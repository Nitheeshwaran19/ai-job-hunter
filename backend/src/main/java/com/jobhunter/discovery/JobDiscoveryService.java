package com.jobhunter.discovery;

import com.jobhunter.config.ResourceNotFoundException;
import com.jobhunter.domain.ApplicationStatus;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.JobSourceEntity;
import com.jobhunter.domain.SearchPreferenceEntity;
import com.jobhunter.domain.UserEntity;
import com.jobhunter.matching.MatchDecision;
import com.jobhunter.repository.JobRepository;
import com.jobhunter.repository.JobSourceRepository;
import com.jobhunter.repository.SearchPreferenceRepository;
import com.jobhunter.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobDiscoveryService {
    private static final Logger log = LoggerFactory.getLogger(JobDiscoveryService.class);
    private static final Map<String, String> SOURCE_NAMES = Map.ofEntries(
            Map.entry("GREENHOUSE", "Greenhouse"),
            Map.entry("LEVER", "Lever"),
            Map.entry("ASHBY", "Ashby"),
            Map.entry("SMARTRECRUITERS", "SmartRecruiters"),
            Map.entry("WORKABLE", "Workable"),
            Map.entry("ADZUNA_IN", "Adzuna India"),
            Map.entry("JOOBLE_IN", "Jooble India"),
            Map.entry("REMOTIVE", "Remotive"),
            Map.entry("JOBICY", "Jobicy"),
            Map.entry("HIMALAYAS", "Himalayas"),
            Map.entry("NAUKRI", "Naukri (manual import)"),
            Map.entry("LINKEDIN", "LinkedIn (manual import)"),
            Map.entry("CUSTOM", "Custom (manual import)"),
            Map.entry("CAREER_PAGE", "Company career page (manual import)"));
    private final List<JobSourceProvider> providers;
    private final JobSourceRepository jobSourceRepository;
    private final JobRepository jobRepository;
    private final UserRepository userRepository;
    private final SearchPreferenceRepository searchPreferenceRepository;
    private final boolean indiaOnly;
    private final boolean indiaLocationBoost;

    public JobDiscoveryService(List<JobSourceProvider> providers, JobSourceRepository jobSourceRepository,
                               JobRepository jobRepository, UserRepository userRepository,
                               SearchPreferenceRepository searchPreferenceRepository,
                               @Value("${app.discovery.india-only:false}") boolean indiaOnly,
                               @Value("${app.discovery.india-location-boost:true}") boolean indiaLocationBoost) {
        this.providers = providers;
        this.jobSourceRepository = jobSourceRepository;
        this.jobRepository = jobRepository;
        this.userRepository = userRepository;
        this.searchPreferenceRepository = searchPreferenceRepository;
        this.indiaOnly = indiaOnly;
        this.indiaLocationBoost = indiaLocationBoost;
    }

    @Transactional
    public Map<String, Object> discoverAndStoreJobs() {
        ensureSources();
        JobSearchQuery query = buildSearchQueryFromPreferences();
        Instant now = Instant.now();
        int fetchedCount = 0;
        int insertedCount = 0;
        int duplicateSkippedCount = 0;
        int expiredSkippedCount = 0;
        int locationFilteredCount = 0;
        Map<String, Integer> perSourceInserted = new LinkedHashMap<>();

        for (JobSourceProvider provider : providers) {
            JobSourceEntity source = ensureSource(provider.getSourceCode());
            if (!source.isEnabled()) continue;
            List<NormalizedJobDto> fetched;
            try {
                fetched = provider.fetchJobs(query);
            } catch (Exception exception) {
                log.warn("Job source {} failed; continuing with other sources: {}",
                        provider.getSourceCode(), exception.getMessage());
                continue;
            }
            fetchedCount += fetched.size();
            int sourceInserted = 0;
            for (NormalizedJobDto dto : fetched) {
                if (indiaOnly && !PublicJobApiSupport.indiaOrRemote(dto.location())) {
                    locationFilteredCount++;
                    continue;
                }
                if (dto.expiresAt() != null && dto.expiresAt().isBefore(now)) {
                    expiredSkippedCount++;
                    continue;
                }
                if (jobRepository.findBySourceIdAndExternalId(source.getId(), dto.externalId()).isPresent()) {
                    duplicateSkippedCount++;
                    continue;
                }
                String dedupKey = computeDedupKey(dto.company(), dto.title(), dto.location());
                if (jobRepository.findFirstByDedupKeyAndImportedByIsNull(dedupKey).isPresent()) {
                    duplicateSkippedCount++;
                    continue;
                }
                JobEntity entity = new JobEntity();
                entity.setSource(source);
                entity.setExternalId(dto.externalId());
                entity.setDedupKey(dedupKey);
                entity.setTitle(dto.title());
                entity.setCompany(dto.company());
                entity.setLocation(dto.location());
                entity.setWorkMode(dto.workMode());
                entity.setCompensationText(dto.compensationText());
                entity.setApplyUrl(dto.applyUrl());
                entity.setDescriptionText(dto.descriptionText());
                entity.setPublishedAt(dto.publishedAt());
                entity.setExpiresAt(dto.expiresAt());
                entity.setStatus(ApplicationStatus.DISCOVERED);
                jobRepository.save(entity);
                insertedCount++;
                sourceInserted++;
            }
            perSourceInserted.put(provider.getSourceCode(), sourceInserted);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("fetchedCount", fetchedCount);
        summary.put("insertedCount", insertedCount);
        summary.put("duplicateSkippedCount", duplicateSkippedCount);
        summary.put("expiredSkippedCount", expiredSkippedCount);
        summary.put("locationFilteredCount", locationFilteredCount);
        summary.put("totalStoredJobs", jobRepository.count());
        summary.put("perSourceInserted", perSourceInserted);
        return summary;
    }

    @Transactional
    public Map<String, Object> importJob(ImportJobRequest request) {
        UserEntity user = currentUser();
        String sourceCode = request.source() == null || request.source().isBlank()
                ? "CUSTOM" : request.source().trim().toUpperCase(Locale.ROOT);
        if (!SOURCE_NAMES.containsKey(sourceCode)) {
            throw new IllegalArgumentException("Unsupported import source: " + sourceCode);
        }
        URI applyUri;
        try {
            applyUri = URI.create(request.applyUrl().trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Apply URL must be a valid HTTP or HTTPS URL.");
        }
        if (!Set.of("http", "https").contains(applyUri.getScheme().toLowerCase(Locale.ROOT))
                || applyUri.getHost() == null || applyUri.getHost().isBlank()) {
            throw new IllegalArgumentException("Apply URL must be a valid HTTP or HTTPS URL.");
        }

        String title = request.title().trim();
        String company = request.company().trim();
        String location = request.location() == null || request.location().isBlank()
                ? "Unspecified" : request.location().trim();
        String dedupKey = computeDedupKey(company, title, location);
        JobEntity publicExisting = jobRepository.findFirstByDedupKeyAndImportedByIsNull(dedupKey).orElse(null);
        if (publicExisting != null) {
            return Map.of("id", publicExisting.getId(), "alreadyExists", true,
                    "message", "This public job is already in your job list.");
        }
        JobEntity existing = jobRepository.findByDedupKeyAndImportedById(dedupKey, user.getId()).orElse(null);
        if (existing != null) {
            return Map.of("id", existing.getId(), "alreadyExists", true,
                    "message", "A matching job is already in your pipeline.");
        }

        JobSourceEntity source = ensureSource(sourceCode);
        String externalId = "IMPORT:" + user.getId() + ":" + sha256(applyUri.normalize().toString());
        JobEntity job = new JobEntity();
        job.setSource(source);
        job.setImportedBy(user);
        job.setExternalId(externalId);
        job.setDedupKey(dedupKey);
        job.setTitle(title);
        job.setCompany(company);
        job.setLocation(location);
        job.setWorkMode(request.workMode() == null || request.workMode().isBlank()
                ? PublicJobApiSupport.workMode("", title, location, "")
                : request.workMode().trim().toUpperCase(Locale.ROOT));
        job.setCompensationText(request.compensationText() == null ? null : request.compensationText().trim());
        job.setApplyUrl(applyUri.normalize().toString());
        job.setDescriptionText(request.description() == null || request.description().isBlank()
                ? title + " at " + company : request.description().trim());
        job.setStatus(ApplicationStatus.DISCOVERED);
        job = jobRepository.save(job);
        return Map.of("id", job.getId(), "alreadyExists", false, "message", "Job added to your pipeline.");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listJobs(String status, String q, int page, int size) {
        ApplicationStatus parsedStatus = null;
        String requestedStatus = null;
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            requestedStatus = status.trim().toUpperCase(Locale.ROOT);
            try {
                parsedStatus = ApplicationStatus.valueOf(requestedStatus);
            } catch (IllegalArgumentException ignored) {
                parsedStatus = null;
            }
        }
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        UserEntity user = currentUser();
        String normalizedQuery = normalizeSearchQuery(q);
        Page<JobEntity> jobPage = jobRepository.searchJobs(
                requestedStatus == null ? "" : requestedStatus, parsedStatus,
                normalizedQuery == null ? "" : normalizedQuery, indiaLocationBoost, user.getId(),
                PageRequest.of(safePage, safeSize));
        List<Map<String, Object>> items = jobPage.getContent().stream().map(this::toJobSummaryMap).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("page", jobPage.getNumber());
        result.put("size", jobPage.getSize());
        result.put("totalElements", jobPage.getTotalElements());
        result.put("totalPages", jobPage.getTotalPages());
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, String>> searchSuggestions(String query) {
        String normalizedQuery = normalizeSearchQuery(query);
        if (normalizedQuery == null || normalizedQuery.length() < 2) {
            return List.of();
        }
        UserEntity user = currentUser();
        return jobRepository.findSearchSuggestions(normalizedQuery, user.getId()).stream()
                .map(row -> Map.of(
                        "value", String.valueOf(row[0]),
                        "category", String.valueOf(row[1])))
                .toList();
    }

    private String normalizeSearchQuery(String query) {
        if (query == null || query.isBlank()) return null;
        return query.trim().replaceAll("\\s+", " ");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getJobById(Long id) {
        JobEntity job = jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found with id: " + id));
        if (job.getImportedBy() != null && !job.getImportedBy().getId().equals(currentUser().getId())) {
            throw new ResourceNotFoundException("Job not found with id: " + id);
        }
        Map<String, Object> map = toJobSummaryMap(job);
        map.put("descriptionText", job.getDescriptionText());
        map.put("requirementsJson", job.getRequirementsJson());
        map.put("matchExplanation", job.getMatchExplanation());
        map.put("mandatorySatisfied", job.getMandatorySatisfied());
        return map;
    }

    private Map<String, Object> toJobSummaryMap(JobEntity job) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", job.getId());
        map.put("title", job.getTitle());
        map.put("company", job.getCompany());
        map.put("location", job.getLocation());
        map.put("workMode", job.getWorkMode());
        map.put("compensationText", job.getCompensationText());
        map.put("applyUrl", job.getApplyUrl());
        map.put("source", job.getSource().getCode());
        map.put("status", job.getStatus().name());
        map.put("matchScore", job.getMatchScore());
        map.put("matchedSkillsJson", job.getMatchedSkillsJson());
        map.put("missingSkillsJson", job.getMissingSkillsJson());
        map.put("matchExplanation", job.getMatchExplanation());
        map.put("mandatorySatisfied", job.getMandatorySatisfied());
        map.put("decision", toDecision(job.getStatus()).name());
        map.put("publishedAt", job.getPublishedAt());
        map.put("discoveredAt", job.getDiscoveredAt());
        return map;
    }

    private JobSearchQuery buildSearchQueryFromPreferences() {
        UserEntity user = currentUserOrNull();
        if (user == null) return new JobSearchQuery(List.of(), List.of(), List.of());
        SearchPreferenceEntity preferences = searchPreferenceRepository.findByUserId(user.getId()).orElse(null);
        if (preferences == null) return new JobSearchQuery(List.of(), List.of(), List.of());
        return new JobSearchQuery(splitCsv(preferences.getTargetRoles()), splitCsv(preferences.getRequiredSkills()),
                splitCsv(preferences.getPreferredLocations()));
    }

    private UserEntity currentUser() {
        UserEntity user = currentUserOrNull();
        if (user == null) throw new IllegalStateException("Sign in to continue.");
        return user;
    }

    private UserEntity currentUserOrNull() {
        org.springframework.security.core.Authentication authentication =
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) return null;
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }

    private List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(",")).map(String::trim).filter(value -> !value.isEmpty()).toList();
    }

    private void ensureSources() {
        providers.forEach(provider -> ensureSource(provider.getSourceCode()));
        SOURCE_NAMES.keySet().forEach(this::ensureSource);
    }

    private JobSourceEntity ensureSource(String code) {
        return jobSourceRepository.findByCode(code).orElseGet(() -> {
            JobSourceEntity source = new JobSourceEntity();
            source.setCode(code);
            source.setName(SOURCE_NAMES.getOrDefault(code, code));
            source.setProviderType(code);
            source.setEnabled(true);
            source.setSupportsAutoApply("GREENHOUSE".equals(code) || "LEVER".equals(code));
            return jobSourceRepository.save(source);
        });
    }

    private String computeDedupKey(String company, String title, String location) {
        String normalized = (safe(company) + "|" + safe(title) + "|" + safe(location))
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        return sha256(normalized);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private MatchDecision toDecision(ApplicationStatus status) {
        if (status == ApplicationStatus.SHORTLISTED) return MatchDecision.AUTO_APPLY;
        if (status == ApplicationStatus.REVIEW) return MatchDecision.REVIEW;
        if (status == ApplicationStatus.NEEDS_USER_INPUT) return MatchDecision.NEEDS_USER_INPUT;
        return MatchDecision.SKIP;
    }
}
