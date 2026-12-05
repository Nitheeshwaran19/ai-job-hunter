package com.jobhunter.discovery;

import java.time.Instant;

public record NormalizedJobDto(
        String sourceCode,
        String externalId,
        String title,
        String company,
        String location,
        String workMode,
        String compensationText,
        String applyUrl,
        String descriptionText,
        Instant publishedAt,
        Instant expiresAt
) {}
