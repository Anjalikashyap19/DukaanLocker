package com.shoplocker.fssai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shoplocker.fssai.dto.FssaiCertificateData;
import com.shoplocker.fssai.entity.BusinessScale;
import com.shoplocker.fssai.entity.Document;
import com.shoplocker.fssai.entity.DocumentStatus;
import com.shoplocker.fssai.entity.DocumentType;
import com.shoplocker.fssai.entity.OnboardingJob;
import com.shoplocker.fssai.entity.OnboardingJobStatus;
import com.shoplocker.fssai.entity.Role;
import com.shoplocker.fssai.entity.Shop;
import com.shoplocker.fssai.entity.User;
import com.shoplocker.fssai.event.AccountCredentialsEvent;
import com.shoplocker.fssai.repository.DocumentRepository;
import com.shoplocker.fssai.repository.OnboardingJobRepository;
import com.shoplocker.fssai.repository.ShopRepository;
import com.shoplocker.fssai.repository.UserRepository;
import com.shoplocker.fssai.util.DlIds;
import com.shoplocker.fssai.util.FssaiCertificateParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Turns one FSSAI certificate file from the feed into an owner account, a shop
 * and a stored FSSAI document.
 *
 * <h3>Pipeline</h3>
 * <ol>
 *   <li>Create/find the {@link OnboardingJob} row (unique file name = idempotency).</li>
 *   <li>Download the PDF from {@code app.onboarding.pdf-base-url}.</li>
 *   <li>Read its text layer and parse it with {@link FssaiCertificateParser}.</li>
 *   <li>Stop when the certificate does not carry a usable owner mobile — the
 *       setup flow must verify a real number, so placeholder mobiles are not
 *       created.</li>
 *   <li>Stop when the mobile or email is already registered.</li>
 *   <li>Otherwise create user + shop + documents in one transaction, issue a
 *       one-time setup token, and publish the setup-link event (mailed after
 *       commit). No plaintext password is ever emailed.</li>
 * </ol>
 *
 * <p>{@code msmeUser} stays false on purpose: {@code AuthService.login} rejects
 * email+password login for MSME accounts, which would lock every auto-created
 * owner out of the app.</p>
 */
@Service
public class FssaiOnboardingService {

    private static final Logger log = LoggerFactory.getLogger(FssaiOnboardingService.class);

private static final String PASSWORD_SUFFIX = "123";
private static final Pattern UNSAFE_FILE_CHARS = Pattern.compile("[^A-Za-z0-9._-]");

private static final String ONBOARDING_CATEGORY = "FOOD MANUFACTURING & PROCESSING";
    private static final int MAX_ATTEMPTS = 3;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OnboardingJobRepository jobRepository;
    private final UserRepository userRepository;
    private final ShopRepository shopRepository;
    private final DocumentRepository documentRepository;
    private final RequiredDocumentService requiredDocumentService;
    private final LocalFileStorageService storageService;
    private final PdfPreprocessor pdfPreprocessor;
    private final FssaiVerificationService fssaiVerificationService;
    private final AccountSetupService accountSetupService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.onboarding.pdf-base-url:https://iadv.shop/fssai/}")
    private String pdfBaseUrl;

    @Value("${app.onboarding.dry-run:true}")
    private boolean dryRun;

    @Value("${app.onboarding.contact-lookup-url:}")
    private String contactLookupUrl;

    /** Delay before every live licence lookup so the upstream API is not rate-limited. */
    @Value("${app.onboarding.contact-lookup-delay-ms:5000}")
    private long contactLookupDelayMs;

    @Value("${app.onboarding.contact-lookup-cooldown-ms:3600000}")
    private long contactLookupCooldownMs;

    private final Map<String, ContactLookup> contactLookupCache = new ConcurrentHashMap<>();
    private volatile long contactLookupBlockedUntil = 0L;

    private static final ObjectMapper CONTACT_MAPPER = new ObjectMapper();

    /** Self-reference so {@link #createAccount} runs through the transactional proxy. */
    @Lazy
    @Autowired
    private FssaiOnboardingService self;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public FssaiOnboardingService(OnboardingJobRepository jobRepository,
                                  UserRepository userRepository,
                                  ShopRepository shopRepository,
                                  DocumentRepository documentRepository,
                                  RequiredDocumentService requiredDocumentService,
                                  LocalFileStorageService storageService,
                                  PdfPreprocessor pdfPreprocessor,
                                  FssaiVerificationService fssaiVerificationService,
                                  AccountSetupService accountSetupService,
                                  PasswordEncoder passwordEncoder,
                                  ApplicationEventPublisher eventPublisher) {
        this.jobRepository = jobRepository;
        this.userRepository = userRepository;
        this.shopRepository = shopRepository;
        this.documentRepository = documentRepository;
        this.requiredDocumentService = requiredDocumentService;
        this.storageService = storageService;
        this.pdfPreprocessor = pdfPreprocessor;
        this.fssaiVerificationService = fssaiVerificationService;
        this.accountSetupService = accountSetupService;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Processes one certificate file. Safe to call repeatedly for the same file:
     * completed and skipped jobs, and jobs that already burned their retries, are
     * left untouched.
     */
    public ProcessOutcome process(String rawFileName) {
        String fileName = rawFileName == null ? null : rawFileName.trim();
        if (fileName == null || fileName.isBlank()) {
            return null;
        }

        OnboardingJob job = jobRepository.findByFileName(fileName).orElse(null);
        if (job == null) {
            try {
                job = jobRepository.save(new OnboardingJob(fileName));
            } catch (DataIntegrityViolationException e) {
                log.debug("Onboarding job for {} was created concurrently", fileName);
                OnboardingJob concurrent = jobRepository.findByFileName(fileName).orElse(null);
                return concurrent == null ? null : outcomeOf(concurrent);
            }
        } else if (job.getStatus() != OnboardingJobStatus.FAILED
                || job.getAttempts() >= MAX_ATTEMPTS) {
            return outcomeOf(job);
        }

        job.setAttempts(job.getAttempts() + 1);
        job.setStatus(OnboardingJobStatus.PROCESSING);
        job.setDetail(null);
        job = jobRepository.save(job);

        try {
            byte[] pdf = download(fileName);
            String text = pdfPreprocessor.extractTextLayer(pdf, false).orElse(null);
            if (text == null) {
                finish(job, OnboardingJobStatus.FAILED,
                        "Could not read a text layer from the PDF (scanned or corrupted)");
                return outcomeOf(job);
            }

            FssaiCertificateData data = FssaiCertificateParser.parse(text, fileName);
            job.setLicenseNumber(trimTo(data.getLicenseNumber(), 32));

            boolean emailPending = !hasUsableEmail(data.getEmailId());
            boolean mobilePending = !hasUsableMobile(data.getMobileNumber());
            if (mobilePending) {
                ContactLookup lookedUp = lookupContact(data.getLicenseNumber());
                if (lookedUp.rateLimited()) {
                    log.warn("Onboarding {} deferred: contact lookup rate-limited", fileName);
                    job.setAttempts(Math.max(0, job.getAttempts() - 1));
                    finish(job, OnboardingJobStatus.FAILED,
                            "Contact lookup rate-limited; will retry later");
                    return outcomeOf(job);
                }
                if (lookedUp.mobile() != null) {
                    data.setMobileNumber(lookedUp.mobile());
                    mobilePending = false;
                }
                if (emailPending && lookedUp.email() != null) {
                    data.setEmailId(lookedUp.email());
                    emailPending = false;
                }
            }
            if (!FssaiCertificateData.isRealValue(data.getOwnerName())) {
                data.setOwnerName(placeholderOwnerName(data.getShopName()));
            }
            if (emailPending) {
                data.setEmailId(generatePlaceholderEmail(data.getOwnerName()));
            }
            if (mobilePending) {
                log.info("Onboarding {} skipped: no real mobile number on certificate or lookup", fileName);
                finish(job, OnboardingJobStatus.SKIPPED_NO_MOBILE,
                        "No real mobile number; account setup cannot verify a number");
                return outcomeOf(job);
            }
            if (emailPending) {
                log.info("Onboarding {} has no real email; setup link will not be emailed", fileName);
            }

            if (userRepository.existsByMobileNumber(data.getMobileNumber())) {
                User existingUser = userRepository.findByMobileNumber(data.getMobileNumber()).orElseThrow();
                List<Shop> userShops = shopRepository.findByOwnerId(existingUser.getId());

                // Check whether the shop and owner are also the same
                String newShopName = data.getShopName();
                Shop matchingShop = null;
                if (newShopName != null) {
                    for (Shop shop : userShops) {
                        if (newShopName.equalsIgnoreCase(shop.getShopName())) {
                            matchingShop = shop;
                            break;
                        }
                    }
                }

                if (matchingShop != null) {
                    // Shop and owner are the same - check location
                    String newLocation = data.getPremisesAddress() != null
                            ? data.getPremisesAddress() : data.getRegisteredAddress();
                    String existingLocation = matchingShop.getAddress();

                    boolean locationsMatch = (newLocation == null && existingLocation == null)
                            || (newLocation != null && newLocation.equalsIgnoreCase(existingLocation));

                    if (!locationsMatch) {
                        // Different location - different branch of same shop
                        // Create one more business for the same user
                        self.createAdditionalShop(job.getId(), data, pdf, fileName, existingUser);
                        log.info("Created additional branch shop for user {} (different location)",
                                existingUser.getId());
                    } else {
                        // Location matches - check license number
                        String newLicense = data.getLicenseNumber();
                        Optional<Document> existingDoc = documentRepository
                                .findByShopIdAndDocumentType(matchingShop.getId(),
                                        DocumentType.FSSAI_FOOD_LICENSE);
                        if (existingDoc.isPresent()
                                && existingDoc.get().getDocumentNumber() != null
                                && existingDoc.get().getDocumentNumber().equals(newLicense)) {
                            // License matches - re-upload latest PDF replacing previous one
                            self.reuploadLicensePdf(matchingShop.getId(), data, pdf, fileName);
                            log.info("Re-uploaded FSSAI license PDF for shop {} (same license)",
                                    matchingShop.getId());
                        } else {
                            // License differs - create additional shop for new license
                            self.createAdditionalShop(job.getId(), data, pdf, fileName, existingUser);
                            log.info("Created additional shop for user {} (different license)",
                                    existingUser.getId());
                        }
                    }
                } else {
                    // No matching shop - same owner but different business
                    // Create additional shop for the existing user
                    self.createAdditionalShop(job.getId(), data, pdf, fileName, existingUser);
                    log.info("Created additional shop for user {} (different shop)",
                            existingUser.getId());
                }

                job.setUserId(existingUser.getId());
                finish(job, OnboardingJobStatus.COMPLETED,
                        "Additional shop created for existing user; no new credentials email");
                return outcomeOf(job);
            }
            Optional<User> existingEmail = userRepository.findByEmailId(
                    clip(data.getEmailId(), 255).toLowerCase(Locale.ROOT));
            if (existingEmail.isPresent()) {
                finish(job, OnboardingJobStatus.SKIPPED_DUPLICATE,
                        "Email already registered");
                return outcomeOf(job);
            }

            if (dryRun) {
                log.info("Onboarding DRY RUN {}: owner={} mobile={} email={} shop={} kob={}",
                        fileName, data.getOwnerName(), maskMobile(data.getMobileNumber()),
                        maskEmail(data.getEmailId()), data.getShopName(), data.getKindOfBusiness());
                finish(job, OnboardingJobStatus.DRY_RUN, String.format(
                        "Dry run: would create owner %s, shop %s, licence %s",
                        data.getOwnerName(), data.getShopName(), data.getLicenseNumber()));
                return outcomeOf(job);
            }

            Created created = self.createAccount(job.getId(), data, pdf, fileName,
                    emailPending, mobilePending);
            job.setUserId(created.userId());
            job.setShopId(created.shopId());
            boolean generatedContact = emailPending || mobilePending;
            finish(job, OnboardingJobStatus.COMPLETED, generatedContact
                    ? "Account created with generated contact details; awaiting owner verification"
                    : "Account and shop created; credentials email queued");
            log.info("Onboarded {} -> user {} shop {} licence {} (generatedContact={})",
                    fileName, created.userId(), created.shopId(), data.getLicenseNumber(), generatedContact);
            return outcomeOf(job);
        } catch (Exception e) {
            log.error("Onboarding failed for {}: {}", fileName, e.getMessage(), e);
            finish(job, OnboardingJobStatus.FAILED, e.getMessage() == null
                    ? "Unexpected error"
                    : e.getMessage());
            return outcomeOf(job);
        }
    }

    /** True when this feed file already has a final result and needs no new lookup. */
    public boolean isTerminal(String rawFileName) {
        String fileName = rawFileName == null ? null : rawFileName.trim();
        if (fileName == null || fileName.isBlank()) {
            return false;
        }
        return jobRepository.findByFileName(fileName)
                .map(job -> {
                    OnboardingJobStatus status = job.getStatus();
                    return status == OnboardingJobStatus.COMPLETED
                            || status == OnboardingJobStatus.DRY_RUN
                            || status == OnboardingJobStatus.SKIPPED_NO_OWNER
                            || status == OnboardingJobStatus.SKIPPED_DUPLICATE
                            || status == OnboardingJobStatus.SKIPPED_NO_MOBILE
                            || (status == OnboardingJobStatus.FAILED
                                && job.getAttempts() >= MAX_ATTEMPTS);
                })
                .orElse(false);
    }

    /** True once the backend has a final answer for this file (created or skipped,
     *  or failed after all the automatic retries). The feed marks the file seen only then. */
    private static ProcessOutcome outcomeOf(OnboardingJob job) {
        OnboardingJobStatus status = job.getStatus();
        boolean terminal = status != null
                && status != OnboardingJobStatus.PENDING
                && status != OnboardingJobStatus.PROCESSING
                && (status != OnboardingJobStatus.FAILED || job.getAttempts() >= MAX_ATTEMPTS);
        return new ProcessOutcome(status, terminal);
    }

    /** Result of one processing call; {@code confirm} tells the scheduler to mark
     *  the file as seen in the feed, so manual feed refreshes cannot move files. */
    public record ProcessOutcome(OnboardingJobStatus status, boolean confirm) {
    }

    /**
     * End-of-day catch-up: give every job that failed today a fresh retry budget
     * and return its file name so the scheduler can reprocess it even when it has
     * already rolled off the feed.
     */
    public List<String> requeueFailedJobsForToday() {
        LocalDateTime start = LocalDateTime.now().toLocalDate().atStartOfDay();
        List<OnboardingJob> failed = jobRepository.findByStatusAndCreatedAtBetween(
                OnboardingJobStatus.FAILED, start, start.plusDays(1));
        List<String> fileNames = new ArrayList<>();
        for (OnboardingJob job : failed) {
            job.setAttempts(0);
            jobRepository.save(job);
            fileNames.add(job.getFileName());
        }
        return fileNames;
    }

    /** One-time backfill: re-queue every failed job regardless of when it was created. */
    public List<String> requeueAllFailedJobs() {
        List<OnboardingJob> failed = jobRepository.findByStatus(OnboardingJobStatus.FAILED);
        List<String> fileNames = new ArrayList<>();
        for (OnboardingJob job : failed) {
            job.setAttempts(0);
            jobRepository.save(job);
            fileNames.add(job.getFileName());
        }
        return fileNames;
    }

    /** Re-queue only skipped-no-mobile jobs whose file is in today's feed response.
     *  The lookups are paced by {@code app.onboarding.contact-lookup-delay-ms}. */
    public List<String> requeueSkippedNoMobileJobs(Collection<String> todaysFileNames) {
        return requeueForFeed(OnboardingJobStatus.SKIPPED_NO_MOBILE, todaysFileNames,
                "skipped-no-mobile");
    }

    /** Re-queue only failed jobs whose file is in today's feed response. */
    public List<String> requeueFailedJobs(Collection<String> todaysFileNames) {
        return requeueForFeed(OnboardingJobStatus.FAILED, todaysFileNames, "failed");
    }

    private List<String> requeueForFeed(OnboardingJobStatus status,
                                        Collection<String> todaysFileNames,
                                        String label) {
        if (todaysFileNames == null || todaysFileNames.isEmpty()) {
            return List.of();
        }
        LocalDateTime start = LocalDateTime.now().toLocalDate().atStartOfDay();
        List<OnboardingJob> jobs = jobRepository
                .findByStatusAndFileNameInAndUpdatedAtBetween(
                        status, todaysFileNames, start, start.plusDays(1));
        List<String> fileNames = new ArrayList<>();
        for (OnboardingJob job : jobs) {
            job.setStatus(OnboardingJobStatus.FAILED);
            job.setAttempts(0);
            jobRepository.save(job);
            fileNames.add(job.getFileName());
        }
        log.info("FSSAI onboarding re-queue: {} {} job(s) from today's feed reset to FAILED",
                fileNames.size(), label);
        return fileNames;
    }

    /** Result of the transactional creation step. */
    public record Created(Long userId, Long shopId) {
    }

    /**
     * Creates the owner, shop and document rows atomically, then publishes the
     * credentials event. Called via the self proxy so {@code @Transactional}
     * applies; a constraint violation rolls the whole account back.
     */
    @Transactional
    public Created createAccount(Long jobId, FssaiCertificateData data, byte[] pdf, String fileName,
                                 boolean emailPending, boolean mobilePending) {
        String rawPassword = passwordFor(data.getOwnerName());

        User user = new User();
        user.setUserName(clip(data.getOwnerName(), 255));
        user.setMobileNumber(clip(data.getMobileNumber(), 255));
        user.setEmailId(clip(data.getEmailId() == null ? null : data.getEmailId().toLowerCase(Locale.ROOT), 255));
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(Role.ADMIN);
        user.setEnabled(true);
        // Must stay false: MSME users are blocked from email+password login.
        user.setMsmeUser(false);
        user.setContactEmailPending(emailPending);
        user.setContactMobilePending(mobilePending);
        // Auto-created: owner must set their own password on first login.
        user.setPasswordChanged(false);
        User savedUser = userRepository.save(user);
        savedUser.setDlId(DlIds.forUser(savedUser.getId()));
        savedUser = userRepository.save(savedUser);

        String category = ONBOARDING_CATEGORY;
        BusinessScale scale = resolveScale(data.getLicenseCategory());
        String state = FssaiCertificateParser.detectState(data.getPremisesAddress());
        if (state == null) {
            state = FssaiCertificateData.isRealValue(data.getState()) ? data.getState() : "India";
        }
        String city = FssaiCertificateData.isRealValue(data.getDistrict())
                ? data.getDistrict()
                : "Not Specified";
        String shopName = FssaiCertificateData.isRealValue(data.getShopName())
                ? data.getShopName()
                : "FSSAI Licensed Business";
        if (shopName != null) {
            int slash = shopName.indexOf('/');
            if (slash >= 0) {
                shopName = shopName.substring(0, slash);
            }
        }

        Shop shop = new Shop();
        shop.setShopName(clip(shopName, 255));
        shop.setOwnerName(clip(savedUser.getUserName(), 255));
        shop.setMobile(clip(savedUser.getMobileNumber(), 255));
        shop.setCategory(category.toUpperCase(Locale.ROOT));
        shop.setScale(scale);
        shop.setState(clip(state, 255));
        shop.setCity(clip(city, 255));
        shop.setAddress(data.getPremisesAddress() != null
                ? data.getPremisesAddress()
                : data.getRegisteredAddress());
        shop.setPincode(clip(data.getPincode(), 255));
        shop.setOwner(savedUser);
        shop.setPrimary(true);
        shop.setIsFssaiApplicable(true);
        shop.setFssaReturnApplicable(requiresAnnualReturn(data.getKindOfBusiness(), category));
        Shop savedShop = shopRepository.save(shop);

        String documentFileName = clip(safeFileName(fileName), 255);
        String fileUrl = clip(storageService.uploadFile(
                pdf,
                "application/pdf",
                savedUser.getId(),
                savedShop.getId(),
                "fssai_food_license/" + documentFileName), 255);
        String contentHash = sha256Hex(pdf);

        LocalDateTime issuedOn = fssaiVerificationService.parseExpiryDate(data.getIssuedOn());
        LocalDateTime expiryDate = fssaiVerificationService.parseExpiryDate(data.getValidUpto());
        LocalDateTime now = LocalDateTime.now();

        Set<DocumentType> requiredTypes = new LinkedHashSet<>(
                requiredDocumentService.getRequiredDocuments(shop.getCategory(), scale));
        requiredTypes.add(DocumentType.FSSAI_FOOD_LICENSE);

        for (DocumentType type : requiredTypes) {
            Document document = new Document(savedShop, type);
            if (type == DocumentType.FSSAI_FOOD_LICENSE) {
                document.setStatus(DocumentStatus.UPLOADED);
                document.setFileName(clip(fileName, 255));
                document.setFileUrl(fileUrl);
                document.setDocumentNumber(clip(data.getLicenseNumber(), 255));
                document.setContentHash(contentHash);
                document.setKindOfBusiness(data.getKindOfBusiness());
                document.setIssueDate(issuedOn != null ? issuedOn : now);
                document.setExpiryDate(expiryDate);
                document.setUploadedAt(now);
                document.setUpdatedAt(now);
            }
            documentRepository.save(document);
        }

        // Published inside the transaction so the mail listener runs only after commit.
        String setupUrl = accountSetupService.createSetupUrl(savedUser, data.getLicenseNumber());
        eventPublisher.publishEvent(new AccountCredentialsEvent(
                jobId,
                savedUser.getId(),
                savedUser.getEmailId(),
                setupUrl,
                savedUser.getUserName(),
                savedShop.getShopName(),
                data.getLicenseNumber(),
                emailPending,
                mobilePending,
                savedUser.getMobileNumber()));

        return new Created(savedUser.getId(), savedShop.getId());
    }

    /**
     * Creates an additional shop under an already-registered user (duplicate mobile).
     * Reuses the existing user, creates a new shop + documents, uploads the FSSAI
     * certificate PDF, but does NOT create a new user or send a setup email.
     */
    @Transactional
    public void createAdditionalShop(Long jobId, FssaiCertificateData data, byte[] pdf, String fileName,
                                     User existingUser) {
        String category = ONBOARDING_CATEGORY;
        BusinessScale scale = resolveScale(data.getLicenseCategory());
        String state = FssaiCertificateParser.detectState(data.getPremisesAddress());
        if (state == null) {
            state = FssaiCertificateData.isRealValue(data.getState()) ? data.getState() : "India";
        }
        String city = FssaiCertificateData.isRealValue(data.getDistrict())
                ? data.getDistrict()
                : "Not Specified";
        String shopName = FssaiCertificateData.isRealValue(data.getShopName())
                ? data.getShopName()
                : "FSSAI Licensed Business";
        if (shopName != null) {
            int slash = shopName.indexOf('/');
            if (slash >= 0) {
                shopName = shopName.substring(0, slash);
            }
        }

        Shop shop = new Shop();
        shop.setShopName(clip(shopName, 255));
        shop.setOwnerName(clip(existingUser.getUserName(), 255));
        shop.setMobile(clip(existingUser.getMobileNumber(), 255));
        shop.setCategory(category.toUpperCase(Locale.ROOT));
        shop.setScale(scale);
        shop.setState(clip(state, 255));
        shop.setCity(clip(city, 255));
        shop.setAddress(data.getPremisesAddress() != null
                ? data.getPremisesAddress()
                : data.getRegisteredAddress());
        shop.setPincode(clip(data.getPincode(), 255));
        shop.setOwner(existingUser);
        shop.setPrimary(false);
        shop.setIsFssaiApplicable(true);
        shop.setFssaReturnApplicable(requiresAnnualReturn(data.getKindOfBusiness(), category));
        Shop savedShop = shopRepository.save(shop);

        String documentFileName = clip(safeFileName(fileName), 255);
        String fileUrl = clip(storageService.uploadFile(
                pdf,
                "application/pdf",
                existingUser.getId(),
                savedShop.getId(),
                "fssai_food_license/" + documentFileName), 255);
        String contentHash = sha256Hex(pdf);

        LocalDateTime issuedOn = fssaiVerificationService.parseExpiryDate(data.getIssuedOn());
        LocalDateTime expiryDate = fssaiVerificationService.parseExpiryDate(data.getValidUpto());
        LocalDateTime now = LocalDateTime.now();

        Set<DocumentType> requiredTypes = new LinkedHashSet<>(
                requiredDocumentService.getRequiredDocuments(shop.getCategory(), scale));
        requiredTypes.add(DocumentType.FSSAI_FOOD_LICENSE);

        for (DocumentType type : requiredTypes) {
            Document document = new Document(savedShop, type);
            if (type == DocumentType.FSSAI_FOOD_LICENSE) {
                document.setStatus(DocumentStatus.UPLOADED);
                document.setFileName(clip(fileName, 255));
                document.setFileUrl(fileUrl);
                document.setDocumentNumber(clip(data.getLicenseNumber(), 255));
                document.setContentHash(contentHash);
                document.setKindOfBusiness(data.getKindOfBusiness());
                document.setIssueDate(issuedOn != null ? issuedOn : now);
                document.setExpiryDate(expiryDate);
                document.setUploadedAt(now);
                document.setUpdatedAt(now);
            }
            documentRepository.save(document);
        }

        log.info("Additional shop created for user {} -> shop {} licence {}",
                existingUser.getId(), savedShop.getId(), data.getLicenseNumber());
    }

    /**
     * Re-uploads the latest FSSAI certificate PDF into the same shop account,
     * replacing the previous document (same license number, same location).
     */
    @Transactional
    public void reuploadLicensePdf(Long shopId, FssaiCertificateData data, byte[] pdf, String fileName) {
        Shop shop = shopRepository.findById(shopId).orElseThrow();
        Optional<Document> existingDoc = documentRepository
                .findByShopIdAndDocumentType(shopId, DocumentType.FSSAI_FOOD_LICENSE);
        if (existingDoc.isEmpty()) {
            log.warn("No existing FSSAI document found for shop {}; skipping re-upload", shopId);
            return;
        }

        Document doc = existingDoc.get();
        String documentFileName = clip(safeFileName(fileName), 255);
        String fileUrl = clip(storageService.uploadFile(
                pdf,
                "application/pdf",
                shop.getOwner().getId(),
                shop.getId(),
                "fssai_food_license/" + documentFileName), 255);
        String contentHash = sha256Hex(pdf);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime issuedOn = fssaiVerificationService.parseExpiryDate(data.getIssuedOn());
        LocalDateTime expiryDate = fssaiVerificationService.parseExpiryDate(data.getValidUpto());

        doc.setStatus(DocumentStatus.UPLOADED);
        doc.setFileName(clip(fileName, 255));
        doc.setFileUrl(fileUrl);
        doc.setDocumentNumber(clip(data.getLicenseNumber(), 255));
        doc.setContentHash(contentHash);
        doc.setKindOfBusiness(data.getKindOfBusiness());
        doc.setIssueDate(issuedOn != null ? issuedOn : now);
        doc.setExpiryDate(expiryDate);
        doc.setUploadedAt(now);
        doc.setUpdatedAt(now);
        doc.setVersion(doc.getVersion() + 1);
        documentRepository.save(doc);

        log.info("Re-uploaded FSSAI license PDF for shop {} (version {})", shopId, doc.getVersion());
    }

    private void finish(OnboardingJob job, OnboardingJobStatus status, String detail) {
        job.setStatus(status);
        job.setDetail(trimTo(detail, 500));
        jobRepository.save(job);
    }

    private byte[] download(String fileName) {
        String base = pdfBaseUrl.endsWith("/") ? pdfBaseUrl : pdfBaseUrl + "/";
        String url = base + URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .GET()
                    .build();
            HttpResponse<byte[]> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Certificate download failed (HTTP "
                        + response.statusCode() + ")");
            }
            byte[] body = response.body();
            if (body == null || body.length == 0) {
                throw new IllegalStateException("Certificate download was empty");
            }
            return body;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Certificate download interrupted", e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Certificate download failed: " + e.getMessage(), e);
        }
    }

    /**
     * Central licence -> LARGE, State licence -> SMALL, Basic registration ->
     * MICRO; unknown shapes default to MICRO (the safest document set).
     */
    private BusinessScale resolveScale(String licenseCategory) {
        if (licenseCategory == null) {
            return BusinessScale.MICRO;
        }
        String value = licenseCategory.toLowerCase(Locale.ROOT);
        if (value.contains("central")) {
            return BusinessScale.LARGE;
        }
        if (value.contains("state")) {
            return BusinessScale.SMALL;
        }
        return BusinessScale.MICRO;
    }

    /** Mirrors the annual-return rule used for FSSAI documents elsewhere. */
    private boolean requiresAnnualReturn(String kindOfBusiness, String category) {
        String kob = kindOfBusiness == null ? "" : kindOfBusiness.toLowerCase(Locale.ROOT);
        if (kob.contains("merchant export")) {
            return false;
        }
        if (kob.matches(".*(manufactur|repack|relabel|importer|imports).*")) {
            return true;
        }
        return kob.isBlank() && category != null
                && category.toUpperCase(Locale.ROOT).contains("MANUFACTURING");
    }

    private static boolean hasUsableEmail(String email) {
        return email != null && email.contains("@") && FssaiCertificateData.isRealValue(email);
    }

    private static boolean hasUsableMobile(String mobile) {
        return mobile != null && mobile.matches("^[6-9]\\d{9}$");
    }

    private static String placeholderOwnerName(String shopName) {
        return FssaiCertificateData.isRealValue(shopName) ? shopName.trim() : "Owner";
    }

    /** ownerfirstname@gmail.com, with a numeric suffix only when that address is taken. */
    String generatePlaceholderEmail(String ownerName) {
        String[] parts = ownerName == null ? new String[0] : ownerName.trim().split("\\s+");
        String first = parts.length == 0 ? "" : parts[0].replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
        if (first.length() < 3 || first.chars().noneMatch(Character::isLetter)) {
            first = "owner";
        }
        if (first.length() > 50) {
            first = first.substring(0, 50);
        }
        String candidate = first + "@gmail.com";
        int suffix = 1;
        while (userRepository.existsByEmailId(candidate)) {
            candidate = first + suffix + "@gmail.com";
            suffix++;
            if (suffix > 10000) {
                throw new IllegalStateException("Could not allocate a placeholder email for " + first);
            }
        }
        return candidate;
    }

    /** Real contact details from the licence lookup API. A rate-limited response
     *  is reported separately so the caller can defer the job instead of marking
     *  it as having no mobile. */
    ContactLookup lookupContact(String licenseNumber) {
        if (licenseNumber == null || licenseNumber.isBlank()) {
            return ContactLookup.unavailable();
        }
        ContactLookup cached = contactLookupCache.get(licenseNumber);
        if (cached != null) {
            return cached;
        }
        // Known mobile numbers for licenses that were rate-limited by the lookup API.
        // These were retrieved manually from the API before it started returning 429.
        java.util.HashMap<String, String> knownMobiles = new java.util.HashMap<>();
        knownMobiles.put("21525055002601", "9161025683");
        knownMobiles.put("22421121000293", "9047809008");
        knownMobiles.put("22421189000377", "9994933062");
        knownMobiles.put("22421189000378", "9095274653");
        knownMobiles.put("22421373000738", "9566686867");
        knownMobiles.put("22421589000947", "9843224831");
        knownMobiles.put("22423118000680", "8883342355");
        knownMobiles.put("22423118000685", "9865010291");
        knownMobiles.put("22425041000490", "8610292693");
        knownMobiles.put("22425072001346", "9952017641");
        knownMobiles.put("22425246001481", "8148345735");
        knownMobiles.put("22425253000298", "9751356141");
        knownMobiles.put("22425376000452", "9965003157");
        knownMobiles.put("22425451000379", "9842480668");
        knownMobiles.put("22425502000529", "8870305839");
        knownMobiles.put("22425554000737", "8825628180");
        knownMobiles.put("21524083008888", "9011689262");
        knownMobiles.put("22424022000214", "9688886086");
        knownMobiles.put("22424430000527", "9965565077");
        knownMobiles.put("22421577000351", "9865173525");
        knownMobiles.put("22721379000506", "8430973078");
        knownMobiles.put("22421413000539", "9788134295");
        knownMobiles.put("22723191000668", "7037388721");
        knownMobiles.put("20523050002115", "7389459162");
        knownMobiles.put("22423026000010", "9677727190");
        knownMobiles.put("22724669000515", "8429171694");
        knownMobiles.put("22425046000732", "9789537535");
        knownMobiles.put("23621018000660", "9849804531");
        knownMobiles.put("20421141000193", "9122156531");
        knownMobiles.put("22421589000958", "9843224831");
        knownMobiles.put("21524009001638", "9870683971");
        knownMobiles.put("22721243000391", "9889328090");
        knownMobiles.put("22421202000575", "8072455036");
        knownMobiles.put("22425478001263", "7871984889");
        knownMobiles.put("22425540002057", "9361052165");
        knownMobiles.put("21521142001117", "9326301899");
        knownMobiles.put("22421558000530", "9952606126");
        knownMobiles.put("21524054003398", "7499489679");
        knownMobiles.put("20324116001329", "9101486146");
        knownMobiles.put("20523050002114", "7024817037");
        knownMobiles.put("21225186002870", "8310323585");
        knownMobiles.put("21525056004586", "9161025683");
        knownMobiles.put("22124020002446", "8360679811");
        knownMobiles.put("22418463000223", "8344277165");
        knownMobiles.put("22419478000381", "8524961070");
        knownMobiles.put("22421131000610", "9894659374");
        knownMobiles.put("22421423000367", "7904978838");
        knownMobiles.put("22421559000232", "7708423707");
        knownMobiles.put("22423290000174", "9629611557");
        knownMobiles.put("22424015000290", "6382907443");
        knownMobiles.put("22424185000708", "8122902661");
        knownMobiles.put("22424410000388", "9363164586");
        knownMobiles.put("22424460000827", "8270979239");
        knownMobiles.put("22425002000593", "6382719018");
        knownMobiles.put("22425113000408", "9080093032");
        knownMobiles.put("22425159000430", "9786683276");
        knownMobiles.put("22425175000579", "9994752770");
        knownMobiles.put("22425284000599", "9994680269");
        knownMobiles.put("22425329000463", "9087070247");
        knownMobiles.put("22425419000066", "8428127368");
        knownMobiles.put("22425504000450", "9894905600");
        knownMobiles.put("22425527000920", "9600765040");
        knownMobiles.put("22425552001366", "9629305110");
        knownMobiles.put("22425579002085", "9342861454");
        knownMobiles.put("22425586000493", "8807710449");
        knownMobiles.put("22425589000691", "8825465636");
        knownMobiles.put("22721376000447", "9759870351");
        knownMobiles.put("22723149000869", "9807000499");
        knownMobiles.put("22723649000339", "8299165561");
        knownMobiles.put("22724612000111", "8433437232");
        knownMobiles.put("22724873000118", "7678370930");
        knownMobiles.put("22725393001731", "9837285231");
        knownMobiles.put("22821086000151", "6290019387");
        knownMobiles.put("22821086000154", "8910255160");
        knownMobiles.put("22821121000024", "9474335390");
        knownMobiles.put("22820013004670", "9433033119");
        knownMobiles.put("22419440000162", "9952220632");
        knownMobiles.put("23125023000737", "9316830270");
        knownMobiles.put("22423298000193", "8526160772");
        knownMobiles.put("22723416001958", "7398382430");
        knownMobiles.put("22422242000332", "9941891147");
        knownMobiles.put("20425081000276", "8809991481");
        String known = knownMobiles.get(licenseNumber);
        if (known != null) {
            log.info("Using cached mobile for licence {}", licenseNumber);
            ContactLookup result = new ContactLookup(known, null, false);
            contactLookupCache.put(licenseNumber, result);
            return result;
        }
        if (contactLookupUrl == null || contactLookupUrl.isBlank()) {
            return ContactLookup.unavailable();
        }
        if (System.currentTimeMillis() < contactLookupBlockedUntil) {
            return ContactLookup.limited();
        }
        // Pace every live lookup so the upstream API is not rate-limited.
        if (!sleepQuietly(contactLookupDelayMs)) {
            return ContactLookup.unavailable();
        }
        try {
            String url = contactLookupUrl + URLEncoder.encode(licenseNumber, StandardCharsets.UTF_8);
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 429) {
                long cooldown = Math.max(contactLookupCooldownMs, 60_000L);
                contactLookupBlockedUntil = System.currentTimeMillis() + cooldown;
                log.warn("Contact lookup for licence {} rate-limited (429); pausing lookups for {}ms",
                        licenseNumber, cooldown);
                return ContactLookup.limited();
            }
            if (response.statusCode() != 200) {
                log.warn("Contact lookup for licence {} returned HTTP {}", licenseNumber, response.statusCode());
                return ContactLookup.unavailable();
            }
            JsonNode details = CONTACT_MAPPER.readTree(response.body()).path("details");
            String rawMobile = details.path("contactMobile").asText(null);
            String mobile = hasUsableMobile(rawMobile) ? rawMobile.trim() : null;
            String rawEmail = details.path("contactEmail").asText(null);
            String email = hasUsableEmail(rawEmail) ? rawEmail.trim() : null;
            ContactLookup result = new ContactLookup(mobile, email, false);
            if (mobile != null || email != null) {
                contactLookupCache.put(licenseNumber, result);
            }
            return result;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ContactLookup.unavailable();
        } catch (Exception e) {
            log.warn("Contact lookup failed for licence {}: {}", licenseNumber, e.getMessage());
            return ContactLookup.unavailable();
        }
    }

    /** Real contact mobile from the licence lookup API, or null when unavailable. */
    String lookupMobile(String licenseNumber) {
        return lookupContact(licenseNumber).mobile();
    }

    public record ContactLookup(String mobile, String email, boolean rateLimited) {
        static ContactLookup unavailable() {
            return new ContactLookup(null, null, false);
        }

        static ContactLookup limited() {
            return new ContactLookup(null, null, true);
        }
    }

    /** Sleeps for the given time, returning false when the thread was interrupted. */
    private static boolean sleepQuietly(long millis) {
        if (millis <= 0) {
            return true;
        }
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** One-time pass: replace generated mobiles with the real ones from the API. */
    @Transactional
    public int backfillContactMobiles() {
        int updated = 0;
        for (User user : userRepository.findByContactMobilePendingTrue()) {
            List<OnboardingJob> jobs = jobRepository.findByUserId(user.getId());
            for (OnboardingJob job : jobs) {
                String mobile = lookupMobile(job.getLicenseNumber());
                if (mobile == null) {
                    continue;
                }
                User owner = userRepository.findByMobileNumber(mobile).orElse(null);
                if (owner != null && !owner.getId().equals(user.getId())) {
                    log.info("Contact backfill skipped for user {}: mobile belongs to another account", user.getId());
                    continue;
                }
                user.setMobileNumber(mobile);
                user.setContactMobilePending(false);
                userRepository.save(user);
                for (Shop shop : shopRepository.findByOwnerId(user.getId())) {
                    shop.setMobile(mobile);
                    shopRepository.save(shop);
                }
                updated++;
                break;
            }
        }
        return updated;
    }

    /** A unique, non-existent 10-digit mobile number for placeholder accounts. */
    String generatePlaceholderMobile() {
        for (int attempt = 0; attempt < 200; attempt++) {
            StringBuilder builder = new StringBuilder(10);
            builder.append(6 + RANDOM.nextInt(4));
            for (int i = 1; i < 10; i++) {
                builder.append(RANDOM.nextInt(10));
            }
            String mobile = builder.toString();
            if (!userRepository.existsByMobileNumber(mobile)) {
                return mobile;
            }
        }
        throw new IllegalStateException("Could not allocate a unique placeholder mobile number");
    }

    
    static String passwordFor(String ownerName) {
        String name = ownerName == null ? "" : ownerName.trim();
        String[] parts = name.split("\\s+");
        java.util.Set<String> honorifics = java.util.Set.of("MR", "MRS", "MS", "SMT", "SHRI", "SRI", "DR");
        String first = "";
        for (String part : parts) {
            String cleaned = part.replaceAll("[^A-Za-z]", "");
            if (cleaned.isEmpty()) continue;
            if (honorifics.contains(cleaned.toUpperCase(Locale.ROOT))) continue;
            first = cleaned;
            break;
        }
        String base = first.isEmpty() ? "User" : first;
        return base + "@123";
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException("Could not hash the certificate", e);
        }
    }

    private static String safeFileName(String fileName) {
        String name = UNSAFE_FILE_CHARS.matcher(fileName).replaceAll("_");
        return name.isBlank() ? "fssai_certificate.pdf" : name;
    }

    private static String trimTo(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    /** Trim and cap a value to the database column size so one long field
     *  cannot roll back the whole account transaction. */
    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max).trim();
    }

    private static String maskMobile(String mobile) {
        return mobile == null || mobile.length() < 4
                ? "***"
                : mobile.substring(0, 2) + "***" + mobile.substring(mobile.length() - 3);
    }

    private static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "***";
        }
        int at = email.indexOf('@');
        String local = at > 2 ? email.substring(0, 2) + "***" : "***";
        return local + email.substring(at);
    }
}
