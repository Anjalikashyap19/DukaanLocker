package com.shoplocker.fssai.controller;

import com.shoplocker.fssai.dto.AccountSetupCompleteRequest;
import com.shoplocker.fssai.dto.AccountSetupCompleteResponse;
import com.shoplocker.fssai.dto.AccountSetupResolveResponse;
import com.shoplocker.fssai.dto.AccountSetupSendOtpRequest;
import com.shoplocker.fssai.dto.AccountSetupSendOtpResponse;
import com.shoplocker.fssai.dto.AccountSetupVerifyOtpRequest;
import com.shoplocker.fssai.dto.AccountSetupVerifyOtpResponse;
import com.shoplocker.fssai.service.AccountSetupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/account-setup")
@SecurityRequirements
public class AccountSetupController {

    private final AccountSetupService accountSetupService;

    public AccountSetupController(AccountSetupService accountSetupService) {
        this.accountSetupService = accountSetupService;
    }

    @Operation(summary = "Resolve a one-time account setup token")
    @GetMapping("/resolve")
    public ResponseEntity<AccountSetupResolveResponse> resolve(@RequestParam("t") String token) {
        return ResponseEntity.ok(accountSetupService.resolve(token));
    }

    @Operation(summary = "Send an OTP to the mobile entered on the setup form")
    @PostMapping("/send-otp")
    public ResponseEntity<AccountSetupSendOtpResponse> sendOtp(
            @Valid @RequestBody AccountSetupSendOtpRequest request) {
        return ResponseEntity.ok(accountSetupService.sendOtp(request.token(), request.mobileNumber()));
    }

    @Operation(summary = "Verify OTP for the mobile entered on the setup form")
    @PostMapping("/verify-otp")
    public ResponseEntity<AccountSetupVerifyOtpResponse> verifyOtp(
            @Valid @RequestBody AccountSetupVerifyOtpRequest request) {
        var r = accountSetupService.verifyOtp(request.token(), request.mobileNumber(), request.otp());
        return ResponseEntity.ok(new AccountSetupVerifyOtpResponse(true, r.message()));
    }

    @Operation(summary = "Complete setup: replace mobile, set password, consume token")
    @PostMapping("/complete")
    public ResponseEntity<AccountSetupCompleteResponse> complete(
            @Valid @RequestBody AccountSetupCompleteRequest request) {
        return ResponseEntity.ok(accountSetupService.complete(
                request.token(),
                request.mobileNumber(),
                request.otp(),
                request.password(),
                request.confirmPassword()));
    }
}
