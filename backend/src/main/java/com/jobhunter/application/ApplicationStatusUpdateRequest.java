package com.jobhunter.application;

import com.jobhunter.domain.ApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ApplicationStatusUpdateRequest(
        @NotNull(message = "Status is required.") ApplicationStatus status,
        @Size(max = 1000, message = "Details must be 1000 characters or fewer.") String details) {
}
