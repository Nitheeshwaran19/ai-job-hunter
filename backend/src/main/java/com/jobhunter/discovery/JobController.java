package com.jobhunter.discovery;

import com.jobhunter.ai.SpringAiResumeCoach;
import com.jobhunter.config.CurrentUserService;
import com.jobhunter.domain.UserJobMatchEntity;
import com.jobhunter.repository.UserJobMatchRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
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
    private final CurrentUserService currentUserService;
    private final UserJobMatchRepository userJobMatchRepository;
    private final Optional<SpringAiResumeCoach> aiAssistant;

    public JobController(JobDiscoveryService jobDiscoveryService,
                         CurrentUserService currentUserService,
                         UserJobMatchRepository userJobMatchRepository,
                         Optional<SpringAiResumeCoach> aiAssistant) {
        this.jobDiscoveryService = jobDiscoveryService;
        this.currentUserService = currentUserService;
        this.userJobMatchRepository = userJobMatchRepository;
        this.aiAssistant = aiAssistant;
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
        Map<String, Object> response = jobDiscoveryService.listJobs(status, q, page, size);
        Object rawItems = response.get("items");
        if (rawItems instanceof List<?> items) {
            List<Map<String, Object>> personalized = new ArrayList<>();
            for (Object item : items) {
                if (item instanceof Map<?, ?> map && map.get("id") instanceof Number id) {
                    Map<String, Object> mutable = new LinkedHashMap<>();
                    map.forEach((key, value) -> mutable.put(String.valueOf(key), value));
                    userJobMatchRepository.findByUserIdAndJobId(
                                    currentUserService.requireCurrentUser().getId(), id.longValue())
                            .ifPresentOrElse(match -> applyPersonalMatch(mutable, match),
                                    () -> clearPersonalMatch(mutable));
                    personalized.add(mutable);
                }
            }
            response.put("items", personalized);
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/suggestions")
    public ResponseEntity<List<Map<String, String>>> searchSuggestions(
            @RequestParam(required = false) String q) {
        return ResponseEntity.ok(jobDiscoveryService.searchSuggestions(q));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getJob(@PathVariable Long id) {
        Map<String, Object> response = jobDiscoveryService.getJobById(id);
        userJobMatchRepository.findByUserIdAndJobId(currentUserService.requireCurrentUser().getId(), id)
                .ifPresentOrElse(match -> applyPersonalMatch(response, match),
                        () -> clearPersonalMatch(response));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/ai-summary")
    public ResponseEntity<Map<String, String>> summarizeJob(@PathVariable Long id) {
        currentUserService.requireCurrentUser();
        SpringAiResumeCoach coach = aiAssistant.orElseThrow(() -> new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "Local Ollama AI is not available."));
        Map<String, Object> job = jobDiscoveryService.getJobById(id);
        String summary;
        try {
            summary = coach.summarizeJob(
                    String.valueOf(job.get("title")),
                    String.valueOf(job.get("company")),
                    String.valueOf(job.get("descriptionText")));
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Local Ollama could not summarize this posting. Check that Ollama is running and the configured model is available.",
                    exception);
        }
        return ResponseEntity.ok(Map.of("summary", summary));
    }

    private void applyPersonalMatch(Map<String, Object> job, UserJobMatchEntity match) {
        job.put("matchScore", match.getMatchScore());
        job.put("matchedSkillsJson", match.getMatchedSkillsJson());
        job.put("missingSkillsJson", match.getMissingSkillsJson());
        job.put("matchExplanation", match.getMatchExplanation());
        job.put("mandatorySatisfied", match.getMandatorySatisfied());
        job.put("decision", match.getDecision());
        job.put("status", match.getMatchingStatus());
    }

    private void clearPersonalMatch(Map<String, Object> job) {
        job.put("matchScore", null);
        job.put("matchedSkillsJson", null);
        job.put("missingSkillsJson", null);
        job.put("matchExplanation", null);
        job.put("mandatorySatisfied", null);
        job.put("decision", null);
        if (Set.of("SHORTLISTED", "REVIEW", "SKIPPED", "NEEDS_USER_INPUT").contains(job.get("status"))) {
            job.put("status", "DISCOVERED");
        }
    }
}
