package com.shoplocker.fssai.service;

import com.shoplocker.fssai.dto.AccountSetupCompleteResponse;
import com.shoplocker.fssai.dto.AccountSetupResolveResponse;
import com.shoplocker.fssai.dto.AccountSetupSendOtpResponse;
import com.shoplocker.fssai.entity.AccountSetupToken;
import com.shoplocker.fssai.entity.Document;
import com.shoplocker.fssai.entity.DocumentType;
import com.shoplocker.fssai.entity.OtpChallenge;
import com.shoplocker.fssai.entity.Shop;
import com.shoplocker.fssai.entity.User;
import com.shoplocker.fssai.exception.FailureCode;
import com.shoplocker.fssai.exception.FssaiException;
import com.shoplocker.fssai.repository.AccountSetupTokenRepository;
import com.shoplocker.fssai.repository.DocumentRepository;
import com.shoplocker.fssai.repository.ShopRepository;
import com.shoplocker.fssai.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** Public one-time account setup: verify the entered mobile, replace mobile, set password. */
@Service
public class AccountSetupService {

    private static final Logger log = LoggerFactory.getLogger(AccountSetupService.class);

    public static final String PURPOSE_ACCOUNT_SETUP = "ACCOUNT_SETUP";

    public static final String STATE_READY = "READY";
    public static final String STATE_ALREADY_SETUP = "ALREADY_SETUP";
    public static final String STATE_ACCOUNT_WITH_NEW_LICENSE = "ACCOUNT_WITH_NEW_LICENSE";
    public static final String STATE_EXPIRED = "EXPIRED";
    public static final String STATE_INVALID = "INVALID";
    public static final String STATE_NOT_FOUND = "NOT_FOUND";

    public static final String ALREADY_SETUP_MESSAGE =
            "You have already setup your account. Please use your registered user credentials "
                    + "to log in to DukaanLocker.";

    public static final String ACCOUNT_WITH_NEW_LICENSE_MESSAGE =
            "An account is already found for the same user with the same number. "
                    + "Your new license copy has been uploaded to the same account which was previously "
                    + "created and setup. Download the DukaanLocker application and log in with your "
                    + "credentials to see your license copy.";

    private static final Pattern MOBILE = Pattern.compile("^[6-9]\\d{9}$");
    private static final Pattern PASSWORD_POLICY = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>/?]).{8,64}$");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final AccountSetupTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final ShopRepository shopRepository;
    private final DocumentRepository documentRepository;
    private final OtpService otpService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.account-setup.setup-url:https://dukaanlocker.in/setup}")
    private String setupUrl;

    @Value("${app.account-setup.token-ttl-hours:168}")
    private long tokenTtlHours;

    public AccountSetupService(AccountSetupTokenRepository tokenRepository,
                               UserRepository userRepository,
                               ShopRepository shopRepository,
                               DocumentRepository documentRepository,
                               OtpService otpService,
                               PasswordEncoder passwordEncoder) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.shopRepository = shopRepository;
        this.documentRepository = documentRepository;
        this.otpService = otpService;
        this.passwordEncoder = passwordEncoder;
    }

    /** Creates a fresh opaque token. Previous tokens stay valid until setup completes. */
    @Transactional
    public String createToken(User user, String licenseNumber) {
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = URL_ENCODER.encodeToString(raw);

        AccountSetupToken entity = new AccountSetupToken();
        entity.setTokenHash(hash(token));
        entity.setUserId(user.getId());
        entity.setLicenseNumber(trim(licenseNumber, 32));
        entity.setExpiresAt(LocalDateTime.now().plusHours(tokenTtlHours));
        tokenRepository.save(entity);
        return token;
    }

    /** Full URL placed in the onboarding email. */
    @Transactional
    public String createSetupUrl(User user, String licenseNumber) {
        String token = createToken(user, licenseNumber);
        String base = setupUrl == null || setupUrl.isBlank()
                ? "https://dukaanlocker.in/setup" : setupUrl.trim();
        return base + (base.contains("?") ? "&" : "?") + "t=" + token;
    }

    public AccountSetupResolveResponse resolve(String rawToken) {
        Context context = findContext(rawToken);
        if (context.state() != STATE_READY) {
            return new AccountSetupResolveResponse(context.state(), messageFor(context.state()));
        }
        return new AccountSetupResolveResponse(STATE_READY, "Account setup is ready.");
    }

    /**
     * Tracker entry: resolve the license through the stored FSSAI document and
     * return either a fresh setup URL or a terminal state.
     */
    @Transactional
    public TrackerStartResult startFromTracker(String licenseNumber) {
        String license = licenseNumber == null ? "" : licenseNumber.trim();
        if (license.isBlank()) {
            return new TrackerStartResult(STATE_NOT_FOUND, null);
        }
        Document document = documentRepository
                .findFirstByDocumentNumberAndDocumentTypeOrderByIdDesc(license, DocumentType.FSSAI_FOOD_LICENSE)
                .orElse(null);
        if (document == null || document.getShop() == null || document.getShop().getOwner() == null) {
            return new TrackerStartResult(STATE_NOT_FOUND, null);
        }
        User user = document.getShop().getOwner();
        // If the user already has shops (i.e. account already exists from a previous
        // license), treat this as a new license copy uploaded to the same account.
        List<Shop> existingShops = shopRepository.findByOwnerId(user.getId());
        boolean hasAdditionalShop = existingShops != null && existingShops.size() > 1;
        if (isComplete(user) && hasAdditionalShop) {
            return new TrackerStartResult(STATE_ACCOUNT_WITH_NEW_LICENSE, null);
        }
        if (isComplete(user)) {
            return new TrackerStartResult(STATE_ALREADY_SETUP, null);
        }
        return new TrackerStartResult(STATE_READY, createSetupUrl(user, license));
    }

    @Transactional
    public AccountSetupSendOtpResponse sendOtp(String rawToken, String mobileNumber) {
        Context context = requireReady(rawToken);
        String mobile = normalizeMobile(mobileNumber);
        assertMobileAllowed(context.user(), mobile);

        OtpService.OtpRequestResult result = otpService.requestOtp(
                PURPOSE_ACCOUNT_SETUP, context.token().getTokenHash(), mobile);
        // Bind the number being verified to this token; any change requires a fresh OTP.
        AccountSetupToken token = context.token();
        token.setVerifiedMobile(null);
        token.setOtpVerifiedAt(null);
        tokenRepository.save(token);
        log.info("Account setup OTP sent to mobile {} for user {}", maskMobile(mobile), context.user().getId());
        return new AccountSetupSendOtpResponse(
                true,
                result.remainingSends(),
                result.resendAvailableInSeconds(),
                result.devOtp(),
                "OTP sent to the mobile number you entered.");
    }

    /** Verifies OTP and marks this token as mobile-verified so password can be set next. */
    @Transactional
    public AccountSetupSendOtpResponse verifyOtp(String rawToken, String mobileNumber, String otp) {
        Context context = requireReady(rawToken);
        String mobile = normalizeMobile(mobileNumber);
        assertMobileAllowed(context.user(), mobile);

        otpService.verifyOtp(PURPOSE_ACCOUNT_SETUP, mobile, context.token().getTokenHash(), otp);

        AccountSetupToken token = context.token();
        token.setVerifiedMobile(mobile);
        token.setOtpVerifiedAt(LocalDateTime.now());
        tokenRepository.save(token);
        log.info("Account setup mobile verified for user {} mobile {}", context.user().getId(), maskMobile(mobile));
        return new AccountSetupSendOtpResponse(true, 0, 0, null,
                "Mobile number verified. Now set your password.");
    }

    /**
     * Completes setup atomically after mobile OTP has been verified.
     * The verified mobile is bound to this token by {@link #verifyOtp}.
     */
    @Transactional
    public AccountSetupCompleteResponse complete(String rawToken,
                                                 String mobileNumber,
                                                 String otp,
                                                 String password,
                                                 String confirmPassword) {
        if (password == null || !password.equals(confirmPassword)) {
            throw new FssaiException("Password and confirmation do not match", FailureCode.INVALID_REQUEST);
        }
        if (!PASSWORD_POLICY.matcher(password).matches()) {
            throw new FssaiException(
                    "Password must be 8 to 64 characters and include at least one uppercase letter, "
                            + "lowercase letter, digit, and special character",
                    FailureCode.INVALID_REQUEST);
        }

        Context context = requireReady(rawToken);
        String mobile = normalizeMobile(mobileNumber);

        AccountSetupToken token = context.token();
        if (token.getOtpVerifiedAt() == null || token.getVerifiedMobile() == null
                || !token.getVerifiedMobile().equals(mobile)) {
            throw new FssaiException("Please verify the mobile number OTP before setting password.",
                    FailureCode.INVALID_REQUEST);
        }

        User user = userRepository.findByIdForUpdate(context.user().getId())
                .orElseThrow(() -> new FssaiException("Account not found", FailureCode.ACCOUNT_SETUP_INVALID));
        if (isComplete(user)) {
            return new AccountSetupCompleteResponse(false, ALREADY_SETUP_MESSAGE);
        }
        assertMobileAllowed(user, mobile);

        LocalDateTime now = LocalDateTime.now();
        user.setMobileNumber(mobile);
        user.setPassword(passwordEncoder.encode(password));
        user.setPasswordChanged(true);
        user.setSetupCompletedAt(now);
        user.setContactMobilePending(false);
        userRepository.save(user);

        List<Shop> shops = shopRepository.findByOwnerId(user.getId());
        for (Shop shop : shops) {
            shop.setMobile(mobile);
            shopRepository.save(shop);
        }

        tokenRepository.consumeAllForUser(user.getId(), now);
        otpService.clearRateLimit(mobile);
        log.info("Account setup completed for user {} with mobile {}", user.getId(), maskMobile(mobile));
        return new AccountSetupCompleteResponse(true,
                "Account setup successful. Download DukaanLocker from the Play Store to view your FSSAI certificate.");
    }

    private Context requireReady(String rawToken) {
        Context context = findContext(rawToken);
        if (context.state() != STATE_READY) {
            throw new FssaiException(messageFor(context.state()), FailureCode.ACCOUNT_SETUP_INVALID);
        }
        return context;
    }

    private Context findContext(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return new Context(null, null, STATE_INVALID);
        }
        AccountSetupToken token = tokenRepository.findByTokenHash(hash(rawToken.trim())).orElse(null);
        if (token == null) {
            return new Context(null, null, STATE_INVALID);
        }
        User user = userRepository.findById(token.getUserId()).orElse(null);
        if (user == null) {
            return new Context(null, null, STATE_INVALID);
        }
        if (isComplete(user) || token.getConsumedAt() != null) {
            return new Context(user, token, STATE_ALREADY_SETUP);
        }
        if (token.getExpiresAt() != null && token.getExpiresAt().isBefore(LocalDateTime.now())) {
            return new Context(user, token, STATE_EXPIRED);
        }
        return new Context(user, token, STATE_READY);
    }

    private void assertMobileAllowed(User user, String mobile) {
        User existing = userRepository.findByMobileNumber(mobile).orElse(null);
        if (existing != null && !existing.getId().equals(user.getId())) {
            throw new FssaiException(
                    "An account is already registered with this number.",
                    FailureCode.DUPLICATE_MOBILE);
        }
    }

    private static boolean isComplete(User user) {
        return user.isPasswordChanged() || user.getSetupCompletedAt() != null;
    }

    private static String normalizeMobile(String mobile) {
        if (mobile == null || !MOBILE.matcher(mobile.trim()).matches()) {
            throw new FssaiException(
                    "Enter a valid 10-digit mobile number", FailureCode.INVALID_REQUEST);
        }
        return mobile.trim();
    }

    private static String messageFor(String state) {
        return switch (state) {
            case STATE_ALREADY_SETUP -> ALREADY_SETUP_MESSAGE;
            case STATE_ACCOUNT_WITH_NEW_LICENSE -> ACCOUNT_WITH_NEW_LICENSE_MESSAGE;
            case STATE_EXPIRED -> "This setup link has expired. Please use the tracker again or contact support.";
            case STATE_NOT_FOUND -> "Account is not ready yet. Please try after some time.";
            default -> "This setup link is invalid. Please check the link and try again.";
        };
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not hash setup token", e);
        }
    }

    private static String trim(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String maskMobile(String mobile) {
        return mobile == null || mobile.length() < 4
                ? "***" : mobile.substring(0, 2) + "***" + mobile.substring(mobile.length() - 3);
    }

    private record Context(User user, AccountSetupToken token, String state) {}

    /** Outcome of a tracker-initiated setup start. */
    public record TrackerStartResult(String state, String setupUrl) {}
}
