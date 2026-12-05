package com.jobhunter.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GreenhouseJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(GreenhouseJobSource.class);
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final List<String> boardTokens;

    public GreenhouseJobSource(ObjectMapper objectMapper,
                               @Value("${app.discovery.greenhouse-boards:stripe,cloudflare,gitlab}") String boardsConfig) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.boardTokens = Arrays.stream(boardsConfig.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @Override
    public String getSourceCode() {
        return "GREENHOUSE";
    }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        List<NormalizedJobDto> results = new ArrayList<>();
        for (String board : boardTokens) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create("https://boards-api.greenhouse.io/v1/boards/" + board + "/jobs?content=true"))
                        .timeout(Duration.ofSeconds(15))
                        .header("Accept", "application/json")
                        .GET()
                        .build();
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    log.warn("Greenhouse board '{}' returned HTTP {}", board, response.statusCode());
                    continue;
                }
                JsonNode jobs = objectMapper.readTree(response.body()).path("jobs");
                if (!jobs.isArray()) continue;
                String companyName = capitalize(board);
                for (JsonNode node : jobs) {
                    String externalId = node.path("id").asText("");
                    String title = node.path("title").asText("").trim();
                    String applyUrl = node.path("absolute_url").asText("").trim();
                    String location = node.path("location").path("name").asText("Unspecified").trim();
                    String description = stripHtml(node.path("content").asText(""));
                    if (externalId.isEmpty() || title.isEmpty() || applyUrl.isEmpty()) continue;
                    if (!matchesQueryBroadly(title, description, query)) continue;
                    results.add(new NormalizedJobDto(
                            getSourceCode(), board + ":" + externalId, title, companyName, location,
                            inferWorkMode(title, location, description), null, applyUrl,
                            description.isEmpty() ? title + " at " + companyName : description,
                            parseInstant(node.path("updated_at").asText(null)), null));
                }
            } catch (Exception exception) {
                log.warn("Failed fetching Greenhouse board '{}': {}", board, exception.getMessage());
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

    private String inferWorkMode(String title, String location, String description) {
        String haystack = (title + " " + location + " " + description).toLowerCase(Locale.ROOT);
        if (haystack.contains("remote")) return "REMOTE";
        if (haystack.contains("hybrid")) return "HYBRID";
        return "ONSITE";
    }

    private Instant parseInstant(String iso) {
        if (iso == null || iso.isBlank()) return null;
        try { return OffsetDateTime.parse(iso).toInstant(); } catch (Exception exception) { return null; }
    }

    private String stripHtml(String html) {
        if (html == null || html.isBlank()) return "";
        return html.replaceAll("<[^>]*>", " ").replace("&nbsp;", " ").replace("&amp;", "&").replaceAll("\\s+", " ").trim();
    }

    private String capitalize(String value) {
        if (value == null || value.isEmpty()) return value;
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
