package com.jobhunter.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class LocalAiProvider implements AiProvider {
    private static final List<String> KNOWN_SKILLS = List.of(
            "Spring Data JPA", "Spring Boot", "Spring Framework", "Spring",
            "Java", "Kotlin", "Scala", "C#", "C++", "Python", "TypeScript",
            "JavaScript", "Golang", "Rust", "Ruby", "PHP", "Swift", "Dart",
            "Bash", "PowerShell", "SQL", "PL/SQL", "T-SQL",
            "REST APIs", "REST API", "GraphQL", "SOAP", "gRPC", ".NET", "ASP.NET",
            "Node.js", "Express.js", "Django", "Flask", "FastAPI", "Ruby on Rails",
            "Laravel", "Microservices", "Hibernate", "JPA", "Maven", "Gradle",
            "PostgreSQL", "MySQL", "SQL Server", "Oracle", "MongoDB", "Redis",
            "Elasticsearch", "Cassandra", "DynamoDB", "MariaDB", "SQLite",
            "Apache Kafka", "Kafka", "RabbitMQ", "Apache Spark", "Spark", "Hadoop",
            "Airflow", "Databricks", "Snowflake", "BigQuery", "Redshift", "dbt",
            "Pandas", "NumPy", "scikit-learn", "TensorFlow", "PyTorch",
            "Tableau", "Power BI", "ETL", "Docker", "Kubernetes", "Helm",
            "Terraform", "Ansible", "Jenkins", "GitHub Actions", "GitLab CI",
            "CI/CD", "AWS", "Azure", "GCP", "Google Cloud", "Linux", "Git",
            "GitHub", "GitLab", "Bitbucket", "React", "Next.js", "Angular",
            "Vue.js", "Svelte", "Redux", "Tailwind CSS", "HTML", "CSS",
            "JUnit", "Mockito", "TestNG", "Pytest", "Jest", "Cypress",
            "Playwright", "Selenium", "Appium", "Camunda", "Zeebe", "Agile",
            "Scrum", "Kanban", "SAFe", "Jira", "Figma", "OAuth", "OpenID Connect",
            "JWT", "OWASP", "Penetration Testing", "Machine Learning",
            "Deep Learning", "Natural Language Processing", "Computer Vision",
            "Data Analysis", "Data Engineering", "Data Science", "Product Management",
            "Business Analysis", "Project Management", "System Design",
            "Object-Oriented Programming", "OOP", "Data Structures",
            "Algorithms", "Networking", "Information Security"
    );
    private static final List<String> WEAK_VERBS = List.of(
            "worked on", "helped with", "responsible for", "assisted in", "involved in"
    );

    @Override
    public Map<String, Object> extractProfileFromResumeText(String resumeText) {
        String safeText = resumeText == null ? "" : resumeText;
        String lower = safeText.toLowerCase(Locale.ROOT);
        List<String> extractedSkills = detectSkills(safeText);
        BigDecimal yearsExp = extractYearsOfExperience(lower);
        List<String> lines = safeText.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();

        String headline = lines.stream().limit(10)
                .filter(line -> line.matches("(?i).*\\b(engineer|developer|analyst|architect|manager|designer|consultant|specialist|scientist)\\b.*"))
                .findFirst()
                .orElseGet(() -> lines.isEmpty() ? "Software Engineer" : lines.getFirst());
        if (headline.length() > 140) headline = headline.substring(0, 140);
        String summary = extractProfessionalSummary(lines, headline);

        List<String> inferredRoles = new ArrayList<>();
        if (isRoleTitle(headline)) inferredRoles.add(cleanRoleTitle(headline));
        if (inferredRoles.isEmpty()) {
            lines.stream()
                    .filter(this::isRoleTitle)
                    .filter(line -> line.length() <= 100)
                    .map(this::cleanRoleTitle)
                    .filter(role -> !role.isBlank())
                    .distinct()
                    .limit(3)
                    .forEach(inferredRoles::add);
        }

        List<String> locations = new ArrayList<>();
        for (String city : List.of("Bengaluru", "Bangalore", "Coimbatore", "Chennai", "Hyderabad", "Pune", "Mumbai", "Remote")) {
            if (lower.contains(city.toLowerCase(Locale.ROOT))) locations.add(city);
        }

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("headline", headline);
        profile.put("summary", summary);
        profile.put("yearsOfExperience", yearsExp);
        profile.put("skills", extractedSkills);
        profile.put("technologies", extractedSkills);
        profile.put("preferredRoles", inferredRoles);
        profile.put("locations", locations);
        profile.put("groundedInResumeOnly", true);
        return profile;
    }

    private String extractProfessionalSummary(List<String> lines, String headline) {
        int summaryHeader = -1;
        for (int i = 0; i < lines.size(); i++) {
            String compactLine = lines.get(i).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            if (compactLine.contains("professionalsummary")
                    || compactLine.equals("summary")
                    || compactLine.equals("profile")
                    || compactLine.equals("aboutme")) {
                summaryHeader = i;
                break;
            }
        }

        List<String> summaryLines = new ArrayList<>();
        if (summaryHeader >= 0) {
            for (int i = summaryHeader + 1; i < lines.size(); i++) {
                if (isResumeSectionHeading(lines.get(i))) break;
                if (!isContactLine(lines.get(i))) summaryLines.add(lines.get(i));
            }
        }
        if (summaryLines.isEmpty()) {
            summaryLines = lines.stream()
                    .filter(line -> !line.equals(headline))
                    .filter(line -> !isContactLine(line))
                    .filter(line -> !isResumeSectionHeading(line))
                    .limit(4)
                    .toList();
        }

        String summary = String.join(" ", summaryLines).replaceAll("\\s+", " ").trim();
        return summary.length() > 600 ? summary.substring(0, 600) : summary;
    }

    private boolean isResumeSectionHeading(String line) {
        String compactLine = line.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return compactLine.length() <= 45 && List.of(
                "experience", "workexperience", "professionalexperience", "employment",
                "technicalskills", "skills", "certification", "certifications",
                "education", "projects").stream().anyMatch(compactLine::startsWith);
    }

    private boolean isContactLine(String line) {
        return line.contains("@") || line.matches(".*\\+?\\d[\\d ()-]{7,}\\d.*");
    }

    @Override
    public Map<String, Object> analyzeResume(String resumeText, List<String> detectedSkills) {
        String safeText = resumeText == null ? "" : resumeText;
        String lower = safeText.toLowerCase(Locale.ROOT);
        String compactLower = lower.replaceAll("[^a-z]", "");
        List<String> weakBullets = new ArrayList<>();
        List<String> betterBulletSuggestions = new ArrayList<>();
        List<String> missingImpactBullets = new ArrayList<>();
        List<String> duplicatePoints = new ArrayList<>();
        List<String> weakVerbsFound = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Pattern metricPattern = Pattern.compile("(\\d+\\s*(%|x|ms|s|sec|hours|days|k|m|million|billion|\\+|years?))", Pattern.CASE_INSENSITIVE);

        for (String line : safeText.lines().map(String::trim).filter(line -> !line.isEmpty()).toList()) {
            String normalized = line.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim();
            if (normalized.length() > 15 && !seen.add(normalized)) duplicatePoints.add(line);
            boolean weakVerb = false;
            for (String verb : WEAK_VERBS) {
                if (line.toLowerCase(Locale.ROOT).contains(verb)) {
                    weakVerb = true;
                    if (!weakVerbsFound.contains(verb)) weakVerbsFound.add(verb);
                }
            }
            boolean looksLikeBullet = line.matches("^(?:[-*•]|\\d+[.)])\\s+.+");
            if (looksLikeBullet && !metricPattern.matcher(line).find()) missingImpactBullets.add(line);
            if (weakVerb) {
                weakBullets.add(line);
                betterBulletSuggestions.add("Rewrite using an active verb + concrete action + real outcome from your resume for: \"" + line + "\"");
            }
        }

        List<String> suggestedKeywords = new ArrayList<>();
        if (lower.contains("spring") && !lower.contains("spring boot")) suggestedKeywords.add("Spring Boot");
        if (lower.contains("sql") && !lower.contains("postgresql")) suggestedKeywords.add("PostgreSQL");
        if (lower.contains("rest") && !lower.contains("rest api")) suggestedKeywords.add("REST APIs");
        if (lower.contains("docker") && !lower.contains("container")) suggestedKeywords.add("Containerization");

        List<String> formattingIssues = new ArrayList<>();
        if (safeText.length() < 200) formattingIssues.add("Extracted resume text is very short; verify scanned PDFs or complex tables did not lose text.");
        if (!compactLower.contains("experience") && !compactLower.contains("work") && !compactLower.contains("employment")) {
            formattingIssues.add("No clear Experience/Work section heading detected for ATS parsers.");
        }
        if (!compactLower.contains("skills") && !compactLower.contains("technical")) {
            formattingIssues.add("No clear Skills/Technical Skills section heading detected for ATS keyword matching.");
        }

        int score = 75 - Math.min(15, weakBullets.size() * 3) - Math.min(15, formattingIssues.size() * 5) - Math.min(10, duplicatePoints.size() * 5);
        if (!detectedSkills.isEmpty()) score += Math.min(10, detectedSkills.size());
        score = Math.max(20, Math.min(98, score));

        Map<String, Object> analysis = new LinkedHashMap<>();
        analysis.put("overallScore", score);
        analysis.put("wordCount", safeText.trim().isEmpty() ? 0 : safeText.trim().split("\\s+").length);
        analysis.put("detectedSkillsCount", detectedSkills.size());
        analysis.put("grammarAndSpellingNotes", List.of("Review proper nouns, acronyms, and tense consistency across roles."));
        analysis.put("atsSuggestions", formattingIssues.isEmpty() ? List.of("Standard section headings and plain text extraction look ATS-friendly.") : formattingIssues);
        analysis.put("weakBullets", weakBullets);
        analysis.put("betterBulletSuggestions", betterBulletSuggestions);
        analysis.put("missingMeasurableImpactCount", missingImpactBullets.size());
        analysis.put("missingMeasurableImpactSamples", missingImpactBullets.stream().limit(5).toList());
        analysis.put("duplicatePoints", duplicatePoints);
        analysis.put("weakActionVerbs", weakVerbsFound);
        analysis.put("missingRelevantKeywords", suggestedKeywords);
        analysis.put("consistencyChecks", List.of("Confirm dates, skill durations, and role titles match across all sections without adding unverified claims."));
        analysis.put("formattingIssues", formattingIssues);
        analysis.put("improvementPoints", List.of(
                "Keep every bullet strictly truthful to your actual experience and verified metrics.",
                "Use strong action verbs at the start of experience bullets.",
                "Keep single-column clean formatting so PDF/DOCX text parses cleanly."
        ));
        return analysis;
    }

    public List<String> detectSkills(String text) {
        if (text == null || text.isBlank()) return List.of();
        Set<String> found = new LinkedHashSet<>();
        for (String skill : KNOWN_SKILLS) {
            Pattern pattern = Pattern.compile("(?<![A-Za-z0-9])" + Pattern.quote(skill) + "(?![A-Za-z0-9])", Pattern.CASE_INSENSITIVE);
            if (pattern.matcher(text).find()) found.add(skill);
        }
        if (Pattern.compile("(?<![A-Za-z0-9])(?:amazon web services|aws)(?![A-Za-z0-9])", Pattern.CASE_INSENSITIVE)
                .matcher(text).find()) found.add("AWS");
        if (Pattern.compile("(?<![A-Za-z0-9])(?:google cloud platform|gcp)(?![A-Za-z0-9])", Pattern.CASE_INSENSITIVE)
                .matcher(text).find()) found.add("GCP");
        if (Pattern.compile("(?<![A-Za-z0-9])(?:postgres)(?![A-Za-z0-9])", Pattern.CASE_INSENSITIVE)
                .matcher(text).find()) found.add("PostgreSQL");
        if (Pattern.compile("(?<![A-Za-z0-9])(?:reactjs|react\\.js)(?![A-Za-z0-9])", Pattern.CASE_INSENSITIVE)
                .matcher(text).find()) found.add("React");
        if (found.contains("Spring Boot") || found.contains("Spring Data JPA")
                || found.contains("Spring Framework")) found.remove("Spring");
        if (found.contains("Apache Kafka")) found.remove("Kafka");
        if (found.contains("Apache Spark")) found.remove("Spark");
        if (found.contains("REST APIs")) found.remove("REST API");
        return List.copyOf(found);
    }

    private boolean isRoleTitle(String value) {
        return value != null && value.matches(
                "(?i).*(engineer|developer|analyst|architect|scientist|designer|consultant|specialist|"
                        + "administrator|manager|tester|recruiter|accountant|technician|officer|"
                        + "product owner|scrum master|data scientist|data engineer|data analyst).*");
    }

    private String cleanRoleTitle(String value) {
        return value.split("\\s*(?:\\||@|—|–)\\s*", 2)[0].trim();
    }

    private BigDecimal extractYearsOfExperience(String lowerText) {
        Matcher matcher = Pattern.compile("(\\d+(?:\\.\\d+)?)\\+?\\s*(?:years?|yrs?)\\s+(?:of\\s+)?(?:experience|exp)", Pattern.CASE_INSENSITIVE).matcher(lowerText);
        BigDecimal maxYears = null;
        while (matcher.find()) {
            try {
                BigDecimal value = new BigDecimal(matcher.group(1));
                if (value.compareTo(BigDecimal.valueOf(45)) <= 0 && (maxYears == null || value.compareTo(maxYears) > 0)) maxYears = value;
            } catch (NumberFormatException ignored) {
            }
        }
        return maxYears;
    }
}
