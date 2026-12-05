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
public class WorkableJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(WorkableJobSource.class);
    private final ObjectMapper mapper;
    private final List<String> accounts;

    public WorkableJobSource(ObjectMapper mapper,
            @Value("${app.discovery.workable-accounts:}") String accounts) {
        this.mapper = mapper;
        this.accounts = PublicJobApiSupport.csv(accounts);
    }

    @Override public String getSourceCode() { return "WORKABLE"; }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        List<NormalizedJobDto> results = new ArrayList<>();
        for (String slug : accounts) {
            try {
                String account = URLEncoder.encode(slug, StandardCharsets.UTF_8);
                JsonNode root = PublicJobApiSupport.getJson(mapper,
                        "https://apply.workable.com/api/v1/widget/accounts/" + account + "?details=true",
                        java.util.Map.of());
                for (JsonNode job : PublicJobApiSupport.array(root, "jobs")) {
                    String id = PublicJobApiSupport.text(job, "shortcode", "id");
                    String title = PublicJobApiSupport.text(job, "title");
                    String url = PublicJobApiSupport.text(job, "url");
                    if (url.isBlank() && !id.isBlank()) url = "https://apply.workable.com/" + account + "/j/" + id + "/";
                    String location = PublicJobApiSupport.text(job, "location");
                    String description = PublicJobApiSupport.stripHtml(PublicJobApiSupport.text(job, "description"));
                    if (id.isBlank() || title.isBlank()
                            || !PublicJobApiSupport.matchesQuery(title, description, query)) continue;
                    results.add(new NormalizedJobDto(getSourceCode(), slug + ":" + id, title,
                            PublicJobApiSupport.text(job, "account.name").isBlank()
                                    ? slug : PublicJobApiSupport.text(job, "account.name"),
                            location, PublicJobApiSupport.workMode("", title, location, description),
                            PublicJobApiSupport.compensation(job), url, description,
                            PublicJobApiSupport.instant(PublicJobApiSupport.text(job, "published_on", "publishedAt")), null));
                }
            } catch (Exception exception) {
                log.warn("Failed fetching Workable account '{}': {}", slug, exception.getMessage());
            }
        }
        return results;
    }
}
