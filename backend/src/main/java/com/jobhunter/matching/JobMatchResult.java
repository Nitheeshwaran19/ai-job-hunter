package com.jobhunter.matching;

import java.util.List;

public record JobMatchResult(
        Long jobId,
        String title,
        String company,
        int matchScore,
        List<String> matchedSkills,
        List<String> missingSkills,
        boolean mandatoryRequirementsSatisfied,
        MatchDecision decision,
        String explanation
) {}
