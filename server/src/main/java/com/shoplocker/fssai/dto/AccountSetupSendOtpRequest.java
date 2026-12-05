package com.shoplocker.fssai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AccountSetupSendOtpRequest(
        @NotBlank(message = "token is required") String token,
        @NotBlank(message = "mobileNumber is required")
        @Pattern(regexp = "^[6-9]\\d{9}$", message = "mobileNumber must be a valid 10-digit number")
        String mobileNumber
) {}
