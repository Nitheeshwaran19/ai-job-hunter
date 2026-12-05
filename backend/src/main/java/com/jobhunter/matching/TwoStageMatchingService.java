package com.jobhunter.matching;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.ai.LocalAiProvider;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.SearchPreferenceEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.ApplicationRepository;
import com.jobhunter.repository.CandidateProfileRepository;
import com.jobhunter.repository.JobRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TwoStageMatchingService {
    private static final String DEFAULT_USER_EMAIL = "local.candidate@example.com";
    private final UserRepository userRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final SearchPreferenceRepository searchPreferenceRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final LocalAiProvider localAiProvider;
    private final ObjectMapper objectMapper;

    public TwoStageMatchingService(UserRepository userRepository,
                                   CandidateProfileRepository candidateProfileRepository,
                                   SearchPreferenceRepository searchPreferenceRepository,
                                   JobRepository jobRepository,
                                   ApplicationRepository applicationRepository,
                                   LocalAiProvider localAiProvider,
                                   ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.candidateProfileRepository = candidateProfileRepository;
        this.searchPreferenceRepository = searchPreferenceRepository;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
        this.localAiProvider = localAiProvider;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Map<String, Object> runMatchingBatch(int limit) {
        UserEntity user = userRepository.findByEmail(DEFAULT_USER_EMAIL)
                .orElseThrow(() -> new IllegalStateException("Default candidate user not initialized."));
        CandidateProfileEntity profile = candidateProfileRepository.findByUserId(user.getId()).orElse(null);
        SearchPreferenceEntity prefs = searchPreferenceRepository.findByUserId(user.getId())
                .orElseGet(() -> {
                    SearchPreferenceEntity preference = new SearchPreferenceEntity();
                    preference.setUser(user);
                    return searchPreferenceRepository.save(preference);
                });

        Set<String> candidateSkills = extractCandidateSkillSet(profile, prefs);
        BigDecimal candidateYears = profile == null ? null : profile.getYearsOfExperience();
        List<String> targetRoles = splitCsv(prefs.getTargetRoles());
        List<String> preferredLocations = splitCsv(prefs.getPreferredLocations());
        List<String> mandatorySkills = splitCsv(prefs.getRequiredSkills());
        int safeLimit = Math.min(250, Math.max(1, limit));
        Instant now = Instant.now();

        List<JobEntity> candidates = jobRepository.findAll().stream()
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
            String jobText = safe(job.getTitle()) + " " + safe(job.getLocation()) + " " + safe(job.getDescriptionText());
            List<String> jobSkills = localAiProvider.detectSkills(jobText);
            if (jobSkills.isEmpty() && !mandatorySkills.isEmpty()) jobSkills = mandatorySkills;

            List<String> matchedSkills = new ArrayList<>();
            List<String> missingSkills = new ArrayList<>();
            for (String requiredSkill : jobSkills) {
                if (containsIgnoreCase(candidateSkills, requiredSkill)) matchedSkills.add(requiredSkill);
                else missingSkills.add(requiredSkill);
            }

            boolean mandatorySatisfied = true;
            for (String required : mandatorySkills) {
                if (!containsIgnoreCase(candidateSkills, required)
                        && containsIgnoreCaseToken(jobText, required)) {
                    mandatorySatisfied = false;
                    if (!containsIgnoreCase(missingSkills, required)) missingSkills.add(required);
                }
            }

            BigDecimal requiredYears = extractRequiredYears(jobText.toLowerCase(Locale.ROOT));
            double experienceRatio = computeExperienceRatio(candidateYears, requiredYears);
            double skillRatio = jobSkills.isEmpty() ? 0.5 : (double) matchedSkills.size() / jobSkills.size();
            double roleRatio = computeRoleSimilarity(job.getTitle(), targetRoles);
            double locationRatio = computeLocationSimilarity(job.getLocation(), job.getWorkMode(), preferredLocations);
            double domainRatio = computeDomainAndCertRatio(jobText.toLowerCase(Locale.ROOT), candidateSkills);

            int totalWeight = Math.max(1, prefs.getWeightSkills() + prefs.getWeightExperience()
                    + prefs.getWeightRole() + prefs.getWeightLocation() + prefs.getWeightEducationDomain());
            double weightedSum = skillRatio * prefs.getWeightSkills()
                    + experienceRatio * prefs.getWeightExperience()
                    + roleRatio * prefs.getWeightRole()
                    + locationRatio * prefs.getWeightLocation()
                    + domainRatio * prefs.getWeightEducationDomain();

            int score = (int) Math.round(weightedSum / totalWeight * 100.0);
            if (!mandatorySatisfied) score = Math.min(score, 69);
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
                    mandatorySatisfied, decision, experienceRatio, roleRatio, locationRatio);
            job.setMatchScore(score);
            job.setMatchedSkillsJson(toJson(matchedSkills));
            job.setMissingSkillsJson(toJson(missingSkills));
            job.setMandatorySatisfied(mandatorySatisfied);
            job.setMatchExplanation(explanation);
            job.setStatus(nextStatus);
            jobRepository.save(job);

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
        summary.put("sampleMatches", topResults);
        return summary;
    }

    private boolean hasRequiredApplicationAnswers(CandidateProfileEntity profile) {
        return profile != null
                && notBlank(profile.getCurrentLocation())
                && profile.getNoticePeriodDays() != null
                && notBlank(profile.getWorkAuthorization());
    }

    private Set<String> extractCandidateSkillSet(CandidateProfileEntity profile, SearchPreferenceEntity prefs) {
        Set<String> skills = new LinkedHashSet<>(splitCsv(prefs.getRequiredSkills()));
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

    private double computeExperienceRatio(BigDecimal candidateYears, BigDecimal requiredYears) {
        if (requiredYears == null) return 0.8;
        if (candidateYears == null) return 0.5;
        if (candidateYears.compareTo(requiredYears) >= 0) return 1.0;
        return Math.max(0.0, Math.min(1.0, candidateYears.doubleValue()
                / Math.max(0.5, requiredYears.doubleValue())));
    }

    private double computeRoleSimilarity(String title, List<String> targetRoles) {
        if (title == null || title.isBlank()) return 0.0;
        String lowerTitle = title.toLowerCase(Locale.ROOT);
        if (targetRoles.isEmpty()) {
            return lowerTitle.contains("backend") || lowerTitle.contains("software")
                    || lowerTitle.contains("java") ? 0.75 : 0.35;
        }
        for (String role : targetRoles) {
            String lowerRole = role.toLowerCase(Locale.ROOT);
            if (lowerTitle.contains(lowerRole)) return 1.0;
            for (String token : lowerRole.split("\\s+")) {
                if (token.length() > 3 && lowerTitle.contains(token)) return 0.75;
            }
        }
        return 0.25;
    }

    private double computeLocationSimilarity(String location, String workMode, List<String> preferredLocations) {
        if ("REMOTE".equalsIgnoreCase(workMode)) return 1.0;
        if (preferredLocations.isEmpty()) return 0.7;
        String lowerLocation = safe(location).toLowerCase(Locale.ROOT);
        if (lowerLocation.contains("remote")) return 1.0;
        for (String preferred : preferredLocations) {
            if (!preferred.isBlank() && lowerLocation.contains(preferred.toLowerCase(Locale.ROOT))) return 1.0;
        }
        return 0.3;
    }

    private double computeDomainAndCertRatio(String lowerJobText, Set<String> candidateSkills) {
        int hits = 0;
        int checks = 0;
        for (String skill : candidateSkills) {
            checks++;
            if (lowerJobText.contains(skill.toLowerCase(Locale.ROOT))) hits++;
        }
        return checks == 0 ? 0.6 : Math.min(1.0, 0.4 + 0.6 * ((double) hits / checks));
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
                                    double roleRatio, double locationRatio) {
        return String.format(
                "Score %d/100 for %s at %s -> Decision: %s. Matched skills (%d): [%s]. Missing skills (%d): [%s]. Mandatory satisfied: %s. Sub-factors -> exp: %.0f%%, role: %.0f%%, location: %.0f%%.",
                score, job.getTitle(), job.getCompany(), decision.name(), matched.size(),
                String.join(", ", matched), missing.size(), String.join(", ", missing),
                mandatorySatisfied ? "YES" : "NO", expRatio * 100, roleRatio * 100, locationRatio * 100);
    }

    private boolean containsIgnoreCase(Set<String> set, String target) {
        return set.stream().anyMatch(item -> item.equalsIgnoreCase(target));
    }

    private boolean containsIgnoreCase(List<String> list, String target) {
        return list.stream().anyMatch(item -> item.equalsIgnoreCase(target));
    }

    private boolean containsIgnoreCaseToken(String text, String token) {
        return text != null && token != null && !token.isBlank()
                && text.toLowerCase(Locale.ROOT).contains(token.toLowerCase(Locale.ROOT));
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
