package com.jobhunter.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobhunter.ai.LocalAiProvider;
import com.jobhunter.domain.CandidateProfileEntity;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.ResumeEntity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class ResumeTailoringService {
    private final LocalAiProvider localAiProvider;
    private final ObjectMapper objectMapper;

    public ResumeTailoringService(LocalAiProvider localAiProvider, ObjectMapper objectMapper) {
        this.localAiProvider = localAiProvider;
        this.objectMapper = objectMapper;
    }

    public TailoredPackage tailorTruthfully(ResumeEntity masterResume,
                                            CandidateProfileEntity profile,
                                            JobEntity job) {
        String masterText = masterResume != null && masterResume.getRawText() != null
                ? masterResume.getRawText() : "";
        List<String> candidateSkills = localAiProvider.detectSkills(masterText);
        String jobText = safe(job.getTitle()) + " " + safe(job.getDescriptionText());
        List<String> jobSkills = localAiProvider.detectSkills(jobText);

        List<String> groundedMatchingSkills = new ArrayList<>();
        List<String> honestGaps = new ArrayList<>();
        for (String jobSkill : jobSkills) {
            if (candidateSkills.stream().anyMatch(skill -> skill.equalsIgnoreCase(jobSkill))) {
                groundedMatchingSkills.add(jobSkill);
            } else {
                honestGaps.add(jobSkill);
            }
        }

        List<String> relevantMasterLines = masterText.lines()
                .map(String::trim)
                .filter(line -> !line.isEmpty())
                .filter(line -> {
                    String lower = line.toLowerCase(Locale.ROOT);
                    for (String skill : groundedMatchingSkills) {
                        if (lower.contains(skill.toLowerCase(Locale.ROOT))) return true;
                    }
                    return lower.contains("experience") || lower.contains("project")
                            || lower.contains("skill") || lower.contains("backend")
                            || lower.contains("java");
                })
                .limit(20)
                .toList();

        StringBuilder tailored = new StringBuilder();
        tailored.append("TARGET ROLE: ").append(job.getTitle()).append(" (").append(job.getCompany()).append(")\n");
        if (profile != null && profile.getHeadline() != null) {
            tailored.append("HEADLINE (FROM MASTER RESUME): ").append(profile.getHeadline()).append("\n");
        }
        tailored.append("RELEVANT VERIFIED SKILLS: ")
                .append(groundedMatchingSkills.isEmpty()
                        ? String.join(", ", candidateSkills)
                        : String.join(", ", groundedMatchingSkills))
                .append("\n\n");
        tailored.append("SELECTED MASTER RESUME HIGHLIGHTS (UNMODIFIED FACTS):\n");
        for (String line : relevantMasterLines) tailored.append("- ").append(line).append("\n");
        if (!honestGaps.isEmpty()) {
            tailored.append("\nSKILL GAPS NOT IN MASTER RESUME (NOT ADDED): ")
                    .append(String.join(", ", honestGaps)).append("\n");
        }

        String emphasizedSkills = groundedMatchingSkills.isEmpty()
                ? String.join(", ", candidateSkills)
                : String.join(", ", groundedMatchingSkills);
        String coverLetter = String.format(
                "Dear %s Hiring Team,\n\nI am applying for the %s role. Based on my background in %s, "
                        + "I bring hands-on experience aligned with your backend and engineering needs. "
                        + "Any additional skills noted in the job description (%s) are transparently identified "
                        + "rather than overstated.\n\nSincerely,\n%s",
                job.getCompany(), job.getTitle(), emphasizedSkills,
                honestGaps.isEmpty() ? "none" : String.join(", ", honestGaps),
                profile != null && profile.getHeadline() != null ? profile.getHeadline() : "Candidate");

        Map<String, Object> notes = new LinkedHashMap<>();
        notes.put("groundedInMasterResumeOnly", true);
        notes.put("fabricatedContentAllowed", false);
        notes.put("emphasizedVerifiedSkills", groundedMatchingSkills);
        notes.put("unverifiedJobSkillsExcluded", honestGaps);
        notes.put("atsCheck", honestGaps.isEmpty()
                ? "Verified resume skills align well with detected posting keywords."
                : "Missing posting keywords not present in master resume: " + String.join(", ", honestGaps));

        return new TailoredPackage(tailored.toString(), coverLetter, toJson(notes));
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            return "{}";
        }
    }

    public record TailoredPackage(String tailoredResumeText,
                                  String coverLetterText,
                                  String tailoringNotesJson) {}
}
