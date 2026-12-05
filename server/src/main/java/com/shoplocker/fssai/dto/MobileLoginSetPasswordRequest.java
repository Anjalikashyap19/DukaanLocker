package com.shoplocker.fssai.dto;

public record MobileLoginSetPasswordRequest(String mobileNumber, String otp, String password, String confirmPassword) {}