package com.jobhunter.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.config.ResourceNotFoundException;
import com.jobhunter.config.CurrentUserService;
import com.jobhunter.domain.ApplicationEntity;
import com.jobhunter.domain.ApplicationEventEntity;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.ResumeEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.ApplicationEventRepository;
import com.jobhunter.repository.ApplicationRepository;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.JobRepository;
import com.jobhunter.repository.ResumeRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.Instant;
import java.util.EnumSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationWorkflowService {
    private final CurrentUserService currentUserService;
    private final JobRepository jobRepository;
    private final ResumeRepository resumeRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationEventRepository applicationEventRepository;
    private final ResumeTailoringService tailoringService;
    private final ApplicationProvider applicationProvider;
    private final ObjectMapper objectMapper;

    public ApplicationWorkflowService(CurrentUserService currentUserService,
                                      JobRepository jobRepository,
                                      ResumeRepository resumeRepository,
                                      CandidateProfileRepository candidateProfileRepository,
                                      ApplicationRepository applicationRepository,
                                      ApplicationEventRepository applicationEventRepository,
                                      ResumeTailoringService tailoringService,
                                      ApplicationProvider applicationProvider,
                                      ObjectMapper objectMapper) {
        this.currentUserService = currentUserService;
        this.jobRepository = jobRepository;
        this.resumeRepository = resumeRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.applicationRepository = applicationRepository;
        this.applicationEventRepository = applicationEventRepository;
        this.tailoringService = tailoringService;
        this.applicationProvider = applicationProvider;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> prepareOrRunApplication(Long jobId) {
        UserEntity user = currentUserService.requireCurrentUser();
        JobEntity job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found: " + jobId));
        if (job.getImportedBy() != null && !job.getImportedBy().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Job not found: " + jobId);
        }

        ApplicationEntity existing = applicationRepository.findByUserIdAndJobId(user.getId(), job.getId()).orElse(null);
        if (existing != null) return toDetailMap(existing, true);

        ResumeEntity masterResume = resumeRepository
                .findFirstByUserIdAndMasterTrueOrderByCreatedAtDesc(user.getId()).orElse(null);
        CandidateProfileEntity profile = candidateProfileRepository.findByUserId(user.getId()).orElse(null);
        ResumeTailoringService.TailoredPackage tailored = tailoringService.tailorTruthfully(masterResume, profile, job);

        ApplicationEntity application = new ApplicationEntity();
        application.setUser(user);
        application.setJob(job);
        application.setResume(masterResume);
        application.setTailoredResumeText(tailored.tailoredResumeText());
        application.setCoverLetterText(tailored.coverLetterText());
        application.setTailoringNotesJson(tailored.tailoringNotesJson());
        application.setStatus(ApplicationStatus.TAILORED);
        application = applicationRepository.save(application);
        recordEvent(application, null, ApplicationStatus.TAILORED,
                "Tailored resume truthfully from master resume.");

        List<String> missingAnswers = findMissingRequiredAnswers(profile);
        if (!missingAnswers.isEmpty()) {
            ApplicationStatus previous = application.getStatus();
            application.setStatus(ApplicationStatus.NEEDS_USER_INPUT);
            application.setMissingAnswersJson(toJson(missingAnswers));
            application = applicationRepository.save(application);
            recordEvent(application, previous, ApplicationStatus.NEEDS_USER_INPUT,
                    "Missing reusable profile answers (no guessing): " + String.join(", ", missingAnswers));
            return toDetailMap(application, false);
        }

        ApplicationStatus previous = application.getStatus();
        application = applicationProvider.executeOrPrepare(application, job);
        application = applicationRepository.save(application);
        recordEvent(application, previous, application.getStatus(),
                "Prepared application package for " + job.getApplyUrl());
        return toDetailMap(application, false);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listApplications() {
        UserEntity user = currentUserService.requireCurrentUser();
        return applicationRepository.findByUserIdOrderByUpdatedAtDesc(user.getId()).stream()
                .map(this::toSummaryMap)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getApplicationDetail(Long id) {
        UserEntity user = currentUserService.requireCurrentUser();
        ApplicationEntity application = applicationRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found: " + id));
        return toDetailMap(application, false);
    }

    @Transactional
    public Map<String, Object> updateApplicationStatus(Long id, ApplicationStatusUpdateRequest request) {
        UserEntity user = currentUserService.requireCurrentUser();
        ApplicationEntity application = applicationRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Application not found: " + id));
        ApplicationStatus current = application.getStatus();
        ApplicationStatus next = request.status();
        if (!allowedNextStatuses(current).contains(next)) {
            throw new IllegalArgumentException(
                    "Cannot change application status from " + current + " to " + next + ".");
        }

        if ((current == ApplicationStatus.TAILORED || current == ApplicationStatus.NEEDS_USER_INPUT)
                && (next == ApplicationStatus.READY_TO_APPLY || next == ApplicationStatus.MANUAL_REQUIRED)) {
            CandidateProfileEntity profile = candidateProfileRepository
                    .findByUserId(application.getUser().getId()).orElse(null);
            List<String> missingAnswers = findMissingRequiredAnswers(profile);
            if (!missingAnswers.isEmpty()) {
                throw new IllegalArgumentException(
                        "Complete these profile answers before marking this application ready: "
                                + String.join(", ", missingAnswers));
            }
            ApplicationStatus preparedStatus =
                    applicationProvider.executeOrPrepare(application, application.getJob()).getStatus();
            if (preparedStatus != next) {
                throw new IllegalArgumentException(
                        "This job should be tracked as " + preparedStatus + " based on its application provider.");
            }
            application.setMissingAnswersJson(null);
        }

        application.setStatus(next);
        if (next == ApplicationStatus.APPLIED) {
            application.setAppliedAt(Instant.now());
        }
        application = applicationRepository.save(application);
        String details = request.details() == null || request.details().isBlank()
                ? "Status updated by user."
                : request.details().trim();
        recordEvent(application, current, next, details);
        return toDetailMap(application, false);
    }

    private EnumSet<ApplicationStatus> allowedNextStatuses(ApplicationStatus current) {
        return switch (current) {
            case TAILORED -> EnumSet.of(
                    ApplicationStatus.NEEDS_USER_INPUT,
                    ApplicationStatus.READY_TO_APPLY,
                    ApplicationStatus.MANUAL_REQUIRED);
            case NEEDS_USER_INPUT -> EnumSet.of(
                    ApplicationStatus.READY_TO_APPLY,
                    ApplicationStatus.MANUAL_REQUIRED);
            case READY_TO_APPLY -> EnumSet.of(
                    ApplicationStatus.APPLIED,
                    ApplicationStatus.MANUAL_REQUIRED);
            case MANUAL_REQUIRED -> EnumSet.of(ApplicationStatus.APPLIED);
            case APPLIED -> EnumSet.of(
                    ApplicationStatus.INTERVIEW,
                    ApplicationStatus.REJECTED,
                    ApplicationStatus.OFFER);
            case INTERVIEW -> EnumSet.of(ApplicationStatus.REJECTED, ApplicationStatus.OFFER);
            default -> EnumSet.noneOf(ApplicationStatus.class);
        };
    }

    private List<String> findMissingRequiredAnswers(CandidateProfileEntity profile) {
        List<String> missing = new ArrayList<>();
        if (profile == null) {
            missing.add("currentLocation");
            missing.add("noticePeriodDays");
            missing.add("workAuthorization");
            return missing;
        }
        if (profile.getCurrentLocation() == null || profile.getCurrentLocation().isBlank()) {
            missing.add("currentLocation");
        }
        if (profile.getNoticePeriodDays() == null) {
            missing.add("noticePeriodDays");
        }
        if (profile.getWorkAuthorization() == null || profile.getWorkAuthorization().isBlank()) {
            missing.add("workAuthorization");
        }
        return missing;
    }

    private void recordEvent(ApplicationEntity application, ApplicationStatus from,
                             ApplicationStatus to, String details) {
        ApplicationEventEntity event = new ApplicationEventEntity();
        event.setApplication(application);
        event.setFromStatus(from);
        event.setToStatus(to);
        event.setDetails(details);
        applicationEventRepository.save(event);
    }

    private Map<String, Object> toSummaryMap(ApplicationEntity application) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", application.getId());
        map.put("jobId", application.getJob().getId());
        map.put("jobTitle", application.getJob().getTitle());
        map.put("company", application.getJob().getCompany());
        map.put("applyUrl", application.getJob().getApplyUrl());
        map.put("status", application.getStatus().name());
        map.put("missingAnswersJson", application.getMissingAnswersJson());
        map.put("externalSubmissionRef", application.getExternalSubmissionRef());
        map.put("createdAt", application.getCreatedAt());
        map.put("updatedAt", application.getUpdatedAt());
        map.put("appliedAt", application.getAppliedAt());
        return map;
    }

    private Map<String, Object> toDetailMap(ApplicationEntity application, boolean alreadyExisted) {
        Map<String, Object> map = toSummaryMap(application);
        map.put("alreadyExisted", alreadyExisted);
        map.put("tailoredResumeText", application.getTailoredResumeText());
        map.put("coverLetterText", application.getCoverLetterText());
        map.put("tailoringNotesJson", application.getTailoringNotesJson());
        map.put("errorMessage", application.getErrorMessage());
        map.put("events", applicationEventRepository.findByApplicationIdOrderByCreatedAtAsc(application.getId()).stream()
                .map(event -> Map.of(
                        "id", event.getId(),
                        "fromStatus", event.getFromStatus() == null ? "" : event.getFromStatus().name(),
                        "toStatus", event.getToStatus().name(),
                        "details", event.getDetails() == null ? "" : event.getDetails(),
                        "createdAt", event.getCreatedAt().toString()))
                .toList());
        return map;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            return "[]";
        }
    }
}
