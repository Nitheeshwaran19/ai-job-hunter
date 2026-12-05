package com.jobhunter.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class LocalAiProvider implements AiProvider {
    private static final List<String> KNOWN_SKILLS = List.of(
            "Java", "Java 21", "Java 17", "Java 8", "Spring Boot", "Spring",
            "Spring Data JPA", "Hibernate", "Microservices", "REST APIs", "REST",
            "SOAP", "PostgreSQL", "MySQL", "SQL", "Apache Kafka", "Kafka",
            "Docker", "Kubernetes", "Git", "GitLab", "Jenkins", "Maven",
            "Liquibase", "Flyway", "JUnit", "Camunda", "Zeebe", "Redis",
            "TypeScript", "JavaScript", "React", "Next.js", "Python", "AWS"
    );
    private static final List<String> WEAK_VERBS = List.of(
            "worked on", "helped with", "responsible for", "assisted in", "involved in"
    );

    @Override
    public Map<String, Object> extractProfileFromResumeText(String resumeText) {
        String safeText = resumeText == null ? "" : resumeText;
        String lower = safeText.toLowerCase(Locale.ROOT);
        List<String> extractedSkills = detectSkills(safeText);
        BigDecimal yearsExp = extractYearsOfExperience(lower);
        List<String> lines = safeText.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();

        String headline = lines.isEmpty() ? "Software Engineer" : lines.getFirst();
        if (headline.length() > 140) headline = headline.substring(0, 140);
        String summary = String.join(" ", lines.stream().limit(4).toList());
        if (summary.length() > 600) summary = summary.substring(0, 600);

        List<String> inferredRoles = new ArrayList<>();
        if (lower.contains("java") && (lower.contains("spring") || lower.contains("backend"))) {
            inferredRoles.add("Java Backend Developer");
            inferredRoles.add("Spring Boot Developer");
            inferredRoles.add("Backend Engineer");
        }
        if (lower.contains("software engineer") || lower.contains("developer")) inferredRoles.add("Software Engineer");
        if (inferredRoles.isEmpty()) inferredRoles.add("Software Engineer");

        List<String> locations = new ArrayList<>();
        for (String city : List.of("Bengaluru", "Bangalore", "Coimbatore", "Chennai", "Hyderabad", "Pune", "Mumbai", "Remote")) {
            if (lower.contains(city.toLowerCase(Locale.ROOT))) locations.add(city);
        }

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("headline", headline);
        profile.put("summary", summary);
        profile.put("yearsOfExperience", yearsExp);
        profile.put("skills", extractedSkills);
        profile.put("technologies", extractedSkills);
        profile.put("preferredRoles", inferredRoles);
        profile.put("locations", locations);
        profile.put("groundedInResumeOnly", true);
        return profile;
    }

    @Override
    public Map<String, Object> analyzeResume(String resumeText, List<String> detectedSkills) {
        String safeText = resumeText == null ? "" : resumeText;
        String lower = safeText.toLowerCase(Locale.ROOT);
        List<String> weakBullets = new ArrayList<>();
        List<String> betterBulletSuggestions = new ArrayList<>();
        List<String> missingImpactBullets = new ArrayList<>();
        List<String> duplicatePoints = new ArrayList<>();
        List<String> weakVerbsFound = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Pattern metricPattern = Pattern.compile("(\\d+\\s*(%|x|ms|s|sec|hours|days|k|m|million|billion|\\+|years?))", Pattern.CASE_INSENSITIVE);

        for (String line : safeText.lines().map(String::trim).filter(line -> !line.isEmpty()).toList()) {
            String normalized = line.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim();
            if (normalized.length() > 15 && !seen.add(normalized)) duplicatePoints.add(line);
            boolean weakVerb = false;
            for (String verb : WEAK_VERBS) {
                if (line.toLowerCase(Locale.ROOT).contains(verb)) {
                    weakVerb = true;
                    if (!weakVerbsFound.contains(verb)) weakVerbsFound.add(verb);
                }
            }
            boolean looksLikeBullet = line.startsWith("-") || line.startsWith("*") || line.startsWith("•") || line.length() > 45;
            if (looksLikeBullet && !metricPattern.matcher(line).find()) missingImpactBullets.add(line);
            if (weakVerb) {
                weakBullets.add(line);
                betterBulletSuggestions.add("Rewrite using an active verb + concrete action + real outcome from your resume for: \"" + line + "\"");
            }
        }

        List<String> suggestedKeywords = new ArrayList<>();
        if (lower.contains("spring") && !lower.contains("spring boot")) suggestedKeywords.add("Spring Boot");
        if (lower.contains("sql") && !lower.contains("postgresql")) suggestedKeywords.add("PostgreSQL");
        if (lower.contains("rest") && !lower.contains("rest api")) suggestedKeywords.add("REST APIs");
        if (lower.contains("docker") && !lower.contains("container")) suggestedKeywords.add("Containerization");

        List<String> formattingIssues = new ArrayList<>();
        if (safeText.length() < 200) formattingIssues.add("Extracted resume text is very short; verify scanned PDFs or complex tables did not lose text.");
        if (!lower.contains("experience") && !lower.contains("work") && !lower.contains("employment")) {
            formattingIssues.add("No clear Experience/Work section heading detected for ATS parsers.");
        }
        if (!lower.contains("skills") && !lower.contains("technical")) {
            formattingIssues.add("No clear Skills/Technical Skills section heading detected for ATS keyword matching.");
        }

        int score = 75 - Math.min(15, weakBullets.size() * 3) - Math.min(15, formattingIssues.size() * 5) - Math.min(10, duplicatePoints.size() * 5);
        if (!detectedSkills.isEmpty()) score += Math.min(10, detectedSkills.size());
        score = Math.max(20, Math.min(98, score));

        Map<String, Object> analysis = new LinkedHashMap<>();
        analysis.put("overallScore", score);
        analysis.put("wordCount", safeText.trim().isEmpty() ? 0 : safeText.trim().split("\\s+").length);
        analysis.put("detectedSkillsCount", detectedSkills.size());
        analysis.put("grammarAndSpellingNotes", List.of("Review proper nouns, acronyms, and tense consistency across roles."));
        analysis.put("atsSuggestions", formattingIssues.isEmpty() ? List.of("Standard section headings and plain text extraction look ATS-friendly.") : formattingIssues);
        analysis.put("weakBullets", weakBullets);
        analysis.put("betterBulletSuggestions", betterBulletSuggestions);
        analysis.put("missingMeasurableImpactCount", missingImpactBullets.size());
        analysis.put("missingMeasurableImpactSamples", missingImpactBullets.stream().limit(5).toList());
        analysis.put("duplicatePoints", duplicatePoints);
        analysis.put("weakActionVerbs", weakVerbsFound);
        analysis.put("missingRelevantKeywords", suggestedKeywords);
        analysis.put("consistencyChecks", List.of("Confirm dates, skill durations, and role titles match across all sections without adding unverified claims."));
        analysis.put("formattingIssues", formattingIssues);
        analysis.put("improvementPoints", List.of(
                "Keep every bullet strictly truthful to your actual experience and verified metrics.",
                "Use strong action verbs at the start of experience bullets.",
                "Keep single-column clean formatting so PDF/DOCX text parses cleanly."
        ));
        return analysis;
    }

    public List<String> detectSkills(String text) {
        if (text == null || text.isBlank()) return List.of();
        Set<String> found = new LinkedHashSet<>();
        for (String skill : KNOWN_SKILLS) {
            Pattern pattern = Pattern.compile("(?<![A-Za-z0-9])" + Pattern.quote(skill) + "(?![A-Za-z0-9])", Pattern.CASE_INSENSITIVE);
            if (pattern.matcher(text).find()) found.add(skill);
        }
        return List.copyOf(found);
    }

    private BigDecimal extractYearsOfExperience(String lowerText) {
        Matcher matcher = Pattern.compile("(\\d+(?:\\.\\d+)?)\\+?\\s*(?:years?|yrs?)\\s+(?:of\\s+)?(?:experience|exp)", Pattern.CASE_INSENSITIVE).matcher(lowerText);
        BigDecimal maxYears = null;
        while (matcher.find()) {
            try {
                BigDecimal value = new BigDecimal(matcher.group(1));
                if (value.compareTo(BigDecimal.valueOf(45)) <= 0 && (maxYears == null || value.compareTo(maxYears) > 0)) maxYears = value;
            } catch (NumberFormatException ignored) {
            }
        }
        return maxYears;
    }
}
