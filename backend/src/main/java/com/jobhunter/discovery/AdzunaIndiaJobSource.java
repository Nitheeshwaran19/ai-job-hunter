package com.jobhunter.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AdzunaIndiaJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(AdzunaIndiaJobSource.class);
    private final ObjectMapper mapper;
    private final String appId;
    private final String appKey;

    public AdzunaIndiaJobSource(ObjectMapper mapper,
            @Value("${app.discovery.adzuna-app-id:}") String appId,
            @Value("${app.discovery.adzuna-app-key:}") String appKey) {
        this.mapper = mapper;
        this.appId = appId;
        this.appKey = appKey;
    }

    @Override public String getSourceCode() { return "ADZUNA_IN"; }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        if (appId.isBlank() || appKey.isBlank()) return List.of();
        String keywords = query == null ? "software engineer" : String.join(" ", query.targetRoles());
        if (keywords.isBlank()) keywords = "software engineer";
        String url = "https://api.adzuna.com/v1/api/jobs/in/search/1?app_id="
                + URLEncoder.encode(appId, StandardCharsets.UTF_8)
                + "&app_key=" + URLEncoder.encode(appKey, StandardCharsets.UTF_8)
                + "&results_per_page=100&what=" + URLEncoder.encode(keywords, StandardCharsets.UTF_8);
        try {
            JsonNode root = PublicJobApiSupport.getJson(mapper, url, java.util.Map.of());
            List<NormalizedJobDto> results = new ArrayList<>();
            for (JsonNode job : PublicJobApiSupport.array(root, "results")) {
                String id = PublicJobApiSupport.text(job, "id");
                String title = PublicJobApiSupport.text(job, "title");
                String location = PublicJobApiSupport.text(job, "location.display_name");
                String description = PublicJobApiSupport.stripHtml(PublicJobApiSupport.text(job, "description"));
                String applyUrl = PublicJobApiSupport.text(job, "redirect_url");
                if (id.isBlank() || title.isBlank() || applyUrl.isBlank()
                        || !PublicJobApiSupport.matchesQuery(title, description, query)) continue;
                String company = PublicJobApiSupport.text(job, "company.display_name");
                results.add(new NormalizedJobDto(getSourceCode(), id, title,
                        company.isBlank() ? "Unknown company" : company, location,
                        PublicJobApiSupport.workMode("", title, location, description),
                        PublicJobApiSupport.compensation(job), applyUrl, description,
                        PublicJobApiSupport.instant(PublicJobApiSupport.text(job, "created")), null));
            }
            return results;
        } catch (Exception exception) {
            log.warn("Failed fetching Adzuna India jobs: {}", exception.getMessage());
            return List.of();
        }
    }
}
