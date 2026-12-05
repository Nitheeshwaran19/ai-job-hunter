package com.jobhunter.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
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
import java.util.Map;
import java.util.regex.Pattern;

final class PublicJobApiSupport {
    static final String INDIA_HUB_LOCATION_REGEX =
            "(^|[^a-z])(agra|ahmedabad|aligarh|amritsar|anantapur|aurangabad|"
                    + "bangalore|bengaluru|"
                    + "belagavi|belgaum|bhagalpur|bhubaneswar|bhopal|bilaspur|"
                    + "chennai|coimbatore|dehradun|delhi|faridabad|ghaziabad|"
                    + "durgapur|guntur|gurgaon|gurugram|guwahati|gwalior|"
                    + "howrah|hubballi|hubli|hyderabad|hosur|indore|jaipur|"
                    + "jalandhar|jammu|jabalpur|jodhpur|kanpur|kannur|"
                    + "kakinada|kochi|cochin|kolhapur|kolkata|kottayam|"
                    + "kozhikode|calicut|lucknow|ludhiana|madurai|mangaluru|mangalore|"
                    + "mohali|mumbai|bombay|mysore|mysuru|nagpur|nashik|"
                    + "navi mumbai|nellore|noida|palakkad|panvel|patna|"
                    + "panchkula|puducherry|pondicherry|pune|prayagraj|"
                    + "raipur|rajahmundry|rajkot|ranchi|rourkela|"
                    + "siliguri|shimla|srinagar|salem|surat|thane|"
                    + "thiruvananthapuram|trivandrum|tiruchirappalli|trichy|"
                    + "tirunelveli|tirupati|tiruppur|udaipur|vadodara|"
                    + "baroda|varanasi|vellore|vijayawada|visakhapatnam|vizag|"
                    + "warangal|greater noida|new delhi|ncr)([^a-z]|$)";
    static final String INDIA_REGION_LOCATION_REGEX =
            "(^|[^a-z])(andhra pradesh|arunachal pradesh|assam|bihar|"
                    + "chhattisgarh|goa|gujarat|haryana|himachal pradesh|"
                    + "jharkhand|karnataka|kerala|madhya pradesh|maharashtra|"
                    + "manipur|meghalaya|mizoram|nagaland|odisha|punjab|"
                    + "rajasthan|sikkim|tamil nadu|telangana|tripura|"
                    + "uttar pradesh|uttarakhand|west bengal|"
                    + "andaman and nicobar islands|chandigarh|"
                    + "dadra and nagar haveli|daman and diu|delhi|"
                    + "jammu and kashmir|ladakh|lakshadweep|puducherry)([^a-z]|$)";
    private static final Pattern INDIA_HUB_LOCATION_PATTERN =
            Pattern.compile(INDIA_HUB_LOCATION_REGEX, Pattern.CASE_INSENSITIVE);
    private static final Pattern INDIA_REGION_LOCATION_PATTERN =
            Pattern.compile(INDIA_REGION_LOCATION_REGEX, Pattern.CASE_INSENSITIVE);
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private PublicJobApiSupport() {
    }

    static List<String> csv(String value) {
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .distinct()
                .toList();
    }

    static JsonNode getJson(ObjectMapper mapper, String url, Map<String, String> headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .GET();
        headers.forEach(builder::header);
        HttpResponse<String> response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("HTTP " + response.statusCode());
        }
        return mapper.readTree(response.body());
    }

    static JsonNode postJson(ObjectMapper mapper, String url, String jsonBody) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("HTTP " + response.statusCode());
        }
        return mapper.readTree(response.body());
    }

    static List<JsonNode> array(JsonNode root, String... paths) {
        for (String path : paths) {
            JsonNode node = root;
            for (String part : path.split("\\.")) {
                node = node.path(part);
            }
            if (node.isArray()) {
                List<JsonNode> items = new ArrayList<>();
                node.forEach(items::add);
                return items;
            }
        }
        return List.of();
    }

    static String text(JsonNode node, String... paths) {
        for (String path : paths) {
            JsonNode value = node;
            for (String part : path.split("\\.")) {
                value = value.path(part);
            }
            if (!value.isMissingNode() && !value.isNull() && !value.asText().isBlank()) {
                return value.asText().trim();
            }
        }
        return "";
    }

    static Instant instant(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Instant.parse(value);
        } catch (Exception ignored) {
            try {
                return OffsetDateTime.parse(value).toInstant();
            } catch (Exception ignoredAgain) {
                return null;
            }
        }
    }

    static String stripHtml(String value) {
        if (value == null || value.isBlank()) return "";
        return value.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ")
                .replaceAll("<[^>]*>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replaceAll("\\s+", " ")
                .trim();
    }

    static boolean matchesQuery(String title, String description, JobSearchQuery query) {
        if (query == null) return true;
        String haystack = (title + " " + description).toLowerCase(Locale.ROOT);
        List<String> terms = new ArrayList<>();
        if (query.targetRoles() != null) terms.addAll(query.targetRoles());
        if (query.skills() != null) terms.addAll(query.skills());
        if (terms.isEmpty()) return true;
        return terms.stream().filter(term -> term != null && !term.isBlank())
                .anyMatch(term -> haystack.contains(term.toLowerCase(Locale.ROOT)))
                || haystack.matches("(?s).*(engineer|developer|backend|software|data|security|product).*");
    }

    static String workMode(String hint, String title, String location, String description) {
        String text = (hint + " " + title + " " + location + " " + description).toLowerCase(Locale.ROOT);
        if (text.contains("remote") || text.contains("worldwide") || text.contains("anywhere")) return "REMOTE";
        if (text.contains("hybrid")) return "HYBRID";
        return "ONSITE";
    }

    static boolean indiaOrRemote(String location) {
        String value = location == null ? "" : location.toLowerCase(Locale.ROOT);
        return isIndiaLocation(value)
                || value.contains("india") || value.contains("worldwide") || value.contains("anywhere")
                || value.contains("apac") || value.contains("asia pacific") || value.contains("global");
    }

    static boolean isIndiaLocation(String location) {
        if (location == null || location.isBlank()) return false;
        return INDIA_HUB_LOCATION_PATTERN.matcher(location).find()
                || INDIA_REGION_LOCATION_PATTERN.matcher(location).find();
    }

    static String compensation(JsonNode node) {
        String salary = text(node, "compensation", "salary", "salaryRange", "salary_text");
        if (!salary.isBlank()) return stripHtml(salary);
        String min = text(node, "salary_min", "salaryMin");
        String max = text(node, "salary_max", "salaryMax");
        if (min.isBlank() && max.isBlank()) return "";
        return (min.isBlank() ? "" : min) + (min.isBlank() || max.isBlank() ? "" : " - ")
                + (max.isBlank() ? "" : max);
    }
}
