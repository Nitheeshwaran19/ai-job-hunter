package com.jobhunter.ai;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ResumeAiAdvisor {
    private static final Logger log = LoggerFactory.getLogger(ResumeAiAdvisor.class);

    private final Optional<SpringAiResumeCoach> springAiResumeCoach;

    public ResumeAiAdvisor(Optional<SpringAiResumeCoach> springAiResumeCoach) {
        this.springAiResumeCoach = springAiResumeCoach;
    }

    public ResumeAiAdvice advise(String resumeText, List<String> detectedSkills) {
        if (springAiResumeCoach.isEmpty()) {
            log.warn("Local Spring AI coach is unavailable; deterministic resume checks remain active.");
            return new ResumeAiAdvice("DETERMINISTIC", "UNAVAILABLE",
                    "Local AI is unavailable; deterministic resume checks remain active.", List.of());
        }
        try {
            List<String> suggestions = springAiResumeCoach.get()
                    .suggestImprovements(resumeText, detectedSkills);
            return new ResumeAiAdvice("SPRING_AI_OLLAMA", "ACTIVE",
                    "Spring AI suggestions are separate from verified resume facts and do not edit the resume.",
                    suggestions);
        } catch (RuntimeException exception) {
            log.warn("Local AI resume coaching failed; retaining deterministic analysis: {}",
                    exception.getMessage());
            return new ResumeAiAdvice("DETERMINISTIC", "FALLBACK",
                    "Local AI did not respond; deterministic resume checks remain active.", List.of());
        }
    }

    public ProfileExtractionAdvice extractProfile(String resumeText, Map<String, Object> profile) {
        if (springAiResumeCoach.isEmpty()) {
            return new ProfileExtractionAdvice("UNAVAILABLE", List.of(), List.of());
        }
        try {
            SpringAiResumeCoach.ProfileExtraction extraction =
                    springAiResumeCoach.get().extractProfileEvidence(resumeText);
            LinkedHashSet<String> roles = new LinkedHashSet<>();
            LinkedHashSet<String> skills = new LinkedHashSet<>();
            Object existingRoles = profile.get("preferredRoles");
            if (existingRoles instanceof List<?> list) {
                list.stream().filter(String.class::isInstance).map(String.class::cast)
                        .filter(role -> !role.isBlank()).forEach(roles::add);
            }
            Object existingSkills = profile.get("skills");
            if (existingSkills instanceof List<?> list) {
                list.stream().filter(String.class::isInstance).map(String.class::cast)
                        .filter(skill -> !skill.isBlank()).forEach(skills::add);
            }
            if (extraction.roles() != null) {
                for (SpringAiResumeCoach.RoleEvidence evidence : extraction.roles()) {
                    if (evidence == null || evidence.role() == null || evidence.evidence() == null) continue;
                    String role = evidence.role().trim();
                    String quote = evidence.evidence().trim();
                    if (!role.isBlank() && !quote.isBlank()
                            && containsIgnoreCase(resumeText, quote)
                            && containsIgnoreCase(quote, role)) {
                        roles.add(role);
                    }
                }
            }
            if (extraction.skills() != null) {
                for (SpringAiResumeCoach.SkillEvidence evidence : extraction.skills()) {
                    if (evidence == null || evidence.skill() == null || evidence.evidence() == null) continue;
                    String skill = evidence.skill().trim();
                    String quote = evidence.evidence().trim();
                    if (!skill.isBlank() && !quote.isBlank()
                            && containsIgnoreCase(resumeText, quote)
                            && containsIgnoreCase(quote, skill)) {
                        skills.add(skill);
                    }
                }
            }
            if (!roles.isEmpty()) profile.put("preferredRoles", roles.stream().limit(3).toList());
            if (!skills.isEmpty()) {
                List<String> verifiedSkills = skills.stream().limit(80).toList();
                profile.put("skills", verifiedSkills);
                profile.put("technologies", verifiedSkills);
            }
            String headlineEvidence = extraction.headlineEvidence();
            if (headlineEvidence != null && !headlineEvidence.isBlank()
                    && containsIgnoreCase(resumeText, headlineEvidence.trim())
                    && isRoleTitleEvidence(headlineEvidence)) {
                profile.put("headline", headlineEvidence.trim());
            }
            return new ProfileExtractionAdvice("ACTIVE", List.copyOf(roles), List.copyOf(skills));
        } catch (RuntimeException exception) {
            log.warn("Local AI profile extraction failed; retaining verified extraction: {}",
                    exception.getMessage());
            return new ProfileExtractionAdvice("FALLBACK", List.of(), List.of());
        }
    }

    public ResumeReviewAdvice reviewResume(String resumeText, List<String> detectedSkills) {
        if (springAiResumeCoach.isEmpty()) {
            return new ResumeReviewAdvice("UNAVAILABLE", List.of());
        }
        try {
            List<String> suggestions =
                    springAiResumeCoach.get().reviewResume(resumeText, detectedSkills);
            List<String> usableSuggestions = suggestions == null ? List.of()
                    : suggestions.stream().filter(value -> value != null && !value.isBlank())
                    .map(String::trim).map(value -> value.length() > 160
                            ? value.substring(0, 160).stripTrailing() : value)
                    .limit(3).toList();
            return new ResumeReviewAdvice("ACTIVE", usableSuggestions);
        } catch (RuntimeException exception) {
            log.warn("Local AI resume review failed; retaining deterministic analysis: {}",
                    exception.getMessage());
            return new ResumeReviewAdvice("FALLBACK", List.of());
        }
    }

    private boolean containsIgnoreCase(String source, String value) {
        return source != null && value != null
                && source.toLowerCase(java.util.Locale.ROOT).contains(value.toLowerCase(java.util.Locale.ROOT));
    }

    private boolean isRoleTitleEvidence(String value) {
        return value.matches("(?i).*\\b(engineer|developer|analyst|architect|manager|designer|consultant|specialist|scientist|tester|administrator)\\b.*");
    }

    public record ResumeAiAdvice(String provider, String status, String message,
                                 List<String> suggestions) {}
    public record ProfileExtractionAdvice(String status, List<String> roles, List<String> skills) {}
    public record ResumeReviewAdvice(String status, List<String> suggestions) {}
}
