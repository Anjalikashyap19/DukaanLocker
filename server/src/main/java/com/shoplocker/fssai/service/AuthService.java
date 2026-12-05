package com.shoplocker.fssai.service;

import com.shoplocker.fssai.dto.AuthResponse;
import java.util.UUID;
import java.util.regex.Pattern;
import com.shoplocker.fssai.dto.BiometricLoginRequest;
import com.shoplocker.fssai.dto.ForgotPasswordRequest;
import com.shoplocker.fssai.dto.GoogleRegisterRequest;
import com.shoplocker.fssai.dto.LoginRequest;
import com.shoplocker.fssai.dto.ManagerCodeLoginRequest;
import com.shoplocker.fssai.dto.MessageResponse;
import com.shoplocker.fssai.dto.MobileHintRequest;
import com.shoplocker.fssai.dto.MobileHintResponse;
import com.shoplocker.fssai.dto.MobileLoginRequest;
import com.shoplocker.fssai.dto.MsmeAuthResponse;
import com.shoplocker.fssai.dto.MsmeOtpRequest;
import com.shoplocker.fssai.dto.MsmeOtpResponse;
import com.shoplocker.fssai.dto.MsmeOtpVerifyRequest;
import com.shoplocker.fssai.dto.MsmeParsedData;
import com.shoplocker.fssai.dto.OtpSendResponse;
import com.shoplocker.fssai.dto.RegisterRequest;
import com.shoplocker.fssai.dto.RegisterWithMsmeRequest;
import com.shoplocker.fssai.dto.ResetPasswordRequest;
import com.shoplocker.fssai.dto.UdyamVerifyRequest;
import com.shoplocker.fssai.dto.UdyamVerifyResponse;
import com.shoplocker.fssai.service.UdyamVerificationService;
import com.shoplocker.fssai.service.OtpService;
import com.shoplocker.fssai.entity.*;
import com.shoplocker.fssai.exception.FailureCode;
import com.shoplocker.fssai.exception.FssaiException;
import com.shoplocker.fssai.exception.OtpRateLimitedException;
import com.shoplocker.fssai.repository.*;
import com.shoplocker.fssai.security.JwtService;
import com.shoplocker.fssai.scheduler.DocumentMissingScheduler;
import com.shoplocker.fssai.util.DlIds;
import com.shoplocker.fssai.util.MsmeDataParser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * Authentication flows — registration and login.
 *
 * <h3>Registration</h3>
 * <ol>
 *   <li>Validate request ({@code @Valid} in controller).</li>
 *   <li>Normalize emailId to lowercase; trim name/mobile.</li>
 *   <li>Reject on duplicate email or mobile — both surface as 409 with
 *       stable {@code FailureCode}s.</li>
 *   <li>Create a new user, force {@code role = ADMIN} (never read from
 *       request), force {@code enabled = true}.</li>
 *   <li>BCrypt-encode the password before persisting.</li>
 *   <li>Issue a JWT and return {@link AuthResponse}.</li>
 * </ol>
 *
 * <h3>Login</h3>
 * <ol>
 *   <li>Normalize emailId to lowercase.</li>
 *   <li>Delegate to Spring Security's {@link AuthenticationManager} —
 *       never manually compare plaintext passwords.</li>
 *   <li>Translate {@code BadCredentialsException}/{@code DisabledException}
 *       to safe user-facing messages (no internal Spring text leaks).</li>
 *   <li>Issue a JWT and return {@link AuthResponse}.</li>
 * </ol>
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /**
     * Mask email for logging: "j***@e***.com"
     */
    private static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@");
        String local = parts[0].length() > 2 ? parts[0].substring(0, 2) + "***" : "***";
        String domain = parts[1].length() > 3 ? "***." + parts[1].substring(parts[1].lastIndexOf('.') + 1) : "***";
        return local + "@" + domain;
    }

    /**
     * Mask mobile for logging: "98***456"
     */
    private static String maskMobile(String mobile) {
        if (mobile == null || mobile.length() < 4) return "***";
        return mobile.substring(0, 2) + "***" + mobile.substring(mobile.length() - 3);
    }

    /**
     * The forgot-password response body, shared by the eligible and ineligible
     * paths so the endpoint cannot be used to enumerate registered mobiles.
     */
    private static final String PASSWORD_RESET_REQUEST_MESSAGE =
            "If this mobile number is registered to an owner account, an OTP has been sent to it.";

    /**
     * Masked-hint lookups a single client IP may make per window. The hint is a
     * courtesy, not a gate: a real user asks once, and a scraper enumerating emails
     * should run out long before it matters.
     */
    private static final int HINT_MAX_PER_IP = 30;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final ShopRepository shopRepository;
    private final DocumentRepository documentRepository;
    private final RequiredDocumentService requiredDocumentService;
    private final GoogleOAuthService googleOAuthService;
    private final LoginAttemptService loginAttemptService;
    private final OtpService otpService;
    private final NotificationService notificationService;
    private final DocumentMissingScheduler documentMissingScheduler;
    private final ShopService shopService;

    /**
     * Self-reference (via the Spring proxy) so the DB-creation phase can run
     * inside its own transaction even though {@link #registerWithMsme} must stay
     * non-transactional (it makes long external HTTP/S3 calls). Without this,
     * a direct {@code this.persistMsmeAccount(...)} call would bypass the
     * transactional proxy and offer no atomicity.
     */
    @Lazy
    @Autowired
    private AuthService self;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuthenticationManager authenticationManager,
                       ShopRepository shopRepository,
                       DocumentRepository documentRepository,
                       RequiredDocumentService requiredDocumentService,
                       GoogleOAuthService googleOAuthService,
                       LoginAttemptService loginAttemptService,
                       OtpService otpService,
                       NotificationService notificationService,
                       DocumentMissingScheduler documentMissingScheduler,
                       ShopService shopService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.shopRepository = shopRepository;
        this.documentRepository = documentRepository;
        this.requiredDocumentService = requiredDocumentService;
        this.googleOAuthService = googleOAuthService;
        this.loginAttemptService = loginAttemptService;
        this.otpService = otpService;
        this.notificationService = notificationService;
        this.documentMissingScheduler = documentMissingScheduler;
        this.shopService = shopService;
    }

    /**
     * Builds the auth payload and guarantees the account carries a DL ID first.
     * Accounts created before the DL ID column existed (or any row where it is
     * still NULL) are backfilled and persisted here, so every token the app
     * receives comes with the folder id that storage paths are built from.
     */
    private AuthResponse authResponse(User user, String token) {
        if (DlIds.isMissing(user.getDlId())) {
            user.setDlId(DlIds.forUser(user.getId()));
            userRepository.save(user);
            log.debug("Assigned DL ID {} to user {}", user.getDlId(), user.getId());
        }
        return AuthResponse.from(user, token);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.getEmailId());
        String mobile = request.getMobileNumber() == null ? null : request.getMobileNumber().trim();
        String name = request.getUserName() == null ? null : request.getUserName().trim();

        // Defensive normalization check — these are validated by @Valid in
        // AuthController and would normally fail bean validation first.
        // Kept as belt-and-suspenders in case AuthService is ever called from
        // another path (e.g., admin tooling).
        if (mobile == null || mobile.isBlank() || !mobile.matches("^[0-9]{10}$")) {
            throw new FssaiException(
                    "Invalid registration details",
                    FailureCode.INVALID_REQUEST);
        }
        if (email == null || email.isBlank()) {
            throw new FssaiException(
                    "Invalid registration details",
                    FailureCode.INVALID_REQUEST);
        }

        if (userRepository.existsByEmailId(email)) {
            log.info("Registration rejected: duplicate email {}", maskEmail(email));
            throw new FssaiException(
                    "An account already exists with this email address",
                    FailureCode.DUPLICATE_EMAIL);
        }
        if (userRepository.existsByMobileNumber(mobile)) {
            log.info("Registration rejected: duplicate mobile {}", maskMobile(mobile));
            throw new FssaiException(
                    "An account already exists with this mobile number",
                    FailureCode.DUPLICATE_MOBILE);
        }

        User user = new User();
        user.setUserName(name);
        user.setMobileNumber(mobile);
        user.setEmailId(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(Role.ADMIN);
        user.setEnabled(true);
        // Manual registration: user sets their own password, so no forced change.
        user.setPasswordChanged(true);

        User saved = userRepository.save(user);
        refreshLastActive(saved);
        String token = jwtService.generateToken(saved);

        log.info("User registered: id={} email={} role={}", saved.getId(), maskEmail(saved.getEmailId()), saved.getRole());
        return authResponse(saved, token);
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.getEmailId());
        String password = request.getPassword();

        User user = userRepository.findByEmailId(email)
                .orElseThrow(() -> new FssaiException("Invalid email or password", FailureCode.INVALID_CREDENTIALS));

        if (!user.isEnabled()) {
            throw new FssaiException("Account disabled", FailureCode.DISABLED_USER);
        }
        if (!user.isPasswordChanged()) {
            throw new FssaiException("Account not set up. Please complete registration via setup URL.", FailureCode.ACCOUNT_NOT_SETUP);
        }
        if (user.isMsmeUser()) {
            throw new FssaiException("MSME-registered accounts cannot log in with email and password. Use Udyam OTP.", FailureCode.MSME_LOGIN_NOT_ALLOWED);
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            log.info("Login failed (bad credentials) for {}", maskEmail(email));
            throw new FssaiException("Invalid email or password", FailureCode.INVALID_CREDENTIALS);
        }

        refreshLastActive(user);
        String token = jwtService.generateToken(user);
        createLoginNotifications(user);
        return authResponse(user, token);
    }

    public AuthResponse loginByMobile(MobileLoginRequest request) {
        String mobile = request.mobileNumber();
        String password = request.password();

        User user = userRepository.findByMobileNumber(mobile)
                .orElseThrow(() -> new FssaiException("User not found", FailureCode.USER_NOT_FOUND));

        if (!user.isEnabled()) {
            throw new FssaiException("Account disabled", FailureCode.DISABLED_USER);
        }
        if (!user.isPasswordChanged()) {
            throw new FssaiException("Account not set up. Please complete registration via setup URL.", FailureCode.ACCOUNT_NOT_SETUP);
        }
        if (user.isMsmeUser()) {
            throw new FssaiException("MSME-registered accounts cannot log in with mobile and password. Use Udyam OTP.", FailureCode.MSME_LOGIN_NOT_ALLOWED);
        }

        if (!passwordEncoder.matches(password, user.getPassword())) {
            log.info("Mobile login failed (bad credentials) for {}", maskMobile(mobile));
            throw new FssaiException("Invalid mobile or password", FailureCode.INVALID_CREDENTIALS);
        }

        refreshLastActive(user);
        String token = jwtService.generateToken(user);
        createLoginNotifications(user);
        return authResponse(user, token);
    }

    /**
     * Runs on every successful login. Creates the welcome-back notification and
     * immediately surfaces this owner's missing-document reminders (distinct docs,
     * capped at the daily quota) so a freshly logged-in user always sees their
     * daily minimum. A failure here must never break login.
     */
    private void createLoginNotifications(User user) {
        String name = user.getUserName() == null || user.getUserName().isBlank()
                ? "there"
                : user.getUserName().trim();
        notificationService.createNotification(
                user.getId(),
                "Welcome back, " + name + "!",
                "You have successfully logged in to DukaanLocker.",
                "WELCOME",
                null,
                null);

        try {
            int sent = documentMissingScheduler.checkMissingDocumentsForOwner(user.getId());
            if (sent > 0) {
                log.info("Sent {} missing-document notification(s) to user {} on login", sent, user.getId());
            }
        } catch (Exception e) {
            log.warn("Missing-document check failed for user {} on login: {}", user.getId(), e.getMessage());
        }
    }

    /**
     * Login a manager using their unique 6-character access code.
     * No password required - the code is the only credential.
     *
     * @param request contains the 6-character manager code
     * @return AuthResponse with JWT token
     */
    /**
     * Register a new user via Google account, or login if email already exists.
     * Uses Firebase UID as a unique identifier. No password required.
     *
     * <p>For a login-only flow that never creates accounts, see
     * {@link #loginWithGoogle(GoogleRegisterRequest)}.</p>
     *
     * @param request contains firebaseUid, userName, emailId from Google
     * @return AuthResponse with JWT token
     */
    @Transactional
    public AuthResponse registerWithGoogle(GoogleRegisterRequest request) {
        String name = request.getUserName() != null ? request.getUserName().trim() : "Google User";

        // Verify the Google ID token server-side. The token's verified email is
        // canonical — the emailId in the request is only trusted after it matches.
        VerifiedGoogleToken verified = verifyGoogleRequest(request);
        String email = normalizeEmail(verified.email());

        // Check if user already exists with this email
        java.util.Optional<User> existingUser = userRepository.findByEmailId(email);
        if (existingUser.isPresent()) {
            // User already exists — just log them in
            User user = existingUser.get();
            refreshLastActive(user);
            String token = jwtService.generateToken(user);
            createLoginNotifications(user);
            log.info("Google login: existing user email={}", maskEmail(email));
            return authResponse(user, token);
        }

        // Create new user from Google account
        User user = new User();
        user.setUserName(name);
        user.setEmailId(email);
        user.setMobileNumber(generateUniqueMobile());
        // Google users don't have a password — use a random hash that can't be matched
        user.setPassword(passwordEncoder.encode("google-oauth-no-password-" + verified.subject()));
        user.setRole(Role.ADMIN);
        user.setEnabled(true);

        User saved = userRepository.save(user);
        refreshLastActive(saved);
        String token = jwtService.generateToken(saved);

        log.info("Google registration: userId={} email={}", saved.getId(), maskEmail(email));
        return authResponse(saved, token);
    }

    /**
     * Login an EXISTING user via Google account. Never creates an account: if
     * the email has no registered user, throws USER_NOT_FOUND (HTTP 404) so
     * the client can direct the user to register through another flow.
     *
     * @param request contains firebaseUid, userName, emailId from Google
     * @return AuthResponse with JWT token
     */
    @Transactional
    public AuthResponse loginWithGoogle(GoogleRegisterRequest request) {
        VerifiedGoogleToken verified = verifyGoogleRequest(request);
        String email = normalizeEmail(verified.email());

        User user = userRepository.findByEmailId(email)
                .orElseThrow(() -> new FssaiException(
                        "No account found with this Google email. Please register with email/password first.",
                        FailureCode.USER_NOT_FOUND));

        refreshLastActive(user);
        String token = jwtService.generateToken(user);
        createLoginNotifications(user);
        log.info("Google login: existing user email={}", maskEmail(email));
        return authResponse(user, token);
    }

    /**
     * Verify the Google ID token server-side and enforce that the token's
     * verified email matches the emailId in the request. The token's verified
     * email is canonical — the request email is only trusted after it matches.
     *
     * @param request Google credentials from the client
     * @return the verified token claims (email, subject)
     * @throws FssaiException with INVALID_REQUEST if verification fails or the emails mismatch
     */
    private VerifiedGoogleToken verifyGoogleRequest(GoogleRegisterRequest request) {
        VerifiedGoogleToken verified = googleOAuthService.verify(request.getIdToken());
        String email = normalizeEmail(verified.email());
        if (email == null || email.isBlank()) {
            throw new FssaiException("Google authentication failed", FailureCode.INVALID_REQUEST);
        }
        if (!email.equals(normalizeEmail(request.getEmailId()))) {
            log.warn("Google token email mismatch: token={} request={}", maskEmail(email), maskEmail(request.getEmailId()));
            throw new FssaiException("Google authentication failed", FailureCode.INVALID_REQUEST);
        }
        return verified;
    }

    /**
     * Generate a unique 10-digit mobile number for Google users.
     * Uses timestamp-based generation to avoid collisions.
     */
    private String generateUniqueMobile() {
        String mobile;
        int attempts = 0;
        do {
            long timestamp = System.currentTimeMillis() % 10000000000L;
            mobile = String.format("%010d", timestamp + attempts);
            attempts++;
        } while (userRepository.existsByMobileNumber(mobile) && attempts < 100);
        return mobile;
    }

    public AuthResponse loginByCode(ManagerCodeLoginRequest request, String clientIp) {
        String code = request.getManagerCode().trim().toUpperCase();

        String codeKey = "code:" + code;
        String ipKey = "ip:" + (clientIp == null ? "unknown" : clientIp);

        if (loginAttemptService.isLocked(codeKey) || loginAttemptService.isLocked(ipKey)) {
            log.info("Manager login rejected: too many failed attempts");
            throw new FssaiException(
                    "Too many failed attempts. Please try again in 15 minutes.",
                    FailureCode.TOO_MANY_ATTEMPTS);
        }

        User user = userRepository.findByManagerCode(code)
                .orElseThrow(() -> {
                    loginAttemptService.registerFailure(codeKey);
                    loginAttemptService.registerFailure(ipKey);
                    log.info("Manager login failed: invalid code");
                    return new FssaiException(
                            "Invalid access code",
                            FailureCode.INVALID_CREDENTIALS);
                });

        if (user.getRole() != Role.MANAGER) {
            loginAttemptService.registerFailure(codeKey);
            loginAttemptService.registerFailure(ipKey);
            log.info("Manager login failed: user is not a manager");
            throw new FssaiException(
                    "Invalid access code",
                    FailureCode.INVALID_CREDENTIALS);
        }

        if (!user.isEnabled()) {
            log.info("Manager login failed: disabled account");
            throw new FssaiException(
                    "This account has been disabled. Please contact support.",
                    FailureCode.DISABLED_USER);
        }

        loginAttemptService.reset(codeKey);
        loginAttemptService.reset(ipKey);

        refreshLastActive(user);

        String token = jwtService.generateToken(user);
        createLoginNotifications(user);
        log.info("Manager logged in via code: userId={}", user.getId());
        return authResponse(user, token);
    }

    /**
     * Register a new user by verifying their Udyam (MSME) number against the
     * government portal.  On success:
     * <ol>
     *   <li>Verifies Udyam number + CAPTCHA against government portal.</li>
     *   <li>Generates PDF from HTML and uploads to S3.</li>
     *   <li>Parses enterprise data from the HTML certificate.</li>
     *   <li>Creates a User account with the entrepreneur's name.</li>
     *   <li>Creates a Shop linked to the user with enterprise details.</li>
     *   <li>Creates all required document records (MSME = VERIFIED, others = NOT_UPLOADED).</li>
     *   <li>Attaches the MSME certificate as a verified document.</li>
     *   <li>Returns JWT token with user, shop, and certificate details.</li>
     * </ol>
     *
     * <p>NOTE: This method is intentionally NOT @Transactional because it makes
     * external HTTP calls (government portal verification, PDF generation, S3 upload)
     * that can take minutes. DB operations are grouped at the end after external calls
     * complete.</p>
     */
    public MsmeAuthResponse registerWithMsme(RegisterWithMsmeRequest request,
                                         UdyamVerificationService udyamService) {
        String mobile = request.getMobileNumber() == null ? null : request.getMobileNumber().trim();

        if (mobile == null || mobile.isBlank() || !mobile.matches("^[0-9]{10}$")) {
            throw new FssaiException("Invalid registration details", FailureCode.INVALID_REQUEST);
        }

        if (userRepository.existsByMobileNumber(mobile)) {
            log.info("MSME registration rejected: duplicate mobile {}", maskMobile(mobile));
            throw new FssaiException(
                    "An account already exists with this mobile number",
                    FailureCode.DUPLICATE_MOBILE);
        }

        // ── Step 0: Reject MSME numbers already registered once ──
        // An Udyam number can be used to create an account exactly once. After
        // that, the business owner must log in with the email from the MSME
        // certificate and the password set at registration.
        String udyamNumber = request.getMsmeNumber().trim().toUpperCase();
        if (documentRepository.existsByDocumentNumberAndDocumentType(
                udyamNumber, DocumentType.MSME_CERTIFICATE)) {
            log.info("MSME registration rejected: Udyam number already registered {}", udyamNumber);
            throw new FssaiException(
                    "This MSME number is already registered. Please log in with the email " +
                    "on your MSME certificate and the password you set during registration.",
                    FailureCode.DUPLICATE_MSME);
        }

        // ── Step 1: Verify Udyam against government portal + generate PDF ──
        UdyamVerifyRequest verifyReq = new UdyamVerifyRequest();
        verifyReq.setSessionId(request.getSessionId());
        verifyReq.setUdyamNumber(udyamNumber);
        verifyReq.setCaptchaText(request.getCaptchaText());

        UdyamVerifyResponse verifyResult = udyamService.verifyAndGeneratePdf(verifyReq, null, null);

        if (!verifyResult.isSuccess()) {
            throw new FssaiException(
                    verifyResult.getErrorMessage() != null
                            ? verifyResult.getErrorMessage()
                            : "Udyam verification failed",
                    FailureCode.INVALID_REQUEST);
        }

        // ── Step 2: Parse MSME data from HTML certificate ──
        MsmeParsedData parsedData = null;
        if (verifyResult.getCertificateHtml() != null && !verifyResult.getCertificateHtml().isBlank()) {
            try {
                parsedData = MsmeDataParser.parse(verifyResult.getCertificateHtml());
                log.info("Parsed Email = {}", parsedData.getEmailId());
                log.info("Parsed Owner = {}", parsedData.getEntrepreneurName());

                log.info("Parsed MSME data: enterprise={}, owner={}",
                        parsedData.getEnterpriseName(), parsedData.getEntrepreneurName());
            } catch (Exception e) {
                log.warn("Failed to parse MSME HTML, using fallback data: {}", e.getMessage());
            }
        }

        // The portal masks the mobile number in the HTML (e.g. "83*****456"),
        // so the parser can't extract it. Use the mobile from the registration
        // request instead — it's the actual number the user provided.
        if (parsedData != null && (parsedData.getMobileNumber() == null || parsedData.getMobileNumber().isBlank())) {
            parsedData.setMobileNumber(mobile);
        }

        // Fail closed: without a parsed enterprise name we cannot trust the
        // certificate. This happens when the portal served a non-certificate page
        // (e.g. a wrong CAPTCHA that slipped past), and it used to create an account
        // named "MSME Owner" with the Udyam number as the shop name and a certificate
        // full of placeholders. Reject instead so the user retries with a good CAPTCHA.
        if (parsedData == null || parsedData.getEnterpriseName() == null
                || parsedData.getEnterpriseName().isBlank()) {
            log.warn("MSME registration aborted: no enterprise name parsed from the certificate for Udyam {}", udyamNumber);
            throw new FssaiException(
                    "We couldn't read your Udyam certificate from the government portal. " +
                            "This usually means the CAPTCHA was entered incorrectly or the session expired. " +
                            "Please go back and try again with a fresh CAPTCHA.",
                    FailureCode.INVALID_REQUEST);
        }

        // ── Step 2b: Regenerate PDF from parsed data for reliable content ──
        // The initial PDF from verifyAndGeneratePdf() may have empty fields if the
        // government portal HTML was not fully populated. Regenerating from parsed
        // data ensures the PDF contains the correct enterprise details.
        String finalPdfUrl = verifyResult.getPdfUrl();
        if (parsedData != null && udyamNumber != null) {
            try {
                String regeneratedPdfUrl = udyamService.generatePdfFromParsedData(parsedData, udyamNumber, null, null);
                if (regeneratedPdfUrl != null && !regeneratedPdfUrl.isBlank()) {
                    finalPdfUrl = regeneratedPdfUrl;
                    log.info("Regenerated MSME PDF from parsed data for Udyam {}", udyamNumber);
                }
            } catch (Exception e) {
                log.warn("Failed to regenerate PDF from parsed data, using original: {}", e.getMessage());
            }
        }

        // ── Steps 3-5: Create User, Shop and required documents atomically ──
        // Runs in its own transaction (via self-proxy) so a failure rolls back
        // completely instead of leaving orphaned rows, and so a constraint
        // violation becomes a clean 409 instead of an unhandled 500.
        MsmePersistResult persisted;
        try {
            persisted = self.persistMsmeAccount(
                    mobile, parsedData, udyamNumber, request.getEmailId(), finalPdfUrl);
        } catch (DataIntegrityViolationException e) {
            log.warn("MSME registration rolled back due to a data constraint (likely a duplicate email from a concurrent registration): {}", e.getMessage());
            throw new FssaiException(
                    "This account or its details are already registered. Please log in, or use a different email address.",
                    FailureCode.DUPLICATE_MSME, e);
        }
        User savedUser = persisted.user();
        Shop savedShop = persisted.shop();
        log.info("MSME user created: id={} mobile={} name={}",
                savedUser.getId(), maskMobile(mobile), savedUser.getUserName());
        log.info("MSME shop created: id={} name={}", savedShop.getId(), savedShop.getShopName());
        log.info("Required documents created for shop {}", savedShop.getId());

        // ── Step 6: Generate JWT token ──
        refreshLastActive(savedUser);
        String token = jwtService.generateToken(savedUser);

        log.info("MSME auto-registration complete: userId={} shopId={} udyam={}",
                savedUser.getId(), savedShop.getId(), udyamNumber);

        // ── Step 7: Build response with all details ──
        AuthResponse auth = authResponse(savedUser, token);
        MsmeAuthResponse msmeAuth = new MsmeAuthResponse(
                auth, finalPdfUrl, udyamNumber);

        // Populate enterprise and shop details
        if (parsedData != null) {
            msmeAuth.setEnterpriseName(parsedData.getEnterpriseName());
            msmeAuth.setEntrepreneurName(parsedData.getEntrepreneurName());
        }
        msmeAuth.setEmailId(savedUser.getEmailId());
        msmeAuth.setShopId(savedShop.getId());
        msmeAuth.setShopName(savedShop.getShopName());
        msmeAuth.setShopCategory(savedShop.getCategory());
        msmeAuth.setShopState(savedShop.getState());
        msmeAuth.setShopCity(savedShop.getCity());
        msmeAuth.setShopAddress(savedShop.getAddress());

        return msmeAuth;
    }

    /**
     * Result holder for {@link #persistMsmeAccount} — the persisted user and shop.
     */
    private record MsmePersistResult(User user, Shop shop) {}

    /**
     * Atomically persists the MSME user, shop and required documents in a single
     * transaction. Invoked via the self-proxy ({@code self.persistMsmeAccount})
     * so the {@code @Transactional} advice actually applies.
     *
     * <p>Running this as one transaction means any failure rolls back fully
     * instead of leaving orphaned rows (user without shop, shop without docs).
     * It also makes the Udyam number's registration durable only on success, so
     * a later duplicate attempt is cleanly rejected at the pre-portal check
     * rather than re-hitting the government portal or crashing with a 500.</p>
     *
     * @throws DataIntegrityViolationException if a uniqueness constraint is hit
     *         (e.g. concurrent registration with the same parsed email). Callers
     *         translate this into a clean 409.
     */
    @Transactional
    public MsmePersistResult persistMsmeAccount(String mobile,
                                                MsmeParsedData parsedData,
                                                String udyamNumber,
                                                String requestEmailId,
                                                String pdfUrl) {
        User savedUser = createMsmeUser(mobile, parsedData, udyamNumber, requestEmailId);
        Shop savedShop = createMsmeShop(savedUser, parsedData, udyamNumber);
        createRequiredDocuments(savedShop, pdfUrl, udyamNumber);
        return new MsmePersistResult(savedUser, savedShop);
    }

    /**
     * Creates a new User account from MSME parsed data.
     * MSME-registered users authenticate via their Udyam number + OTP, so they
     * have NO email and NO password — {@code emailId} and {@code password} stay
     * null. The mobile number is the account's stable identifier.
     * Falls back to enterprise name or generic "MSME Owner" if entrepreneur name is missing.
     */
    private User createMsmeUser(String mobile, MsmeParsedData parsedData, String udyamNumber, String requestEmailId) {
        if (userRepository.existsByMobileNumber(mobile)) {
            throw new FssaiException(
                    "An account already exists with this mobile number",
                    FailureCode.DUPLICATE_MOBILE);
        }

        // Use entrepreneur name if available, otherwise fallback to enterprise name or generic
        String userName = "MSME Owner";
        if (parsedData != null) {
            if (parsedData.getEntrepreneurName() != null && !parsedData.getEntrepreneurName().isBlank()) {
                userName = parsedData.getEntrepreneurName();
            } else if (parsedData.getEnterpriseName() != null && !parsedData.getEnterpriseName().isBlank()) {
                userName = parsedData.getEnterpriseName();
            }
        }

        User user = new User();
        user.setUserName(userName);
        user.setMobileNumber(mobile);
        // Resolve emailId WITHOUT ever storing the Udyam number (leaking the MSME
        // number through API responses is a security risk). Preference:
        // client-supplied email -> certificate-parsed email -> opaque unique dummy.
        // The column stays non-null via the generated dummy; login/resolution uses
        // the MSME_CERTIFICATE document, never emailId.
        user.setEmailId(resolveMsmeEmail(requestEmailId, parsedData));
        user.setPassword(null);
        user.setRole(Role.ADMIN);
        user.setEnabled(true);
        user.setMsmeUser(true);

        return userRepository.save(user);
    }

    // Opaque, non-revealing dummy email domain. Must never equal a real address
    // and must stay distinct from any Udyam number.
    private static final String DUMMY_EMAIL_DOMAIN = "dukaanlocker.com";
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b");

    /**
     * Determines the emailId for an MSME user.
     * Order: client-supplied email (most trusted) -> email parsed from the
     * government certificate -> an opaque, unique dummy. The Udyam number is
     * NEVER used, to avoid leaking the MSME number through API responses.
     */
    private String resolveMsmeEmail(String requestEmailId, MsmeParsedData parsedData) {
        // A real email is only used if it is actually free. Reusing an already
        // registered email would trip the unique constraint and surface as a 500.
        // MSME users never log in by email (they use Udyam number + OTP), so
        // silently falling back to an opaque dummy is safe and avoids that crash.
        if (isValidEmail(requestEmailId) && !emailExists(requestEmailId)) {
            return requestEmailId.trim().toLowerCase();
        }
        if (parsedData != null && isValidEmail(parsedData.getEmailId())
                && !emailExists(parsedData.getEmailId())) {
            return parsedData.getEmailId().trim().toLowerCase();
        }
        return generateDummyEmail();
    }

    private boolean emailExists(String email) {
        return userRepository.findByEmailId(email.trim().toLowerCase()).isPresent();
    }

    private boolean isValidEmail(String email) {
        return email != null && !email.isBlank() && EMAIL_PATTERN.matcher(email).find();
    }

    /**
     * Generates a unique opaque dummy email (e.g. msme-<uuid>@dukaanlocker.com)
     * so the non-null emailId constraint is satisfied without exposing PII or
     * the Udyam number. Retries until a free address is found.
     */
    private String generateDummyEmail() {
        String email;
        do {
            email = "msme-" + UUID.randomUUID().toString().replace("-", "") + "@" + DUMMY_EMAIL_DOMAIN;
        } while (userRepository.findByEmailId(email).isPresent());
        return email;
    }

    /**
     * Creates a Shop linked to the user with enterprise details parsed from MSME data.
     * Falls back to sensible defaults for any missing fields.
     */
    private Shop createMsmeShop(User user, MsmeParsedData parsedData, String udyamNumber) {
        Shop shop = new Shop();

        // Shop name = Enterprise Name (fallback to Udyam number)
        String shopName = udyamNumber;
        if (parsedData != null && parsedData.getEnterpriseName() != null && !parsedData.getEnterpriseName().isBlank()) {
            shopName = parsedData.getEnterpriseName();
        }
        shop.setShopName(shopName);

        // Owner name = Entrepreneur Name (fallback to user name)
        shop.setOwnerName(user.getUserName());

        // Mobile = user's mobile
        shop.setMobile(user.getMobileNumber());

        // Category = Major Activity mapped to DukaanLocker category (fallback to GENERAL STORE)
        String category = "GENERAL STORE";
        if (parsedData != null && parsedData.getMajorActivity() != null && !parsedData.getMajorActivity().isBlank()) {
            category = MsmeDataParser.mapToDukaanLockerCategory(parsedData.getMajorActivity());
        }
        shop.setCategory(category.toUpperCase());

        // Scale = Enterprise Type (Micro/Small/Medium -> BUSINESS_SCALE enum)
        BusinessScale scale = BusinessScale.MICRO; // default
        if (parsedData != null && parsedData.getEnterpriseType() != null) {
            try {
                scale = BusinessScale.valueOf(parsedData.getEnterpriseType().trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                // Try partial match
                String typeLower = parsedData.getEnterpriseType().toLowerCase();
                if (typeLower.contains("small")) {
                    scale = BusinessScale.SMALL;
                } else if (typeLower.contains("medium")) {
                    scale = BusinessScale.MEDIUM;
                } else if (typeLower.contains("large")) {
                    scale = BusinessScale.LARGE;
                } else {
                    scale = BusinessScale.MICRO;
                }
            }
        }
        shop.setScale(scale);

        // State, City, District, Pincode, Address with sensible defaults
        if (parsedData != null) {
            shop.setState(parsedData.getState() != null && !parsedData.getState().isBlank()
                         ? parsedData.getState() : "India");
            shop.setCity(parsedData.getCity() != null && !parsedData.getCity().isBlank() ? parsedData.getCity() :
                         (parsedData.getDistrict() != null && !parsedData.getDistrict().isBlank()
                          ? parsedData.getDistrict() : "Not Specified"));
            shop.setAddress(parsedData.getAddress() != null ? parsedData.getAddress() : "");
            shop.setPincode(parsedData.getPincode());
        } else {
            shop.setState("India");
            shop.setCity("Not Specified");
            shop.setAddress("");
        }

        shop.setOwner(user);

        // Same duplicate rule as ShopService.createShop: catch a user who
        // registers via Udyam and then tries to add the same business again.
        shopService.assertNoDuplicateShop(user.getId(), shop.getShopName(), shop.getBranchName(), null);

        // First shop for this brand-new profile → primary shop (Home shows only it).
        if (shopRepository.findByOwnerId(user.getId()).isEmpty()) {
            shop.setPrimary(true);
        }

        return shopRepository.save(shop);
    }

    /**
     * Creates all required document records for the shop.
     * MSME document is marked as VERIFIED with the PDF URL.
     * All other required documents are marked as NOT_UPLOADED.
     */
    private void createRequiredDocuments(Shop shop, String pdfUrl, String udyamNumber) {
        // Get required document types for this shop's category and scale
        Set<DocumentType> requiredTypes = requiredDocumentService.getRequiredDocuments(
                shop.getCategory(), shop.getScale());

        LocalDateTime now = LocalDateTime.now();

        for (DocumentType type : requiredTypes) {
            Document doc = new Document(shop, type);

            if (type == DocumentType.MSME_CERTIFICATE) {
                // MSME certificate is verified against the government portal. The PDF
                // may be absent if PDF generation/S3 upload degraded gracefully — in
                // that case the document is still VERIFIED, just without a file URL.
                doc.setStatus(DocumentStatus.UPLOADED);
                doc.setDocumentNumber(udyamNumber);
                if (pdfUrl != null && !pdfUrl.isBlank()) {
                    doc.setFileUrl(pdfUrl);
                    doc.setFileName("Udyam_Certificate_" + udyamNumber + ".pdf");
                }
                doc.setIssueDate(now);
            } else {
                // Other documents are pending upload
                doc.setStatus(DocumentStatus.NOT_UPLOADED);
            }

            doc.setUploadedAt(now);
            doc.setUpdatedAt(now);
            documentRepository.save(doc);
        }
    }

    /**
     * Biometric login - issues a fresh JWT token after biometric authentication.
     * The client has already authenticated via biometric (CryptoObject) and decrypted
     * stored credentials. This endpoint validates the userId and emailId match,
     * then issues a new JWT token.
     *
     * @param request contains userId and emailId from decrypted biometric credentials
     * @return AuthResponse with fresh JWT token
     */
    @Transactional
    public AuthResponse biometricLogin(BiometricLoginRequest request) {
        Long userId = request.getUserId();
        String email = normalizeEmail(request.getEmailId());
        String proofToken = request.getToken();

        if (userId == null || email == null || email.isBlank()
                || proofToken == null || proofToken.isBlank()) {
            throw new FssaiException("Invalid biometric login request", FailureCode.INVALID_REQUEST);
        }

        // Verify the client possesses a server-issued JWT bound to this account.
        // The signature is always verified; expiration is tolerated so a stored
        // proof token stays usable between sessions.
        Claims claims;
        try {
            claims = jwtService.parseAllowExpired(proofToken);
        } catch (JwtException e) {
            log.info("Biometric login failed: invalid proof token for userId={}", userId);
            throw new FssaiException(
                    "Invalid biometric credentials",
                    FailureCode.INVALID_CREDENTIALS);
        }
        if (!email.equalsIgnoreCase(claims.getSubject())) {
            log.info("Biometric login failed: proof token subject mismatch for userId={}", userId);
            throw new FssaiException(
                    "Invalid biometric credentials",
                    FailureCode.INVALID_CREDENTIALS);
        }

        // Find user by ID and verify email matches
        User user = userRepository.findById(userId)
                .orElseThrow(() -> {
                    log.info("Biometric login failed: user not found for userId={}", userId);
                    return new FssaiException(
                            "User not found",
                            FailureCode.INVALID_CREDENTIALS);
                });

        if (!user.getEmailId().equals(email)) {
            log.info("Biometric login failed: email mismatch for userId={}", userId);
            throw new FssaiException(
                    "Invalid biometric credentials",
                    FailureCode.INVALID_CREDENTIALS);
        }

        if (!user.isEnabled()) {
            log.info("Biometric login failed: disabled account for userId={}", userId);
            throw new FssaiException(
                    "This account has been disabled. Please contact support.",
                    FailureCode.DISABLED_USER);
        }

        // MSME-registered users authenticate via Udyam number + OTP, not biometrics.
        if (user.isMsmeUser()) {
            log.info("Biometric login rejected: MSME user userId={}", userId);
            throw new FssaiException(
                    "MSME-registered accounts cannot use biometric login. " +
                    "Please sign in with your Udyam (MSME) number and OTP.",
                    FailureCode.MSME_LOGIN_NOT_ALLOWED);
        }

        // Issue fresh JWT token
        refreshLastActive(user);
        String token = jwtService.generateToken(user);
        createLoginNotifications(user);
        log.info("Biometric login successful: userId={} email={}", userId, maskEmail(email));
        return authResponse(user, token);
    }

    /**
     * MSME (Udyam) number + OTP login — step 1: request an OTP.
     *
     * <p>Resolves the Udyam number to its registered user, then asks
     * {@link OtpService} to generate + SMS an OTP to the user's registered
     * mobile. If the Udyam number is unknown, a generic success message is
     * returned (no SMS sent) to avoid leaking which numbers are registered.</p>
     *
     * <p>NOTE: intentionally NOT {@code @Transactional}, for the same reason as
     * {@link #registerWithMsme} — it makes an external HTTP call to the SMS
     * gateway. If the gateway rejects the send, a transaction spanning that call
     * would roll back the freshly created OTP challenge too, leaving the client
     * with no record that a code was requested and defeating the resend cooldown
     * in {@link OtpService#requestOtp} (the endpoint could then be spammed without
     * limit whenever the gateway is failing). The challenge is therefore committed
     * by its own transaction inside {@code OtpService} before the SMS is sent.</p>
     */
    public MsmeOtpResponse msmeLoginRequest(MsmeOtpRequest request) {
        String udyamNumber = request.getMsmeNumber().trim().toUpperCase();
        User user = resolveMsmeUser(udyamNumber);

        if (user == null) {
            log.info("MSME login-request: unknown Udyam number {}", udyamNumber);
            return new MsmeOtpResponse(
                    null,
                    "If this Udyam number is registered, an OTP has been sent to its linked mobile number.");
        }

        OtpService.OtpRequestResult result = otpService.requestOtp(udyamNumber, user.getMobileNumber());

        log.info("MSME login-request: OTP requested for Udyam {} mobile {}", udyamNumber, user.getMobileNumber());
        String message = result.devOtp() != null
                ? "DEV MODE — your OTP is " + result.devOtp()
                : "OTP sent to your registered mobile number.";

        MsmeOtpResponse response = new MsmeOtpResponse(result.requestId(), message);
        response.setResendAvailableInSeconds(result.resendAvailableInSeconds());
        response.setRemainingSends(result.remainingSends());
        return response;
    }

    /**
     * MSME (Udyam) number + OTP login — step 2: verify the OTP and issue a JWT.
     *
     * <p>On success a fresh JWT is returned (same shape as other logins). Failed
     * attempts are tracked per Udyam number via {@link LoginAttemptService}.</p>
     */
    @Transactional
    public AuthResponse msmeLoginVerify(MsmeOtpVerifyRequest request) {
        String udyamNumber = request.getMsmeNumber().trim().toUpperCase();
        String lockKey = "msme:" + udyamNumber;

        if (loginAttemptService.isLocked(lockKey)) {
            log.info("MSME login-verify rejected: locked {}", udyamNumber);
            throw new FssaiException(
                    "Too many failed attempts. Please try again in 15 minutes.",
                    FailureCode.TOO_MANY_ATTEMPTS);
        }

        User user = resolveMsmeUser(udyamNumber);
        if (user == null) {
            loginAttemptService.registerFailure(lockKey);
            throw new FssaiException("Invalid OTP. Please try again.", FailureCode.INVALID_OTP);
        }

        try {
            otpService.verifyOtp(user.getMobileNumber(), udyamNumber, request.getOtp());
        } catch (FssaiException e) {
            loginAttemptService.registerFailure(lockKey);
            throw e;
        }

        loginAttemptService.reset(lockKey);
        // A completed login clears the send budget, so a legitimate owner is not
        // left locked out by their own earlier resends.
        otpService.clearRateLimit(user.getMobileNumber());
        refreshLastActive(user);
        String token = jwtService.generateToken(user);
        createLoginNotifications(user);
        log.info("MSME login successful: userId={} udyam={}", user.getId(), udyamNumber);
        return authResponse(user, token);
    }

    /**
     * Masked mobile hint for the forgot-password screen.
     *
     * <p>The reset screen asks for a registered mobile number, and an owner who has
     * forgotten their password often cannot recall which number they signed up with.
     * Given the email already typed on the sign-in form, this returns the last three
     * digits of that account's mobile — enough to recognise the number, never enough
     * to address an SMS to it.</p>
     *
     * <p>It answers only for accounts that could actually complete a reset
     * ({@link #canResetPassword}), so managers, MSME (Udyam) users, disabled accounts
     * and unknown emails all get {@code registered = false} and no tail. Unlike the OTP
     * endpoints this does deliberately distinguish "matched an eligible account" from
     * "no match" — the sign-in screen uses that to refuse to open a reset flow for an
     * address that is not in the database — so it is throttled per client IP, returns
     * three digits at most, and answers a throttled caller with 429 instead of a
     * misleading "not registered".</p>
     */
    public MobileHintResponse mobileHint(MobileHintRequest request, String clientIp) {
        String email = normalizeEmail(request.getEmailId());

        String ipKey = "hint:ip:" + (clientIp == null || clientIp.isBlank() ? "unknown" : clientIp);
        if (loginAttemptService.isOverLimit(ipKey, HINT_MAX_PER_IP)) {
            int wait = loginAttemptService.retryAfterSeconds(ipKey, HINT_MAX_PER_IP);
            log.info("Mobile hint throttled: caller over the per-IP limit ({}s left)", wait);
            throw new OtpRateLimitedException(
                    "Too many email checks. Please try again later.", wait, 0, true);
        }
        loginAttemptService.recordUse(ipKey);

        if (email == null || !email.contains("@")) return new MobileHintResponse(false, null);

        User user = userRepository.findByEmailId(email).orElse(null);
        if (!canResetPassword(user)) {
            log.info("Mobile hint: no eligible account for {}", maskEmail(email));
            return new MobileHintResponse(false, null);
        }

        String mobile = user.getMobileNumber();
        if (mobile == null || mobile.length() < 4) return new MobileHintResponse(true, null);

        log.info("Mobile hint issued for userId={} {}", user.getId(), maskEmail(email));
        return new MobileHintResponse(true, mobile.substring(mobile.length() - 3));
    }

    /**
     * Forgot password — step 1: send an OTP to the account's registered mobile.
     *
     * <p>Only ADMIN accounts that actually have a password are served; MSME (Udyam)
     * users have no password and are told nothing. The email and the mobile must both
     * belong to the same eligible account, so a made-up email cannot start a reset.
     * The response is byte-for-byte identical whether the pair exists, is ineligible,
     * or is entirely unknown — probing the endpoint never reveals which accounts exist.</p>
     *
     * <p>Rate limiting lives inside {@link OtpService#requestOtp}, so an ineligible
     * probe costs no SMS and no send credit.</p>
     */
    public OtpSendResponse forgotPassword(ForgotPasswordRequest request) {
        String mobile = request.getMobileNumber().trim();
        String email = normalizeEmail(request.getEmailId());
        User user = email == null ? null : userRepository.findByEmailId(email).orElse(null);

        if (!canResetPassword(user) || !mobile.equals(user.getMobileNumber())) {
            log.info("Forgot-password request for {} rejected: {}",
                    maskMobile(mobile),
                    user == null ? "no such email" : "email/mobile mismatch or account not eligible");
            return new OtpSendResponse(null, PASSWORD_RESET_REQUEST_MESSAGE);
        }

        OtpService.OtpRequestResult result = otpService.requestOtp(
                OtpChallenge.PURPOSE_PASSWORD_RESET, null, mobile);

        log.info("Forgot-password OTP requested for userId={} mobile={}", user.getId(), maskMobile(mobile));
        String message = result.devOtp() != null
                ? "DEV MODE — your OTP is " + result.devOtp()
                : PASSWORD_RESET_REQUEST_MESSAGE;

        OtpSendResponse response = new OtpSendResponse(result.requestId(), message);
        response.setResendAvailableInSeconds(result.resendAvailableInSeconds());
        response.setRemainingSends(result.remainingSends());
        return response;
    }

    /**
     * Forgot password — step 2: verify the OTP and store the new password.
     *
     * <p>The OTP is verified <i>before</i> the account is looked at, so nothing about
     * the account (existence, role, eligibility) is disclosed to a caller who cannot
     * first prove control of the registered mobile. The password is BCrypt-encoded
     * like every other write.</p>
     */
    @Transactional
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        String mobile = request.getMobileNumber().trim();

        otpService.verifyOtp(OtpChallenge.PURPOSE_PASSWORD_RESET, mobile, null, request.getOtp());

        User user = userRepository.findByMobileNumber(mobile)
                .orElseThrow(() -> {
                    log.warn("Password reset: OTP verified but no user for mobile {}", maskMobile(mobile));
                    return new FssaiException("Account not found.", FailureCode.USER_NOT_FOUND);
                });

        if (!canResetPassword(user)) {
            throw new FssaiException(
                    "This account does not use password login, so its password can't be reset here.",
                    FailureCode.PASSWORD_RESET_NOT_ALLOWED);
        }

        // The reset is only valid for the email the account was started with, so a
        // stale or forged email on the final step cannot claim this mobile's reset.
        String email = normalizeEmail(request.getEmailId());
        if (email == null || !email.equals(normalizeEmail(user.getEmailId()))) {
            log.warn("Password reset: email/mobile mismatch for userId={}", user.getId());
            throw new FssaiException(
                    "This reset no longer matches the account. Start again from the sign-in screen.",
                    FailureCode.PASSWORD_RESET_NOT_ALLOWED);
        }

        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setPasswordChanged(true);
        userRepository.save(user);

        // A completed reset clears the send budget so a legitimate owner is not
        // left locked out by their own earlier resends.
        otpService.clearRateLimit(mobile);
        log.info("Password reset successful for userId={} mobile={}", user.getId(), maskMobile(mobile));

        return new MessageResponse(true,
                "Your password has been updated. Please sign in with your new password.");
    }

    /**
     * Only ADMIN accounts that actually hold a password may self-service reset:
     * managers sign in with an access code, MSME (Udyam) users sign in with an
     * OTP, and disabled accounts must not be resurrected through this flow.
     */
    private static boolean canResetPassword(User user) {
        if (user == null) return false;
        if (user.getRole() != Role.ADMIN) return false;
        if (user.isMsmeUser()) return false;
        if (!user.isEnabled()) return false;
        String password = user.getPassword();
        return password != null && !password.isBlank();
    }

    /**
     * Resolves a Udyam (MSME) number to its owning user via the verified
     * MSME_CERTIFICATE document. Returns {@code null} if the number is not
     * registered or does not belong to an MSME user.
     */
    private User resolveMsmeUser(String udyamNumber) {        return documentRepository
                .findByDocumentNumberAndDocumentType(udyamNumber, DocumentType.MSME_CERTIFICATE)
                .map(doc -> {
                    Shop shop = doc.getShop();
                    User owner = shop == null ? null : shop.getOwner();
                    return (owner != null && owner.isMsmeUser()) ? owner : null;
                })
                .orElse(null);
    }

    private void refreshLastActive(User user) {
        user.setLastActiveAt(LocalDateTime.now());
        userRepository.save(user);
    }

    private static String normalizeEmail(String raw) {
        return raw == null ? null : raw.trim().toLowerCase();
    }
}
