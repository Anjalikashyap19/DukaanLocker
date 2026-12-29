package com.iadv.dukaanlocker.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.iadv.dukaanlocker.ui.components.appBackground
import com.iadv.dukaanlocker.ui.components.CircularBackButton
import com.iadv.dukaanlocker.ui.components.headerTintFade
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iadv.dukaanlocker.api.MobileHintResult
import com.iadv.dukaanlocker.api.MobileLoginSendOtpResponse
import com.iadv.dukaanlocker.api.RateLimitInfo
import com.iadv.dukaanlocker.R
import com.iadv.dukaanlocker.ui.components.FieldErrorText
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.theme.AppColors
import com.iadv.dukaanlocker.ui.theme.BrandDark
import com.iadv.dukaanlocker.ui.theme.LocalAppColors

@Composable
fun LoginScreen(
    onOwnerLogin: (email: String, password: String, onDone: (success: Boolean) -> Unit) -> Unit,
    onManagerLogin: (code: String, onDone: (success: Boolean) -> Unit) -> Unit,
    onRegister: () -> Unit,
    onRegisterWithMsme: (msmeNumber: String, mobile: String, sessionId: String, captchaText: String, onDone: () -> Unit) -> Unit = { _, _, _, _, onDone -> onDone() },
    onInitMsmeCaptcha: (onResult: (sessionId: String, captchaImage: String) -> Unit) -> Unit = { onResult -> onResult("", "") },
    onMsmeLoginRequest: (msmeNumber: String, onResult: (success: Boolean, message: String?, limit: RateLimitInfo?) -> Unit) -> Unit = { _, _ -> },
    onMsmeLoginVerify: (msmeNumber: String, otp: String, onResult: (success: Boolean, message: String?) -> Unit) -> Unit = { _, _, _ -> },
    onForgotPasswordRequest: (email: String, mobile: String, onResult: (success: Boolean, message: String?, limit: RateLimitInfo?) -> Unit) -> Unit = { _, _, _ -> },
    onForgotPasswordReset: (email: String, mobile: String, otp: String, password: String, onResult: (success: Boolean, message: String?) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onMobileHint: (email: String, onResult: (MobileHintResult) -> Unit) -> Unit = { _, onResult -> onResult(MobileHintResult(failed = true)) },
    onGoogleSignIn: () -> Unit = {},
    isGoogleSigningIn: Boolean = false,
    onBackToMain: () -> Unit,
    isBiometricLoginEnabled: Boolean = false,
    onBiometricLogin: () -> Unit = {},
    onMobileLoginTap: () -> Unit = {},
    onMobileLoginByPassword: (String, String, (Boolean, String?) -> Unit) -> Unit = { _, _, onResult -> onResult(false, null) },
    onMobileLoginSendOtp: (String, (Boolean, String?, MobileLoginSendOtpResponse?) -> Unit) -> Unit = { _, _ -> },
    onMobileLoginVerifyAndSetPassword: (String, String, String, String, (Boolean, String?) -> Unit) -> Unit = { _, _, _, _, _ -> }
) {
    val colors = LocalAppColors.current
    val lang = LocalAppLanguage.current
    var selectedView by remember { mutableStateOf<Any?>(null) }

    var biometricTriggered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (isBiometricLoginEnabled && !biometricTriggered) {
            biometricTriggered = true
            kotlinx.coroutines.delay(800)
            onBiometricLogin()
        }
    }

    var loginEmail by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var loginPasswordVisible by remember { mutableStateOf(false) }
    var loginIsChecking by remember { mutableStateOf(false) }
    var loginEmailError by remember { mutableStateOf(false) }
    var loginPasswordError by remember { mutableStateOf(false) }
    // Shown on the form when an action needs attention but has no field of its own
    // (today: tapping "forgot password?" without a registered email typed).
    var loginFormMessage by remember { mutableStateOf<String?>(null) }

    // Email that passed the server's registered-account check; the reset screen
    // carries it through both steps so the server can bind it to the mobile.
var resetEmail by remember { mutableStateOf("") }
var mobileEnding by remember { mutableStateOf<String?>(null) }
var setupUrl by remember { mutableStateOf<String?>(null) }
var isCheckingEmail by remember { mutableStateOf(false) }

    var accessCode by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf(false) }

    var showMobileLoginDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    // Swapping the auth view disposes the fields of the old one. Clearing focus first
    // keeps Compose's focus tree consistent (a field removed while focused can leave
    // an active parent with no focused child and crash the next tap).
    val authFocusManager = LocalFocusManager.current
    var ownerLockoutMs by remember { mutableStateOf(LoginRateLimiter.lockoutRemainingMs(context, LoginRateLimiter.OWNER)) }
    var managerLockoutMs by remember { mutableStateOf(LoginRateLimiter.lockoutRemainingMs(context, LoginRateLimiter.MANAGER)) }

    LaunchedEffect(ownerLockoutMs > 0L) {
        if (ownerLockoutMs <= 0L) return@LaunchedEffect
        while (ownerLockoutMs > 0L) {
            kotlinx.coroutines.delay(1000)
            ownerLockoutMs = LoginRateLimiter.lockoutRemainingMs(context, LoginRateLimiter.OWNER)
        }
    }
    LaunchedEffect(managerLockoutMs > 0L) {
        if (managerLockoutMs <= 0L) return@LaunchedEffect
        while (managerLockoutMs > 0L) {
            kotlinx.coroutines.delay(1000)
            managerLockoutMs = LoginRateLimiter.lockoutRemainingMs(context, LoginRateLimiter.MANAGER)
        }
    }

    fun validateAndLogin() {
        val emailInvalid = !isValidEmail(loginEmail)
        val passwordMissing = loginPassword.isBlank()
        loginEmailError = emailInvalid
        loginPasswordError = passwordMissing
        // Red field borders plus one inline warning in the "forgot password?" row.
        // The fields' own error lines stay hidden while it shows, so validating the
        // form cannot change its height and push LOGIN under the footer.
        loginFormMessage = when {
            emailInvalid -> AppStrings.get(lang, "Enter a valid email address")
            passwordMissing -> AppStrings.get(lang, "Password is required")
            else -> null
        }
        if (!loginEmailError && !loginPasswordError && ownerLockoutMs <= 0L) {
            loginIsChecking = true
            onOwnerLogin(loginEmail.trim(), loginPassword) { success ->
                loginIsChecking = false
                if (success) {
                    LoginRateLimiter.recordSuccess(context, LoginRateLimiter.OWNER)
                } else {
                    ownerLockoutMs = LoginRateLimiter.recordFailure(context, LoginRateLimiter.OWNER)
                }
            }
        }
    }

    // The keyboard counts as open when the IME inset is non-zero; the sign-in form then
    // trims itself down so only the email/password fields and the LOGIN button are shown.
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground(colors)
            .headerTintFade(colors)
            .navigationBarsPadding()
            .imePadding()
            // Real frosted glass: while the mobile-login popup is open the page
            // behind it is blurred, so the veil reads as glass, not a flat tint.
            .blur(
                radius = if (showMobileLoginDialog) 24.dp else 0.dp,
                edgeTreatment = BlurredEdgeTreatment.Unbounded
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .statusBarsPadding()
        ) {
            CircularBackButton(
                onClick = {
                    if (selectedView == null) {
                        onBackToMain()
                    } else {
                        authFocusManager.clearFocus(force = true)
                        selectedView = null
                        codeError = false
                        mobileEnding = null
                    }
                },
                modifier = Modifier.align(Alignment.TopStart)
            )
            Text(
                text = AppStrings.get(lang, "Login"),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val formViewportHeight = maxHeight
        AnimatedContent(
            // The sign-in form is the root of this screen; manager, MSME and forgot
            // password are one step deeper, so they slide in from the right and slide
            // back out to the left, matching the app's screen transitions.
            targetState = selectedView,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val forward = targetState != null
                val enter = slideInHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing)
                ) { width -> if (forward) width else -width } + fadeIn(
                    animationSpec = tween(240, easing = FastOutSlowInEasing)
                )
                val exit = fadeOut(
                    animationSpec = tween(120, easing = FastOutLinearInEasing)
                )
                enter togetherWith exit
            },
            label = "authViewTransition"
        ) { view ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // Scrolls only when the content is taller than the screen (small
                    // phones or large font size), so nothing hides behind the footer.
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (view != null) {
                    // Sub-views (manager, MSME, forgot password) have no page title above
                    // them, so keep a small gap under the top bar.
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Box(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (view) {
                        null -> LoginForm(
                            colors = colors,
                            lang = lang,
                            email = loginEmail,
                            onEmailChange = { loginEmail = it; loginEmailError = false; loginFormMessage = null },
                            emailError = loginEmailError,
                            password = loginPassword,
                            onPasswordChange = { loginPassword = it; loginPasswordError = false; loginFormMessage = null },
                            passwordVisible = loginPasswordVisible,
                            onTogglePasswordVisible = { loginPasswordVisible = !loginPasswordVisible },
                            passwordError = loginPasswordError,
                            isChecking = loginIsChecking,
                            // The server-side "is this email registered?" check has no
                            // visible effect today other than blocking a second tap.
                            isCheckingEmail = isCheckingEmail,
                            compact = imeVisible,
                            minHeight = formViewportHeight,
                            lockoutRemainingMs = ownerLockoutMs,
                            formMessage = loginFormMessage,
                            onLogin = { validateAndLogin() },
                            onForgotPassword = {
                                // The reset is keyed to the account's registered email, so
                                // require a valid email on the sign-in form first instead of
                                // opening a reset flow that cannot be tied to an account.
                                val typedEmail = loginEmail.trim()
                                if (!isValidEmail(typedEmail)) {
                                    // Red field border plus the inline warning; the field's
                                    // own error line is suppressed while that warning shows
                                    // so the message cannot add height.
                                    loginEmailError = true
                                    loginFormMessage = AppStrings.get(
                                        lang,
                                        "Enter your registered email address to reset your password"
                                    )
                                } else if (!isCheckingEmail) {
                                    loginEmailError = false
                                    loginFormMessage = null
                                    authFocusManager.clearFocus(force = true)
                                    // Ask the server whether this address belongs to a real,
                                    // resettable account before opening the reset flow. The
                                    // same answer carries the masked mobile tail shown above
                                    // the number field.
                                    isCheckingEmail = true
                                    onMobileHint(typedEmail) { result ->
                                        isCheckingEmail = false
                                        when {
                                            result.registered -> {
                                                resetEmail = typedEmail
                                                mobileEnding = result.mobileEnding
                                                selectedView = "forgot"
                                            }
                                            result.failed -> loginFormMessage = AppStrings.get(
                                                lang,
                                                "Could not verify your email. Check your connection and try again."
                                            )
                                            result.retryAfterSeconds > 0 -> loginFormMessage = String.format(
                                                AppStrings.get(lang, "Too many attempts. Try again in %s"),
                                                formatCountdown(result.retryAfterSeconds)
                                            )
                                            else -> {
                                                loginEmailError = true
                                                loginFormMessage = AppStrings.get(
                                                    lang,
                                                    "No account found with this email address"
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            onMsmeLoginRequest = onMsmeLoginRequest,
                            onMsmeLoginVerify = onMsmeLoginVerify,
                            onMsmeLoginTap = {
                                authFocusManager.clearFocus(force = true)
                                selectedView = "msme"
                            },
                            onGoogleSignIn = onGoogleSignIn,
                            isGoogleSigningIn = isGoogleSigningIn,
                            onManagerLoginTap = {
                                authFocusManager.clearFocus(force = true)
                                selectedView = "manager"
                            },
                            onMobileLoginTap = {
                                authFocusManager.clearFocus(force = true)
                                showMobileLoginDialog = true
                            }
                        )

                        "msme" -> MsmeLoginForm(
                            colors = colors,
                            lang = lang,
                            onMsmeLoginRequest = onMsmeLoginRequest,
                            onMsmeLoginVerify = onMsmeLoginVerify,
                            onBack = {
                                authFocusManager.clearFocus(force = true)
                                selectedView = null
                            },
                            scrollable = false,
                            showBack = false
                        )

                        "manager" -> ManagerLoginForm(
                            colors = colors,
                            lang = lang,
                            accessCode = accessCode,
                            onAccessCodeChange = { accessCode = it.uppercase().take(6); codeError = false },
                            codeError = codeError,
                            lockoutRemainingMs = managerLockoutMs,
                            onLogin = {
                                when {
                                    managerLockoutMs > 0L -> Unit
                                    accessCode.length == 6 -> {
                                        loginIsChecking = true
                                        onManagerLogin(accessCode) { success ->
                                            loginIsChecking = false
                                            if (success) {
                                                LoginRateLimiter.recordSuccess(context, LoginRateLimiter.MANAGER)
                                            } else {
                                                managerLockoutMs = LoginRateLimiter.recordFailure(context, LoginRateLimiter.MANAGER)
                                            }
                                        }
                                    }
                                    else -> codeError = true
                                }
                            }
                        )

                        "forgot" -> ForgotPasswordScreen(
                            colors = colors,
                            lang = lang,
                            email = resetEmail,
                            mobileEnding = mobileEnding,
                            onRequest = onForgotPasswordRequest,
                            onReset = onForgotPasswordReset,
                            onDone = {
                                authFocusManager.clearFocus(force = true)
                                selectedView = null
                                loginPassword = ""
                                loginPasswordError = false
                            }
                        )
                    }
                }
            }
        }
        }

        // Sign-in footer: a soft tint of the theme blue until both fields
        // validate, then the solid theme blue with white text. It sits outside
        // the padded form column so the band spans the full width, and its
        // height stays the same in both states (only the colours animate).
        if (selectedView == null && !imeVisible) {
            val footerActive = isValidEmail(loginEmail.trim()) && loginPassword.isNotBlank()
            // Theme blue from the palette (BrandDark in light, BrandAction in dark).
            val footerBlue = colors.primary
            val footerBackground by animateColorAsState(
                targetValue = if (footerActive) footerBlue else footerBlue.copy(alpha = 0.10f),
                animationSpec = tween(durationMillis = 250),
                label = "footerBackground"
            )
            val footerContent by animateColorAsState(
                targetValue = if (footerActive) colors.textOnPrimary else footerBlue,
                animationSpec = tween(durationMillis = 250),
                label = "footerContent"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(footerBackground)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = AppStrings.get(lang, "Don't have an account?"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = footerContent,
                    textAlign = TextAlign.Center
                )
                TextButton(
                    onClick = onRegister,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = footerContent)
                ) {
                    Text(
                        text = AppStrings.get(lang, "Sign Up"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = footerContent
                    )
                }
                Text(
                    text = AppStrings.get(lang, "Secure Business Locker for Your Business"),
                    fontSize = 12.sp,
                    color = footerContent.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
    } // root Box: blurred page stays under the popup

    // Mobile login opens as a Material Design popup dialog.
    AnimatedVisibility(
        visible = showMobileLoginDialog,
        enter = fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(150))
    ) {
        Box(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentAlignment = Alignment.Center
        ) {
            // Frosted-glass backdrop: the page behind is blurred by the root
            // modifier above and covered by a light glass tint, so it shows
            // through softened instead of being hidden.
            val backdropColor =
                if (colors.isDark) Color(0xFF121212).copy(alpha = 0.62f)
                else Color(0xFFF2F4F6).copy(alpha = 0.62f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backdropColor)
                    .clickable { showMobileLoginDialog = false }
            )

            // Dialog card — Material Design: rounded corners, constrained width
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .padding(20.dp)
                    .background(colors.cardBg, RoundedCornerShape(20.dp))
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showMobileLoginDialog = false }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = AppStrings.get(lang, "Close"),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                MobileLoginScreen(
                    colors = colors,
                    lang = lang,
                    setupUrl = setupUrl,
                    onLoginByMobile = { mobile, password, onResult ->
                        onMobileLoginByPassword(mobile, password, onResult)
                    },
                    onSendOtp = { mobile, onResult ->
                        onMobileLoginSendOtp(mobile, onResult)
                    },
                    onVerifyAndSetPassword = { mobile, otp, password, confirmPassword, onResult ->
                        onMobileLoginVerifyAndSetPassword(mobile, otp, password, confirmPassword, onResult)
                    },
                    onDone = { success ->
                        showMobileLoginDialog = false
                    },
                    onBack = {
                        showMobileLoginDialog = false
                    }
                )
            }
        }
    }
}

@Composable
fun LoginForm(
    colors: AppColors,
    lang: String,
    email: String, onEmailChange: (String) -> Unit, emailError: Boolean,
    password: String, onPasswordChange: (String) -> Unit,
    passwordVisible: Boolean, onTogglePasswordVisible: () -> Unit,
    passwordError: Boolean,
    isChecking: Boolean,
    isCheckingEmail: Boolean = false,
    compact: Boolean = false,
    minHeight: Dp = 0.dp,
    lockoutRemainingMs: Long = 0L,
    formMessage: String? = null,
    onLogin: () -> Unit,
    onForgotPassword: () -> Unit = {},
    onMsmeLoginRequest: (msmeNumber: String, onResult: (Boolean, String?, RateLimitInfo?) -> Unit) -> Unit = { _, _ -> },
    onMsmeLoginVerify: (msmeNumber: String, otp: String, onResult: (Boolean, String?) -> Unit) -> Unit = { _, _, _ -> },
    onMsmeLoginTap: () -> Unit,
    onGoogleSignIn: () -> Unit = {},
    isGoogleSigningIn: Boolean = false,
    onManagerLoginTap: () -> Unit,
    onMobileLoginTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val emailFocusRequester = remember { FocusRequester() }
    val passwordFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { emailFocusRequester.requestFocus() }

    // With the keyboard closed the form owns the whole area between the header and
    // the footer, so the leftover height is shared out evenly instead of pooling as
    // one empty gap above the footer. While typing, the form scrolls and keeps the
    // old tight stacking.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .then(if (compact) Modifier else Modifier.fillMaxHeight()),
        verticalArrangement = if (compact) Arrangement.spacedBy(2.dp) else evenlySpacedBy(2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = AppStrings.get(lang, "Access your business document vault."),
                fontSize = 13.sp,
                color = colors.textSecondary.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(0.9f).padding(horizontal = 12.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {
                    focusManager.clearFocus(force = true)
                    onMobileLoginTap()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.primary)
            ) {
                Text(
                    AppStrings.get(lang, "Have a mobile number?"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.primary
                )
            }
        }

        LoginUiTextField(
            label = AppStrings.get(lang, "Email Address"),
            placeholder = "you@example.com",
            value = email,
            onValueChange = onEmailChange,
            leadingIcon = Icons.Default.Email,
            modifier = Modifier.focusRequester(emailFocusRequester),
            isError = emailError,
            // While the inline warning below the password is showing, the field only
            // turns red: its own error line would add height and shift the form.
            errorText = if (emailError && formMessage.isNullOrBlank()) {
                AppStrings.get(lang, "Enter a valid email address")
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                capitalization = KeyboardCapitalization.None,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(onNext = { passwordFocusRequester.requestFocus() }),
            enabled = !isChecking,
            colors = colors
        )

        LoginUiTextField(
            label = AppStrings.get(lang, "Password"),
            placeholder = AppStrings.get(lang, "Enter your password"),
            value = password,
            onValueChange = onPasswordChange,
            leadingIcon = Icons.Default.Lock,
            modifier = Modifier.focusRequester(passwordFocusRequester),
            trailingIcon = {
                IconButton(onClick = onTogglePasswordVisible, modifier = Modifier.size(48.dp)) {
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
            errorText = if (passwordError && formMessage.isNullOrBlank()) {
                AppStrings.get(lang, "Password is required")
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus(force = true)
                    if (email.isNotBlank() && password.isNotBlank()) {
                        onLogin()
                    }
                }
            ),
            enabled = !isChecking,
            colors = colors
        )

        // The warning shares the "forgot password?" row: that row's height is already
        // set by the button, so showing a message cannot push LOGIN down and under the
        // footer, and the message still sits right next to the link it belongs to.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formMessage.orEmpty(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                // The warning is red in both themes, with no background strip.
                color = colors.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp)
            )
            // The same button keeps its 48.dp height while the registered-account
            // check runs, so switching to the spinner cannot move LOGIN.
            TextButton(
                onClick = onForgotPassword,
                enabled = !isCheckingEmail,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = colors.primary,
                    disabledContentColor = colors.primary.copy(alpha = 0.6f)
                )
            ) {
                if (isCheckingEmail) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = colors.primary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    AppStrings.get(lang, if (isCheckingEmail) "Checking..." else "forgot password?"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.primary.copy(alpha = if (isCheckingEmail) 0.6f else 1f)
                )
            }
        }

        LoginLockoutBanner(colors = colors, remainingMs = lockoutRemainingMs)

        Button(
            onClick = onLogin,
            enabled = email.isNotBlank() && password.isNotBlank() && !isChecking && lockoutRemainingMs <= 0L,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (colors.isDark) colors.primary else BrandDark,
                contentColor = if (colors.isDark) colors.textOnPrimary else Color.White,
                disabledContainerColor = if (colors.isDark) colors.primary.copy(alpha = 0.4f) else BrandDark.copy(alpha = 0.4f),
                disabledContentColor = if (colors.isDark) colors.textOnPrimary.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.6f)
            )
        ) {
            if (isChecking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = colors.textOnPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    AppStrings.get(lang, "LOGIN"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 1.sp
                )
            }
        }

        if (!compact) {
            SecondaryLoginOptions(
                colors = colors,
                lang = lang,
                onMsmeLoginTap = onMsmeLoginTap,
                onManagerLoginTap = onManagerLoginTap,
                onGoogleSignIn = onGoogleSignIn,
                isGoogleSigningIn = isGoogleSigningIn
            )
        }
    }
}

/** MSME, manager and Google entry points; hidden while the keyboard is open. */
@Composable
private fun SecondaryLoginOptions(
    colors: AppColors,
    lang: String,
    onMsmeLoginTap: () -> Unit,
    onManagerLoginTap: () -> Unit,
    onGoogleSignIn: () -> Unit,
    isGoogleSigningIn: Boolean = false
) {
    // The gap between LOGIN and this group comes from the form's even distribution,
    // so no extra top padding is added here.
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SecondaryAuthButton(
            label = AppStrings.get(lang, "Login with MSME / Udyam"),
            colors = colors,
            onClick = onMsmeLoginTap
        ) {
            Icon(
                Icons.Default.Business,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        SecondaryAuthButton(
            label = AppStrings.get(lang, "Multi-Shop Login"),
            colors = colors,
            onClick = onManagerLoginTap
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        SecondaryAuthButton(
            label = AppStrings.get(
                lang,
                if (isGoogleSigningIn) "Signing in..." else "Google Sign-In"
            ),
            colors = colors,
            loading = isGoogleSigningIn,
            onClick = onGoogleSignIn
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_google),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Keeps at least [minGap] between children but hands any leftover height back to
 * the gaps, split evenly around and between every child. On a screen too short
 * for the content it degrades to plain [minGap] spacing.
 */
private fun evenlySpacedBy(minGap: Dp): Arrangement.Vertical = object : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        if (sizes.isEmpty()) return
        val slots = sizes.size + 1
        val free = totalSize - sizes.sum()
        val gap = maxOf(free / slots, minGap.roundToPx())
        var position = gap
        sizes.forEachIndexed { index, height ->
            outPositions[index] = position
            position += height + gap
        }
    }
}

/** One pill-shaped secondary action shared by MSME, manager and Google sign-in. */
@Composable
private fun SecondaryAuthButton(
    label: String,
    colors: AppColors,
    onClick: () -> Unit,
    loading: Boolean = false,
    icon: @Composable () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !loading,
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.cardBg,
            contentColor = colors.textPrimary,
            disabledContainerColor = colors.cardBg,
            disabledContentColor = colors.textPrimary.copy(alpha = 0.7f)
        )
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = colors.primary,
                strokeWidth = 2.dp
            )
        } else {
            icon()
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary
        )
    }
}

@Composable
private fun LoginUiTextField(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector?,
    prefixText: String? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    errorText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions(),
    keyboardActions: KeyboardActions = KeyboardActions(),
    visualTransformation: VisualTransformation = VisualTransformation.None,
    enabled: Boolean = true,
    colors: AppColors,
    modifier: Modifier = Modifier
) {
    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = if (isError) colors.error else colors.primary,
        unfocusedBorderColor = if (isError) colors.error.copy(alpha = 0.5f) else colors.border,
        focusedLabelColor = if (isError) colors.error else colors.primary,
        unfocusedLabelColor = colors.textSecondary,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        cursorColor = colors.primary
    )

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp, color = colors.textSecondary) },
        placeholder = { Text(placeholder, fontSize = 14.sp, color = colors.textSecondary.copy(alpha = 0.4f)) },
        leadingIcon = leadingIcon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = if (isError) colors.error else colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        prefix = prefixText?.let {
            {
                Text(
                    text = it,
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        },
        trailingIcon = trailingIcon,
        isError = isError,
        supportingText = if (isError && errorText != null) {
            { FieldErrorText(text = errorText, colors = colors) }
        } else {
            null
        },
        enabled = enabled,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        colors = textFieldColors,
        shape = RoundedCornerShape(12.dp)
    )
}

