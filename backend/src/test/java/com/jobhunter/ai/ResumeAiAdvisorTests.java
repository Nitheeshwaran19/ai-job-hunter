package com.jobhunter.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ResumeAiAdvisorTests {
    @Test
    void missingAiCoachKeepsDeterministicAnalysisAvailable() {
        ResumeAiAdvisor advisor = new ResumeAiAdvisor(Optional.empty());

        ResumeAiAdvisor.ResumeAiAdvice advice = advisor.advise("Resume text", List.of("Java"));

        assertEquals("DETERMINISTIC", advice.provider());
        assertEquals("UNAVAILABLE", advice.status());
        assertTrue(advice.suggestions().isEmpty());
        assertTrue(advice.message().contains("deterministic"));
    }

    @Test
    void missingCoachReportsUnavailable() {
        ResumeAiAdvisor advisor = new ResumeAiAdvisor(Optional.empty());

        ResumeAiAdvisor.ResumeAiAdvice advice = advisor.advise("Resume text", List.of());

        assertEquals("UNAVAILABLE", advice.status());
        assertTrue(advice.message().contains("unavailable"));
    }

    @Test
    void profileExtractionAcceptsOnlyResumeSupportedFacts() {
        SpringAiResumeCoach coach = mock(SpringAiResumeCoach.class);
        when(coach.extractProfileEvidence(anyString())).thenReturn(new SpringAiResumeCoach.ProfileExtraction(
                "Senior Java Developer",
                List.of(new SpringAiResumeCoach.RoleEvidence("Senior Java Developer", "Senior Java Developer")),
                List.of(
                        new SpringAiResumeCoach.SkillEvidence("Java", "Built services with Java"),
                        new SpringAiResumeCoach.SkillEvidence("Kubernetes", "Kubernetes"))));
        ResumeAiAdvisor advisor = new ResumeAiAdvisor(Optional.of(coach));
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("skills", List.of());
        profile.put("preferredRoles", List.of());

        ResumeAiAdvisor.ProfileExtractionAdvice advice =
                advisor.extractProfile("Senior Java Developer. Built services with Java.", profile);

        assertEquals("ACTIVE", advice.status());
        assertEquals(List.of("Senior Java Developer"), profile.get("preferredRoles"));
        assertEquals(List.of("Java"), profile.get("skills"));
        assertEquals("Senior Java Developer", profile.get("headline"));
    }

    @Test
    void resumeReviewReturnsSuggestions() {
        SpringAiResumeCoach coach = mock(SpringAiResumeCoach.class);
        when(coach.reviewResume(anyString(), anyList()))
                .thenReturn(List.of("Add a real deployment metric if you can verify one."));
        ResumeAiAdvisor advisor = new ResumeAiAdvisor(Optional.of(coach));

        ResumeAiAdvisor.ResumeReviewAdvice advice =
                advisor.reviewResume("Java Developer. Built services with Java.", List.of("Java"));

        assertEquals("ACTIVE", advice.status());
        assertEquals(List.of("Add a real deployment metric if you can verify one."), advice.suggestions());
    }
}
