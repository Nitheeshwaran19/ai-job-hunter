package com.jobhunter.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JobicyJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(JobicyJobSource.class);
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 3;
    private final ObjectMapper mapper;

    public JobicyJobSource(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override public String getSourceCode() { return "JOBICY"; }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        Map<String, NormalizedJobDto> results = new LinkedHashMap<>();
        String cursor = "";
        try {
            for (int page = 0; page < MAX_PAGES; page++) {
                String url = "https://jobicy.com/api/jobs?count=" + PAGE_SIZE + "&geo=india";
                if (!cursor.isBlank()) {
                    url += "&cursor=" + URLEncoder.encode(cursor, StandardCharsets.UTF_8);
                }
                JsonNode root = PublicJobApiSupport.getJson(mapper, url, Map.of());
                for (NormalizedJobDto job : normalize(root, query)) {
                    results.putIfAbsent(job.externalId(), job);
                }
                if (!root.path("hasMore").asBoolean(false)) break;
                cursor = PublicJobApiSupport.text(root, "nextCursor");
                if (cursor.isBlank()) break;
            }
        } catch (Exception exception) {
            log.warn("Failed fetching Jobicy India-eligible jobs: {}", exception.getMessage());
        }
        return new ArrayList<>(results.values());
    }

    static List<NormalizedJobDto> normalize(JsonNode root, JobSearchQuery query) {
        List<NormalizedJobDto> results = new ArrayList<>();
        for (JsonNode job : PublicJobApiSupport.array(root, "jobs")) {
            String id = PublicJobApiSupport.text(job, "id");
            String title = PublicJobApiSupport.text(job, "jobTitle");
            String url = PublicJobApiSupport.text(job, "url");
            String location = PublicJobApiSupport.text(job, "jobGeo");
            String description = PublicJobApiSupport.stripHtml(
                    PublicJobApiSupport.text(job, "jobDescription", "jobExcerpt"));
            if (id.isBlank() || title.isBlank() || url.isBlank()
                    || !PublicJobApiSupport.indiaOrRemote(location)
                    || !PublicJobApiSupport.matchesQuery(title, description, query)) continue;
            results.add(new NormalizedJobDto(
                    "JOBICY",
                    id,
                    title,
                    PublicJobApiSupport.text(job, "companyName"),
                    location.isBlank() ? "India-eligible remote" : location,
                    "REMOTE",
                    PublicJobApiSupport.text(job, "salary"),
                    url,
                    description,
                    instant(PublicJobApiSupport.text(job, "pubDate")),
                    null));
        }
        return results;
    }

    private static java.time.Instant instant(String value) {
        java.time.Instant parsed = PublicJobApiSupport.instant(value);
        if (parsed != null || value.isBlank()) return parsed;
        try {
            return java.time.Instant.ofEpochSecond(Long.parseLong(value));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
