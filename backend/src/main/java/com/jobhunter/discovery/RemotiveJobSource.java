package com.jobhunter.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class RemotiveJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(RemotiveJobSource.class);
    private final ObjectMapper mapper;

    public RemotiveJobSource(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override public String getSourceCode() { return "REMOTIVE"; }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        try {
            JsonNode root = PublicJobApiSupport.getJson(mapper,
                    "https://remotive.com/api/remote-jobs?category=software-dev", java.util.Map.of());
            List<NormalizedJobDto> results = new ArrayList<>();
            for (JsonNode job : PublicJobApiSupport.array(root, "jobs")) {
                String title = PublicJobApiSupport.text(job, "title");
                String location = PublicJobApiSupport.text(job, "candidate_required_location");
                String description = PublicJobApiSupport.stripHtml(PublicJobApiSupport.text(job, "description"));
                if (!PublicJobApiSupport.indiaOrRemote(location)
                        || !PublicJobApiSupport.matchesQuery(title, description, query)) continue;
                String id = PublicJobApiSupport.text(job, "id");
                String url = PublicJobApiSupport.text(job, "url");
                if (id.isBlank() || title.isBlank() || url.isBlank()) continue;
                results.add(new NormalizedJobDto(getSourceCode(), id, title,
                        PublicJobApiSupport.text(job, "company_name"), location, "REMOTE",
                        PublicJobApiSupport.text(job, "salary"), url, description,
                        PublicJobApiSupport.instant(PublicJobApiSupport.text(job, "publication_date")), null));
            }
            return results;
        } catch (Exception exception) {
            log.warn("Failed fetching Remotive software jobs: {}", exception.getMessage());
            return List.of();
        }
    }
}
