package com.shoplocker.fssai.service;

import com.shoplocker.fssai.dto.*;
import com.shoplocker.fssai.entity.*;
import com.shoplocker.fssai.exception.FailureCode;
import com.shoplocker.fssai.exception.FssaiException;
import com.shoplocker.fssai.repository.DocumentRepository;
import com.shoplocker.fssai.repository.PaymentTransactionRepository;
import com.shoplocker.fssai.repository.RenewalOrderRepository;
import com.shoplocker.fssai.repository.ShopRepository;
import com.shoplocker.fssai.repository.UserRepository;
import com.shoplocker.fssai.scheduler.NotificationCopy;
import com.shoplocker.fssai.util.DlIds;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.Arrays;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shoplocker.fssai.util.FssaReturnEligibility;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Payment service for FSSAI document renewal via the Easebuzz gateway.
 *
 * <p>Pricing (all amounts in INR, GST 18% flat on service charge only):</p>
 * <ul>
 *   <li><b>Basic:</b> gov ₹100/yr + service (1y ₹500, 2y ₹700, 3y ₹900, 4y ₹1,200, 5y ₹1,500)</li>
 *   <li><b>State:</b> gov by KOB (retailer/wholesaler/hotel/restaurant ₹2,000;
 *       manufacturing/dairy ₹3,000; mills ₹5,000) + service ₹1,000/yr</li>
 *   <li><b>Central:</b> gov ₹8,850/yr + service ₹2,000/yr</li>
 * </ul>
 * <p>Total = (govCharge × years) + (serviceCharge × years) + 18% × (serviceCharge × years)
 *   (+ penalty, applied only after expiry — reserved column, default 0).</p>
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private static final BigDecimal GST_RATE = new BigDecimal("0.18");

    /** FSSAI annual return late fee and DukaanLocker filing service charge. */
    private static final int FSSAI_RETURN_FINE_PER_DAY = 100;
    private static final BigDecimal FSSAI_RETURN_SERVICE_CHARGE = new BigDecimal("2000");

    /** Basic-tier service charge by duration (1-5 years). */
    private static final Map<Integer, BigDecimal> BASIC_SERVICE_CHARGE = Map.of(
            1, new BigDecimal("500"),
            2, new BigDecimal("700"),
            3, new BigDecimal("900"),
            4, new BigDecimal("1200"),
            5, new BigDecimal("1500")
    );

    /** State-tier gov charge by kind of business. */
    private static final Map<String, BigDecimal> STATE_GOV_CHARGE_BY_KOB = Map.of(
            "retailer", new BigDecimal("2000"),
            "wholeseller", new BigDecimal("2000"),
            "wholesaler", new BigDecimal("2000"),
            "hotel", new BigDecimal("2000"),
            "restaurant", new BigDecimal("2000"),
            "manufacturing", new BigDecimal("3000"),
            "dairy", new BigDecimal("3000"),
            "mills", new BigDecimal("5000")
    );

    @Value("${app.payment.easbuzz.merchant-key:}")
    private String easbuzzMerchantKey;

    @Value("${app.payment.easbuzz.merchant-salt:}")
    private String easbuzzMerchantSalt;

    @Value("${app.payment.easbuzz.environment:test}")
    private String easbuzzEnvironment;

    @Value("${app.payment.easbuzz.create-url-test:https://testpay.easebuzz.in/payment/initiateLink}")
    private String easbuzzCreateUrlTest;

    @Value("${app.payment.easbuzz.create-url-live:https://pay.easebuzz.in/payment/initiateLink}")
    private String easbuzzCreateUrlLive;

    @Value("${app.fssai.license-url:https://iadv.in/tracker/dist/check-details.php?lic_num=}")
    private String fssaiLicenseApiUrl;

    @Value("${app.fssai.referer:https://iadv.in/}")
    private String fssaiReferer;

    @Value("${app.external-url:http://localhost:8082}")
    private String externalUrl;

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final DocumentRepository documentRepository;
    private final ShopRepository shopRepository;
    private final UserRepository userRepository;
    private final RenewalOrderRepository renewalOrderRepository;
    private final ShopAccessService shopAccessService;
    private final RenewalOrderService renewalOrderService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PaymentService(PaymentTransactionRepository paymentTransactionRepository,
                          DocumentRepository documentRepository,
                          ShopRepository shopRepository,
                          UserRepository userRepository,
                          RenewalOrderRepository renewalOrderRepository,
                          ShopAccessService shopAccessService,
                          RenewalOrderService renewalOrderService,
                          NotificationService notificationService) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.documentRepository = documentRepository;
        this.shopRepository = shopRepository;
        this.userRepository = userRepository;
        this.renewalOrderRepository = renewalOrderRepository;
        this.shopAccessService = shopAccessService;
        this.renewalOrderService = renewalOrderService;
        this.notificationService = notificationService;
    }

    @jakarta.annotation.PostConstruct
    public void init() {
        if (easbuzzMerchantKey == null || easbuzzMerchantKey.isBlank()
                || easbuzzMerchantSalt == null || easbuzzMerchantSalt.isBlank()) {
            log.warn("Easebuzz merchant key/salt not configured. Payments will fail until EASEBUZZ_MERCHANT_KEY and EASEBUZZ_MERCHANT_SALT are set.");
        } else {
            log.info("Easebuzz payment service initialized: environment={}", easbuzzEnvironment);
        }
    }

    /** Calculate the full cost breakdown for a renewal payment.
     *
     * @param daysExpired Days past expiry (0 if not expired). Used to calculate penalty:
     *   0-90 days: 3x gov charge, 90-180 days: 5x gov charge, 180+ days: cannot renew.
     */
    @Transactional(readOnly = true)
    public PaymentBreakdown calculateBreakdown(String documentType, Integer durationYears, String kob,
                                               long daysExpired) {
        if (durationYears == null || durationYears < 1 || durationYears > 5) {
            throw new FssaiException("durationYears must be between 1 and 5", FailureCode.INVALID_REQUEST);
        }

        if (documentType == null || documentType.isBlank()) {
            log.warn("calculateBreakdown called with null/blank documentType");
            throw new FssaiException("documentType is required", FailureCode.INVALID_REQUEST);
        }

        // Handle case where documentType might already be a DocumentType enum name or have different casing
        String normalizedType = documentType.trim().toUpperCase().replace("-", "_");
        DocumentType docType;
        try {
            docType = DocumentType.valueOf(normalizedType);
        } catch (IllegalArgumentException e) {
            log.warn("Invalid document type received: '{}' (normalized: '{}')", documentType, normalizedType);
            throw new FssaiException("Invalid document type: " + documentType + ". Supported: " + Arrays.toString(DocumentType.values()), FailureCode.INVALID_REQUEST);
        }

        BigDecimal govChargePerYear;
        BigDecimal serviceChargePerYear;

        String licenseCategory = docType.name();
        // license tier category: BASIC / STATE / CENTRAL (used for pricing tier selection)
        String category = "";

        if (docType == DocumentType.FSSAI_FOOD_LICENSE) {
            // Determine tier from license category (Basic / State / Central)
            category = licenseCategory != null ? licenseCategory.toUpperCase(Locale.ROOT) : "";
            if (category.contains("CENTRAL")) {
                govChargePerYear = new BigDecimal("8850");
                serviceChargePerYear = new BigDecimal("2000");
            } else if (category.contains("STATE")) {
                govChargePerYear = stateGovCharge(kob);
                serviceChargePerYear = new BigDecimal("1000");
            } else {
                // Basic (default for FSSAI)
                govChargePerYear = new BigDecimal("100");
                serviceChargePerYear = BASIC_SERVICE_CHARGE.get(durationYears);
                if (serviceChargePerYear == null) {
                    throw new FssaiException("Unsupported duration for Basic license: " + durationYears,
                            FailureCode.INVALID_REQUEST);
                }
            }
        } else {
            throw new FssaiException("Renewal payments are only supported for FSSAI Food License",
                    FailureCode.INVALID_REQUEST);
        }

        BigDecimal subtotal = govChargePerYear.multiply(new BigDecimal(durationYears));
        // serviceChargePerYear is already a per-duration total (from BASIC_SERVICE_CHARGE map)
        // or a per-year rate (State/Central tiers). Multiply by duration only for per-year rates.
        BigDecimal serviceCharge;
        if (docType == DocumentType.FSSAI_FOOD_LICENSE && !category.contains("CENTRAL") && !category.contains("STATE")) {
            // Basic tier: map values are already per-duration totals, do NOT multiply again
            serviceCharge = serviceChargePerYear;
        } else {
            // State/Central tiers: per-year rate, multiply by duration
            serviceCharge = serviceChargePerYear.multiply(new BigDecimal(durationYears));
        }
        BigDecimal gstAmount = serviceCharge.multiply(GST_RATE).setScale(2, RoundingMode.HALF_UP);

        // Penalty calculation for expired documents
        BigDecimal penalty = BigDecimal.ZERO;
        if (daysExpired > 0) {
            if (daysExpired <= 90) {
                penalty = govChargePerYear.multiply(new BigDecimal(3));
            } else if (daysExpired <= 180) {
                penalty = govChargePerYear.multiply(new BigDecimal(5));
            } else {
                throw new FssaiException("License expired more than 180 days ago. Cannot renew.",
                        FailureCode.INVALID_REQUEST);
            }
        }

        BigDecimal totalAmount = subtotal.add(serviceCharge).add(gstAmount).add(penalty);

        return new PaymentBreakdown(
                subtotal.setScale(2, RoundingMode.HALF_UP),
                govChargePerYear.setScale(2, RoundingMode.HALF_UP),
                serviceCharge.setScale(2, RoundingMode.HALF_UP),
                gstAmount,
                penalty.setScale(2, RoundingMode.HALF_UP),
                totalAmount.setScale(2, RoundingMode.HALF_UP),
                18
        );
    }

    private BigDecimal stateGovCharge(String kob) {
        if (kob == null || kob.isBlank()) {
            throw new FssaiException("Kind of business is required for State-tier FSSAI pricing",
                    FailureCode.INVALID_REQUEST);
        }
        String key = kob.trim().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, BigDecimal> entry : STATE_GOV_CHARGE_BY_KOB.entrySet()) {
            if (key.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        throw new FssaiException("Unknown kind of business for State-tier pricing: " + kob,
                FailureCode.INVALID_REQUEST);
    }

    /**
     * Create a PENDING payment transaction for a document renewal.
     * Resolves the license category and KOB from the previously uploaded FSSAI document.
     */
    @Transactional
    public PaymentCreateResponse createPayment(User user, Long shopId, String documentType,
                                               Integer durationYears, String requestKob) {
        try {
            if (documentType == null || documentType.isBlank()) {
                log.warn("createPayment called with null/blank documentType for user={}, shopId={}", user.getId(), shopId);
                throw new FssaiException("documentType is required", FailureCode.INVALID_REQUEST);
            }
            log.info("Creating renewal payment for user={}, shopId={}, documentType={}, durationYears={}",
                    user.getId(), shopId, documentType, durationYears);

            shopAccessService.validateShopAccess(user, shopId);

            Shop shop = shopRepository.findById(shopId)
                    .orElseThrow(() -> new FssaiException("Shop not found", FailureCode.SHOP_NOT_FOUND));

            // Look up the previously uploaded FSSAI document for this shop
            Optional<Document> existingDoc = documentRepository.findByShopIdAndDocumentType(
                    shopId, DocumentType.FSSAI_FOOD_LICENSE);
            if (existingDoc.isEmpty()) {
                log.warn("No FSSAI Food License document found for shopId={}, user={}", shopId, user.getId());
                throw new FssaiException("No FSSAI Food License document found for this shop",
                        FailureCode.DOCUMENT_NOT_FOUND);
            }

            Document doc = existingDoc.get();
            String licenseNumber = doc.getDocumentNumber();
            if (licenseNumber == null || licenseNumber.isBlank()) {
                throw new FssaiException("FSSAI license number not found on the uploaded document",
                        FailureCode.INVALID_REQUEST);
            }

            // Resolve KOB: prefer the value sent by the client, then stored value, then FSSAI API
            String kob = requestKob;
            if (kob == null || kob.isBlank()) {
                kob = doc.getKindOfBusiness();
            }
            if (kob == null || kob.isBlank()) {
                try {
                    kob = fetchKobFromFssaiApi(licenseNumber);
                    if (kob != null && !kob.isBlank()) {
                        doc.setKindOfBusiness(kob);
                        documentRepository.save(doc);
                    }
                } catch (Exception e) {
                    log.warn("Failed to fetch KOB from FSSAI API for licenseNumber={}: {}", licenseNumber, e.getMessage());
                }
            }

            // Determine license tier from stored category / document type
            String licenseCategory = doc.getDocumentType() != null ? doc.getDocumentType().name() : "FSSAI_FOOD_LICENSE";

            // A verified KOB decides whether this shop files the annual return.
            // Refresh the flag in case the KOB was only just recovered above.
            shop.setFssaReturnApplicable(
                    FssaReturnEligibility.isApplicable(kob, shop.getCategory()));
            shopRepository.save(shop);

            // Calculate days expired for penalty calculation
            long daysExpired = 0;
            if (doc.getExpiryDate() != null && doc.getExpiryDate().toLocalDate().isBefore(LocalDate.now())) {
                daysExpired = ChronoUnit.DAYS.between(doc.getExpiryDate().toLocalDate(), LocalDate.now());
            }

            PaymentBreakdown breakdown = calculateBreakdown(documentType, durationYears, kob, daysExpired);

            // Idempotency: return an existing open PENDING payment for the same shop+doc+duration
            // only if created within the last 15 minutes (Easebuzz access keys expire after 15-20 min)
            // and matching durationYears
            Optional<PaymentTransaction> existing = paymentTransactionRepository
                    .findTopByUserIdAndShopIdAndDocumentTypeAndDocumentIdAndStatusOrderByCreatedAtDesc(
                            user.getId(), shopId, DocumentType.valueOf(documentType.toUpperCase().replace("-", "_")), doc.getId(),
                            PaymentTransaction.STATUS_PENDING);
            if (existing.isPresent()) {
                PaymentTransaction pt = existing.get();
                boolean isExpired = pt.getCreatedAt() != null &&
                        pt.getCreatedAt().isBefore(LocalDateTime.now().minusMinutes(15));
                boolean durationMismatch = pt.getDurationYears() != null &&
                        !pt.getDurationYears().equals(durationYears);

                if (isExpired || durationMismatch) {
                    pt.setStatus(PaymentTransaction.STATUS_FAILED);
                    paymentTransactionRepository.save(pt);
                } else {
                    return toResponse(pt, breakdownFromEntity(pt), kob);
                }
            }

            PaymentTransaction tx = new PaymentTransaction(
                    user, shop, DocumentType.FSSAI_FOOD_LICENSE, doc.getId(),
                    durationYears,                 breakdown.getSubtotal(), breakdown.getGovCharge(),
                    breakdown.getServiceCharge(), breakdown.getGstAmount(),
                    breakdown.getPenalty(), breakdown.getTotalAmount(), "INR"
            );
            tx = paymentTransactionRepository.save(tx);

            // Build Easebuzz payment via the official Initiate Payment API (returns an access_key for the mobile SDK)
            String orderId = "DL" + tx.getId() + System.currentTimeMillis();
            String accessKey = createInitiatePayment(orderId, breakdown.getTotalAmount(),
                    user, shop, tx.getId());
            String payBaseUrl = "test".equalsIgnoreCase(easbuzzEnvironment)
                    ? "https://testpay.easebuzz.in/pay/"
                    : "https://pay.easebuzz.in/pay/";
            String gatewayCheckoutUrl = payBaseUrl + accessKey;

            tx.setGatewayOrderId(orderId);
            tx.setGatewayCheckoutUrl(gatewayCheckoutUrl);
            paymentTransactionRepository.save(tx);

            log.info("Payment created: tx={} user={} shop={} amount={} orderId={} accessKey={}",
                    tx.getId(), user.getId(), shopId, breakdown.getTotalAmount(), orderId,
                    accessKey != null && !accessKey.isBlank() ? "present" : "absent");

            String payMode = "test".equalsIgnoreCase(easbuzzEnvironment) ? "test" : "production";
            return new PaymentCreateResponse(
                    tx.getId(),
                    breakdown,
                    tx.getStatus(),
                    tx.getCurrency(),
                    tx.getGateway(),
                    orderId,
                    kob,
                    gatewayCheckoutUrl,
                    accessKey,
                    payMode
            );
        } catch (FssaiException e) {
            log.warn("Payment creation failed with FssaiException: {} (code={})", e.getMessage(), e.getFailureCode());
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error creating payment for user={}, shopId={}, docType={}: {}",
                    user.getId(), shopId, documentType, e.getMessage(), e);
            throw new FssaiException("Unexpected error: " + e.getMessage(), FailureCode.INTERNAL_ERROR, e);
        }
    }

    /**
     * Create a water testing payment transaction with a fixed price based on the
     * selected test type, then initiate the Easebuzz checkout and return the
     * access key for the mobile SDK.
     *
     * <p>Prices (INR):
     * <ul>
     *   <li>BASIC — ₹1,999</li>
     *   <li>CHEMICAL — ₹2,999</li>
     *   <li>MICROBIOLOGICAL — ₹3,999</li>
     * </ul>
     */
    @Transactional
    public PaymentCreateResponse createWaterTestingPayment(User user, Long shopId, Long documentId,
                                                           String testType) {
        try {
            shopAccessService.validateShopAccess(user, shopId);

            Shop shop = shopRepository.findById(shopId)
                    .orElseThrow(() -> new FssaiException("Shop not found", FailureCode.SHOP_NOT_FOUND));

            Document doc = null;
            if (documentId != null) {
                doc = documentRepository.findById(documentId)
                        .orElseThrow(() -> new FssaiException("Document not found", FailureCode.DOCUMENT_NOT_FOUND));
            }

            // Fixed pricing by test type
            BigDecimal amount;
            String productInfo;
            switch (testType != null ? testType.toUpperCase() : "BASIC") {
                case "CHEMICAL":
                    amount = new BigDecimal("2999.00");
                    productInfo = "Chemical Water Testing Report";
                    break;
                case "MICROBIOLOGICAL":
                    amount = new BigDecimal("3999.00");
                    productInfo = "Microbiological Water Testing Report";
                    break;
                case "BASIC":
                default:
                    amount = new BigDecimal("1999.00");
                    productInfo = "Basic Water Testing Report";
                    break;
            }

            // Idempotency: return existing PENDING water testing payment for same shop+doc+testType
            Optional<PaymentTransaction> existing = paymentTransactionRepository
                    .findTopByUserIdAndShopIdAndDocumentTypeAndDocumentIdAndStatusOrderByCreatedAtDesc(
                            user.getId(), shopId, DocumentType.WATER_TESTING_CERTIFICATE, documentId,
                            PaymentTransaction.STATUS_PENDING);
            if (existing.isPresent()) {
                PaymentTransaction pt = existing.get();
                boolean isExpired = pt.getCreatedAt() != null &&
                        pt.getCreatedAt().isBefore(LocalDateTime.now().minusMinutes(15));
                if (isExpired) {
                    pt.setStatus(PaymentTransaction.STATUS_FAILED);
                    paymentTransactionRepository.save(pt);
                } else {
                    return toResponse(pt, breakdownFromEntity(pt), testType);
                }
            }

            PaymentTransaction tx = new PaymentTransaction(
                    user, shop, DocumentType.WATER_TESTING_CERTIFICATE, documentId,
                    1, // durationYears — not applicable for water testing, set to 1
                    amount, BigDecimal.ZERO, amount, BigDecimal.ZERO,
                    BigDecimal.ZERO, amount, "INR"
            );
            tx.setPurpose(PaymentTransaction.PURPOSE_WATER_TESTING);
            tx = paymentTransactionRepository.save(tx);

            // Build Easebuzz payment via the official Initiate Payment API
            String orderId = "DLWT" + tx.getId() + System.currentTimeMillis();
            String accessKey = createInitiatePayment(orderId, amount,
                    user, shop, tx.getId());
            String payBaseUrl = "test".equalsIgnoreCase(easbuzzEnvironment)
                    ? "https://testpay.easebuzz.in/pay/"
                    : "https://pay.easebuzz.in/pay/";
            String gatewayCheckoutUrl = payBaseUrl + accessKey;

            tx.setGatewayOrderId(orderId);
            tx.setGatewayCheckoutUrl(gatewayCheckoutUrl);
            paymentTransactionRepository.save(tx);

            log.info("Water testing payment created: tx={} user={} shop={} testType={} amount={} orderId={} accessKey={}",
                    tx.getId(), user.getId(), shopId, testType, amount, orderId,
                    accessKey != null && !accessKey.isBlank() ? "present" : "absent");

            String payMode = "test".equalsIgnoreCase(easbuzzEnvironment) ? "test" : "production";
            return new PaymentCreateResponse(
                    tx.getId(),
                    new PaymentBreakdown(amount, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                            BigDecimal.ZERO, amount, 0),
                    tx.getStatus(),
                    tx.getCurrency(),
                    tx.getGateway(),
                    orderId,
                    testType,
                    gatewayCheckoutUrl,
                    accessKey,
                    payMode
            );
        } catch (FssaiException e) {
            log.warn("Water testing payment creation failed: {}", e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error creating water testing payment for shopId={}: {}", shopId, e.getMessage(), e);
            throw new FssaiException("Unexpected error: " + e.getMessage(), FailureCode.INTERNAL_ERROR, e);
        }
    }

    /**
     * Cancel a pending payment transaction when the user aborts checkout on the
     * Easebuzz gateway. Marks the transaction FAILED so that a subsequent
     * {@link #createPayment} call creates a brand-new transaction with a fresh
     * access key instead of reusing the cancelled one.
     */
    @Transactional
    public void cancelPayment(Long paymentId, User user) {
        PaymentTransaction tx = paymentTransactionRepository
                .findById(paymentId)
                .orElseThrow(() -> new FssaiException("Payment transaction not found", FailureCode.NOT_FOUND));

        if (!tx.getUser().getId().equals(user.getId())) {
            throw new FssaiException("Unauthorized access to payment transaction", FailureCode.UNAUTHORIZED);
        }

        if (PaymentTransaction.STATUS_PENDING.equals(tx.getStatus())) {
            tx.setStatus(PaymentTransaction.STATUS_FAILED);
            paymentTransactionRepository.save(tx);
        }
    }

    /**
     * Create a payment for DukaanLocker to file the FSSAI annual return on the
     * user's behalf. The amount is the late fee (₹100/day after 31 May) plus the
     * ₹2,000 filing service charge. Returns an Easebuzz SDK access key.
     *
     * <p>On payment completion the team gets a renewal-order work item (see
     * {@link #completePayment}) and files the return manually.</p>
     */
    @Transactional
    public PaymentCreateResponse createFssaReturnFilingPayment(User user, FssaReturnFilingRequest request) {
        Long shopId = request.getShopId();
        try {
            shopAccessService.validateShopAccess(user, shopId);
            Shop shop = shopRepository.findById(shopId)
                    .orElseThrow(() -> new FssaiException("Shop not found", FailureCode.SHOP_NOT_FOUND));

            Optional<Document> fssaiDoc = documentRepository
                    .findByShopIdAndDocumentType(shopId, DocumentType.FSSAI_FOOD_LICENSE);
            String kob = fssaiDoc.map(Document::getKindOfBusiness).orElse(null);

            // Re-derive applicability from the stored KOB (falling back to the
            // shop category) so a stale flag can never let a non-manufacturing
            // shop pay for an annual return.
            shop.setFssaReturnApplicable(
                    FssaReturnEligibility.isApplicable(kob, shop.getCategory()));
            shopRepository.save(shop);

            if (!Boolean.TRUE.equals(shop.getFssaReturnApplicable())) {
                throw new FssaiException("FSSAI annual return is not applicable for this shop",
                        FailureCode.INVALID_REQUEST);
            }
            if (Boolean.TRUE.equals(shop.getFssaReturnFiled())) {
                throw new FssaiException("FSSAI annual return is already marked as filed",
                        FailureCode.INVALID_REQUEST);
            }

            LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
            LocalDate deadline = LocalDate.of(today.getYear(), 5, 31);
            long overdueDays = today.isAfter(deadline)
                    ? ChronoUnit.DAYS.between(deadline, today) : 0;
            String financialYear = request.getFinancialYear() != null
                    && !request.getFinancialYear().isBlank()
                    ? request.getFinancialYear().trim()
                    : defaultFinancialYear(today);

            BigDecimal fine = BigDecimal.valueOf(overdueDays * FSSAI_RETURN_FINE_PER_DAY);
            BigDecimal serviceCharge = FSSAI_RETURN_SERVICE_CHARGE;
            BigDecimal total = fine.add(serviceCharge);

            Long documentId = fssaiDoc.map(Document::getId).orElse(null);

            PaymentTransaction tx = new PaymentTransaction(
                    user, shop, DocumentType.FSSAI_FOOD_LICENSE, documentId,
                    1, fine, BigDecimal.ZERO, serviceCharge,
                    BigDecimal.ZERO, BigDecimal.ZERO, total, "INR"
            );
            tx.setPurpose(PaymentTransaction.PURPOSE_FSSAI_RETURN_FILING);
            tx.setFilingDetails(buildFilingDetails(request, financialYear, kob));
            tx = paymentTransactionRepository.save(tx);

            String orderId = "DLAR" + tx.getId() + System.currentTimeMillis();
            String accessKey = createInitiatePayment(orderId, total, user, shop, tx.getId());
            String payBaseUrl = "test".equalsIgnoreCase(easbuzzEnvironment)
                    ? "https://testpay.easebuzz.in/pay/"
                    : "https://pay.easebuzz.in/pay/";
            String gatewayCheckoutUrl = payBaseUrl + accessKey;

            tx.setGatewayOrderId(orderId);
            tx.setGatewayCheckoutUrl(gatewayCheckoutUrl);
            paymentTransactionRepository.save(tx);

            log.info("FSSAI return filing payment created: tx={} user={} shop={} overdueDays={} fine={} total={}",
                    tx.getId(), user.getId(), shopId, overdueDays, fine, total);

            PaymentBreakdown breakdown = new PaymentBreakdown(
                    fine, BigDecimal.ZERO, serviceCharge, BigDecimal.ZERO,
                    BigDecimal.ZERO, total, 0);
            String payMode = "test".equalsIgnoreCase(easbuzzEnvironment) ? "test" : "production";
            return new PaymentCreateResponse(
                    tx.getId(), breakdown, tx.getStatus(), tx.getCurrency(),
                    tx.getGateway(), orderId, null, gatewayCheckoutUrl, accessKey, payMode
            );
        } catch (FssaiException e) {
            log.warn("FSSAI return filing payment failed: {} (code={})", e.getMessage(), e.getFailureCode());
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error creating FSSAI return filing payment for user={}, shopId={}: {}",
                    user.getId(), shopId, e.getMessage(), e);
            throw new FssaiException("Unexpected error: " + e.getMessage(), FailureCode.INTERNAL_ERROR, e);
        }
    }

    /**
     * Verify an Easebuzz webhook callback and mark the transaction COMPLETED.
     * Creates/links a RenewalOrder and notifies the user.
     */
    @Transactional
    public PaymentStatusResponse completePayment(Long paymentId, String gatewayPaymentId,
                                                 String gatewaySignature) {
        PaymentTransaction tx = paymentTransactionRepository.findById(paymentId)
                .orElseThrow(() -> new FssaiException("Payment transaction not found",
                        FailureCode.NOT_FOUND));

        if (PaymentTransaction.STATUS_COMPLETED.equals(tx.getStatus())) {
            return toStatusResponse(tx);
        }

        // Verify Easebuzz signature
        if (!verifyEasebuzzSignature(tx, gatewayPaymentId, gatewaySignature)) {
            tx.setStatus(PaymentTransaction.STATUS_FAILED);
            paymentTransactionRepository.save(tx);
            throw new FssaiException("Invalid payment signature", FailureCode.INVALID_REQUEST);
        }

        tx.setStatus(PaymentTransaction.STATUS_COMPLETED);
        tx.setGatewayPaymentId(gatewayPaymentId);
        tx.setGatewaySignature(gatewaySignature);
        tx = paymentTransactionRepository.save(tx);

        if (PaymentTransaction.PURPOSE_FSSAI_RETURN_FILING.equals(tx.getPurpose())) {
            return completeFssaReturnFiling(tx);
        }

        // Create / link a renewal order
        RenewalOrder renewalOrder = new RenewalOrder(
                tx.getUser(), tx.getShop(), tx.getDocumentType(), tx.getDocumentId(),
                ensureDlId(tx.getUser())
        );
        renewalOrder.setPaymentId(String.valueOf(tx.getId()));
        renewalOrder.setPaymentStatus(PaymentTransaction.STATUS_COMPLETED);
        renewalOrder.setDurationYears(tx.getDurationYears());
        renewalOrder.setNotes("Renewal paid via Easebuzz (payment id " + tx.getId() + ")");
        renewalOrder = renewalOrderRepository.save(renewalOrder);

        tx.setRenewalOrderId(renewalOrder.getId());
        paymentTransactionRepository.save(tx);

        String docName = com.shoplocker.fssai.scheduler.NotificationCopy.formatDocumentName(
                tx.getDocumentType());
        notificationService.sendPushAndCreateNotification(
                tx.getUser().getId(),
                "Payment received — renewal in progress",
                String.format("Your %s renewal payment for %s (₹%s) is confirmed. " +
                                "The certificate will be uploaded to your Dukaan Locker within 24 hours.",
                        docName, NotificationCopy.shopLabel(tx.getShop()), tx.getTotalAmount()),
                "RENEWAL_REQUESTED",
                tx.getShop().getId(),
                Map.of(
                        "shopId", String.valueOf(tx.getShop().getId()),
                        "documentType", tx.getDocumentType().name(),
                        "renewalId", String.valueOf(renewalOrder.getId()),
                        "paymentId", String.valueOf(tx.getId()),
                        "route", "renewal"
                ),
                "renewal:payment:" + tx.getId() + ":completed"
        );

        log.info("Payment completed: tx={} renewalOrder={}", tx.getId(), renewalOrder.getId());
        return toStatusResponse(tx);
    }

    /**
     * FSSAI annual return filing payments are not certificate renewals. Record a
     * work item in the ops renewal queue (with a clear note) and tell the owner
     * the team will file manually.
     */
    private PaymentStatusResponse completeFssaReturnFiling(PaymentTransaction tx) {
        String financialYear = defaultFinancialYear(LocalDate.now(ZoneId.of("Asia/Kolkata")));
        if (tx.getFilingDetails() != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("FY:\\s*([^;]+)").matcher(tx.getFilingDetails());
            if (m.find()) financialYear = m.group(1).trim();
        }

        RenewalOrder order = new RenewalOrder(
                tx.getUser(), tx.getShop(), tx.getDocumentType(), tx.getDocumentId(),
                ensureDlId(tx.getUser())
        );
        order.setPaymentId(String.valueOf(tx.getId()));
        order.setPaymentStatus(PaymentTransaction.STATUS_COMPLETED);
        order.setDurationYears(tx.getDurationYears());
        String note = "FSSAI Annual Return filing (" + financialYear + ") paid via Easebuzz "
                + "(payment id " + tx.getId() + "). Our team will file it on FoSCoS.";
        if (tx.getFilingDetails() != null && !tx.getFilingDetails().isBlank()) {
            note += " Filing details: " + tx.getFilingDetails();
        }
        order.setNotes(note);
        order = renewalOrderRepository.save(order);

        tx.setRenewalOrderId(order.getId());
        paymentTransactionRepository.save(tx);

        notificationService.sendPushAndCreateNotification(
                tx.getUser().getId(),
                "Payment received — FSSAI annual return filing",
                String.format("We received ₹%s for the %s annual return of %s. " +
                                "Our team will file it and update you here.",
                        tx.getTotalAmount(), financialYear, NotificationCopy.shopLabel(tx.getShop())),
                "RENEWAL_REQUESTED",
                tx.getShop().getId(),
                Map.of(
                        "shopId", String.valueOf(tx.getShop().getId()),
                        "renewalId", String.valueOf(order.getId()),
                        "paymentId", String.valueOf(tx.getId()),
                        "route", "fssa_return"
                ),
                "fssa_return:payment:" + tx.getId() + ":completed"
        );

        log.info("FSSAI return filing payment completed: tx={} renewalOrder={}",
                tx.getId(), order.getId());
        return toStatusResponse(tx);
    }

    @Transactional(readOnly = true)
    public PaymentStatusResponse getPayment(Long paymentId, User user) {
        PaymentTransaction tx = paymentTransactionRepository.findById(paymentId)
                .orElseThrow(() -> new FssaiException("Payment transaction not found",
                        FailureCode.NOT_FOUND));
        if (!tx.getUser().getId().equals(user.getId())) {
            throw new FssaiException("You do not own this payment", FailureCode.FORBIDDEN);
        }
        return toStatusResponse(tx);
    }

    @Transactional(readOnly = true)
    public List<PaymentTransaction> getMyPayments(User user) {
        return paymentTransactionRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
    }

    /** Ensure the user has a DL ID, assigning one on first use. */
    private String ensureDlId(User user) {
        if (DlIds.isMissing(user.getDlId())) {
            String dlId = DlIds.forUser(user.getId());
            user.setDlId(dlId);
            userRepository.save(user);
            return dlId;
        }
        return user.getDlId();
    }

    /** Fetch the kind of business from the FSSAI supplementary API. */
    private String fetchKobFromFssaiApi(String licenseNumber) {
        try {
            String url = fssaiLicenseApiUrl + licenseNumber;
            RequestConfig config = RequestConfig.custom()
                    .setConnectTimeout(Timeout.ofSeconds(10))
                    .setResponseTimeout(Timeout.ofSeconds(20))
                    .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                    .build();
            try (CloseableHttpClient client = HttpClients.custom()
                    .setDefaultRequestConfig(config)
                    .build()) {
                HttpGet request = new HttpGet(url);
                request.setHeader("User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
                request.setHeader("Accept", "application/json, text/plain, */*");
                request.setHeader("Referer", fssaiReferer);

                return client.execute(request, response -> {
                    int status = response.getCode();
                    if (status != 200) return null;
                    String body = EntityUtils.toString(response.getEntity());
                    if (body == null || body.isBlank()) return null;
                    try {
                        JsonNode root = objectMapper.readTree(body);
                        String kob = text(root.path("details"), "kobname");
                        if (kob == null || kob.isBlank()) {
                            kob = text(root.path("license"), "kobname");
                        }
                        if (kob == null || kob.isBlank()) {
                            kob = text(root, "kobname");
                        }
                        if (kob == null || kob.isBlank()) {
                            kob = text(root.path("details"), "kindOfBusiness");
                        }
                        return kob;
                    } catch (Exception e) {
                        log.warn("Could not parse FSSAI KOB API response for {}", licenseNumber, e);
                        return null;
                    }
                });
            }
        } catch (Exception e) {
            log.warn("FSSAI KOB API call failed for license {}: {}", licenseNumber, e.getMessage());
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return null;
        String text = value.asText();
        return (text == null || text.trim().isEmpty()) ? null : text.trim();
    }

    /**
     * Initiate a payment through the official Easebuzz Initiate Payment API and return the
     * SDK {@code access_key}.
     *
     * <p>Hash sequence (official): {@code key|txnid|amount|productinfo|firstname|email|udf1|udf2|
     * udf3|udf4|udf5|udf6|udf7|udf8|udf9|udf10|salt}. Note that {@code phone}, {@code surl} and
     * {@code furl} are sent in the form body but are NOT part of the hash, and udf8/udf9/udf10
     * must be empty (but still present in the hash string).</p>
     */
    private String createInitiatePayment(String orderId, BigDecimal amount,
                                         User user, Shop shop, Long txId) throws Exception {
        if (easbuzzMerchantKey == null || easbuzzMerchantKey.isBlank()
                || easbuzzMerchantSalt == null || easbuzzMerchantSalt.isBlank()) {
            throw new FssaiException("Easebuzz merchant key/salt not configured",
                    FailureCode.INTERNAL_ERROR);
        }
        String apiEndpoint = "test".equalsIgnoreCase(easbuzzEnvironment)
                ? easbuzzCreateUrlTest : easbuzzCreateUrlLive;

        String amountStr = amount.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        String name = sanitizeHashField(user.getUserName() != null && !user.getUserName().isBlank() ? user.getUserName().trim() : "Customer");
        String firstname = name;
        String email = sanitizeHashField(user.getEmailId() != null && !user.getEmailId().isBlank() ? user.getEmailId().trim()
                : (user.getMobileNumber() != null ? user.getMobileNumber() + "@dukaanlocker.com" : "customer@dukaanlocker.com"));
        String phone = user.getMobileNumber() != null && !user.getMobileNumber().isBlank() ? user.getMobileNumber().trim() : "9999999999";
        String productInfo = sanitizeHashField("FSSAI Renewal Payment");

        String callbackBase = externalUrl.endsWith("/") ? externalUrl : externalUrl + "/";
        String surl = callbackBase + "api/payments/" + txId + "/callback";
        String furl = callbackBase + "api/payments/" + txId + "/callback";

        String udf1 = String.valueOf(txId);
        String udf2 = sanitizeHashField(shop.getShopName() != null ? shop.getShopName() : "");
        String udf3 = String.valueOf(shop.getId());
        String udf4 = "";
        String udf5 = "";
        String udf6 = "";
        String udf7 = "";
        String udf8 = "";
        String udf9 = "";
        String udf10 = "";

        // Official Initiate Payment hash (no phone, includes all 10 udfs):
        // SHA512(key|txnid|amount|productinfo|firstname|email|udf1|udf2|udf3|udf4|udf5|udf6|udf7|udf8|udf9|udf10|salt)
        String hashInput = easbuzzMerchantKey + "|" + orderId + "|" + amountStr + "|"
                + productInfo + "|" + firstname + "|" + email + "|"
                + udf1 + "|" + udf2 + "|" + udf3 + "|" + udf4 + "|" + udf5 + "|"
                + udf6 + "|" + udf7 + "|" + udf8 + "|" + udf9 + "|" + udf10 + "|"
                + easbuzzMerchantSalt;
        String hash = sha512(hashInput);

        Map<String, String> params = new LinkedHashMap<>();
        params.put("key", easbuzzMerchantKey);
        params.put("txnid", orderId);
        params.put("amount", amountStr);
        params.put("productinfo", productInfo);
        params.put("firstname", firstname);
        params.put("phone", phone);
        params.put("email", email);
        params.put("surl", surl);
        params.put("furl", furl);
        params.put("udf1", udf1);
        params.put("udf2", udf2);
        params.put("udf3", udf3);
        params.put("hash", hash);

        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (body.length() > 0) body.append('&');
            body.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
                .append('=')
                .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }

        log.info("Easebuzz initiate request: endpoint={} orderId={} amount={} hashInputWithoutSalt=[{}***] env={}",
                apiEndpoint, orderId, amountStr,
                hashInput.contains("|") ? hashInput.substring(0, hashInput.lastIndexOf('|')) : hashInput,
                easbuzzEnvironment);

        HttpPost post = new HttpPost(apiEndpoint);
        post.setEntity(new StringEntity(body.toString(), ContentType.create("application/x-www-form-urlencoded", StandardCharsets.UTF_8)));
        post.setHeader("User-Agent", "DukaanLocker/1.0");
        post.setHeader("Accept", "application/json");

        try (CloseableHttpClient client = HttpClients.createDefault();
             org.apache.hc.core5.http.ClassicHttpResponse resp = client.execute(post)) {
            int code = resp.getCode();
            String responseBody = EntityUtils.toString(resp.getEntity());
            log.debug("Easebuzz initiate response: code={} body={}", code, responseBody);
            if (code != 200) {
                throw new FssaiException("Easebuzz initiate returned HTTP " + code + ": " + responseBody,
                        FailureCode.INTERNAL_ERROR);
            }
            JsonNode root = objectMapper.readTree(responseBody);
            String statusText = root.path("status").asText();
            boolean ok = "true".equalsIgnoreCase(statusText) || "1".equals(statusText) || root.path("status").asInt(0) == 1;
            if (!ok) {
                String err = root.path("error_desc").asText();
                if (err == null || err.isBlank()) err = root.path("error").asText();
                if (err == null || err.isBlank()) err = root.path("message").asText();
                if (err == null || err.isBlank()) err = responseBody;
                throw new FssaiException("Easebuzz initiate failed: " + err,
                        FailureCode.INTERNAL_ERROR);
            }
            // Initiate Payment API responds with { "status": 1, "data": "<access_key>" }
            JsonNode data = root.path("data");
            String accessKey = data.isTextual() ? data.asText() : data.path("access_key").asText();
            if (accessKey == null || accessKey.isBlank()) {
                accessKey = root.path("access_key").asText();
            }
            if (accessKey == null || accessKey.isBlank()) {
                throw new FssaiException("Easebuzz initiate returned no access_key: " + responseBody,
                        FailureCode.INTERNAL_ERROR);
            }
            log.info("Easebuzz initiate access_key generated: txId={} orderId={} accessKey={}",
                    txId, orderId, "present");
            return accessKey;
        }
    }

    /** Verify the Easebuzz callback signature. */
    private boolean verifyEasebuzzSignature(PaymentTransaction tx, String gatewayPaymentId,
                                            String gatewaySignature) {
        if (easbuzzMerchantKey == null || easbuzzMerchantKey.isBlank()
                || easbuzzMerchantSalt == null || easbuzzMerchantSalt.isBlank()) {
            log.error("Easebuzz merchant key/salt not configured; rejecting callback without signature verification");
            return false;
        }
        if (gatewaySignature == null || gatewaySignature.isBlank()) return false;

        var user = tx.getUser();
        var shop = tx.getShop();
        String name = user != null && user.getUserName() != null ? user.getUserName().trim() : "Customer";
        String email = user != null && user.getEmailId() != null ? user.getEmailId().trim()
                : (user != null && user.getMobileNumber() != null ? user.getMobileNumber().trim() + "@dukaanlocker.com" : "customer@dukaanlocker.com");
        String phone = user != null && user.getMobileNumber() != null ? user.getMobileNumber().trim() : "9999999999";
        String productInfo = "FSSAI Renewal Payment";
        String amountStr = tx.getTotalAmount() != null
                ? tx.getTotalAmount().setScale(2, RoundingMode.HALF_UP).toPlainString() : "0.00";
        String orderId = tx.getGatewayOrderId() != null ? tx.getGatewayOrderId().trim() : "";
        String txIdStr = String.valueOf(tx.getId()).trim();
        String shopName = shop != null && shop.getShopName() != null ? shop.getShopName().trim() : "";
        String shopIdStr = String.valueOf(shop != null ? shop.getId() : 0).trim();

        // 1. Easebuzz PG reverse hash formula:
        // sha512(salt|status|udf10|udf9|udf8|udf7|udf6|udf5|udf4|udf3|udf2|udf1|email|firstname|productinfo|amount|txnid|key)
        String revData = easbuzzMerchantSalt + "|success||||||" + name + "||" + shopIdStr + "|" + shopName + "|" + txIdStr + "|"
                + email + "|" + name + "|" + productInfo + "|" + amountStr + "|" + orderId + "|" + easbuzzMerchantKey;
        if (sha512(revData).equalsIgnoreCase(gatewaySignature)) {
            return true;
        }

        // 2. Forward request hash formula
        String fwdData = easbuzzMerchantKey + "|" + orderId + "|" + amountStr + "|" + productInfo + "|"
                + name + "|" + email + "|"
                + txIdStr + "|" + shopName + "|" + shopIdStr + "||" + name + "|||||"
                + easbuzzMerchantSalt;
        if (sha512(fwdData).equalsIgnoreCase(gatewaySignature)) {
            return true;
        }

        // 3. EasyCollect legacy hash formula
        String ecData = easbuzzMerchantKey + "|" + orderId + "|" + name + "|" + email + "|" + phone + "|" + amountStr + "|"
                + txIdStr + "|" + shopName + "|" + shopIdStr + "||" + name + "|FSSAI Renewal Payment|" + easbuzzMerchantSalt;
        return sha512(ecData).equalsIgnoreCase(gatewaySignature);
    }

    private static String sha512(String input) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-512");
            byte[] hash = md.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("SHA-512 not available", e);
        }
    }

    /** Removes pipe characters that would break the Easebuzz hash delimiter. */
    private static String sanitizeHashField(String value) {
        if (value == null) return "";
        return value.replace("|", "").trim();
    }

    /** FSSAI returns are filed for the financial year that ended on 31 March (Apr–Mar). */
    private static String defaultFinancialYear(LocalDate today) {
        int start = today.getMonthValue() >= 4 ? today.getYear() - 1 : today.getYear() - 2;
        return start + "-" + String.format("%02d", (start + 1) % 100);
    }

    /** Compact, human-readable summary of the details the team needs to file. */
    private static String buildFilingDetails(FssaReturnFilingRequest request, String financialYear,
                                             String storedKindOfBusiness) {
        StringBuilder sb = new StringBuilder("FY: ").append(financialYear);
        sb.append("; Turnover: ₹").append(request.getAnnualTurnover() != null
                ? request.getAnnualTurnover().stripTrailingZeros().toPlainString() : "—");
        if (request.getEmployeeCount() != null) {
            sb.append("; Employees: ").append(request.getEmployeeCount());
        }
        // KOB comes from the verified FSSAI document, not the form.
        String kob = storedKindOfBusiness != null && !storedKindOfBusiness.isBlank()
                ? storedKindOfBusiness
                : request.getKindOfBusiness();
        if (kob != null && !kob.isBlank()) {
            sb.append("; KOB: ").append(sanitizeHashField(kob));
        }
        if (request.getFoodCategory() != null && !request.getFoodCategory().isBlank()) {
            sb.append("; Category: ").append(sanitizeHashField(request.getFoodCategory()));
        }
        if (request.getNotes() != null && !request.getNotes().isBlank()) {
            sb.append("; Notes: ").append(request.getNotes().trim());
        }
        return sb.toString();
    }

    private PaymentCreateResponse toResponse(PaymentTransaction tx, PaymentBreakdown breakdown, String kob) {
        String checkoutUrl = tx.getGatewayCheckoutUrl();
        String accessKey = checkoutUrl;
        if (checkoutUrl != null && checkoutUrl.contains("/")) {
            accessKey = checkoutUrl.substring(checkoutUrl.lastIndexOf('/') + 1);
        }
        String payMode = (checkoutUrl != null && checkoutUrl.contains("testpay")) ? "test" :
                ("live".equalsIgnoreCase(easbuzzEnvironment) ? "production" : "test");
        return new PaymentCreateResponse(
                tx.getId(), breakdown, tx.getStatus(), tx.getCurrency(),
                tx.getGateway(), tx.getGatewayOrderId(), kob,
                checkoutUrl, accessKey, payMode
        );
    }

    private PaymentStatusResponse toStatusResponse(PaymentTransaction tx) {
        return new PaymentStatusResponse(
                tx.getId(), tx.getStatus(), tx.getTotalAmount(), tx.getCurrency(),
                tx.getGatewayPaymentId(), tx.getRenewalOrderId()
        );
    }

    private PaymentBreakdown breakdownFromEntity(PaymentTransaction tx) {
        return new PaymentBreakdown(
                tx.getSubtotal(), tx.getGovCharge(), tx.getServiceCharge(),
                tx.getGstAmount(), tx.getPenalty(), tx.getTotalAmount(), 18
        );
    }

}
