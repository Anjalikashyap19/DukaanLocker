package com.shoplocker.fssai.dto;

public record MobileLoginSendOtpResponse(boolean isAccountExists, boolean needsPasswordChange, int remainingSends, int resendAvailableInSeconds, String devOtp, String message) {}