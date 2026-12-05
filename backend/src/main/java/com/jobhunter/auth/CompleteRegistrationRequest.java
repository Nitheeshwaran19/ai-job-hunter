package com.jobhunter.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompleteRegistrationRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 43, max = 43) String verificationToken,
        @NotBlank @Size(min = 12, max = 72) String password) {
}
