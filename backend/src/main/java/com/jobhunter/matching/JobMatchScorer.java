package com.jobhunter.matching;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class JobMatchScorer {
    private static final Map<String, String> ROLE_FAMILIES = Map.ofEntries(
            Map.entry("backend", "BACKEND"),
            Map.entry("back-end", "BACKEND"),
            Map.entry("server-side", "BACKEND"),
            Map.entry("frontend", "FRONTEND"),
            Map.entry("front-end", "FRONTEND"),
            Map.entry("full stack", "FULL_STACK"),
            Map.entry("full-stack", "FULL_STACK"),
            Map.entry("data engineer", "DATA_ENGINEERING"),
            Map.entry("data scientist", "DATA_SCIENCE"),
            Map.entry("data analyst", "DATA_ANALYTICS"),
            Map.entry("business analyst", "BUSINESS_ANALYTICS"),
            Map.entry("devops", "DEVOPS"),
            Map.entry("site reliability", "DEVOPS"),
            Map.entry("sre", "DEVOPS"),
            Map.entry("quality assurance", "QUALITY"),
            Map.entry("qa engineer", "QUALITY"),
            Map.entry("test engineer", "QUALITY"),
            Map.entry("automation tester", "QUALITY"),
            Map.entry("cybersecurity", "SECURITY"),
            Map.entry("security engineer", "SECURITY"),
            Map.entry("information security", "SECURITY"),
            Map.entry("android", "ANDROID"),
            Map.entry("ios", "IOS"),
            Map.entry("mobile", "MOBILE"),
            Map.entry("product manager", "PRODUCT"),
            Map.entry("product owner", "PRODUCT"),
            Map.entry("project manager", "PROJECT"),
            Map.entry("program manager", "PROGRAM"),
            Map.entry("ux designer", "UX"),
            Map.entry("ui designer", "UX"),
            Map.entry("product designer", "UX"),
            Map.entry("machine learning", "MACHINE_LEARNING"),
            Map.entry("ml engineer", "MACHINE_LEARNING"),
            Map.entry("cloud engineer", "CLOUD"),
            Map.entry("network engineer", "NETWORK"),
            Map.entry("database administrator", "DATABASE"),
            Map.entry("dba", "DATABASE"),
            Map.entry("hr", "HUMAN_RESOURCES"),
            Map.entry("human resources", "HUMAN_RESOURCES"),
            Map.entry("recruiter", "RECRUITING"),
            Map.entry("accountant", "FINANCE"),
            Map.entry("financial analyst", "FINANCE"),
            Map.entry("sales", "SALES"),
            Map.entry("marketing", "MARKETING"),
            Map.entry("customer success", "CUSTOMER_SUCCESS"),
            Map.entry("customer support", "CUSTOMER_SUPPORT"));
    private static final Set<String> GENERIC_ROLE_WORDS = Set.of(
            "a", "an", "and", "associate", "chief", "developer", "engineer",
            "entry", "executive", "experienced", "expert", "ii", "iii", "i",
            "junior", "lead", "manager", "mid", "of", "officer", "principal",
            "professional", "senior", "specialist", "staff", "the", "with");
    private static final Map<String, String> SKILL_ALIASES = Map.ofEntries(
            Map.entry("amazon web services", "aws"),
            Map.entry("google cloud platform", "gcp"),
            Map.entry("microsoft azure", "azure"),
            Map.entry("postgres", "postgresql"),
            Map.entry("postgresql database", "postgresql"),
            Map.entry("reactjs", "react"),
            Map.entry("react.js", "react"),
            Map.entry("nodejs", "node.js"),
            Map.entry("node js", "node.js"),
            Map.entry("javascript", "javascript"),
            Map.entry("js", "javascript"),
            Map.entry("typescript", "typescript"),
            Map.entry("ts", "typescript"),
            Map.entry("k8s", "kubernetes"),
            Map.entry("amazon s3", "s3"),
            Map.entry("elastic search", "elasticsearch"),
            Map.entry("ci cd", "ci/cd"),
            Map.entry("restful api", "rest apis"),
            Map.entry("restful apis", "rest apis"),
            Map.entry("rest api", "rest apis"));

    private JobMatchScorer() {
    }

    static List<String> matchingSkills(Collection<String> jobSkills, Collection<String> candidateSkills) {
        Set<String> candidateSet = canonicalSkills(candidateSkills);
        return canonicalizeDistinct(jobSkills).stream()
                .filter(skill -> candidateSet.contains(canonicalSkill(skill)))
                .toList();
    }

    static List<String> missingSkills(Collection<String> jobSkills, Collection<String> candidateSkills) {
        Set<String> candidateSet = canonicalSkills(candidateSkills);
        return canonicalizeDistinct(jobSkills).stream()
                .filter(skill -> !candidateSet.contains(canonicalSkill(skill)))
                .toList();
    }

    static boolean hasSkill(Collection<String> candidateSkills, String skill) {
        return canonicalSkills(candidateSkills).contains(canonicalSkill(skill));
    }

    static double skillRatio(Collection<String> jobSkills, Collection<String> candidateSkills) {
        List<String> requirements = canonicalizeDistinct(jobSkills);
        return requirements.isEmpty() ? 0.0
                : (double) matchingSkills(requirements, candidateSkills).size() / requirements.size();
    }

    static double roleSimilarity(String jobTitle, List<String> targetRoles) {
        if (jobTitle == null || jobTitle.isBlank() || targetRoles == null || targetRoles.isEmpty()) return 0.0;
        return targetRoles.stream()
                .filter(role -> role != null && !role.isBlank())
                .mapToDouble(role -> compareRole(jobTitle, role))
                .max()
                .orElse(0.0);
    }

    private static double compareRole(String jobTitle, String targetRole) {
        String job = normalizeRole(jobTitle);
        String target = normalizeRole(targetRole);
        if (job.equals(target)) return 1.0;

        String jobFamily = roleFamily(job);
        String targetFamily = roleFamily(target);
        if (jobFamily != null && targetFamily != null) {
            if (jobFamily.equals(targetFamily)) return 1.0;
            if (isRelatedTechnicalFamily(jobFamily, targetFamily)) return 0.55;
            return 0.0;
        }

        Set<String> jobTokens = meaningfulRoleTokens(job);
        Set<String> targetTokens = meaningfulRoleTokens(target);
        if (jobTokens.isEmpty() || targetTokens.isEmpty()) return 0.0;
        long overlap = targetTokens.stream().filter(jobTokens::contains).count();
        if (overlap < 2) return 0.0;
        double precision = (double) overlap / jobTokens.size();
        double recall = (double) overlap / targetTokens.size();
        return 2.0 * precision * recall / (precision + recall);
    }

    private static String roleFamily(String role) {
        for (Map.Entry<String, String> entry : ROLE_FAMILIES.entrySet()) {
            if (containsPhrase(role, entry.getKey())) return entry.getValue();
        }
        if (role.matches(".*\\b(software|application|platform|java|python|\\.net|web)\\b.*")
                && role.matches(".*\\b(engineer|developer|architect|programmer)\\b.*")) {
            return "SOFTWARE_ENGINEERING";
        }
        return null;
    }

    private static boolean isRelatedTechnicalFamily(String first, String second) {
        Set<String> engineering = Set.of(
                "SOFTWARE_ENGINEERING", "BACKEND", "FRONTEND", "FULL_STACK",
                "DATA_ENGINEERING", "DEVOPS", "CLOUD", "MOBILE", "ANDROID", "IOS");
        return engineering.contains(first) && engineering.contains(second);
    }

    private static Set<String> meaningfulRoleTokens(String role) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String token : role.split("[^a-z0-9+#.]+")) {
            if (token.length() > 1 && !GENERIC_ROLE_WORDS.contains(token)) tokens.add(token);
        }
        return tokens;
    }

    private static String normalizeRole(String role) {
        return role.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9+#.]+", " ").trim();
    }

    private static boolean containsPhrase(String value, String phrase) {
        return (" " + value + " ").contains(" " + phrase + " ");
    }

    private static Set<String> canonicalSkills(Collection<String> skills) {
        Set<String> canonical = new LinkedHashSet<>();
        if (skills != null) {
            for (String skill : skills) {
                if (skill != null && !skill.isBlank()) canonical.add(canonicalSkill(skill));
            }
        }
        return canonical;
    }

    private static List<String> canonicalizeDistinct(Collection<String> skills) {
        Map<String, String> canonical = new LinkedHashMap<>();
        if (skills != null) {
            for (String skill : skills) {
                if (skill != null && !skill.isBlank()) {
                    canonical.putIfAbsent(canonicalSkill(skill), skill.trim());
                }
            }
        }
        return new ArrayList<>(canonical.values());
    }

    private static String canonicalSkill(String skill) {
        String normalized = skill.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9+#./]+", " ")
                .trim()
                .replaceAll("\\s+", " ");
        normalized = SKILL_ALIASES.getOrDefault(normalized, normalized);
        if (normalized.matches("java (8|11|17|21|22|23|24)")) return "java";
        return normalized;
    }
}
