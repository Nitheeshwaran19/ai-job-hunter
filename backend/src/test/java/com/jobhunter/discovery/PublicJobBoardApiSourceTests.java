package com.jobhunter.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class PublicJobBoardApiSourceTests {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void indiaOnlyLocationFilterRecognizesMajorHubsAndStateOnlyLocations() {
        for (String location : List.of(
                "Chennai", "Coimbatore, Tamil Nadu", "Hyderabad", "Bengaluru",
                "Mumbai", "Gurgaon", "Noida", "Kochi", "Vizag", "Mysuru",
                "Telangana", "West Bengal")) {
            assertTrue(PublicJobApiSupport.indiaOrRemote(location), location);
        }
        assertTrue(!PublicJobApiSupport.indiaOrRemote("Dublin, Ireland"));
    }

    @Test
    void jobicyNormalizesIndiaEligibleJobsAndKeepsProviderApplyUrl() throws Exception {
        var root = mapper.readTree("""
                {
                  "jobs": [
                    {
                      "id": 123,
                      "jobTitle": "Software Engineer",
                      "companyName": "Example",
                      "jobGeo": "APAC",
                      "url": "https://jobicy.com/jobs/123",
                      "jobDescription": "<p>Java engineer</p>",
                      "salary": "INR 2,000,000"
                    },
                    {
                      "id": 456,
                      "jobTitle": "Software Engineer",
                      "companyName": "Elsewhere",
                      "jobGeo": "United States",
                      "url": "https://jobicy.com/jobs/456",
                      "jobDescription": "Java engineer"
                    }
                  ]
                }
                """);

        List<NormalizedJobDto> jobs = JobicyJobSource.normalize(root,
                new JobSearchQuery(List.of("software engineer"), List.of(), List.of()));

        assertEquals(1, jobs.size());
        assertEquals("JOBICY", jobs.get(0).sourceCode());
        assertEquals("https://jobicy.com/jobs/123", jobs.get(0).applyUrl());
        assertEquals("REMOTE", jobs.get(0).workMode());
    }

    @Test
    void himalayasRequiresIndiaEligibleTimezoneAndPreservesApplicationLink() throws Exception {
        var root = mapper.readTree("""
                {
                  "jobs": [
                    {
                      "guid": "https://himalayas.app/jobs/example",
                      "title": "Java Software Engineer",
                      "companyName": "Example",
                      "locationRestrictions": ["India"],
                      "timezoneRestrictions": [5.5],
                      "applicationLink": "https://employer.example/apply/1",
                      "description": "<p>Java engineering</p>",
                      "pubDate": 1796451730,
                      "expiryDate": 1801635729,
                      "currency": "INR",
                      "minSalary": 1000000,
                      "maxSalary": 2000000,
                      "salaryPeriod": "annual"
                    },
                    {
                      "guid": "https://himalayas.app/jobs/us-only",
                      "title": "Java Software Engineer",
                      "companyName": "US only",
                      "locationRestrictions": ["United States"],
                      "timezoneRestrictions": [-5],
                      "applicationLink": "https://employer.example/apply/2",
                      "description": "Java engineering"
                    }
                  ]
                }
                """);

        List<NormalizedJobDto> jobs = HimalayasJobSource.normalize(root,
                new JobSearchQuery(List.of("java software engineer"), List.of(), List.of()));

        assertEquals(1, jobs.size());
        assertEquals("HIMALAYAS", jobs.get(0).sourceCode());
        assertEquals("https://employer.example/apply/1", jobs.get(0).applyUrl());
        assertEquals("INR 1000000 - 2000000 annual", jobs.get(0).compensationText());
        assertTrue(jobs.get(0).expiresAt().isAfter(jobs.get(0).publishedAt()));
    }
}
