package com.jobhunter.discovery;

import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {
    private final JobDiscoveryService jobDiscoveryService;

    public JobController(JobDiscoveryService jobDiscoveryService) {
        this.jobDiscoveryService = jobDiscoveryService;
    }

    @PostMapping("/discover")
    public ResponseEntity<Map<String, Object>> discoverJobs() {
        return ResponseEntity.ok(jobDiscoveryService.discoverAndStoreJobs());
    }

    @PostMapping("/import")
    public ResponseEntity<Map<String, Object>> importJob(@Valid @RequestBody ImportJobRequest request) {
        return ResponseEntity.ok(jobDiscoveryService.importJob(request));
    }

    @GetMapping
    public ResponseEntity<?> listJobs(@RequestParam(required = false) String status,
                                      @RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(jobDiscoveryService.listJobs(status, q, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getJob(@PathVariable Long id) {
        return ResponseEntity.ok(jobDiscoveryService.getJobById(id));
    }
}
