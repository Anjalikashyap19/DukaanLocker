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
        @Size(min = 8, max = 64, message = "password must be 8 to 64 characters long")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>/?]).{8,64}$",
                message = "password must contain at least one uppercase letter, one lowercase letter, one digit, and one special character"
        )
        String password,
        @NotBlank(message = "confirmPassword is required") String confirmPassword
) {}
