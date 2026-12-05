package com.jobhunter.resume;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.ai.LocalAiProvider;
import com.jobhunter.ai.ResumeAiAdvisor;
import com.jobhunter.config.CurrentUserService;
import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.ResumeEntity;
import com.jobhunter.domain.SearchPreferenceEntity;
import com.jobhunter.domain.SkillEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.ResumeRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.SkillRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ResumeService {
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".pdf", ".docx");

    private final CurrentUserService currentUserService;
    private final ResumeRepository resumeRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final SkillRepository skillRepository;
    private final SearchPreferenceRepository searchPreferenceRepository;
    private final ResumeTextExtractor resumeTextExtractor;
    private final LocalAiProvider localAiProvider;
    private final ResumeAiAdvisor resumeAiAdvisor;
    private final ObjectMapper objectMapper;

    public ResumeService(CurrentUserService currentUserService, ResumeRepository resumeRepository,
                         CandidateProfileRepository candidateProfileRepository, SkillRepository skillRepository,
                         SearchPreferenceRepository searchPreferenceRepository, ResumeTextExtractor resumeTextExtractor,
                         LocalAiProvider localAiProvider, ResumeAiAdvisor resumeAiAdvisor,
                         ObjectMapper objectMapper) {
        this.currentUserService = currentUserService;
        this.resumeRepository = resumeRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.skillRepository = skillRepository;
        this.searchPreferenceRepository = searchPreferenceRepository;
        this.resumeTextExtractor = resumeTextExtractor;
        this.localAiProvider = localAiProvider;
        this.resumeAiAdvisor = resumeAiAdvisor;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> uploadAndProcessMasterResume(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Uploaded resume file must not be empty.");
        if (file.getSize() > MAX_FILE_BYTES) throw new IllegalArgumentException("Resume file exceeds maximum allowed size of 10MB.");
        String originalName = file.getOriginalFilename() == null ? "resume" : file.getOriginalFilename().trim();
        String lowerName = originalName.toLowerCase(Locale.ROOT);
        if (ALLOWED_EXTENSIONS.stream().noneMatch(lowerName::endsWith)) {
            throw new IllegalArgumentException("Only PDF (.pdf) and Word (.docx) resumes are supported.");
        }

        String extractedText = resumeTextExtractor.extractText(originalName, file.getBytes());
        if (extractedText == null || extractedText.isBlank()) {
            throw new IllegalArgumentException("Could not extract readable text from the uploaded resume.");
        }
        UserEntity user = currentUserService.requireCurrentUser();
        ResumeProcessingResult review = processResume(extractedText);
        Map<String, Object> profileData = review.profile();
        List<String> detectedSkills = review.skills();
        Map<String, Object> analysisData = review.analysis();

        ResumeEntity resume = new ResumeEntity();
        resume.setUser(user);
        resume.setFileName(originalName);
        resume.setContentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType());
        resume.setFileSizeBytes(file.getSize());
        resume.setRawText(extractedText);
        resume.setAnalysisJson(toJson(analysisData));
        resume.setMaster(true);
        ResumeEntity savedResume = resumeRepository.save(resume);

        CandidateProfileEntity profile = candidateProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> { CandidateProfileEntity p = new CandidateProfileEntity(); p.setUser(user); return p; });
        profile.setHeadline((String) profileData.get("headline"));
        profile.setSummary((String) profileData.get("summary"));
        if (profileData.get("yearsOfExperience") instanceof BigDecimal years) profile.setYearsOfExperience(years);
        @SuppressWarnings("unchecked")
        List<String> locations = (List<String>) profileData.getOrDefault("locations", List.of());
        if (!locations.isEmpty()) {
            if (profile.getCurrentLocation() == null || profile.getCurrentLocation().isBlank()) profile.setCurrentLocation(locations.getFirst());
            if (profile.getPreferredLocations() == null || profile.getPreferredLocations().isBlank()) {
                profile.setPreferredLocations(String.join(", ", locations));
            }
        }
        profile.setStructuredJson(toJson(profileData));
        CandidateProfileEntity savedProfile = candidateProfileRepository.save(profile);

        SearchPreferenceEntity prefs = searchPreferenceRepository.findByUserId(user.getId())
                .orElseGet(() -> { SearchPreferenceEntity p = new SearchPreferenceEntity(); p.setUser(user); return p; });
        @SuppressWarnings("unchecked")
        List<String> roles = (List<String>) profileData.getOrDefault("preferredRoles", List.of());
        if ((prefs.getTargetRoles() == null || prefs.getTargetRoles().isBlank()) && !roles.isEmpty()) {
            prefs.setTargetRoles(String.join(", ", roles));
        }
        if (prefs.getRequiredSkills() == null || prefs.getRequiredSkills().isBlank()) prefs.setRequiredSkills(String.join(", ", detectedSkills));
        searchPreferenceRepository.save(prefs);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("resumeId", savedResume.getId());
        response.put("fileName", savedResume.getFileName());
        response.put("fileSizeBytes", savedResume.getFileSizeBytes());
        response.put("extractedTextPreview", extractedText.substring(0, Math.min(500, extractedText.length())));
        response.put("candidateProfileId", savedProfile.getId());
        response.put("profile", profileData);
        response.put("analysis", analysisData);
        return response;
    }

    @Transactional
    public Map<String, Object> reanalyzeMasterResume() {
        UserEntity user = currentUserService.requireCurrentUser();
        ResumeEntity resume = resumeRepository.findFirstByUserIdAndMasterTrueOrderByCreatedAtDesc(user.getId())
                .orElseThrow(() -> new IllegalStateException("Upload a master resume before refreshing its review."));
        String extractedText = resume.getRawText();
        if (extractedText == null || extractedText.isBlank()) {
            throw new IllegalStateException("The saved resume has no readable text. Upload it again to refresh the review.");
        }

        ResumeProcessingResult review = processResume(extractedText);
        Map<String, Object> profileData = review.profile();
        List<String> detectedSkills = review.skills();
        Map<String, Object> analysisData = review.analysis();
        resume.setAnalysisJson(toJson(analysisData));
        resumeRepository.save(resume);

        CandidateProfileEntity profile = candidateProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> { CandidateProfileEntity p = new CandidateProfileEntity(); p.setUser(user); return p; });
        profile.setHeadline((String) profileData.get("headline"));
        profile.setSummary((String) profileData.get("summary"));
        if (profileData.get("yearsOfExperience") instanceof BigDecimal years) profile.setYearsOfExperience(years);
        @SuppressWarnings("unchecked")
        List<String> locations = (List<String>) profileData.getOrDefault("locations", List.of());
        if (!locations.isEmpty()) {
            if (profile.getCurrentLocation() == null || profile.getCurrentLocation().isBlank()) {
                profile.setCurrentLocation(locations.getFirst());
            }
            if (profile.getPreferredLocations() == null || profile.getPreferredLocations().isBlank()) {
                profile.setPreferredLocations(String.join(", ", locations));
            }
        }
        profile.setStructuredJson(toJson(profileData));
        CandidateProfileEntity savedProfile = candidateProfileRepository.save(profile);

        SearchPreferenceEntity preferences = searchPreferenceRepository.findByUserId(user.getId())
                .orElseGet(() -> { SearchPreferenceEntity p = new SearchPreferenceEntity(); p.setUser(user); return p; });
        @SuppressWarnings("unchecked")
        List<String> roles = (List<String>) profileData.getOrDefault("preferredRoles", List.of());
        if ((preferences.getTargetRoles() == null || preferences.getTargetRoles().isBlank()) && !roles.isEmpty()) {
            preferences.setTargetRoles(String.join(", ", roles));
        }
        if (preferences.getRequiredSkills() == null || preferences.getRequiredSkills().isBlank()) {
            preferences.setRequiredSkills(String.join(", ", detectedSkills));
        }
        searchPreferenceRepository.save(preferences);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("resumeId", resume.getId());
        response.put("fileName", resume.getFileName());
        response.put("fileSizeBytes", resume.getFileSizeBytes());
        response.put("extractedTextPreview", extractedText.substring(0, Math.min(500, extractedText.length())));
        response.put("candidateProfileId", savedProfile.getId());
        response.put("profile", profileData);
        response.put("analysis", analysisData);
        return response;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMasterResume() {
        UserEntity user = currentUserService.requireCurrentUser();
        return resumeRepository.findFirstByUserIdAndMasterTrueOrderByCreatedAtDesc(user.getId())
                .map(resume -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", resume.getId());
                    map.put("fileName", resume.getFileName());
                    map.put("contentType", resume.getContentType());
                    map.put("fileSizeBytes", resume.getFileSizeBytes());
                    map.put("rawText", resume.getRawText());
                    map.put("analysisJson", resume.getAnalysisJson());
                    map.put("profile", candidateProfileRepository.findByUserId(user.getId())
                            .map(profile -> parseProfile(profile.getStructuredJson()))
                            .orElse(Map.of()));
                    map.put("createdAt", resume.getCreatedAt());
                    return map;
                }).orElse(Map.of("found", false));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCandidateProfile() {
        UserEntity user = currentUserService.requireCurrentUser();
        return candidateProfileRepository.findByUserId(user.getId())
                .map(profile -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", profile.getId());
                    map.put("headline", profile.getHeadline());
                    map.put("summary", profile.getSummary());
                    map.put("yearsOfExperience", profile.getYearsOfExperience());
                    map.put("currentLocation", profile.getCurrentLocation());
                    map.put("preferredLocations", profile.getPreferredLocations());
                    map.put("remotePreference", profile.getRemotePreference());
                    map.put("noticePeriodDays", profile.getNoticePeriodDays());
                    map.put("currentCompensation", profile.getCurrentCompensation());
                    map.put("expectedCompensation", profile.getExpectedCompensation());
                    map.put("workAuthorization", profile.getWorkAuthorization());
                    map.put("sponsorshipRequired", profile.getSponsorshipRequired());
                    map.put("relocationWilling", profile.getRelocationWilling());
                    map.put("structuredJson", profile.getStructuredJson());
                    map.put("updatedAt", profile.getUpdatedAt());
                    return map;
                }).orElse(Map.of("found", false));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize JSON", exception);
        }
    }

    private ResumeProcessingResult processResume(String extractedText) {
        Map<String, Object> profileData = localAiProvider.extractProfileFromResumeText(extractedText);
        List<String> detectedSkills = extractSkills(profileData);
        ResumeAiAdvisor.ResumeReviewAdvice advice =
                resumeAiAdvisor.reviewResume(extractedText, detectedSkills);
        saveDetectedSkills(detectedSkills);
        Map<String, Object> analysisData = localAiProvider.analyzeResume(extractedText, detectedSkills);
        analysisData.put("aiProvider", "ACTIVE".equals(advice.status())
                ? "SPRING_AI_OLLAMA" : "DETERMINISTIC");
        analysisData.put("aiStatus", advice.status());
        analysisData.put("aiMessage", switch (advice.status()) {
            case "ACTIVE" -> "Coaching was generated in one bounded local AI pass; profile facts remain deterministic.";
            case "UNAVAILABLE" -> "Local AI is unavailable; deterministic resume analysis was retained.";
            default -> "Local AI review failed; deterministic resume analysis was retained.";
        });
        analysisData.put("aiSuggestions", advice.suggestions());
        return new ResumeProcessingResult(profileData, detectedSkills, analysisData);
    }

    private List<String> extractSkills(Map<String, Object> profileData) {
        Object rawSkills = profileData.get("skills");
        if (rawSkills instanceof List<?> list) {
            return list.stream().filter(String.class::isInstance).map(String.class::cast).toList();
        }
        return List.of();
    }

    private void saveDetectedSkills(List<String> skills) {
        for (String skillName : skills) {
            skillRepository.findByNameIgnoreCase(skillName).orElseGet(() -> {
                SkillEntity skill = new SkillEntity();
                skill.setName(skillName);
                skill.setCategory("TECHNICAL");
                return skillRepository.save(skill);
            });
        }
    }

    private record ResumeProcessingResult(Map<String, Object> profile, List<String> skills,
                                          Map<String, Object> analysis) {}

    private Map<String, Object> parseProfile(String structuredJson) {
        if (structuredJson == null || structuredJson.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(structuredJson, new TypeReference<>() {});
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Saved candidate profile is not valid JSON.", exception);
        }
    }
}
