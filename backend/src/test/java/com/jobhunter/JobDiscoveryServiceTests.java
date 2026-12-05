package com.jobhunter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobhunter.discovery.ImportJobRequest;
import com.jobhunter.discovery.JobDiscoveryService;
import com.jobhunter.discovery.JobSearchQuery;
import com.jobhunter.discovery.JobSourceProvider;
import com.jobhunter.discovery.NormalizedJobDto;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.JobSourceEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.repository.JobRepository;
import com.jobhunter.repository.JobSourceRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class JobDiscoveryServiceTests {
    @Test
    void searchSuggestionsNormalizeQueryAndReturnRankedDatabaseSuggestions() {
        JobRepository jobs = mock(JobRepository.class);
        UserRepository users = mock(UserRepository.class);
        UserEntity user = new UserEntity();
        user.setEmail("candidate@example.com");
        ReflectionTestUtils.setField(user, "id", 7L);
        when(users.findByEmail("candidate@example.com")).thenReturn(Optional.of(user));
        when(jobs.findSearchSuggestions("software enginer", 7L)).thenReturn(
                java.util.Collections.singletonList(new Object[] {"Software Engineer", "title", 0.81}));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("candidate@example.com", "password", List.of()));

        try {
            JobDiscoveryService service = new JobDiscoveryService(
                    List.of(), mock(JobSourceRepository.class), jobs, users,
                    mock(SearchPreferenceRepository.class), false, true);

            assertEquals(List.of(Map.of("value", "Software Engineer", "category", "title")),
                    service.searchSuggestions("  software   enginer  "));
            verify(jobs).findSearchSuggestions("software enginer", 7L);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void searchSuggestionsWaitForAtLeastTwoCharacters() {
        JobRepository jobs = mock(JobRepository.class);
        JobDiscoveryService service = new JobDiscoveryService(
                List.of(), mock(JobSourceRepository.class), jobs, mock(UserRepository.class),
                mock(SearchPreferenceRepository.class), false, true);

        assertTrue(service.searchSuggestions(" x ").isEmpty());
        verify(jobs, org.mockito.Mockito.never()).findSearchSuggestions(anyString(), any());
    }

    @Test
    void discoveryCreatesMissingSourcesAndUsesDeduplicationAcrossProviders() {
        JobSourceProvider first = provider("ASHBY", "Example Co", "Engineer");
        JobSourceProvider second = provider("LEVER", "Example Co", "Engineer");
        JobSourceRepository sources = mock(JobSourceRepository.class);
        JobRepository jobs = mock(JobRepository.class);
        UserRepository users = mock(UserRepository.class);
        SearchPreferenceRepository preferences = mock(SearchPreferenceRepository.class);
        java.util.Map<String, JobSourceEntity> savedSources = new java.util.HashMap<>();
        when(sources.findByCode(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(savedSources.get(invocation.getArgument(0))));
        when(sources.save(any(JobSourceEntity.class))).thenAnswer(invocation -> {
            JobSourceEntity source = invocation.getArgument(0);
            savedSources.put(source.getCode(), source);
            return source;
        });
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());

        java.util.Map<String, JobEntity> savedJobs = new java.util.HashMap<>();
        java.util.Set<String> sourceExternalIds = new java.util.HashSet<>();
        when(jobs.findBySourceIdAndExternalId(any(), anyString())).thenAnswer(invocation -> {
            String externalId = invocation.getArgument(1);
            return sourceExternalIds.contains(externalId)
                    ? Optional.of(new JobEntity()) : Optional.empty();
        });
        when(jobs.findFirstByDedupKeyAndImportedByIsNull(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(savedJobs.get(invocation.getArgument(0))));
        when(jobs.save(any(JobEntity.class))).thenAnswer(invocation -> {
            JobEntity job = invocation.getArgument(0);
            savedJobs.put(job.getDedupKey(), job);
            sourceExternalIds.add(job.getExternalId());
            return job;
        });
        when(jobs.count()).thenReturn(1L);

        JobDiscoveryService service = new JobDiscoveryService(
                List.of(first, second), sources, jobs, users, preferences, false, true);
        var result = service.discoverAndStoreJobs();

        assertEquals(2, result.get("fetchedCount"));
        assertEquals(1, result.get("insertedCount"));
        assertEquals(1, result.get("duplicateSkippedCount"));
        verify(sources).save(org.mockito.ArgumentMatchers.argThat(
                source -> "ASHBY".equals(source.getCode())));
        verify(sources).save(org.mockito.ArgumentMatchers.argThat(
                source -> "SMARTRECRUITERS".equals(source.getCode())));
        verify(sources).save(org.mockito.ArgumentMatchers.argThat(
                source -> "WORKABLE".equals(source.getCode())));
        verify(sources).save(org.mockito.ArgumentMatchers.argThat(
                source -> "ADZUNA_IN".equals(source.getCode())));
        verify(sources).save(org.mockito.ArgumentMatchers.argThat(
                source -> "JOOBLE_IN".equals(source.getCode())));
        verify(sources).save(org.mockito.ArgumentMatchers.argThat(
                source -> "REMOTIVE".equals(source.getCode())));
    }

    @Test
    void importOfExistingJobIsIdempotentAcrossSources() {
        JobRepository jobs = mock(JobRepository.class);
        JobEntity existing = new JobEntity();
        ReflectionTestUtils.setField(existing, "id", 42L);
        UserEntity user = new UserEntity();
        user.setEmail("candidate@example.com");
        ReflectionTestUtils.setField(user, "id", 7L);
        UserRepository users = mock(UserRepository.class);
        when(users.findByEmail("candidate@example.com")).thenReturn(Optional.of(user));
        when(jobs.findByDedupKeyAndImportedById(anyString(), org.mockito.ArgumentMatchers.eq(7L)))
                .thenReturn(Optional.of(existing));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("candidate@example.com", "password", List.of()));

        JobDiscoveryService service = new JobDiscoveryService(
                List.of(), mock(JobSourceRepository.class), jobs, users,
                mock(SearchPreferenceRepository.class), false, true);
        Map<String, Object> result;
        try {
            result = service.importJob(new ImportJobRequest(
                    "Backend Engineer", "Example Co", "Bengaluru, India", "HYBRID",
                    null, "https://jobs.example.com/role/42", "Java backend role", "LINKEDIN"));
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertTrue((Boolean) result.get("alreadyExists"));
        assertEquals(42L, result.get("id"));
    }

    private JobSourceProvider provider(String sourceCode, String company, String title) {
        return new JobSourceProvider() {
            @Override
            public String getSourceCode() {
                return sourceCode;
            }

            @Override
            public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
                return List.of(new NormalizedJobDto(
                        sourceCode, sourceCode + ":1", title, company, "Bengaluru, India",
                        "HYBRID", null, "https://jobs.example.com/" + sourceCode,
                        title + " role", Instant.now(), null));
            }
        };
    }
}
