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
public class SmartRecruitersJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(SmartRecruitersJobSource.class);
    private final ObjectMapper mapper;
    private final List<String> companies;

    public SmartRecruitersJobSource(ObjectMapper mapper,
            @Value("${app.discovery.smartrecruiters-companies:}") String companies) {
        this.mapper = mapper;
        this.companies = PublicJobApiSupport.csv(companies);
    }

    @Override public String getSourceCode() { return "SMARTRECRUITERS"; }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        List<NormalizedJobDto> results = new ArrayList<>();
        for (String slug : companies) {
            try {
                String company = URLEncoder.encode(slug, StandardCharsets.UTF_8);
                JsonNode root = PublicJobApiSupport.getJson(mapper,
                        "https://api.smartrecruiters.com/v1/companies/" + company + "/postings?limit=100",
                        java.util.Map.of());
                for (JsonNode job : PublicJobApiSupport.array(root, "content")) {
                    String id = PublicJobApiSupport.text(job, "id");
                    String title = PublicJobApiSupport.text(job, "name");
                    JsonNode loc = job.path("location");
                    String location = String.join(", ", List.of(
                            PublicJobApiSupport.text(loc, "city"),
                            PublicJobApiSupport.text(loc, "region"),
                            PublicJobApiSupport.text(loc, "country"))
                            .stream().filter(part -> !part.isBlank()).toList());
                    String url = PublicJobApiSupport.text(job, "applyUrl", "postingUrl");
                    if (url.isBlank() && !id.isBlank()) {
                        url = "https://jobs.smartrecruiters.com/" + company + "/" + id;
                    }
                    String description = PublicJobApiSupport.stripHtml(
                            PublicJobApiSupport.text(job, "jobAd.sections.jobDescription.text",
                                    "jobAd.sections.qualifications.text"));
                    if (id.isBlank() || title.isBlank()
                            || !PublicJobApiSupport.matchesQuery(title, description, query)) continue;
                    results.add(new NormalizedJobDto(getSourceCode(), slug + ":" + id, title, slug, location,
                            PublicJobApiSupport.workMode("", title, location, description),
                            PublicJobApiSupport.compensation(job), url, description,
                            PublicJobApiSupport.instant(PublicJobApiSupport.text(job, "releasedDate")), null));
                }
            } catch (Exception exception) {
                log.warn("Failed fetching SmartRecruiters company '{}': {}", slug, exception.getMessage());
            }
        }
        return results;
    }
}
