package com.jobhunter.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LeverJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(LeverJobSource.class);
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final List<String> leverSites;

    public LeverJobSource(ObjectMapper objectMapper,
                          @Value("${app.discovery.lever-sites:netflix,plaid}") String sitesConfig) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.leverSites = Arrays.stream(sitesConfig.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @Override
    public String getSourceCode() {
        return "LEVER";
    }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        List<NormalizedJobDto> results = new ArrayList<>();
        for (String site : leverSites) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.lever.co/v0/postings/" + site + "?mode=json"))
                        .timeout(Duration.ofSeconds(15))
                        .header("Accept", "application/json")
                        .GET()
                        .build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    log.warn("Lever site '{}' returned HTTP {}", site, response.statusCode());
                    continue;
                }
                JsonNode jobs = objectMapper.readTree(response.body());
                if (!jobs.isArray()) continue;
                String companyName = capitalize(site);
                for (JsonNode node : jobs) {
                    String externalId = node.path("id").asText("");
                    String title = node.path("text").asText("").trim();
                    String applyUrl = node.path("hostedUrl").asText("").trim();
                    String location = node.path("categories").path("location").asText("Unspecified").trim();
                    String workplaceType = node.path("workplaceType").asText("").trim();
                    String description = node.path("descriptionPlain").asText("").trim();
                    if (externalId.isEmpty() || title.isEmpty() || applyUrl.isEmpty()) continue;
                    if (!matchesQueryBroadly(title, description, query)) continue;
                    long createdAtMillis = node.path("createdAt").asLong(0L);
                    results.add(new NormalizedJobDto(
                            getSourceCode(), site + ":" + externalId, title, companyName, location,
                            inferWorkMode(workplaceType, title, location, description), null, applyUrl,
                            description.isEmpty() ? title + " at " + companyName : description,
                            createdAtMillis > 0 ? Instant.ofEpochMilli(createdAtMillis) : null, null));
                }
            } catch (Exception exception) {
                log.warn("Failed fetching Lever site '{}': {}", site, exception.getMessage());
            }
        }
        return results;
    }

    private boolean matchesQueryBroadly(String title, String description, JobSearchQuery query) {
        if (query == null) return true;
        String haystack = (title + " " + description).toLowerCase(Locale.ROOT);
        boolean roleFilter = query.targetRoles() != null && !query.targetRoles().isEmpty();
        boolean skillFilter = query.skills() != null && !query.skills().isEmpty();
        if (!roleFilter && !skillFilter) return true;
        if (roleFilter) for (String role : query.targetRoles()) if (!role.isBlank() && haystack.contains(role.toLowerCase(Locale.ROOT))) return true;
        if (skillFilter) for (String skill : query.skills()) if (!skill.isBlank() && haystack.contains(skill.toLowerCase(Locale.ROOT))) return true;
        return haystack.contains("engineer") || haystack.contains("developer") || haystack.contains("backend") || haystack.contains("software");
    }

    private String inferWorkMode(String workplaceType, String title, String location, String description) {
        String haystack = (workplaceType + " " + title + " " + location + " " + description).toLowerCase(Locale.ROOT);
        if (haystack.contains("remote")) return "REMOTE";
        if (haystack.contains("hybrid")) return "HYBRID";
        return "ONSITE";
    }

    private String capitalize(String value) {
        if (value == null || value.isEmpty()) return value;
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
