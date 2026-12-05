package com.jobhunter.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class HimalayasJobSource implements JobSourceProvider {
    private static final Logger log = LoggerFactory.getLogger(HimalayasJobSource.class);
    private static final int MAX_PAGES = 3;
    private final ObjectMapper mapper;

    public HimalayasJobSource(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override public String getSourceCode() { return "HIMALAYAS"; }

    @Override
    public List<NormalizedJobDto> fetchJobs(JobSearchQuery query) {
        List<NormalizedJobDto> results = new ArrayList<>();
        String keyword = searchKeyword(query);
        try {
            for (int page = 1; page <= MAX_PAGES; page++) {
                String url = "https://himalayas.app/jobs/api/search?country=IN&worldwide=true&sort=recent&page="
                        + page + "&q=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8);
                JsonNode root = PublicJobApiSupport.getJson(mapper, url, Map.of());
                List<NormalizedJobDto> pageJobs = normalize(root, query);
                results.addAll(pageJobs);
                if (PublicJobApiSupport.array(root, "jobs").isEmpty()) break;
            }
        } catch (Exception exception) {
            log.warn("Failed fetching Himalayas India-eligible remote jobs: {}", exception.getMessage());
        }
        return results;
    }

    private String searchKeyword(JobSearchQuery query) {
        if (query != null && query.targetRoles() != null) {
            return query.targetRoles().stream()
                    .filter(role -> role != null && !role.isBlank())
                    .findFirst()
                    .orElse("software engineer");
        }
        return "software engineer";
    }

    static List<NormalizedJobDto> normalize(JsonNode root, JobSearchQuery query) {
        List<NormalizedJobDto> results = new ArrayList<>();
        for (JsonNode job : PublicJobApiSupport.array(root, "jobs")) {
            String title = PublicJobApiSupport.text(job, "title");
            String applyUrl = PublicJobApiSupport.text(job, "applicationLink");
            String company = PublicJobApiSupport.text(job, "companyName");
            String guid = PublicJobApiSupport.text(job, "guid");
            String description = PublicJobApiSupport.stripHtml(
                    PublicJobApiSupport.text(job, "description", "excerpt"));
            if (title.isBlank() || applyUrl.isBlank()
                    || !PublicJobApiSupport.matchesQuery(title, description, query)) continue;
            List<String> restrictions = PublicJobApiSupport.array(job, "locationRestrictions").stream()
                    .map(JsonNode::asText)
                    .filter(value -> !value.isBlank())
                    .toList();
            if (!indiaEligible(job, restrictions)) continue;
            String location = restrictions.isEmpty()
                    ? "Remote (Worldwide; India eligible)"
                    : "Remote (" + String.join(", ", restrictions) + ")";
            String externalId = guid.isBlank() ? applyUrl : guid;
            results.add(new NormalizedJobDto(
                    "HIMALAYAS",
                    externalId,
                    title,
                    company.isBlank() ? "Unknown company" : company,
                    location,
                    "REMOTE",
                    salary(job),
                    applyUrl,
                    description,
                    epoch(PublicJobApiSupport.text(job, "pubDate")),
                    epoch(PublicJobApiSupport.text(job, "expiryDate"))));
        }
        return results;
    }

    private static boolean indiaEligible(JsonNode job, List<String> restrictions) {
        boolean countryAllowed = restrictions.isEmpty()
                || restrictions.stream().anyMatch(country ->
                        country.equalsIgnoreCase("India") || country.equalsIgnoreCase("Worldwide"));
        if (!countryAllowed) return false;
        JsonNode timezoneRestrictions = job.path("timezoneRestrictions");
        if (!timezoneRestrictions.isArray() || timezoneRestrictions.isEmpty()) return true;
        for (JsonNode offset : timezoneRestrictions) {
            if (Math.abs(offset.asDouble() - 5.5) < 0.001) return true;
        }
        return false;
    }

    private static String salary(JsonNode job) {
        String min = PublicJobApiSupport.text(job, "minSalary");
        String max = PublicJobApiSupport.text(job, "maxSalary");
        if (min.isBlank() && max.isBlank()) return "";
        String amount = (min.isBlank() ? "" : min) + (min.isBlank() || max.isBlank() ? "" : " - ")
                + (max.isBlank() ? "" : max);
        String currency = PublicJobApiSupport.text(job, "currency");
        String period = PublicJobApiSupport.text(job, "salaryPeriod");
        return String.join(" ", List.of(currency, amount, period).stream()
                .filter(value -> !value.isBlank()).toList());
    }

    private static java.time.Instant epoch(String value) {
        if (value.isBlank()) return null;
        try {
            return java.time.Instant.ofEpochSecond(Long.parseLong(value));
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
