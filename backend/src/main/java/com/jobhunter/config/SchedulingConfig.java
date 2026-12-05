package com.jobhunter.config;

import com.jobhunter.discovery.JobDiscoveryService;
import com.jobhunter.matching.TwoStageMatchingService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Configuration
@EnableScheduling
@RestController
@RequestMapping("/api/v1/scheduler")
public class SchedulingConfig {
    private static final Logger log = LoggerFactory.getLogger(SchedulingConfig.class);
    private final JobDiscoveryService jobDiscoveryService;
    private final TwoStageMatchingService matchingService;
    private final boolean schedulerEnabled;

    public SchedulingConfig(JobDiscoveryService jobDiscoveryService,
                            TwoStageMatchingService matchingService,
                            @Value("${app.scheduler.enabled:false}") boolean schedulerEnabled) {
        this.jobDiscoveryService = jobDiscoveryService;
        this.matchingService = matchingService;
        this.schedulerEnabled = schedulerEnabled;
    }

    @Scheduled(fixedDelayString = "${app.scheduler.fixed-delay-ms:1800000}",
            initialDelayString = "${app.scheduler.initial-delay-ms:60000}")
    public void scheduledDiscoveryAndMatching() {
        if (schedulerEnabled) runCycleSafely("SCHEDULED", true);
    }

    @PostMapping("/run-now")
    public Map<String, Object> triggerManualCycle() {
        return runCycleSafely("MANUAL", false);
    }

    public Map<String, Object> runCycleSafely(String mode, boolean allAccounts) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("mode", mode);
        try {
            result.put("discovery", jobDiscoveryService.discoverAndStoreJobs());
            result.put("matching", allAccounts
                    ? matchingService.runMatchingForAllUsers(100)
                    : matchingService.runMatchingBatch(100));
            result.put("status", "OK");
        } catch (Exception exception) {
            log.warn("Background job cycle ({}) encountered an error: {}", mode, exception.getMessage());
            result.put("status", "ERROR");
            result.put("error", exception.getMessage());
        }
        return result;
    }
}
