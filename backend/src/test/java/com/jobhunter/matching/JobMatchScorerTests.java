package com.jobhunter.matching;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class JobMatchScorerTests {
    @Test
    void skillMatchingUsesCanonicalExactSkillsAndNotSubstringMatches() {
        List<String> jobSkills = List.of("Java", "PostgreSQL", "React");
        List<String> candidateSkills = List.of("JavaScript", "Postgres", "ReactJS");

        assertEquals(List.of("PostgreSQL", "React"),
                JobMatchScorer.matchingSkills(jobSkills, candidateSkills));
        assertEquals(List.of("Java"), JobMatchScorer.missingSkills(jobSkills, candidateSkills));
        assertEquals(2.0 / 3.0, JobMatchScorer.skillRatio(jobSkills, candidateSkills), 0.0001);
    }

    @Test
    void roleScoringRejectsGenericTokenOverlapAndRewardsSameRoleFamily() {
        assertEquals(1.0, JobMatchScorer.roleSimilarity(
                "Senior Java Backend Engineer", List.of("Java Backend Developer")));
        assertEquals(0.55, JobMatchScorer.roleSimilarity(
                "Java Full Stack Developer", List.of("Java Backend Developer")));
        assertEquals(0.0, JobMatchScorer.roleSimilarity(
                "Data Analyst", List.of("Software Engineer")));
        assertEquals(0.0, JobMatchScorer.roleSimilarity(
                "Data Science Analyst", List.of("Data Scientist")));
        assertEquals(0.0, JobMatchScorer.roleSimilarity(
                "JavaScript Developer", List.of("Java Developer")));
        assertEquals(0.0, JobMatchScorer.roleSimilarity(
                "Software Engineer", List.of()));
    }
}
