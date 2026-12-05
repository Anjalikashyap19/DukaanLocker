package com.shoplocker.fssai.controller;

import com.shoplocker.fssai.dto.MobileLoginRequest;
import com.shoplocker.fssai.dto.AuthResponse;
import com.shoplocker.fssai.dto.MobileLoginSendOtpRequest;
import com.shoplocker.fssai.dto.MobileLoginSendOtpResponse;
import com.shoplocker.fssai.dto.MobileLoginSetPasswordRequest;
import com.shoplocker.fssai.dto.MobileLoginSetPasswordResponse;
import com.shoplocker.fssai.service.AuthService;
import com.shoplocker.fssai.service.MobileLoginService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mobile-number login flow for auto-created FSSAI owners who never received
 * credentials by email/WhatsApp.
 *
 * <ol>
 *   <li>Client sends mobile number → server sends OTP to that mobile.</li>
 *   <li>Client verifies OTP and sets a new password (+ confirmation).</li>
 *   <li>Server marks {@code passwordChanged = true} and issues a JWT.</li>
 * </ol>
 *
 * <p>All endpoints bypass JWT auth ({@code /api/auth/**} is public).</p>
 */
@RestController
@RequestMapping("/api/auth/mobile-login")
public class MobileLoginController {

    private final MobileLoginService mobileLoginService;
    private final AuthService authService;

    public MobileLoginController(MobileLoginService mobileLoginService, AuthService authService) {
        this.mobileLoginService = mobileLoginService;
        this.authService = authService;
    }

    /**
     * Step 1: send an OTP to the registered mobile. Returns whether the account
     * needs a password set on first use.
     */
    @PostMapping("/send-otp")
    public ResponseEntity<MobileLoginSendOtpResponse> sendOtp(
            @Valid @RequestBody MobileLoginSendOtpRequest request) {
        return ResponseEntity.ok(mobileLoginService.sendOtp(request.mobileNumber()));
    }



    /**
     * Standard login for existing users using mobile number and password.
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> loginByMobile(@Valid @RequestBody MobileLoginRequest request) {
        return ResponseEntity.ok(authService.loginByMobile(request));
    }


}
