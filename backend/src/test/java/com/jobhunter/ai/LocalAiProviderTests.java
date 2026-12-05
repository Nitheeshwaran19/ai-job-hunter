package com.jobhunter.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LocalAiProviderTests {
    private final LocalAiProvider provider = new LocalAiProvider();

    @Test
    void extractsTheProfessionalSummaryInsteadOfContactDetails() {
        String resumeText = """
                NITHEESHWARAN RAJAMANI
                JAVA BACKEND DEVELOPER
                +91-8508744892 | candidate@example.com | Bengaluru, India
                P RO F E SS I ON A L SU M M A R Y
                Java Backend Developer with experience building enterprise services.
                Skilled in Java, Spring Boot, and PostgreSQL.
                W O R K E X P E R I E N C E
                Java Backend Developer | Example Company
                """;

        Map<String, Object> profile = provider.extractProfileFromResumeText(resumeText);

        assertEquals("JAVA BACKEND DEVELOPER", profile.get("headline"));
        String summary = (String) profile.get("summary");
        assertEquals("Java Backend Developer with experience building enterprise services. "
                + "Skilled in Java, Spring Boot, and PostgreSQL.", summary);
        assertFalse(summary.contains("candidate@example.com"));
        assertFalse(summary.contains("WORK EXPERIENCE"));
    }

    @Test
    void countsOnlyExplicitBulletLinesAsMissingImpact() {
        String resumeText = """
                T E C H N I C A L S K I L L S
                W O R K E X P E R I E N C E
                Java backend engineer with experience building reliable distributed services over several years.
                • Developed Java services for order processing and integrations.
                """;

        Map<String, Object> analysis = provider.analyzeResume(resumeText, List.of("Java"));

        assertEquals(1, analysis.get("missingMeasurableImpactCount"));
        @SuppressWarnings("unchecked")
        List<String> atsSuggestions = (List<String>) analysis.get("atsSuggestions");
        assertFalse(atsSuggestions.stream().anyMatch(value -> value.contains("No clear Skills/Technical Skills")));
        assertFalse(atsSuggestions.stream().anyMatch(value -> value.contains("No clear Experience/Work")));
    }

    @Test
    void resumeSkillsAreExactAndRolesComeFromTitlesRatherThanTechnologyMentions() {
        String resumeText = """
                QA Engineer
                Experienced tester with JavaScript, ReactJS, PostgreSQL, and automated testing.
                Worked with backend developers using Java and Spring Boot.
                """;

        Map<String, Object> profile = provider.extractProfileFromResumeText(resumeText);

        @SuppressWarnings("unchecked")
        List<String> skills = (List<String>) profile.get("skills");
        assertEquals(List.of("Spring Boot", "Java", "JavaScript", "PostgreSQL", "React"), skills);
        @SuppressWarnings("unchecked")
        List<String> roles = (List<String>) profile.get("preferredRoles");
        assertEquals(List.of("QA Engineer"), roles);
    }
}
