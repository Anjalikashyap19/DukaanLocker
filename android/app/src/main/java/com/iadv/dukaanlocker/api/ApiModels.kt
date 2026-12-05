package com.iadv.dukaanlocker.api

import com.google.gson.annotations.SerializedName

// ── Authentication ───────────────────────────────────────────────────────────

data class RegisterRequest(
    @SerializedName("userName") val userName: String,
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("emailId") val emailId: String,
    @SerializedName("password") val password: String
)

data class LoginRequest(
    @SerializedName("emailId") val emailId: String,
    @SerializedName("password") val password: String
)

data class MobileLoginRequest(
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("password") val password: String
)

data class AuthResponse(
    @SerializedName("token") val token: String,
    @SerializedName("tokenType") val tokenType: String,
    @SerializedName("userId") val userId: Long,
    @SerializedName("userName") val userName: String,
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("emailId") val emailId: String,
    @SerializedName("role") val role: String,
    @SerializedName("managerCode") val managerCode: String? = null,
    @SerializedName("dlId") val dlId: String? = null,
    @SerializedName("certificatePdfUrl") val certificatePdfUrl: String? = null,
    @SerializedName("shopId") val shopId: Long? = null,
    @SerializedName("shopName") val shopName: String? = null
)

// ── Shops (Businesses) ──────────────────────────────────────────────────────

data class CreateShopRequest(
    @SerializedName("shopName") val shopName: String,
    @SerializedName("ownerName") val ownerName: String,
    @SerializedName("mobile") val mobile: String,
    @SerializedName("category") val category: String,
    @SerializedName("scale") val scale: String,
    @SerializedName("state") val state: String,
    @SerializedName("city") val city: String,
    @SerializedName("branchName") val branchName: String? = null,
    @SerializedName("address") val address: String? = null,
    @SerializedName("pincode") val pincode: String? = null
)

data class UpdateShopRequest(
    @SerializedName("shopName") val shopName: String? = null,
    @SerializedName("ownerName") val ownerName: String? = null,
    @SerializedName("mobile") val mobile: String? = null,
    @SerializedName("category") val category: String? = null,
    @SerializedName("scale") val scale: String? = null,
    @SerializedName("state") val state: String? = null,
    @SerializedName("city") val city: String? = null,
    @SerializedName("branchName") val branchName: String? = null,
    @SerializedName("address") val address: String? = null,
    @SerializedName("pincode") val pincode: String? = null
)

data class ShopResponse(
    @SerializedName("id") val id: Long,
    @SerializedName("shopName") val shopName: String,
    @SerializedName("ownerName") val ownerName: String,
    @SerializedName("mobile") val mobile: String,
    @SerializedName("category") val category: String,
    @SerializedName("scale") val scale: String,
    @SerializedName("state") val state: String,
    @SerializedName("city") val city: String,
    @SerializedName("branchName") val branchName: String?,
    @SerializedName("address") val address: String?,
    @SerializedName("pincode") val pincode: String?,
    @SerializedName("ownerUserId") val ownerUserId: Long,
    @SerializedName("ownerEmail") val ownerEmail: String?,
    @SerializedName("primary") val isPrimary: Boolean = false,
    @SerializedName("createdAt") val createdAt: String?,
    @SerializedName("updatedAt") val updatedAt: String?
)

// ── Documents ────────────────────────────────────────────────────────────────

data class DocumentResponse(
    @SerializedName("id") val id: Long,
    @SerializedName("shopId") val shopId: Long,
    @SerializedName("documentType") val documentType: String,
    @SerializedName("fileName") val fileName: String?,
    @SerializedName("fileUrl") val fileUrl: String?,
    @SerializedName("documentNumber") val documentNumber: String?,
    @SerializedName("kindOfBusiness") val kindOfBusiness: String? = null,
    @SerializedName("issueDate") val issueDate: String?,
    @SerializedName("expiryDate") val expiryDate: String?,
    @SerializedName("status") val status: String,
    @SerializedName("version") val version: Int,
    @SerializedName("uploadedAt") val uploadedAt: String?,
    @SerializedName("updatedAt") val updatedAt: String?
)

// ── Managers ─────────────────────────────────────────────────────────────────

data class CreateManagerRequest(
    @SerializedName("userName") val userName: String,
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("emailId") val emailId: String,
    @SerializedName("password") val password: String? = null
)

data class ManagerResponse(
    @SerializedName("id") val id: Long,
    @SerializedName("userName") val userName: String,
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("emailId") val emailId: String,
    @SerializedName("managerCode") val managerCode: String?,
    @SerializedName("role") val role: String,
    @SerializedName("enabled") val enabled: Boolean,
    @SerializedName("createdByAdminId") val createdByAdminId: Long?,
    @SerializedName("createdAt") val createdAt: String?,
    @SerializedName("updatedAt") val updatedAt: String?
)

data class ManagerCodeLoginRequest(
    @SerializedName("managerCode") val managerCode: String
)

data class GoogleRegisterRequest(
    @SerializedName("firebaseUid") val firebaseUid: String,
    @SerializedName("userName") val userName: String,
    @SerializedName("emailId") val emailId: String,
    @SerializedName("idToken") val idToken: String,
    @SerializedName("mobileNumber") val mobileNumber: String? = null
)

data class BiometricLoginRequest(
    @SerializedName("userId") val userId: Long,
    @SerializedName("emailId") val emailId: String,
    @SerializedName("token") val token: String
)

// ── Business Profile ─────────────────────────────────────────────────────────

data class BusinessProfileRequest(
    @SerializedName("businessCount") val businessCount: String,
    @SerializedName("crossCategory") val crossCategory: Boolean = false,
    @SerializedName("multipleBranches") val multipleBranches: Boolean = false,
    @SerializedName("operationScope") val operationScope: String,
    @SerializedName("businessPresence") val businessPresence: String
)

data class BusinessProfileResponse(
    @SerializedName("id") val id: Long,
    @SerializedName("userId") val userId: Long,
    @SerializedName("businessCount") val businessCount: String,
    @SerializedName("crossCategory") val crossCategory: Boolean,
    @SerializedName("multipleBranches") val multipleBranches: Boolean,
    @SerializedName("operationScope") val operationScope: String,
    @SerializedName("businessPresence") val businessPresence: String,
    @SerializedName("createdAt") val createdAt: String?,
    @SerializedName("updatedAt") val updatedAt: String?
)

// ── Error Response (matches backend FssaiErrorResponse) ──────────────────────

data class ErrorResponse(
    @SerializedName("status") val status: Int = 0,
    @SerializedName("code") val code: String? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("details") val details: List<String>? = null,
    @SerializedName("timestamp") val timestamp: String? = null,
    // Rate-limit metadata; absent on every non-throttled error.
    @SerializedName("retryAfterSeconds") val retryAfterSeconds: Int? = null,
    @SerializedName("remainingSends") val remainingSends: Int? = null,
    @SerializedName("otpLocked") val otpLocked: Boolean? = null
)

// ── Udyam (MSME) Verification ──────────────────────────────────────────

data class UdyamInitResponse(
    @SerializedName("sessionId") val sessionId: String,
    @SerializedName("captchaBase64") val captchaBase64: String,
    @SerializedName("message") val message: String?
)

data class UdyamVerifyRequest(
    @SerializedName("sessionId") val sessionId: String,
    @SerializedName("udyamNumber") val udyamNumber: String,
    @SerializedName("captchaText") val captchaText: String
)

data class UdyamVerifyResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("pdfUrl") val pdfUrl: String?,
    @SerializedName("certificateHtml") val certificateHtml: String?,
    @SerializedName("udyamNumber") val udyamNumber: String?,
    @SerializedName("errorMessage") val errorMessage: String?
)

data class RegisterWithMsmeRequest(
    @SerializedName("msmeNumber") val msmeNumber: String,
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("sessionId") val sessionId: String,
    @SerializedName("captchaText") val captchaText: String,
    @SerializedName("emailId") val emailId: String? = null
)

data class MsmeAuthResponse(
    @SerializedName("token") val token: String,
    @SerializedName("tokenType") val tokenType: String,
    @SerializedName("userId") val userId: Long,
    @SerializedName("userName") val userName: String,
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("emailId") val emailId: String,
    @SerializedName("role") val role: String,
    @SerializedName("certificatePdfUrl") val certificatePdfUrl: String?,
    @SerializedName("udyamNumber") val udyamNumber: String?,
    @SerializedName("enterpriseName") val enterpriseName: String?,
    @SerializedName("entrepreneurName") val entrepreneurName: String?,
    @SerializedName("shopId") val shopId: Long?,
    @SerializedName("shopName") val shopName: String?,
    @SerializedName("shopCategory") val shopCategory: String?,
    @SerializedName("shopState") val shopState: String?,
    @SerializedName("shopCity") val shopCity: String?,
    @SerializedName("shopAddress") val shopAddress: String?,
    @SerializedName("dlId") val dlId: String? = null
)

private val sharedGson = com.google.gson.Gson()

fun <T> retrofit2.Response<T>.parseErrorMessage(): String {
    val body = errorBody()?.string()
    if (body != null) {
        try {
            val err = sharedGson.fromJson(body, ErrorResponse::class.java)
            if (!err.message.isNullOrBlank()) return err.message
        } catch (_: Exception) {}
    }
    return message()
}

/**
 * Rate-limit state carried by the OTP send endpoint.
 *
 * @property retryAfterSeconds seconds until another send is permitted; 0 when the
 *           response carried no limit metadata (e.g. the wrong-OTP ceiling, which is
 *           a different limit entirely and is not surfaced as a resend timer).
 * @property remainingSends sends left before the hard lockout; 0 while locked.
 * @property locked true for the 10-minute lockout, false for the 2-minute resend
 *           cooldown. Sent explicitly by the server so the UI can use different copy
 *           and styling for each state.
 */
data class RateLimitInfo(
    val retryAfterSeconds: Int = 0,
    val remainingSends: Int = 0,
    val locked: Boolean = false
)

/**
 * Extracts rate-limit metadata from a throttled response, falling back to a plain
 * message parse. Returns null when the failure is not a rate limit, so callers can
 * tell "wait" apart from "this was never going to work".
 */
fun <T> retrofit2.Response<T>.parseRateLimit(): RateLimitInfo? {
    if (code() != 429) return null
    val body = errorBody()?.string() ?: return null
    return try {
        val err = sharedGson.fromJson(body, ErrorResponse::class.java)
        val retry = err.retryAfterSeconds ?: 0
        if (retry <= 0) null
        else RateLimitInfo(retry, err.remainingSends ?: 0, err.otpLocked ?: false)
    } catch (_: Exception) {
        null
    }
}

/**
 * Parses an error body exactly once into both the human-readable message and the
 * rate-limit metadata.
 *
 * `errorBody()?.string()` drains and closes the underlying stream, so the message and
 * the limit cannot be read by two separate parse calls — the second one would come back
 * empty. This reads the body a single time and derives both values from it.
 */
fun <T> retrofit2.Response<T>.parseOtpError(): ParsedOtpError {
    val body = errorBody()?.string()
    val err = body?.let {
        try {
            sharedGson.fromJson(it, ErrorResponse::class.java)
        } catch (_: Exception) {
            null
        }
    }
    val parsedMessage = err?.message?.takeIf { it.isNotBlank() } ?: message()
    val limit = if (code() == 429) {
        val retry = err?.retryAfterSeconds ?: 0
        if (retry > 0) RateLimitInfo(retry, err?.remainingSends ?: 0, err?.otpLocked ?: false) else null
    } else {
        null
    }
    return ParsedOtpError(parsedMessage, limit)
}

/** An error body reduced to the two things the OTP screen needs to react to. */
data class ParsedOtpError(
    val message: String,
    val limit: RateLimitInfo?
)

// ── MSME (Udyam) number + OTP login ───────────────────────────────────────

data class MsmeOtpRequest(
    @SerializedName("msmeNumber") val msmeNumber: String
)

data class MsmeOtpVerifyRequest(
    @SerializedName("msmeNumber") val msmeNumber: String,
    @SerializedName("otp") val otp: String
)

data class MsmeOtpResponse(
    @SerializedName("requestId") val requestId: String?,
    @SerializedName("message") val message: String?,
    // Rate-limit state so the UI can run a countdown instead of guessing.
    @SerializedName("resendAvailableInSeconds") val resendAvailableInSeconds: Int? = null,
    @SerializedName("remainingSends") val remainingSends: Int? = null
)

// ── Owner password reset (forgot password) ───────────────────────────────

/**
 * Step 1: ask for an OTP against a registered owner mobile number. The email typed
 * on the sign-in form travels with it, and the server only sends when the two
 * belong to the same account.
 */
data class ForgotPasswordRequest(
    @SerializedName("emailId") val emailId: String,
    @SerializedName("mobileNumber") val mobileNumber: String
)

/** The email typed on the sign-in form, looked up against resettable accounts. */
data class MobileHintRequest(
    @SerializedName("emailId") val emailId: String
)

/**
 * Answer to the sign-in screen's email lookup. `registered` is the gate: the reset
 * flow only opens when it is true. The tail is only ever the last three digits, and
 * only for accounts that can actually reset a password.
 */
data class MobileHintResponse(
    @SerializedName("mobileEnding") val mobileEnding: String? = null,
    /**
     * Null means the backend answered without the flag at all — a server older than
     * the email gate. Such a server still returns [mobileEnding] only for an account
     * that may reset, so the caller falls back to `mobileEnding != null` instead of
     * assuming the address is registered.
     */
    @SerializedName("registered") val registered: Boolean? = null
)

/**
 * What the sign-in screen needs from a hint lookup, with the three outcomes kept
 * apart: found an account, found nothing, or could not ask (throttled/offline).
 * Collapsing them would tell a rate-limited user their email is not registered.
 */
data class MobileHintResult(
    val registered: Boolean = false,
    val mobileEnding: String? = null,
    /** Seconds until another lookup is allowed; 0 when not throttled. */
    val retryAfterSeconds: Int = 0,
    /** True when the lookup never reached the server (network/5xx). */
    val failed: Boolean = false
)

/** Step 2: verify the OTP and store the new password, for the same email/mobile pair. */
data class ResetPasswordRequest(
    @SerializedName("emailId") val emailId: String,
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("otp") val otp: String,
    @SerializedName("password") val password: String
)

/**
 * Sent by both `forgot-password` and `reset-password`'s send step. Fields mirror
 * [MsmeOtpResponse] because both flows share the same server-side OTP machinery;
 * `message` is deliberately opaque (it never confirms whether the mobile is a
 * registered owner account).
 */
data class OtpSendResponse(
    @SerializedName("requestId") val requestId: String?,
    @SerializedName("message") val message: String?,
    @SerializedName("resendAvailableInSeconds") val resendAvailableInSeconds: Int? = null,
    @SerializedName("remainingSends") val remainingSends: Int? = null
)

data class MessageResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String?
)

// ── Mobile login (OTP + set password) ────────────────────────────────────────

/** Step 1: send OTP to a registered mobile number. */
data class MobileLoginSendOtpRequest(
    @SerializedName("mobileNumber") val mobileNumber: String
)

/** Step 1 response: whether an account exists and whether it needs a password set. */
data class MobileLoginSendOtpResponse(
    @SerializedName("sent") val sent: Boolean = false,
    @SerializedName("passwordChangeRequired") val passwordChangeRequired: Boolean = false,
    @SerializedName("message") val message: String?,
    @SerializedName("remainingSends") val remainingSends: Int? = null,
    @SerializedName("resendAvailableInSeconds") val resendAvailableInSeconds: Int? = null,
    @SerializedName("devOtp") val devOtp: String? = null
)

/** Step 2: verify OTP + set a new password. */
data class MobileLoginSetPasswordRequest(
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("otp") val otp: String,
    @SerializedName("password") val password: String,
    @SerializedName("confirmPassword") val confirmPassword: String,
    @SerializedName("setupUrl") val setupUrl: String? = null
)

/** Step 2 response: JWT on success so the user lands straight in the app. */
data class MobileLoginSetPasswordResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String?,
    @SerializedName("token") val token: String?,
    @SerializedName("tokenType") val tokenType: String?,
    @SerializedName("userId") val userId: Long?,
    @SerializedName("userName") val userName: String?,
    @SerializedName("mobileNumber") val mobileNumber: String?,
    @SerializedName("emailId") val emailId: String?,
    @SerializedName("role") val role: String?
)

// ── Verified account contact changes ────────────────────────────────────────

data class EmailVerificationRequest(
    @SerializedName("email") val email: String
)

data class EmailUpdateRequest(
    @SerializedName("email") val email: String,
    @SerializedName("code") val code: String
)

data class MobileVerificationRequest(
    @SerializedName("mobile") val mobile: String
)

data class MobileUpdateRequest(
    @SerializedName("mobile") val mobile: String,
    @SerializedName("otp") val otp: String
)

data class ContactStatusResponse(
    @SerializedName("emailId") val emailId: String? = null,
    @SerializedName("mobileNumber") val mobileNumber: String? = null,
    @SerializedName("emailPending") val emailPending: Boolean = false,
    @SerializedName("mobilePending") val mobilePending: Boolean = false,
    @SerializedName("requestId") val requestId: String? = null,
    @SerializedName("resendAvailableInSeconds") val resendAvailableInSeconds: Int? = null,
    @SerializedName("remainingSends") val remainingSends: Int? = null,
    @SerializedName("devOtp") val devOtp: String? = null
)

// ── GST Verification ─────────────────────────────────────────────────────

data class GstVerificationResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("gstin") val gstin: String?,
    @SerializedName("legalName") val legalName: String?,
    @SerializedName("tradeName") val tradeName: String?,
    @SerializedName("registrationDate") val registrationDate: String?,
    @SerializedName("status") val status: String?,
    @SerializedName("state") val state: String?,
    @SerializedName("constitutionOfBusiness") val constitutionOfBusiness: String?,
    @SerializedName("principalPlaceAddress") val principalPlaceAddress: String?,
    @SerializedName("centralJurisdiction") val centralJurisdiction: String?,
    @SerializedName("periodOfValidity") val periodOfValidity: String?,
    @SerializedName("typeOfRegistration") val typeOfRegistration: String?,
    @SerializedName("pdfUrl") val pdfUrl: String?,
    @SerializedName("certificateHtml") val certificateHtml: String?,
    @SerializedName("errorMessage") val errorMessage: String?
)

data class GstFetchRequest(
    @SerializedName("shopId") val shopId: String,
    @SerializedName("gstin") val gstin: String
)

data class UdyamFetchRequest(
    @SerializedName("shopId") val shopId: String,
    @SerializedName("udyamNumber") val udyamNumber: String,
    @SerializedName("sessionId") val sessionId: String,
    @SerializedName("captchaText") val captchaText: String
)

// ── FSSAI Food License Verification ─────────────────────────────────────

data class FssaiFetchRequest(
    @SerializedName("shopId") val shopId: String,
    @SerializedName("licenseNumber") val licenseNumber: String
)

data class FssaiVerificationResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("licenseNumber") val licenseNumber: String?,
    @SerializedName("companyName") val companyName: String?,
    @SerializedName("contactPerson") val contactPerson: String?,
    @SerializedName("kindOfBusiness") val kindOfBusiness: String?,
    @SerializedName("licenseCategory") val licenseCategory: String?,
    @SerializedName("status") val status: String?,
    @SerializedName("licenseActive") val licenseActive: Boolean?,
    @SerializedName("state") val state: String?,
    @SerializedName("district") val district: String?,
    @SerializedName("address") val address: String?,
    @SerializedName("pincode") val pincode: String?,
    @SerializedName("expiryDate") val expiryDate: String?,
    @SerializedName("pdfUrl") val pdfUrl: String?,
    @SerializedName("certificateHtml") val certificateHtml: String?,
    @SerializedName("errorMessage") val errorMessage: String?
)

// ── Notifications ─────────────────────────────────────────────────────────

data class NotificationItem(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String,
    @SerializedName("body") val body: String,
    @SerializedName("type") val type: String,
    @SerializedName("category") val category: String? = null,
    @SerializedName("referenceId") val referenceId: Long?,
    @SerializedName("metadata") val metadata: String?,
    @SerializedName("read") val isRead: Boolean,
    @SerializedName("createdAt") val createdAt: String?
)

data class UnreadCountResponse(
    @SerializedName("count") val count: Long
)

// ── FSSAI Compliance ───────────────────────────────────────────────────────

data class FssaComplianceStatus(
    @SerializedName("shopId") val shopId: Long,
    @SerializedName("shopName") val shopName: String,
    @SerializedName("branchName") val branchName: String?,
    @SerializedName("filed") val filed: Boolean,
    @SerializedName("filedDate") val filedDate: String?,
    @SerializedName("overdueDays") val overdueDays: Long,
    @SerializedName("fine") val fine: Int,
    @SerializedName("serviceCharge") val serviceCharge: Int,
    @SerializedName("totalPayable") val totalPayable: Int,
    @SerializedName("status") val status: String,
    @SerializedName("deadline") val deadline: String?
)

data class RenewalOrderItem(
    @SerializedName("id") val id: Long,
    @SerializedName("shopId") val shopId: Long,
    @SerializedName("shopName") val shopName: String? = null,
    @SerializedName("documentType") val documentType: String,
    @SerializedName("status") val status: String,
    @SerializedName("dlId") val dlId: String? = null,
    @SerializedName("notes") val notes: String? = null,
    @SerializedName("requestedAt") val requestedAt: String? = null,
    @SerializedName("completedAt") val completedAt: String? = null
)

data class CreateRenewalRequest(
    @SerializedName("shopId") val shopId: Long,
    @SerializedName("documentType") val documentType: String,
    @SerializedName("notes") val notes: String? = null
)

// ── Renewal Payments (Easebuzz) ──────────────────────────────────────────

data class PaymentCreateRequest(
    @SerializedName("shopId") val shopId: Long,
    @SerializedName("documentType") val documentType: String,
    @SerializedName("durationYears") val durationYears: Int,
    @SerializedName("kob") val kob: String? = null
)

data class FssaReturnPaymentRequest(
    @SerializedName("shopId") val shopId: Long,
    @SerializedName("financialYear") val financialYear: String? = null,
    @SerializedName("annualTurnover") val annualTurnover: Double? = null,
    @SerializedName("employeeCount") val employeeCount: Int? = null,
    @SerializedName("kindOfBusiness") val kindOfBusiness: String? = null,
    @SerializedName("foodCategory") val foodCategory: String? = null,
    @SerializedName("notes") val notes: String? = null
)

data class PaymentBreakdown(
    @SerializedName("subtotal") val subtotal: Double? = null,
    @SerializedName("govCharge") val govCharge: Double? = null,
    @SerializedName("serviceCharge") val serviceCharge: Double? = null,
    @SerializedName("gstAmount") val gstAmount: Double? = null,
    @SerializedName("penalty") val penalty: Double? = null,
    @SerializedName("totalAmount") val totalAmount: Double? = null,
    @SerializedName("gstRate") val gstRate: Int? = null
)

data class PaymentCreateResponse(
    @SerializedName("paymentId") val paymentId: Long? = null,
    @SerializedName("breakdown") val breakdown: PaymentBreakdown? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("currency") val currency: String? = null,
    @SerializedName("gateway") val gateway: String? = null,
    @SerializedName("gatewayOrderId") val gatewayOrderId: String? = null,
    @SerializedName("kob") val kob: String? = null,
    @SerializedName("gatewayCheckoutUrl") val gatewayCheckoutUrl: String? = null,
    @SerializedName("accessKey") val accessKey: String? = null,
    @SerializedName("payMode") val payMode: String? = null
)

data class PaymentStatusResponse(
    @SerializedName("paymentId") val paymentId: Long? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("totalAmount") val totalAmount: Double? = null,
    @SerializedName("currency") val currency: String? = null,
    @SerializedName("gatewayPaymentId") val gatewayPaymentId: String? = null,
    @SerializedName("renewalOrderId") val renewalOrderId: Long? = null
)

enum class PaymentStatus {
    PENDING, COMPLETED, FAILED
}

// ── Water Testing Payment Request ──────────────────────────────────────────

data class WaterTestingPaymentRequest(
    @SerializedName("shopId") val shopId: Long,
    @SerializedName("documentId") val documentId: Long? = null,
    @SerializedName("testType") val testType: String  // BASIC, CHEMICAL, MICROBIOLOGICAL
)

// ── Drug License Models ──────────────────────────────────────────

data class DrugLicenseVerificationResponse(
    @SerializedName("licenseNumber") val licenseNumber: String?,
    @SerializedName("licenseHolderName") val licenseHolderName: String?,
    @SerializedName("licenseForm") val licenseForm: String? = null,
    @SerializedName("kindOfBusiness") val kindOfBusiness: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("licenseActive") val licenseActive: Boolean? = null,
    @SerializedName("issueDate") val issueDate: String? = null,
    @SerializedName("expiryDate") val expiryDate: String? = null,
    @SerializedName("state") val state: String? = null,
    @SerializedName("premises") val premises: String? = null,
    @SerializedName("pdfUrl") val pdfUrl: String? = null,
    @SerializedName("certificateHtml") val certificateHtml: String? = null,
    @SerializedName("errorMessage") val errorMessage: String? = null,
    @SerializedName("success") val isSuccess: Boolean = false
)

data class DrugLicenseFetchRequest(
    @SerializedName("shopId") val shopId: String,
    @SerializedName("licenseNumber") val licenseNumber: String
)

// ── Location Search ──────────────────────────────────────────

data class LocationSearchResponse(
    @SerializedName("query") val query: String?,
    @SerializedName("suggestions") val suggestions: List<LocationSuggestion> = emptyList()
)

data class LocationSuggestion(
    @SerializedName("displayName") val displayName: String?,
    @SerializedName("fullAddress") val fullAddress: String?,
    @SerializedName("city") val city: String?,
    @SerializedName("state") val state: String?,
    @SerializedName("latitude") val lat: Double? = null,
    @SerializedName("longitude") val lon: Double? = null
)

// ── Location Search (proxied by backend) ───────────────────────

data class LocationSearchResponseProxy(
    @SerializedName("query") val query: String?,
    @SerializedName("suggestions") val suggestions: List<LocationSuggestion> = emptyList()
)

