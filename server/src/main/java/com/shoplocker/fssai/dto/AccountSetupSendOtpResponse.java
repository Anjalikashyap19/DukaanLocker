package com.shoplocker.fssai.dto;

public record AccountSetupSendOtpResponse(
        boolean sent,
        int remainingSends,
        int resendAvailableInSeconds,
        String devOtp,
        String message
) {}
