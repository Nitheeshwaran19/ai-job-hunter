package com.jobhunter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jobhunter.application.ResumeTailoringService;
import com.jobhunter.domain.JobEntity;
import com.jobhunter.domain.JobSourceEntity;
import com.jobhunter.domain.ResumeEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class JobHunterWorkflowTests {
    @Autowired
    private ResumeTailoringService tailoringService;

    @Test
    void tailoringNeverFabricatesUnverifiedSkills() {
        ResumeEntity master = new ResumeEntity();
        master.setRawText("Backend Engineer experienced with Java 21, Spring Boot, PostgreSQL, and Docker.");

        JobSourceEntity source = new JobSourceEntity();
        source.setCode("GREENHOUSE");

        JobEntity job = new JobEntity();
        job.setSource(source);
        job.setTitle("Senior Java Backend Engineer");
        job.setCompany("Greenhouse Test");
        job.setDescriptionText("Java Spring Boot PostgreSQL Docker Kubernetes AWS.");

        ResumeTailoringService.TailoredPackage result =
                tailoringService.tailorTruthfully(master, null, job);

        assertNotNull(result.tailoredResumeText());
        assertTrue(result.tailoredResumeText().contains("Java"));
        assertTrue(result.tailoringNotesJson().contains("fabricatedContentAllowed"));
        assertTrue(result.tailoringNotesJson().contains("Kubernetes")
                || result.tailoringNotesJson().contains("AWS"));
        String selectedHighlights = result.tailoredResumeText().split(
                "SKILL GAPS NOT IN MASTER RESUME")[0];
        assertFalse(selectedHighlights.contains("Kubernetes"));
        assertFalse(selectedHighlights.contains("AWS"));
    }
}
