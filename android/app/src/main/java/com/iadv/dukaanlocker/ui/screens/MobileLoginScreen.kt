package com.iadv.dukaanlocker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.api.MobileLoginSendOtpResponse
import com.iadv.dukaanlocker.ui.components.FieldErrorText
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import androidx.compose.ui.graphics.Color
import com.iadv.dukaanlocker.ui.theme.AppColors
import com.iadv.dukaanlocker.ui.theme.BrandDark
import kotlinx.coroutines.delay

/**
 * Mobile-number login for account holders.
 *
 * Flow: enter registered mobile + password -> login.
 * If the account is not set up yet (password not changed), falls back to OTP + set-password.
 */
@Composable
fun MobileLoginScreen(
    colors: AppColors,
    lang: String,
    setupUrl: String?,
    onLoginByMobile: (mobile: String, password: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, _, onResult -> onResult(false, null) },
    onSendOtp: (mobile: String, onResult: (Boolean, String?, MobileLoginSendOtpResponse?) -> Unit) -> Unit,
    onVerifyAndSetPassword: (mobile: String, otp: String, password: String, confirmPassword: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onDone: (success: Boolean) -> Unit,
    onBack: () -> Unit
) {
    var step by remember { mutableStateOf("login") } // login | otp | setPassword
    var mobile by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var mobileError by remember { mutableStateOf(false) }
    var otpError by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf(false) }
    var confirmPasswordError by remember { mutableStateOf(false) }

    var isChecking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    // Server-driven rate-limit state, mirrored so the resend control can show a
    // live countdown instead of letting the user tap into a 429.
    var waitSeconds by remember { mutableIntStateOf(0) }
    var isLocked by remember { mutableStateOf(false) }
    var remainingSends by remember { mutableIntStateOf(-1) }
    var passwordChangeRequired by remember { mutableStateOf(false) }

    val isWaiting = waitSeconds > 0
    val lockedActive = isLocked && waitSeconds > 0

    val focusManager = LocalFocusManager.current
    val mobileFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        mobileFocusRequester.requestFocus()
    }

    LaunchedEffect(isWaiting) {
        while (waitSeconds > 0) {
            delay(1000)
            waitSeconds -= 1
        }
    }
    LaunchedEffect(waitSeconds) {
        if (waitSeconds == 0) {
            isLocked = false
            remainingSends = -1
        }
    }

    fun applyRateLimit(response: MobileLoginSendOtpResponse?) {
        if (response == null) return
        waitSeconds = response.resendAvailableInSeconds ?: 0
        passwordChangeRequired = response.passwordChangeRequired
        if (response.remainingSends != null && response.remainingSends >= 0) {
            remainingSends = response.remainingSends
        }
    }

    fun requestOtp(isResend: Boolean) {
        isChecking = true
        message = null
        isError = false
        onSendOtp(mobile.trim()) { success, msg, response ->
            isChecking = false
            applyRateLimit(response)
            if (success) {
                focusManager.clearFocus(force = true)
                step = "otp"
                otp = ""
                otpError = false
                message = msg
                isError = false
            } else {
                if (response == null && !isResend) mobileError = true
                isError = true
                message = msg ?: AppStrings.get(lang, "Could not send OTP. Please try again.")
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    AppStrings.get(lang, "Login with Mobile Number"),
                    fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    when (step) {
                        "login" -> AppStrings.get(lang, "Enter your registered mobile number and password")
                        "otp" -> AppStrings.get(lang, "Enter the OTP sent to your mobile")
                        else -> AppStrings.get(lang, "Choose a new password")
                    },
                    fontSize = 12.sp, color = colors.textSecondary
                )
            }

            val focusManager = LocalFocusManager.current
            OutlinedTextField(
                value = mobile,
                onValueChange = {
                    mobile = it.filter { ch -> ch.isDigit() }.take(10)
                    mobileError = false
                    message = null
                    isError = false
                },
                label = { Text(AppStrings.get(lang, "Mobile Number"), color = colors.textSecondary) },
                placeholder = { Text("9876543210", color = colors.textSecondary.copy(alpha = 0.4f)) },
                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp)) },
                isError = mobileError,
                supportingText = if (mobileError) {{
                    FieldErrorText(AppStrings.get(lang, "Enter the 10-digit registered mobile number"), colors)
                }} else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus(force = true) }),
                singleLine = true,
                enabled = (step == "login" || step == "otp") && !isChecking,
                modifier = Modifier.fillMaxWidth().focusRequester(mobileFocusRequester),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary, unfocusedBorderColor = colors.border,
                    focusedLabelColor = colors.primary, cursorColor = colors.primary
                ),
                shape = RoundedCornerShape(12.dp)
            )

            when (step) {
                "login" -> {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            passwordError = false
                            message = null
                            isError = false
                        },
                        label = { Text(AppStrings.get(lang, "Password"), color = colors.textSecondary) },
                        placeholder = { Text(AppStrings.get(lang, "Enter your password"), color = colors.textSecondary.copy(alpha = 0.4f), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (passwordVisible) AppStrings.get(lang, "Hide password") else AppStrings.get(lang, "Show password"),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = passwordError,
                        supportingText = if (passwordError) {{
                            FieldErrorText(AppStrings.get(lang, "Password is required"), colors)
                        }} else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(force = true) }),
                        singleLine = true,
                        enabled = !isChecking,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary, unfocusedBorderColor = colors.border,
                            focusedLabelColor = colors.primary, cursorColor = colors.primary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                "otp" -> OutlinedTextField(
                    value = otp,
                    onValueChange = {
                        otp = it.filter { ch -> ch.isDigit() }.take(6)
                        otpError = false
                        message = null
                        isError = false
                    },
                    label = { Text(AppStrings.get(lang, "OTP"), color = colors.textSecondary) },
                    placeholder = { Text(AppStrings.get(LocalAppLanguage.current, "6-digit OTP"), color = colors.textSecondary.copy(alpha = 0.4f)) },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp)) },
                    isError = otpError,
                    supportingText = if (otpError) {{
                        FieldErrorText(AppStrings.get(lang, "Enter the 6-digit OTP"), colors)
                    }} else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus(force = true) }),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary, unfocusedBorderColor = colors.border,
                        focusedLabelColor = colors.primary, cursorColor = colors.primary
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                else -> {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            passwordError = false
                            confirmPasswordError = false
                            message = null
                            isError = false
                        },
                        label = { Text(AppStrings.get(lang, "New Password"), color = colors.textSecondary) },
                        placeholder = { Text(AppStrings.get(lang, "Enter your password"), color = colors.textSecondary.copy(alpha = 0.4f), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (passwordVisible) AppStrings.get(lang, "Hide password") else AppStrings.get(lang, "Show password"),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = passwordError,
                        supportingText = if (passwordError) {{
                            FieldErrorText(AppStrings.get(lang, "Use 8+ characters with upper, lower, number & symbol"), colors)
                        }} else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus(force = true) }),
                        singleLine = true,
                        enabled = !isChecking,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary, unfocusedBorderColor = colors.border,
                            focusedLabelColor = colors.primary, cursorColor = colors.primary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            confirmPasswordError = false
                            message = null
                            isError = false
                        },
                        label = { Text(AppStrings.get(lang, "Confirm Password"), color = colors.textSecondary) },
                        placeholder = { Text(AppStrings.get(lang, "Re-enter your password"), color = colors.textSecondary.copy(alpha = 0.4f)) },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp)) },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = confirmPasswordError,
                        supportingText = if (confirmPasswordError) {{
                            FieldErrorText(AppStrings.get(lang, "Passwords do not match"), colors)
                        }} else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(force = true) }),
                        singleLine = true,
                        enabled = !isChecking,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary, unfocusedBorderColor = colors.border,
                            focusedLabelColor = colors.primary, cursorColor = colors.primary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            if (!message.isNullOrBlank()) {
                Text(
                    text = message!!,
                    fontSize = 12.sp,
                    color = if (isError) colors.error else colors.primary,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    when (step) {
                        "login" -> {
                            mobileError = mobile.length != 10
                            passwordError = password.isBlank()
                            if (!mobileError && !passwordError) {
                                isChecking = true
                                message = null
                                isError = false
                                onLoginByMobile(mobile.trim(), password) { success, msg ->
                                    isChecking = false
                                    if (success) {
                                        onDone(true)
                                    } else {
                                        val m = msg ?: "Login failed."
                                        val needsSetup = m.contains("not set up", ignoreCase = true) || m.contains("ACCOUNT_NOT_SETUP", ignoreCase = true)
                                        if (needsSetup) {
                                            step = "otp"
                                            password = ""
                                            confirmPassword = ""
                                            otp = ""
                                            message = "Account not set up. Verify OTP to set your password."
                                            isError = false
                                            requestOtp(isResend = false)
                                        } else {
                                            isError = true
                                            message = m
                                        }
                                    }
                                }
                            }
                        }
                        "otp" -> {
                            otpError = otp.length != 6
                            if (!otpError) {
                                focusManager.clearFocus(force = true)
                                step = "setPassword"
                                message = null
                                isError = false
                            }
                        }
                        else -> {
                            passwordError = password.length < 8
                            confirmPasswordError = confirmPassword != password || confirmPassword.isEmpty()
                            if (!passwordError && !confirmPasswordError) {
                                isChecking = true
                                message = null
                                isError = false
                                onVerifyAndSetPassword(mobile.trim(), otp, password, confirmPassword) { success, msg ->
                                    isChecking = false
                                    if (success) {
                                        onDone(true)
                                    } else {
                                        isError = true
                                        message = msg ?: AppStrings.get(lang, "Could not set password. Please try again.")
                                    }
                                }
                            }
                        }
                    }
                },
                enabled = !isChecking,
                colors = ButtonDefaults.buttonColors(
                    // Light mode matches the Get Started button: the dark nav
                    // bar colour. Dark mode stays gold.
                    containerColor = if (colors.isDark) colors.primary else BrandDark,
                    contentColor = if (colors.isDark) colors.textOnPrimary else Color.White,
                    disabledContainerColor = if (colors.isDark) colors.primary.copy(alpha = 0.35f) else BrandDark.copy(alpha = 0.35f),
                    disabledContentColor = if (colors.isDark) colors.background.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = if (colors.isDark) colors.textOnPrimary else Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Default.Lock, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when (step) {
                            "login" -> AppStrings.get(lang, "Sign In")
                            "otp" -> AppStrings.get(lang, "VERIFY OTP")
                            else -> AppStrings.get(lang, "SAVE NEW PASSWORD")
                        },
                        fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp
                    )
                }
            }

            if (step == "login") {
                TextButton(onClick = {
                    mobileError = mobile.length != 10
                    if (!mobileError) {
                        step = "otp"
                        otp = ""
                        message = null
                        isError = false
                        requestOtp(isResend = false)
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(AppStrings.get(LocalAppLanguage.current, "First time / forgot password? Verify OTP"), fontSize = 12.sp, color = colors.textSecondary)
                }
            }

            // Resend lives on the OTP step.
            if (step == "otp") {
                OutlinedButton(
                    onClick = { if (!isChecking && !isWaiting) requestOtp(isResend = true) },
                    enabled = !isChecking && !isWaiting,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.primary,
                        disabledContentColor = colors.textSecondary.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = colors.primary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (isWaiting) String.format(AppStrings.get(lang, "Resend in %s"), formatCountdown(waitSeconds)) else AppStrings.get(lang, "RESEND OTP"),
                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.5.sp
                        )
                    }
                }
            }

            if (step == "otp" && isWaiting) {
                Text(
                    text = if (lockedActive) {
                        String.format(AppStrings.get(lang, "Too many attempts. Try again in %s"), formatCountdown(waitSeconds))
                    } else {
                        String.format(AppStrings.get(lang, "Resend OTP in %s"), formatCountdown(waitSeconds))
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (lockedActive) colors.error else colors.textSecondary,
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (step == "otp" && remainingSends in 1..2) {
                Text(
                    text = String.format(AppStrings.get(lang, "%d resend(s) left before a 10 minute lockout"), remainingSends),
                    fontSize = 12.sp,
                    color = colors.error,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (step == "otp") {
                TextButton(
                    onClick = {
                        focusManager.clearFocus(force = true)
                        step = "mobile"
                        message = null
                        isError = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(AppStrings.get(lang, "Change mobile number"), fontSize = 12.sp, color = colors.textSecondary)
                }
            } else if (step == "setPassword") {
                TextButton(
                    onClick = {
                        focusManager.clearFocus(force = true)
                        step = "otp"
                        message = null
                        isError = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(AppStrings.get(lang, "Change OTP"), fontSize = 12.sp, color = colors.textSecondary)
                }
            }
        }
    }
}
