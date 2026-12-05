package com.shoplocker.fssai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AccountSetupCompleteRequest(
        @NotBlank(message = "token is required") String token,
        @NotBlank(message = "mobileNumber is required")
        @Pattern(regexp = "^[6-9]\\d{9}$", message = "mobileNumber must be a valid 10-digit number")
        String mobileNumber,
        @NotBlank(message = "otp is required") String otp,
        @NotBlank(message = "password is required")
        @Size(min = 8, message = "password must be at least 8 characters")
        String password,
        @NotBlank(message = "confirmPassword is required") String confirmPassword
) {}
