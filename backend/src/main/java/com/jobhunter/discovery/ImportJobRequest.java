package com.jobhunter.discovery;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ImportJobRequest(
        @NotBlank @Size(max = 255) String title,
        @NotBlank @Size(max = 255) String company,
        @Size(max = 255) String location,
        @Size(max = 50) String workMode,
        @Size(max = 255) String compensationText,
        @NotBlank @Size(max = 2048)
        @Pattern(regexp = "(?i)^https?://.+", message = "Apply URL must begin with http:// or https://.")
        String applyUrl,
        @Size(max = 100000) String description,
        @Pattern(regexp = "(?i)^(NAUKRI|LINKEDIN|CUSTOM|CAREER_PAGE)?$",
                message = "Source must be Naukri, LinkedIn, Custom, or Career Page.")
        String source) {
}
