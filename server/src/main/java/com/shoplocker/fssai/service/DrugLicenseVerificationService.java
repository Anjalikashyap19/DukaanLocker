package com.shoplocker.fssai.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.shoplocker.fssai.dto.DrugLicenseVerificationResponse;
import com.shoplocker.fssai.exception.FailureCode;
import com.shoplocker.fssai.exception.FssaiException;
import com.shoplocker.fssai.util.BusinessNameMatcher;
import com.shoplocker.fssai.util.CertificateTemplate;
import com.shoplocker.fssai.util.DrugLicenseHtmlGenerator;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

/**
 * Verifies drug license numbers against the State Drugs Department API.
 *
 * <p>On successful verification a PDF certificate is generated and uploaded to
 * local storage, exactly like the FSSAI / GST / MSME flows.</p>
 */
@Service
public class DrugLicenseVerificationService {

    private static final Logger log = LoggerFactory.getLogger(DrugLicenseVerificationService.class);

    @Value("${app.drug-license.api-base-url}")
    private String drugLicenseApiBaseUrl;

    @Value("${app.drug-license.pdf-base-uri}")
    private String pdfBaseUri;

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static final Pattern LICENSE_NUMBER_PATTERN = Pattern.compile("^[A-Za-z0-9/-]{4,40}$");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\t\\n\\r]]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final int MAX_RESPONSE_BYTES = 1_048_576;
    private static final int MAX_FIELD_LENGTH = 2_000;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final LocalFileStorageService localFileStorageService;

    public DrugLicenseVerificationService(LocalFileStorageService localFileStorageService) {
        this.localFileStorageService = localFileStorageService;
    }

    /**
     * Verifies a drug license number, validates business-name ownership, generates a PDF
     * certificate, and uploads it to local storage.
     *
     * @param licenseNumber         the drug license number (e.g., "RLF20AP2026007296")
     * @param userId                the DL user ID for folder structure
     * @param shopId                the shop ID for folder structure
     * @param expectedBusinessName  the shop / business name the user created (null = skip validation)
     * @return DrugLicenseVerificationResponse with license details, PDF URL and HTML certificate
     */
    public DrugLicenseVerificationResponse verifyLicense(String licenseNumber, Long userId, Long shopId,
                                                         String expectedBusinessName) {
        String normalized = normalizeLicenseNumber(licenseNumber);

        // Step 1: call the State Drugs Department API
        String body = callDrugLicenseApi(normalized);

        // Step 2: parse the response
        DrugLicenseVerificationResponse parsed = parseResponse(body, normalized);
        if (!parsed.isSuccess()) {
            return parsed;
        }

        // Step 3: the certificate must belong to the user's own business — compare the
        // license holder name returned by the API with the shop name the user created.
        if (parsed.isSuccess() && !businessNameMatches(expectedBusinessName, parsed.getLicenseHolderName())) {
            log.info("Drug license {} rejected: holder name '{}' does not match shop name '{}'",
                    normalized, parsed.getLicenseHolderName(), expectedBusinessName);
            return DrugLicenseVerificationResponse.error(
                    "Seems like this certificate doesn't belong to your business.");
        }

        // Step 4: only the fetch path generates and stores a PDF. A read-only
        // verification has no user/shop to file it under.
        if (userId == null || shopId == null) {
            parsed.setCertificateHtml(certificateHtml(parsed, false));
            return parsed;
        }

        try {
            byte[] pdfBytes = renderCertificate(parsed, normalized);
            String fileKey = "drug-license/verify/" + normalized.toLowerCase() + "/drug_license.pdf";
            String pdfUrl = localFileStorageService.uploadFile(pdfBytes,
                    ContentType.APPLICATION_PDF.getMimeType(),
                    userId, shopId, fileKey);

            parsed.setPdfUrl(pdfUrl);
            parsed.setContentHash(sha256Hex(pdfBytes));

            log.info("Drug license certificate PDF generated and uploaded for license: {}, size: {} bytes",
                    normalized, pdfBytes.length);
        } catch (FssaiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Drug license {} was verified but PDF generation/storage upload failed", normalized, e);
            throw new FssaiException(
                    "The license was verified but we couldn't generate or store the certificate PDF. Please try again.",
                    com.shoplocker.fssai.exception.FailureCode.PDF_PROCESSING_ERROR, e);
        }

        return parsed;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * Renders the certificate as a <b>single page</b>. If it spills onto a second page,
     * re-renders with the compact layout.
     */
    byte[] renderCertificate(DrugLicenseVerificationResponse data, String licenseNumber) {
        String html = certificateHtml(data, false);
        byte[] pdf = convertHtmlToPdf(html, licenseNumber);
        int pages = pageCount(pdf);
        if (pages <= 1) {
            data.setCertificateHtml(html);
            return pdf;
        }

        log.info("Drug license certificate for {} spans {} pages at full size; re-rendering with the compact layout",
                licenseNumber, pages);
        html = certificateHtml(data, true);
        pdf = convertHtmlToPdf(html, licenseNumber);
        data.setCertificateHtml(html);

        pages = pageCount(pdf);
        if (pages > 1) {
            log.warn("Drug license certificate for {} still spans {} pages after the compact layout",
                    licenseNumber, pages);
        }
        return pdf;
    }

    private String certificateHtml(DrugLicenseVerificationResponse data, boolean compact) {
        return DrugLicenseHtmlGenerator.generateCertificateHtml(
                data.getLicenseNumber(),
                data.getLicenseHolderName(),
                data.getLicenseForm(),
                data.getKindOfBusiness(),
                data.getStatus(),
                data.getLicenseActive(),
                data.getIssueDate(),
                data.getExpiryDate(),
                data.getState(),
                data.getDistrict(),
                data.getFlatDoor(),
                data.getPremises(),
                data.getContactPerson(),
                data.getRegistrationNumber(),
                compact);
    }

    /** Pages in the rendered PDF; {@code 1} when it cannot be read (never forces a re-render). */
    int pageCount(byte[] pdf) {
        try (org.apache.pdfbox.pdmodel.PDDocument document = org.apache.pdfbox.pdmodel.PDDocument.load(pdf)) {
            return document.getNumberOfPages();
        } catch (Exception e) {
            log.warn("Could not count the certificate's page count: {}", e.getMessage());
            return 1;
        }
    }

    /**
     * Calls the State Drugs Department API and returns the raw response body.
     * Transport / HTTP failures raise {@link FssaiException}.
     */
    private String callDrugLicenseApi(String licenseNumber) {
        String baseUrl = drugLicenseApiBaseUrl == null ? "" : drugLicenseApiBaseUrl.trim();
        if (baseUrl.isEmpty()) {
            throw new FssaiException(
                    "Drug license verification is not configured. Please try again later.",
                    FailureCode.FSSAI_VERIFICATION_FAILED);
        }
        String url = baseUrl + URLEncoder.encode(licenseNumber, StandardCharsets.UTF_8);
        log.info("Drug license request for license: {}, URL: {}", licenseNumber, url);
        return executeGet(url, licenseNumber);
    }

    private String executeGet(String url, String licenseNumber) {
        RequestConfig config = RequestConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(10))
                .setResponseTimeout(Timeout.ofSeconds(20))
                .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                .build();

        try (CloseableHttpClient client = HttpClients.custom()
                .setDefaultRequestConfig(config)
                .disableRedirectHandling()
                .build()) {

            HttpGet request = new HttpGet(url);
            request.setHeader("User-Agent", USER_AGENT);
            request.setHeader("Accept", "application/json, text/plain, */*");

            return client.execute(request, response -> {
                int status = response.getCode();
                log.info("Drug license upstream HTTP status {} for license {}", status, licenseNumber);

                if (status == 200) {
                    return readBody(response.getEntity());
                }
                if (status == 404) {
                    return "{\"error\": \"License not found\"}";
                }
                throw new FssaiException(
                        "Drug license verification service returned an error (HTTP " + status + "). Please try again later.",
                        FailureCode.FSSAI_VERIFICATION_FAILED);
            });

        } catch (FssaiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to verify drug license: {}", licenseNumber, e);
            throw new FssaiException(
                    "We couldn't complete the drug license verification right now. Please try again in a few minutes.",
                    FailureCode.FSSAI_VERIFICATION_FAILED, e);
        }
    }

    private String readBody(HttpEntity entity) throws IOException {
        if (entity == null) {
            return "";
        }
        try (InputStream inputStream = entity.getContent()) {
            byte[] bytes = inputStream.readNBytes(MAX_RESPONSE_BYTES + 1);
            if (bytes.length > MAX_RESPONSE_BYTES) {
                throw new FssaiException(
                        "Drug license verification service returned an oversized response.",
                        FailureCode.FSSAI_VERIFICATION_FAILED);
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    /**
     * Parses the raw upstream JSON payload into a {@link DrugLicenseVerificationResponse}.
     * Returns an error response when the license is not found or the payload cannot be parsed.
     */
    private DrugLicenseVerificationResponse parseResponse(String body, String licenseNumber) {
        if (body == null || body.isBlank()) {
            return DrugLicenseVerificationResponse.error("No response from drug license verification service.");
        }

        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode record = locateRecord(root);

            JsonNode errorNode = firstNode(root, record, "error");
            if (hasErrorValue(errorNode)) {
                String errorText = errorNode.isContainerNode()
                        ? cleanText(errorNode.toString())
                        : cleanText(errorNode.asText());
                return DrugLicenseVerificationResponse.error(
                        "Drug license not found: " + (isBlank(errorText) ? "unknown error" : errorText));
            }
            if (root.has("success") && !root.get("success").asBoolean(true)) {
                String message = firstText(root, record, "message", "errorMessage");
                return DrugLicenseVerificationResponse.error(
                        isBlank(message) ? "Drug license not found." : message);
            }

            String licenseNumberValue = firstText(record, root,
                    "str_ondls_licence_no", "licence_no", "licenceNo",
                    "licenseNumber", "licenseno", "license_no");
            String licenseHolderName = firstText(record, root,
                    "institute_name", "licenseHolderName", "holderName",
                    "firmName", "companyName", "companyname");
            String licenseForm = firstText(record, root,
                    "licence_form_no", "licenseFormNo", "licenceForm",
                    "licenseForm", "formNo");
            String kindOfBusiness = firstText(record, root,
                    "kindOfBusiness", "kind_of_business", "kob");
            String status = firstText(record, root,
                    "licence_status", "licenseStatus", "status", "statusdesc");
            String issueDate = firstText(record, root,
                    "dt_issue_date", "dt_issue", "issueDate", "dateOfIssue", "issuedOn");
            String expiryDate = firstText(record, root,
                    "dt_curr_validity_date", "dt_valid_upto", "expiryDate",
                    "validTill", "dateOfExpiry", "validUpto");
            String state = firstText(record, root, "state", "stateName", "statename");
            String district = firstText(record, root, "district", "districtName", "districtname");
            String flatDoor = firstText(record, root,
                    "flatDoor", "flatDoorNo", "flat_door_no", "flatdoor");
            String premises = firstText(record, root,
                    "full_address", "fullAddress", "premises", "premiseAddress",
                    "premiseaddress", "address");
            String contactPerson = firstText(record, root,
                    "contactPerson", "contact_person", "technicalPersonName", "qualifiedPerson");
            String registrationNumber = firstText(record, root,
                    "registrationNumber", "registration_no", "registrationNo", "reg_no");

            if (isBlank(licenseNumberValue)) {
                licenseNumberValue = licenseNumber;
            } else if (!sameLicenseNumber(licenseNumberValue, licenseNumber)) {
                log.warn("Drug license response mismatch: requested {}, received {}",
                        licenseNumber, licenseNumberValue);
                return DrugLicenseVerificationResponse.error(
                        "The drug license verification service returned details for a different license number.");
            }

            Boolean licenseActive = parseBoolean(firstText(record, root,
                    "licenseActive", "licenceActive", "isActive", "active"));
            if (licenseActive == null && !isBlank(status)) {
                licenseActive = status.equalsIgnoreCase("active");
            }

            if (isBlank(licenseHolderName) && isBlank(premises)) {
                return DrugLicenseVerificationResponse.error(
                        "Could not extract drug license details for this license number.");
            }

            DrugLicenseVerificationResponse response = DrugLicenseVerificationResponse.ok(
                    licenseNumberValue, licenseHolderName, kindOfBusiness, issueDate,
                    expiryDate, state, district, flatDoor, premises, contactPerson,
                    registrationNumber, null, null);
            response.setLicenseForm(licenseForm);
            response.setStatus(status);
            response.setLicenseActive(licenseActive);
            return response;

        } catch (Exception e) {
            log.error("Failed to parse drug license verification response for {}", licenseNumber, e);
            return DrugLicenseVerificationResponse.error("Failed to parse the response from the drug license verification service.");
        }
    }

    private JsonNode locateRecord(JsonNode root) {
        if (root == null || root.isNull()) {
            return null;
        }
        if (root.isArray() && root.size() > 0) {
            return root.get(0);
        }
        JsonNode wrapped = recordFrom(root.get("record"));
        if (wrapped != null) {
            return wrapped;
        }
        wrapped = recordFrom(root.get("data"));
        if (wrapped != null) {
            return wrapped;
        }
        return root;
    }

    private JsonNode recordFrom(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            return node;
        }
        if (node.isArray() && node.size() > 0) {
            JsonNode first = node.get(0);
            return first != null && first.isObject() ? first : null;
        }
        return null;
    }

    private JsonNode firstNode(JsonNode primary, JsonNode fallback, String field) {
        for (JsonNode node : new JsonNode[]{primary, fallback}) {
            if (node == null || node.isNull()) continue;
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) {
                return value;
            }
        }
        return null;
    }

    private boolean hasErrorValue(JsonNode node) {
        if (node == null || node.isNull()) {
            return false;
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        if (node.isContainerNode()) {
            return true;
        }
        String value = node.asText();
        return !isBlank(value);
    }

    private String firstText(JsonNode primary, JsonNode fallback, String... fields) {
        for (JsonNode node : new JsonNode[]{primary, fallback}) {
            if (node == null || node.isNull()) continue;
            for (String field : fields) {
                String value = text(node, field);
                if (!isBlank(value)) {
                    return cleanText(value);
                }
            }
        }
        return null;
    }

    private String text(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isContainerNode()) return null;
        String text = value.asText();
        if (text == null) return null;
        text = text.trim();
        return text.isEmpty() ? null : text;
    }

    private String cleanText(String value) {
        if (value == null) {
            return null;
        }
        String cleaned = CONTROL_CHARS.matcher(value).replaceAll(" ");
        cleaned = WHITESPACE.matcher(cleaned).replaceAll(" ").trim();
        if (cleaned.length() > MAX_FIELD_LENGTH) {
            cleaned = cleaned.substring(0, MAX_FIELD_LENGTH).trim();
        }
        return cleaned.isEmpty() ? null : cleaned;
    }

    private String normalizeLicenseNumber(String licenseNumber) {
        if (isBlank(licenseNumber)) {
            throw new FssaiException("Please enter a drug license number.", FailureCode.INVALID_REQUEST);
        }
        String normalized = licenseNumber.trim().toUpperCase(Locale.ROOT);
        if (!LICENSE_NUMBER_PATTERN.matcher(normalized).matches()) {
            throw new FssaiException("Please enter a valid drug license number.", FailureCode.INVALID_REQUEST);
        }
        return normalized;
    }

    private boolean sameLicenseNumber(String first, String second) {
        return normalizeForComparison(first).equals(normalizeForComparison(second));
    }

    private String normalizeForComparison(String value) {
        return value == null ? "" : value.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    private Boolean parseBoolean(String value) {
        if (isBlank(value)) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("true") || normalized.equals("yes") || normalized.equals("1")
                || normalized.equals("active")) {
            return true;
        }
        if (normalized.equals("false") || normalized.equals("no") || normalized.equals("0")
                || normalized.equals("inactive")) {
            return false;
        }
        return null;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /**
     * Matches the shop / business name the user created against the license holder name
     * returned by the State Drugs Department API.
     *
     * <p>Returns {@code true} when either name is missing — there is nothing to compare,
     * so the fetch is not blocked.</p>
     */
    static boolean businessNameMatches(String shopName, String apiCompanyName) {
        return BusinessNameMatcher.matches(shopName, apiCompanyName);
    }

    /**
     * Converts XHTML to PDF using OpenHTMLtoPDF.
     */
    private byte[] convertHtmlToPdf(String xhtml, String licenseNumber) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.withHtmlContent(xhtml, pdfBaseUri);
            builder.toStream(baos);

            CertificateTemplate.registerFonts(builder);
            builder.run();

            byte[] pdfBytes = baos.toByteArray();
            log.info("Generated Drug License PDF: {} bytes for license {}", pdfBytes.length, licenseNumber);
            return pdfBytes;

        } catch (Exception e) {
            log.error("Failed to convert Drug License HTML to PDF for {}", licenseNumber, e);
            throw new FssaiException(
                    "The license was verified but we couldn't generate the PDF. Please try again.",
                    com.shoplocker.fssai.exception.FailureCode.PDF_PROCESSING_ERROR, e);
        }
    }
}
