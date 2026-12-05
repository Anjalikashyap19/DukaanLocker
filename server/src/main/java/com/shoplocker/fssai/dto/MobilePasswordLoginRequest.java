package com.shoplocker.fssai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record MobilePasswordLoginRequest(
        @NotBlank(message = "mobileNumber is required")
        @Pattern(regexp = "^[6-9]\\d{9}$", message = "mobileNumber must be a valid 10-digit number")
        String mobileNumber,
        @NotBlank(message = "password is required") String password
) {}
