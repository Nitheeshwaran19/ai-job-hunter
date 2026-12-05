package com.jobhunter.matching;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/matching")
public class MatchingController {
    private final TwoStageMatchingService matchingService;

    public MatchingController(TwoStageMatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @PostMapping("/run")
    public ResponseEntity<Map<String, Object>> runMatching(
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(matchingService.runMatchingBatch(limit));
    }
}
