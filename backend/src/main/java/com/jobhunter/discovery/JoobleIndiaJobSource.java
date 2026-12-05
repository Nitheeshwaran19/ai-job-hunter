package com.jobhunter.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JoobleIndiaJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(JoobleIndiaJobSource.class);
    private final ObjectMapper mapper;
    private final String apiKey;

    public JoobleIndiaJobSource(ObjectMapper mapper,
            @Value("${app.discovery.jooble-in-api-key:}") String apiKey) {
        this.mapper = mapper;
        this.apiKey = apiKey;
    }

    @Override public String getSourceCode() { return "JOOBLE_IN"; }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        if (apiKey.isBlank()) return List.of();
        String keywords = query == null ? "software engineer" : String.join(" ", query.targetRoles());
        if (keywords.isBlank()) keywords = "software engineer";
        String url = "https://in.jooble.org/api/" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
        try {
            String body = mapper.writeValueAsString(java.util.Map.of(
                    "keywords", keywords,
                    "location", "India"));
            JsonNode root = PublicJobApiSupport.postJson(mapper, url, body);
            List<NormalizedJobDto> results = new ArrayList<>();
            for (JsonNode job : PublicJobApiSupport.array(root, "jobs")) {
                String title = PublicJobApiSupport.text(job, "title");
                String location = PublicJobApiSupport.text(job, "location");
                String description = PublicJobApiSupport.stripHtml(PublicJobApiSupport.text(job, "snippet"));
                String link = PublicJobApiSupport.text(job, "link");
                String id = PublicJobApiSupport.text(job, "id");
                if (id.isBlank()) id = link;
                if (title.isBlank() || link.isBlank()
                        || !PublicJobApiSupport.matchesQuery(title, description, query)) continue;
                String company = PublicJobApiSupport.text(job, "company");
                results.add(new NormalizedJobDto(getSourceCode(), id, title,
                        company.isBlank() ? "Unknown company" : company, location,
                        PublicJobApiSupport.workMode("", title, location, description),
                        PublicJobApiSupport.text(job, "salary"), link, description,
                        PublicJobApiSupport.instant(PublicJobApiSupport.text(job, "updated")), null));
            }
            return results;
        } catch (Exception exception) {
            log.warn("Failed fetching Jooble India jobs: {}", exception.getMessage());
            return List.of();
        }
    }
}
