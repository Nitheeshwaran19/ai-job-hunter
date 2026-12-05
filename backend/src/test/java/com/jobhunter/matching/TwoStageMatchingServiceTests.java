package com.jobhunter.matching;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.jobhunter.repository.UserJobMatchRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class TwoStageMatchingServiceTests {
    @Test
    void searchPreferenceSkillsDoNotCountAsResumeEvidence() {
        UserEntity user = new UserEntity();
        ReflectionTestUtils.setField(user, "id", 7L);
        CandidateProfileEntity profile = new CandidateProfileEntity();
        profile.setStructuredJson("""
                {"skills":["JavaScript"],"preferredRoles":["Java Backend Developer"]}
                """);
        profile.setYearsOfExperience(BigDecimal.valueOf(4));

        SearchPreferenceEntity preferences = new SearchPreferenceEntity();
        preferences.setTargetRoles("Java Backend Developer");
        preferences.setRequiredSkills("Java");

        JobEntity job = new JobEntity();
        ReflectionTestUtils.setField(job, "id", 11L);
        job.setTitle("Java Backend Developer");
        job.setCompany("Example");
        job.setLocation("Chennai");
        job.setWorkMode("ONSITE");
        job.setDescriptionText("JavaScript and Spring Boot. Requires 3 years experience.");
        job.setStatus(ApplicationStatus.DISCOVERED);

        CandidateProfileRepository profiles = mock(CandidateProfileRepository.class);
        SearchPreferenceRepository preferenceRepository = mock(SearchPreferenceRepository.class);
        JobRepository jobs = mock(JobRepository.class);
        ApplicationRepository applications = mock(ApplicationRepository.class);
        UserJobMatchRepository matches = mock(UserJobMatchRepository.class);
        when(profiles.findByUserId(7L)).thenReturn(Optional.of(profile));
        when(preferenceRepository.findByUserId(7L)).thenReturn(Optional.of(preferences));
        when(jobs.findAll()).thenReturn(List.of(job));
        when(applications.findByUserIdAndJobId(7L, 11L)).thenReturn(Optional.empty());
        when(matches.findByUserIdAndJobId(7L, 11L)).thenReturn(Optional.empty());
        when(matches.save(any(UserJobMatchEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        SpringAiResumeCoach aiCoach = mock(SpringAiResumeCoach.class);
        when(aiCoach.evaluateJobMatch(any(), any(), any(), any()))
                .thenReturn(new SpringAiResumeCoach.JobMatchEvaluation(100, "Strong semantic fit."));

        TwoStageMatchingService service = new TwoStageMatchingService(
                mock(CurrentUserService.class), mock(com.jobhunter.repository.UserRepository.class),
                profiles, preferenceRepository, jobs, applications, matches,
                new LocalAiProvider(), new ObjectMapper(), Optional.of(aiCoach));

        var summary = service.runMatchingBatch(10, user);

        org.mockito.ArgumentCaptor<UserJobMatchEntity> matchCaptor =
                org.mockito.ArgumentCaptor.forClass(UserJobMatchEntity.class);
        org.mockito.Mockito.verify(matches).save(matchCaptor.capture());
        UserJobMatchEntity savedMatch = matchCaptor.getValue();
        assertEquals("[\"JavaScript\"]", savedMatch.getMatchedSkillsJson());
        assertTrue(savedMatch.getMissingSkillsJson().contains("Java"));
        assertTrue(savedMatch.getMissingSkillsJson().contains("Spring Boot"));
        assertFalse(savedMatch.getMandatorySatisfied());
        assertTrue(savedMatch.getMatchScore() <= 69);
        assertEquals(1, summary.get("aiEvaluatedCount"));
        verify(aiCoach).evaluateJobMatch(any(), any(), any(), any());
    }

    @Test
    void missingResumeSkillsCannotProduceAHighMatchScore() {
        UserEntity user = new UserEntity();
        ReflectionTestUtils.setField(user, "id", 9L);
        CandidateProfileEntity profile = new CandidateProfileEntity();
        profile.setStructuredJson("""
                {"skills":[],"preferredRoles":["Data Analyst"]}
                """);
        SearchPreferenceEntity preferences = new SearchPreferenceEntity();
        preferences.setTargetRoles("Data Analyst");

        JobEntity job = new JobEntity();
        ReflectionTestUtils.setField(job, "id", 13L);
        job.setTitle("Data Analyst");
        job.setCompany("Example");
        job.setLocation("Bengaluru");
        job.setWorkMode("ONSITE");
        job.setDescriptionText("SQL and Tableau required.");
        job.setStatus(ApplicationStatus.DISCOVERED);

        CandidateProfileRepository profiles = mock(CandidateProfileRepository.class);
        SearchPreferenceRepository preferenceRepository = mock(SearchPreferenceRepository.class);
        JobRepository jobs = mock(JobRepository.class);
        ApplicationRepository applications = mock(ApplicationRepository.class);
        UserJobMatchRepository matches = mock(UserJobMatchRepository.class);
        when(profiles.findByUserId(9L)).thenReturn(Optional.of(profile));
        when(preferenceRepository.findByUserId(9L)).thenReturn(Optional.of(preferences));
        when(jobs.findAll()).thenReturn(List.of(job));
        when(applications.findByUserIdAndJobId(9L, 13L)).thenReturn(Optional.empty());
        when(matches.findByUserIdAndJobId(9L, 13L)).thenReturn(Optional.empty());
        when(matches.save(any(UserJobMatchEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TwoStageMatchingService service = new TwoStageMatchingService(
                mock(CurrentUserService.class), mock(com.jobhunter.repository.UserRepository.class),
                profiles, preferenceRepository, jobs, applications, matches,
                new LocalAiProvider(), new ObjectMapper(), Optional.empty());

        service.runMatchingBatch(10, user);

        org.mockito.ArgumentCaptor<UserJobMatchEntity> matchCaptor =
                org.mockito.ArgumentCaptor.forClass(UserJobMatchEntity.class);
        org.mockito.Mockito.verify(matches).save(matchCaptor.capture());
        assertTrue(matchCaptor.getValue().getMatchScore() <= 49);
        assertEquals("[]", matchCaptor.getValue().getMatchedSkillsJson());
    }
}
