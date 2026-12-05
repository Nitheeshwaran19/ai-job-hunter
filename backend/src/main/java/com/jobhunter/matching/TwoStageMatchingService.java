package com.jobhunter.matching;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.ai.LocalAiProvider;
import com.jobhunter.ai.SpringAiResumeCoach;
import com.jobhunter.config.CurrentUserService;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.SearchPreferenceEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.domain.UserJobMatchEntity;
import com.jobhunter.repository.ApplicationRepository;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.JobRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.UserRepository;
import com.jobhunter.repository.UserJobMatchRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TwoStageMatchingService {
    private static final Logger log = LoggerFactory.getLogger(TwoStageMatchingService.class);
    private static final int MAX_AI_MATCH_REVIEWS = 20;
    private final CurrentUserService currentUserService;
    private final UserRepository userRepository;
    private final UserJobMatchRepository userJobMatchRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final SearchPreferenceRepository searchPreferenceRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final LocalAiProvider localAiProvider;
    private final ObjectMapper objectMapper;
    private final Optional<SpringAiResumeCoach> aiAssistant;

    public TwoStageMatchingService(CurrentUserService currentUserService,
                                   UserRepository userRepository,
                                   CandidateProfileRepository candidateProfileRepository,
                                   SearchPreferenceRepository searchPreferenceRepository,
                                   JobRepository jobRepository,
                                   ApplicationRepository applicationRepository,
                                   UserJobMatchRepository userJobMatchRepository,
                                   LocalAiProvider localAiProvider,
                                   ObjectMapper objectMapper,
                                   Optional<SpringAiResumeCoach> aiAssistant) {
        this.currentUserService = currentUserService;
        this.userRepository = userRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.searchPreferenceRepository = searchPreferenceRepository;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
        this.userJobMatchRepository = userJobMatchRepository;
        this.localAiProvider = localAiProvider;
        this.objectMapper = objectMapper;
        this.aiAssistant = aiAssistant;
    }

    @Transactional
    public Map<String, Object> runMatchingBatch(int limit) {
        return runMatchingBatch(limit, currentUserService.requireCurrentUser());
    }

    @Transactional
    public Map<String, Object> runMatchingBatch(int limit, UserEntity user) {
        CandidateProfileEntity profile = candidateProfileRepository.findByUserId(user.getId()).orElse(null);
        SearchPreferenceEntity prefs = searchPreferenceRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    SearchPreferenceEntity preference = new SearchPreferenceEntity();
                    preference.setUser(user);
                    return searchPreferenceRepository.save(preference);
                });

        Set<String> candidateSkills = extractCandidateSkillSet(profile);
        BigDecimal candidateYears = profile == null ? null : profile.getYearsOfExperience();
        List<String> targetRoles = resolveTargetRoles(profile, prefs);
        List<String> preferredLocations = splitCsv(prefs.getPreferredLocations());
        List<String> mandatorySkills = splitCsv(prefs.getRequiredSkills());
        int safeLimit = Math.min(250, Math.max(1, limit));
        Instant now = Instant.now();

        List<JobEntity> candidates = jobRepository.findAll().stream()
                .filter(job -> job.getImportedBy() == null
                        || job.getImportedBy().getId().equals(user.getId()))
                .filter(job -> job.getStatus() == ApplicationStatus.DISCOVERED
                        || job.getStatus() == ApplicationStatus.ANALYZED)
                .limit(safeLimit)
                .toList();

        int evaluatedCount = 0;
        int skippedStage1Count = 0;
        int autoApplyCandidates = 0;
        int reviewCandidates = 0;
        int needsInputCandidates = 0;
        int skippedScoreCount = 0;
        int aiEvaluatedCount = 0;
        boolean aiUnavailable = false;
        List<JobMatchResult> topResults = new ArrayList<>();

        for (JobEntity job : candidates) {
            if (job.getExpiresAt() != null && job.getExpiresAt().isBefore(now)) {
                job.setStatus(ApplicationStatus.EXPIRED);
                jobRepository.save(job);
                skippedStage1Count++;
                continue;
            }
            if (applicationRepository.findByUserIdAndJobId(user.getId(), job.getId()).isPresent()) {
                skippedStage1Count++;
                continue;
            }

            evaluatedCount++;
            String jobText = safe(job.getTitle()) + " " + safe(job.getDescriptionText());
            List<String> jobSkills = localAiProvider.detectSkills(jobText);
            List<String> matchedSkills = JobMatchScorer.matchingSkills(jobSkills, candidateSkills);
            List<String> missingSkills = new ArrayList<>(JobMatchScorer.missingSkills(jobSkills, candidateSkills));

            boolean mandatorySatisfied = true;
            for (String required : mandatorySkills) {
                if (JobMatchScorer.hasSkill(jobSkills, required)
                        && !JobMatchScorer.hasSkill(candidateSkills, required)) {
                    mandatorySatisfied = false;
                    if (!containsIgnoreCase(missingSkills, required)) missingSkills.add(required);
                }
            }

            BigDecimal requiredYears = extractRequiredYears(jobText.toLowerCase(Locale.ROOT));
            double experienceRatio = computeExperienceRatio(candidateYears, requiredYears);
            double skillRatio = JobMatchScorer.skillRatio(jobSkills, candidateSkills);
            double roleRatio = JobMatchScorer.roleSimilarity(job.getTitle(), targetRoles);
            double locationRatio = computeLocationSimilarity(job.getLocation(), job.getWorkMode(), preferredLocations);

            int totalWeight = Math.max(1, prefs.getWeightSkills() + prefs.getWeightExperience()
                    + prefs.getWeightRole() + prefs.getWeightLocation());
            double weightedSum = skillRatio * prefs.getWeightSkills()
                    + experienceRatio * prefs.getWeightExperience()
                    + roleRatio * prefs.getWeightRole()
                    + locationRatio * prefs.getWeightLocation();

            int score = (int) Math.round(weightedSum / totalWeight * 100.0);
            SpringAiResumeCoach.JobMatchEvaluation aiEvaluation = null;
            if (!aiUnavailable && aiEvaluatedCount < MAX_AI_MATCH_REVIEWS
                    && !candidateSkills.isEmpty() && !targetRoles.isEmpty() && !jobSkills.isEmpty()
                    && profile != null && notBlank(profile.getStructuredJson()) && aiAssistant.isPresent()) {
                try {
                    aiEvaluation = aiAssistant.get().evaluateJobMatch(profile.getStructuredJson(),
                            job.getTitle(), job.getCompany(), job.getDescriptionText());
                    score = (int) Math.round(score * 0.65 + aiEvaluation.score() * 0.35);
                    aiEvaluatedCount++;
                } catch (RuntimeException exception) {
                    log.warn("Local AI job matching failed for job {}: {}", job.getId(), exception.getMessage());
                    aiUnavailable = true;
                }
            }
            if (!mandatorySatisfied) score = Math.min(score, 69);
            if (candidateSkills.isEmpty() || jobSkills.isEmpty() || targetRoles.isEmpty()) {
                score = Math.min(score, 49);
            }
            score = Math.max(0, Math.min(100, score));

            boolean profileAnswersComplete = hasRequiredApplicationAnswers(profile);
            MatchDecision decision;
            ApplicationStatus nextStatus;
            if (score >= prefs.getAutoApplyMinScore() && mandatorySatisfied) {
                if (!profileAnswersComplete) {
                    decision = MatchDecision.NEEDS_USER_INPUT;
                    nextStatus = ApplicationStatus.NEEDS_USER_INPUT;
                    needsInputCandidates++;
                } else {
                    decision = MatchDecision.AUTO_APPLY;
                    nextStatus = ApplicationStatus.SHORTLISTED;
                    autoApplyCandidates++;
                }
            } else if (score >= prefs.getReviewMinScore()) {
                decision = MatchDecision.REVIEW;
                nextStatus = ApplicationStatus.REVIEW;
                reviewCandidates++;
            } else {
                decision = MatchDecision.SKIP;
                nextStatus = ApplicationStatus.SKIPPED;
                skippedScoreCount++;
            }

            String explanation = buildExplanation(job, score, matchedSkills, missingSkills,
                    mandatorySatisfied, decision, experienceRatio, roleRatio, locationRatio, aiEvaluation);
            UserJobMatchEntity match = userJobMatchRepository.findByUserIdAndJobId(user.getId(), job.getId())
                    .orElseGet(() -> {
                        UserJobMatchEntity created = new UserJobMatchEntity();
                        created.setUser(user);
                        created.setJob(job);
                        return created;
                    });
            match.setMatchScore(score);
            match.setMatchedSkillsJson(toJson(matchedSkills));
            match.setMissingSkillsJson(toJson(missingSkills));
            match.setMandatorySatisfied(mandatorySatisfied);
            match.setMatchExplanation(explanation);
            match.setDecision(decision.name());
            match.setMatchingStatus(nextStatus.name());
            userJobMatchRepository.save(match);

            if (topResults.size() < 15) {
                topResults.add(new JobMatchResult(job.getId(), job.getTitle(), job.getCompany(), score,
                        matchedSkills, missingSkills, mandatorySatisfied, decision, explanation));
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("evaluatedCount", evaluatedCount);
        summary.put("skippedStage1Count", skippedStage1Count);
        summary.put("autoApplyCandidates", autoApplyCandidates);
        summary.put("reviewCandidates", reviewCandidates);
        summary.put("needsInputCandidates", needsInputCandidates);
        summary.put("skippedScoreCount", skippedScoreCount);
        summary.put("aiEvaluatedCount", aiEvaluatedCount);
        summary.put("aiMatchStatus", aiUnavailable ? "FALLBACK"
                : aiEvaluatedCount > 0 ? "ACTIVE" : "NOT_USED");
        summary.put("sampleMatches", topResults);
        return summary;
    }

    @Transactional
    public Map<String, Object> runMatchingForAllUsers(int limit) {
        List<Map<String, Object>> results = userRepository.findAll().stream()
                .filter(user -> user.getPasswordHash() != null)
                .map(user -> {
                    Map<String, Object> result = runMatchingBatch(limit, user);
                    result.put("email", user.getEmail());
                    return result;
                })
                .toList();
        return Map.of("accountsProcessed", results.size(), "results", results);
    }

    private boolean hasRequiredApplicationAnswers(CandidateProfileEntity profile) {
        return profile != null
                && notBlank(profile.getCurrentLocation())
                && profile.getNoticePeriodDays() != null
                && notBlank(profile.getWorkAuthorization());
    }

    private Set<String> extractCandidateSkillSet(CandidateProfileEntity profile) {
        Set<String> skills = new LinkedHashSet<>();
        if (profile != null && notBlank(profile.getStructuredJson())) {
            try {
                Map<String, Object> parsed = objectMapper.readValue(profile.getStructuredJson(),
                        new TypeReference<Map<String, Object>>() {});
                Object rawSkills = parsed.get("skills");
                if (rawSkills instanceof List<?> list) {
                    for (Object item : list) {
                        if (item != null && notBlank(item.toString())) skills.add(item.toString().trim());
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return skills;
    }

    private List<String> resolveTargetRoles(CandidateProfileEntity profile, SearchPreferenceEntity prefs) {
        List<String> configuredRoles = splitCsv(prefs.getTargetRoles());
        if (!configuredRoles.isEmpty()) return configuredRoles;
        if (profile == null || !notBlank(profile.getStructuredJson())) return List.of();
        try {
            Map<String, Object> parsed = objectMapper.readValue(profile.getStructuredJson(),
                    new TypeReference<Map<String, Object>>() {});
            Object roles = parsed.get("preferredRoles");
            if (roles instanceof List<?> list) {
                List<String> values = list.stream()
                        .filter(item -> item != null && notBlank(item.toString()))
                        .map(Object::toString)
                        .map(String::trim)
                        .toList();
                if (!values.isEmpty()) return values;
            }
        } catch (Exception ignored) {
        }
        return notBlank(profile.getHeadline()) ? List.of(profile.getHeadline()) : List.of();
    }

    private double computeExperienceRatio(BigDecimal candidateYears, BigDecimal requiredYears) {
        if (requiredYears == null) return 0.5;
        if (candidateYears == null) return 0.0;
        if (candidateYears.compareTo(requiredYears) >= 0) return 1.0;
        return Math.max(0.0, Math.min(1.0, candidateYears.doubleValue()
                / Math.max(0.5, requiredYears.doubleValue())));
    }

    private double computeLocationSimilarity(String location, String workMode, List<String> preferredLocations) {
        if (preferredLocations.isEmpty()) return 0.5;
        String lowerLocation = safe(location).toLowerCase(Locale.ROOT);
        if ("REMOTE".equalsIgnoreCase(workMode) && preferredLocations.stream()
                .anyMatch(value -> value.equalsIgnoreCase("remote"))) return 1.0;
        for (String preferred : preferredLocations) {
            if (!preferred.isBlank()
                    && lowerLocation.contains(preferred.toLowerCase(Locale.ROOT))) return 1.0;
        }
        return 0.0;
    }

    private BigDecimal extractRequiredYears(String lowerText) {
        Matcher matcher = Pattern.compile("(\\d+(?:\\.\\d+)?)\\+?\\s*(?:years?|yrs?)\\s+(?:of\\s+)?(?:experience|exp)")
                .matcher(lowerText);
        if (matcher.find()) {
            try { return new BigDecimal(matcher.group(1)); } catch (NumberFormatException ignored) {}
        }
        return null;
    }

    private String buildExplanation(JobEntity job, int score, List<String> matched,
                                    List<String> missing, boolean mandatorySatisfied,
                                    MatchDecision decision, double expRatio,
                                    double roleRatio, double locationRatio,
                                    SpringAiResumeCoach.JobMatchEvaluation aiEvaluation) {
        return String.format(
                "Score %d/100 for %s at %s -> Decision: %s. Matched skills (%d): [%s]. Missing skills (%d): [%s]. Mandatory satisfied: %s. Sub-factors -> exp: %.0f%%, role: %.0f%%, location: %.0f%%.",
                score, job.getTitle(), job.getCompany(), decision.name(), matched.size(),
                String.join(", ", matched), missing.size(), String.join(", ", missing),
                mandatorySatisfied ? "YES" : "NO", expRatio * 100, roleRatio * 100, locationRatio * 100)
                + " Education/domain was not scored because the resume has no verified structured education-domain data."
                + (aiEvaluation == null ? "" : " Local AI semantic review: " + aiEvaluation.score()
                + "/100. " + aiEvaluation.reason());
    }

    private boolean containsIgnoreCase(List<String> list, String target) {
        return list.stream().anyMatch(item -> item.equalsIgnoreCase(target));
    }

    private List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(",")).map(String::trim).filter(value -> !value.isEmpty()).toList();
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String toJson(Object value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (Exception exception) { return "[]"; }
    }
}
