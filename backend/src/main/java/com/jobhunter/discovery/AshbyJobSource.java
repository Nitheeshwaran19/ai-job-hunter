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
public class AshbyJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(AshbyJobSource.class);
    private final ObjectMapper mapper;
    private final List<String> boards;

    public AshbyJobSource(ObjectMapper mapper,
            @Value("${app.discovery.ashby-boards:}") String boards) {
        this.mapper = mapper;
        this.boards = PublicJobApiSupport.csv(boards);
    }

    @Override public String getSourceCode() { return "ASHBY"; }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        List<NormalizedJobDto> results = new ArrayList<>();
        for (String slug : boards) {
            try {
                String encodedSlug = URLEncoder.encode(slug, StandardCharsets.UTF_8);
                JsonNode root = PublicJobApiSupport.getJson(mapper,
                        "https://api.ashbyhq.com/posting-api/job-board/" + encodedSlug + "?includeCompensation=true",
                        java.util.Map.of());
                String company = PublicJobApiSupport.text(root, "organizationName");
                if (company.isBlank()) company = slug;
                for (JsonNode job : PublicJobApiSupport.array(root, "jobs")) {
                    String id = PublicJobApiSupport.text(job, "id", "jobId");
                    String title = PublicJobApiSupport.text(job, "title");
                    String url = PublicJobApiSupport.text(job, "jobUrl", "applyUrl");
                    String location = PublicJobApiSupport.text(job, "location", "locationName");
                    String description = PublicJobApiSupport.stripHtml(
                            PublicJobApiSupport.text(job, "descriptionPlain", "descriptionHtml", "description"));
                    if (id.isBlank() || title.isBlank() || url.isBlank()
                            || !PublicJobApiSupport.matchesQuery(title, description, query)) continue;
                    results.add(new NormalizedJobDto(getSourceCode(), slug + ":" + id, title, company, location,
                            PublicJobApiSupport.workMode(PublicJobApiSupport.text(job, "workplaceType", "isRemote"),
                                    title, location, description),
                            PublicJobApiSupport.compensation(job), url, description,
                            PublicJobApiSupport.instant(PublicJobApiSupport.text(job, "publishedAt", "updatedAt")), null));
                }
            } catch (Exception exception) {
                log.warn("Failed fetching Ashby board '{}': {}", slug, exception.getMessage());
            }
        }
        return results;
    }
}
