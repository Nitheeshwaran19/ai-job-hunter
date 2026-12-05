package com.jobhunter.application;

import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/applications")
public class ApplicationController {
    private final ApplicationWorkflowService workflowService;

    public ApplicationController(ApplicationWorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    @PostMapping("/prepare/{jobId}")
    public ResponseEntity<?> prepareApplication(@PathVariable Long jobId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(workflowService.prepareOrRunApplication(jobId));
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listApplications() {
        return ResponseEntity.ok(workflowService.listApplications());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getApplication(@PathVariable Long id) {
        return ResponseEntity.ok(workflowService.getApplicationDetail(id));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> updateApplicationStatus(
            @PathVariable Long id, @Valid @RequestBody ApplicationStatusUpdateRequest request) {
        return ResponseEntity.ok(workflowService.updateApplicationStatus(id, request));
    }
}
