package com.shoplocker.fssai.exception;

import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes returned by the API in
 * {@code FssaiErrorResponse.code}. Each value pairs a lower_snake_case
 * string with the HTTP status that {@link GlobalExceptionHandler} should
 * surface for that failure reason.
 */
public enum FailureCode {

    /** Uploaded file was missing, empty, oversized, wrong content type, or had bad PDF magic bytes. */
    INVALID_FILE_FORMAT        ("invalid_file_format",        HttpStatus.BAD_REQUEST),
    UNSUPPORTED_DOCUMENT_FORMAT("unsupported_document_format", HttpStatus.BAD_REQUEST),

    /** AWS SDK call to Textract failed at the AWS side (AccessDenied, throttling, network, etc.). */
    TEXTRACT_FAILURE           ("textract_failure",           HttpStatus.BAD_GATEWAY),

    /** AWS SDK call to S3 PutObject failed at the AWS side. */
    S3_UPLOAD_FAILED           ("s3_upload_failed",           HttpStatus.BAD_GATEWAY),

    /** AWS SDK call to S3 GetObject failed at the AWS side (object not found, access denied, etc.). */
    S3_OBJECT_NOT_FOUND        ("s3_object_not_found",        HttpStatus.NOT_FOUND),

    /** OCR succeeded but the document content does not match the expected document type (missing fields, bad ID regex, etc.). */
    DOCUMENT_VALIDATION_FAILED ("document_validation_failed", HttpStatus.UNPROCESSABLE_ENTITY),

    /** OCR succeeded but the document strongly resembles a *different* document type (cross-contamination detected). */
    DOCUMENT_TYPE_MISMATCH     ("document_type_mismatch",     HttpStatus.UNPROCESSABLE_ENTITY),

    /** Right document type, but it appears to have been issued to a different business than the shop. */
    BUSINESS_NAME_MISMATCH      ("business_name_mismatch",     HttpStatus.UNPROCESSABLE_ENTITY),

    /** FSSAI portal scraper (Playwright) failed to fetch or parse a license on the government site. */
    SCRAPER_FAILURE            ("scraper_failure",            HttpStatus.BAD_GATEWAY),

    /** Ola Maps API call failed (network, auth, rate-limit, or invalid response). */
    OLA_MAPS_API_FAILURE       ("ola_maps_api_failure",       HttpStatus.BAD_GATEWAY),

    /** Resource not found (e.g. shop, license, document). */
    NOT_FOUND                  ("not_found",                  HttpStatus.NOT_FOUND),

    // ---- Auth / registration failures (added by JwtAuth feature) ----
    /** Defensive shape failure detected server-side on /api/auth/register (e.g. mobile regex miss). */
    INVALID_REQUEST            ("invalid_request",            HttpStatus.BAD_REQUEST),
    /** /api/auth/register tried to reuse an existing email (case-insensitive). */
    DUPLICATE_EMAIL            ("duplicate_email",            HttpStatus.CONFLICT),
    /** /api/auth/register tried to reuse an existing mobile number. */
    DUPLICATE_MOBILE           ("duplicate_mobile",           HttpStatus.CONFLICT),
    /** /api/auth/register-msme tried to reuse an MSME (Udyam) number that is already registered. */
    DUPLICATE_MSME             ("duplicate_msme",             HttpStatus.CONFLICT),
    /** /api/auth/login email+password did not match (or email unknown — same code by design). */
    INVALID_CREDENTIALS        ("invalid_credentials",        HttpStatus.UNAUTHORIZED),
    /** /api/auth/login hit a User that has been disabled in the DB. */
    DISABLED_USER              ("disabled_user",              HttpStatus.FORBIDDEN),
    /** Account exists but first-time setup/password not completed yet. */
    ACCOUNT_NOT_SETUP          ("account_not_setup",          HttpStatus.FORBIDDEN),
    /** Too many failed attempts (brute-force guard) on a public auth endpoint. */
    TOO_MANY_ATTEMPTS          ("too_many_attempts",          HttpStatus.TOO_MANY_REQUESTS),
    /** MSME-registered users may not log in with email+password; use Udyam number + OTP. */
    MSME_LOGIN_NOT_ALLOWED     ("msme_login_not_allowed",     HttpStatus.FORBIDDEN),
    /** Fast2SMS gateway call failed (network / auth / template rejection). */
    SMS_FAILURE               ("sms_failure",               HttpStatus.BAD_GATEWAY),
    /** Submitted OTP did not match the active challenge. */
    INVALID_OTP              ("invalid_otp",               HttpStatus.UNAUTHORIZED),
    /** Active OTP challenge expired or was already consumed. */
    OTP_EXPIRED              ("otp_expired",              HttpStatus.UNAUTHORIZED),
    /** One-time account setup token is invalid, consumed or expired. */
    ACCOUNT_SETUP_INVALID    ("account_setup_invalid",    HttpStatus.GONE),
    /** Password reset was attempted for an account that has no password to reset
     *  (MSME / Udyam login, Google sign-in) or for a non-admin role. */
    PASSWORD_RESET_NOT_ALLOWED("password_reset_not_allowed", HttpStatus.FORBIDDEN),

    /** Rasterizer itself crashed (native lib failure, OOM, etc.) - NOT for client-bad PDFs.
     *  Corrupted / encrypted / image-only PDFs use UNSUPPORTED_DOCUMENT_FORMAT (400) instead. */
    PDF_PROCESSING_ERROR       ("pdf_processing_error",       HttpStatus.INTERNAL_SERVER_ERROR),

    // ---- Location / External API errors ----
    /** GST verification via API Setu failed (network, auth, or invalid response). */
    GST_VERIFICATION_FAILED     ("gst_verification_failed",     HttpStatus.BAD_GATEWAY),
    /** FSSAI food license verification via the license lookup API failed (network, auth, or invalid response). */
    FSSAI_VERIFICATION_FAILED   ("fssai_verification_failed",   HttpStatus.BAD_GATEWAY),

    // ---- Shop / Manager / Assignment errors ----
    /** Shop not found. */
    SHOP_NOT_FOUND             ("shop_not_found",             HttpStatus.NOT_FOUND),
    /** Shop create/update rejected: the owner already has a shop whose name is
     *  the same as — or a word-subset of — the requested name. */
    DUPLICATE_SHOP             ("duplicate_shop",             HttpStatus.CONFLICT),
    /** Upload rejected: identical file bytes are already filed under another
     *  shop belonging to the same account. */
    DUPLICATE_DOCUMENT         ("duplicate_document",         HttpStatus.CONFLICT),
    /** Manager not found. */
    MANAGER_NOT_FOUND          ("manager_not_found",          HttpStatus.NOT_FOUND),
    /** User not found. */
    USER_NOT_FOUND             ("user_not_found",             HttpStatus.NOT_FOUND),
    /** Document not found. */
    DOCUMENT_NOT_FOUND         ("document_not_found",         HttpStatus.NOT_FOUND),
    /** Assignment not found. */
    ASSIGNMENT_NOT_FOUND       ("assignment_not_found",       HttpStatus.NOT_FOUND),

    /** Wizard business profile not found. */
    WIZARD_PROFILE_NOT_FOUND   ("wizard_profile_not_found",   HttpStatus.NOT_FOUND),

    /** Duplicate manager-shop assignment. */
    DUPLICATE_ASSIGNMENT       ("duplicate_assignment",       HttpStatus.CONFLICT),

    /** Unauthorized access. */
    UNAUTHORIZED               ("unauthorized",               HttpStatus.UNAUTHORIZED),
    /** Forbidden role or resource access. */
    FORBIDDEN                  ("forbidden",                  HttpStatus.FORBIDDEN),

    /** View token expired or invalid. */
    VIEW_TOKEN_EXPIRED         ("view_token_expired",         HttpStatus.GONE),
    /** View token already used (one-time use). */
    VIEW_TOKEN_USED            ("view_token_used",            HttpStatus.GONE),

    /** Unhandled / unexpected exception. */
    INTERNAL_ERROR             ("internal_error",             HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final HttpStatus httpStatus;

    FailureCode(String code, HttpStatus httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public String getCode() { return code; }
    public HttpStatus getHttpStatus() { return httpStatus; }

    /** Lookup by stable code string; returns {@code null} if unknown. */
    public static FailureCode fromCode(String code) {
        if (code == null) return null;
        for (FailureCode fc : values()) {
            if (fc.code.equalsIgnoreCase(code)) return fc;
        }
        return null;
    }
}
