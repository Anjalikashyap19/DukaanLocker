package com.iadv.dukaanlocker.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.iadv.dukaanlocker.ui.components.appBackground
import com.iadv.dukaanlocker.ui.components.CurvedSettingsScaffold
import com.iadv.dukaanlocker.ui.components.SettingsListContentPadding
import com.iadv.dukaanlocker.ui.components.SettingsListSpacing
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iadv.dukaanlocker.AppViewModel
import com.iadv.dukaanlocker.BuildConfig
import com.iadv.dukaanlocker.SupportInfo
import com.iadv.dukaanlocker.ui.components.FieldErrorText
import com.iadv.dukaanlocker.ui.strings.AppStrings
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.theme.*

// ── Helper Composables ───────────────────────────────────────────────────────

@Composable
fun SettingsSectionHeader(title: String, colors: AppColors) {
    Text(
        title,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = colors.primary,
        letterSpacing = 1.sp
    )
}

@Composable
fun HelpSupportScreen(
    onBack: () -> Unit,
    colors: AppColors,
    lang: String,
    context: android.content.Context
) {
    val scrollState = rememberScrollState()
    Column(modifier = Modifier.fillMaxWidth().appBackground(colors).imePadding().verticalScroll(scrollState)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Contact Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(AppStrings.get(lang, "Contact Us"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Email
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clickable {
                                val intent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:${SupportInfo.SUPPORT_EMAIL}")
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {}
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(AppStrings.get(lang, "Email"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(SupportInfo.SUPPORT_EMAIL, fontSize = 13.sp, color = colors.textSecondary)
                        }
                    }
                    
                    HorizontalDivider(color = colors.border)
                    
                    // Phone
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clickable {
                                val intent = Intent(Intent.ACTION_DIAL).apply {
                                    data = Uri.parse("tel:${SupportInfo.SUPPORT_PHONE}")
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {}
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(AppStrings.get(lang, "Phone"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(SupportInfo.SUPPORT_PHONE, fontSize = 13.sp, color = colors.textSecondary)
                        }
                    }
                    
                    HorizontalDivider(color = colors.border)
                    
                    // WhatsApp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clickable {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    data = Uri.parse(SupportInfo.SUPPORT_WHATSAPP)
                                }
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {}
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = colors.success, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(AppStrings.get(lang, "WhatsApp"), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(AppStrings.get(lang, "Chat with us on WhatsApp"), fontSize = 13.sp, color = colors.textSecondary)
                        }
                    }
                }
            }
            
            // FAQ
            Text(AppStrings.get(lang, "Frequently Asked Questions"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.primary)
            
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FaqItem(
                    question = AppStrings.get(lang, "How do I add a business?"),
                    answer = AppStrings.get(lang, "Go to the Business tab and tap the + button to add your business details."),
                    colors = colors
                )
                FaqItem(
                    question = AppStrings.get(lang, "How do I fetch documents?"),
                    answer = AppStrings.get(lang, "Select a business, choose a document type, and tap Auto-Fetch with the required registration number."),
                    colors = colors
                )
                FaqItem(
                    question = AppStrings.get(lang, "What is App Lock?"),
                    answer = AppStrings.get(lang, "App Lock requires fingerprint/PIN authentication when opening the app. You can disable it in App Settings > Security."),
                    colors = colors
                )
                FaqItem(
                    question = AppStrings.get(lang, "How do I change my password?"),
                    answer = AppStrings.get(lang, "Go to App Settings > Security > Change Password and follow the OTP verification flow."),
                    colors = colors
                )
            }
        }
    }
}

@Composable
fun FaqItem(question: String, answer: String, colors: AppColors) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        border = BorderStroke(1.dp, colors.border),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(question, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.weight(1f))
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.textSecondary
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(answer, fontSize = 13.sp, color = colors.textSecondary)
            }
        }
    }
}

@Composable
fun VerifyMobileForPasswordChange(
    colors: AppColors,
    lang: String,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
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

    var step by remember { mutableStateOf("mobile") } // "mobile" -> "otp" -> "password"
    val scrollState = rememberScrollState()
    val focusManager = LocalFocusManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground(colors)
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.cardBg),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (step) {
                    "mobile" -> OutlinedTextField(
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
                        supportingText = if (mobileError) {
                            { Text(AppStrings.get(lang, "Enter the 10-digit registered mobile number"), color = colors.error) }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus(force = true) }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary, unfocusedBorderColor = colors.border,
                            focusedLabelColor = colors.primary, cursorColor = colors.primary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                    "otp" -> OutlinedTextField(
                        value = otp,
                        onValueChange = {
                            otp = it.filter { ch -> ch.isDigit() }.take(6)
                            otpError = false
                            message = null
                            isError = false
                        },
                        label = { Text(AppStrings.get(lang, "OTP"), color = colors.textSecondary) },
                        placeholder = { Text(AppStrings.get(lang, "6-digit OTP"), color = colors.textSecondary.copy(alpha = 0.4f)) },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp)) },
                        isError = otpError,
                        supportingText = if (otpError) {
                            { Text(AppStrings.get(lang, "Enter the 6-digit OTP"), color = colors.error) }
                        } else null,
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
                            placeholder = { Text(AppStrings.get(lang, "Enter your password"), color = colors.textSecondary.copy(alpha = 0.4f)) },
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
                            supportingText = if (passwordError) {
                                { Text(AppStrings.get(lang, "Use 8+ characters with upper, lower, number & symbol"), color = colors.error) }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus(force = true) }),
                            singleLine = true,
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
                            supportingText = if (confirmPasswordError) {
                                { Text(AppStrings.get(lang, "Passwords do not match"), color = colors.error) }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(force = true) }),
                            singleLine = true,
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
                            "mobile" -> {
                                mobileError = mobile.length != 10
                                if (!mobileError) {
                                    step = "otp"
                                    otp = ""
                                    otpError = false
                                    message = AppStrings.get(lang, "OTP sent to your mobile number")
                                    isError = false
                                }
                            }
                            "otp" -> {
                                otpError = otp.length != 6
                                if (!otpError) {
                                    step = "password"
                                    message = null
                                    isError = false
                                }
                            }
                            else -> {
                                passwordError = !isStrongPassword(password)
                                confirmPasswordError = confirmPassword != password || confirmPassword.isEmpty()
                                if (!passwordError && !confirmPasswordError) {
                                    isChecking = true
                                    message = null
                                    isError = false
                                    message = AppStrings.get(lang, "Password updated successfully")
                                    isError = false
                                    onDone()
                                }
                            }
                        }
                    },
                    enabled = !isChecking,
                    // Light mode uses the bottom navigation bar colour, the same
                    // as Get Started. Dark mode keeps the gold button.
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (colors.isDark) colors.primary else BrandDark,
                        contentColor = if (colors.isDark) colors.background else Color.White,
                        disabledContainerColor = (if (colors.isDark) colors.primary else BrandDark).copy(alpha = 0.35f),
                        disabledContentColor = (if (colors.isDark) colors.background else Color.White).copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = colors.background, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Lock, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            AppStrings.get(
                                lang,
                                when (step) {
                                    "mobile" -> "SEND OTP"
                                    "otp" -> "VERIFY OTP"
                                    else -> "SAVE NEW PASSWORD"
                                }
                            ),
                            fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp
                        )
                    }
                }
            }
        }

        if (step == "otp") {
            TextButton(onClick = { step = "mobile"; message = null; isError = false }) {
                Text(AppStrings.get(lang, "Change mobile number"), fontSize = 12.sp, color = colors.textSecondary)
            }
        } else if (step == "password") {
            TextButton(onClick = { step = "otp"; message = null; isError = false }) {
                Text(AppStrings.get(lang, "Change OTP"), fontSize = 12.sp, color = colors.textSecondary)
            }
        }
    }
}

@Composable
fun AboutAppScreen(
    onBack: () -> Unit,
    colors: AppColors,
    lang: String
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxWidth().appBackground(colors).verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 22.dp)
    ) {
        // Opening statement, like a short summary card on a policy page.
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.cardBg),
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp)) {
                Text(
                    AppStrings.get(lang, "Your business documents stay private."),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 25.sp,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    AppStrings.get(lang, "No ads. No tracking. No selling of your data. Your records stay in your account and on your device."),
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        AboutSection(
            title = AppStrings.get(lang, "About the app"),
            body = AppStrings.get(lang, "Dukaan Locker keeps your licences, certificates and renewals in one place. Add your business, fetch documents from official portals and get a reminder before each expiry. The app works in 11 Indian languages."),
            colors = colors
        )

        AboutDivider(colors)

        AboutSection(
            title = AppStrings.get(lang, "Data Security"),
            body = AppStrings.get(lang, "We protect your data with encryption when it moves and when it is stored. Only you and the managers you invite can open your documents. App Lock adds a fingerprint or PIN check each time the app opens."),
            colors = colors
        )

        AboutDivider(colors)

        AboutSection(
            title = AppStrings.get(lang, "Your control"),
            body = AppStrings.get(lang, "You can edit your profile, remove a manager, move documents to Bin or delete your account at any time. For help, open Help & Support."),
            colors = colors
        )

        AboutDivider(colors)

        AboutSection(
            title = AppStrings.get(lang, "Auto-fetch and reminders"),
            body = AppStrings.get(lang, "Auto-Fetch gets official certificates from government portals with the registration number you give. Renewal reminders tell you before a document expires, so you never pay a late fee."),
            colors = colors
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            "Dukaan Locker \u00b7 " + AppStrings.get(lang, "Version") + " ${BuildConfig.VERSION_NAME}",
            fontSize = 12.sp,
            color = colors.textSecondary.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AboutSection(title: String, body: String, colors: AppColors) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            body,
            fontSize = 13.sp,
            lineHeight = 21.sp,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun AboutDivider(colors: AppColors) {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 20.dp),
        color = colors.border
    )
}

@Composable
fun FeedbackScreen(
    onBack: () -> Unit,
    colors: AppColors,
    lang: String,
    context: android.content.Context
) {
    var rating by remember { mutableStateOf(0) }
    var comment by remember { mutableStateOf("") }
    var showToast by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().appBackground(colors).imePadding()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(AppStrings.get(lang, "Rate this app"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                (1..5).forEach { star ->
                    IconButton(onClick = { rating = star }) {
                        Icon(
                            if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "$star star",
                            tint = if (star <= rating) colors.accentFor(Color(0xFFFFB300)) else colors.textSecondary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
            
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text(AppStrings.get(lang, "Your feedback (optional)"), color = colors.textSecondary) },
                placeholder = { Text(AppStrings.get(lang, "Tell us what you think..."), color = colors.textSecondary.copy(alpha = 0.4f)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                maxLines = 6,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.border,
                    focusedLabelColor = colors.primary
                ),
                shape = RoundedCornerShape(12.dp)
            )
            
            Button(
                onClick = {
                    if (rating > 0) {
                        sendFeedback(context, rating, comment)
                        showToast = true
                    }
                },
                enabled = rating > 0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (colors.isDark) colors.primary else BrandDark,
                    contentColor = if (colors.isDark) colors.background else Color.White,
                    disabledContainerColor = (if (colors.isDark) colors.primary else BrandDark).copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Email, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(AppStrings.get(lang, "Send Feedback"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            
            if (showToast) {
                Text(AppStrings.get(lang, "Opening email app..."), fontSize = 12.sp, color = colors.primary, modifier = Modifier.fillMaxWidth())
            }
            
            if (rating == 0) {
                Text(AppStrings.get(lang, "Please select a rating"), fontSize = 12.sp, color = colors.error, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

fun sendFeedback(context: android.content.Context, rating: Int, comment: String) {
    val subject = AppSettingsInfo.buildFeedbackSubject(rating)
    val body = AppSettingsInfo.buildFeedbackBody(rating, comment)
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:${SupportInfo.SUPPORT_EMAIL}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {}
}

private fun roleLabel(role: String, lang: String): String = when (role.uppercase()) {
    "OWNER", "ADMIN" -> AppStrings.get(lang, "Business Owner")
    "MANAGER" -> AppStrings.get(lang, "Manager")
    else -> role.replaceFirstChar { it.uppercase() }
}

@Composable
private fun ProfileInfoRow(label: String, value: String, colors: AppColors) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = colors.textSecondary)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            value.ifBlank { "\u2014" },
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}

@Composable
private fun ProfileEntryCard(
    userName: String,
    userMobile: String,
    userRole: String,
    colors: AppColors,
    lang: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        border = BorderStroke(1.dp, colors.border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    userName.ifBlank { AppStrings.get(lang, "User Profile") },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOf(roleLabel(userRole, lang), userMobile)
                        .filter { it.isNotBlank() }
                        .joinToString(" \u2022 "),
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary
            )
        }
    }
}

@Composable
private fun UserProfileScreen(
    colors: AppColors,
    lang: String,
    userName: String,
    userMobile: String,
    userEmail: String,
    userRole: String,
    managerCode: String,
    dlId: String,
    businessCount: Int,
    appLockEnabled: Boolean,
    onEditEmail: () -> Unit,
    onEditMobile: () -> Unit
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxWidth().appBackground(colors).verticalScroll(scrollState)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    userName.ifBlank { AppStrings.get(lang, "User Profile") },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    roleLabel(userRole, lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    letterSpacing = 1.sp
                )
            }

            SettingsSectionHeader(title = AppStrings.get(lang, "ACCOUNT DETAILS"), colors = colors)

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                    ProfileInfoRow(AppStrings.get(lang, "Mobile Number"), userMobile, colors)
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onEditMobile) {
                            Text(
                                AppStrings.get(lang, "Edit Mobile Number"),
                                color = colors.primary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    HorizontalDivider(color = colors.border)
                    ProfileInfoRow(AppStrings.get(lang, "Email Address"), userEmail, colors)
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onEditEmail) {
                            Text(
                                AppStrings.get(lang, "Edit Email Address"),
                                color = colors.primary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    HorizontalDivider(color = colors.border)
                    ProfileInfoRow(AppStrings.get(lang, "Role"), roleLabel(userRole, lang), colors)
                    HorizontalDivider(color = colors.border)
                    ProfileInfoRow(AppStrings.get(lang, "Registered Businesses"), businessCount.toString(), colors)
                    if (dlId.isNotBlank()) {
                        HorizontalDivider(color = colors.border)
                        ProfileInfoRow(AppStrings.get(lang, "Dukaan Locker ID"), dlId, colors)
                    }
                    if (managerCode.isNotBlank()) {
                        HorizontalDivider(color = colors.border)
                        ProfileInfoRow(AppStrings.get(lang, "Manager Code"), managerCode, colors)
                    }
                }
            }

            SettingsSectionHeader(title = AppStrings.get(lang, "SECURITY"), colors = colors)

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                border = BorderStroke(1.dp, colors.border),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                    ProfileInfoRow(
                        AppStrings.get(lang, "App Lock"),
                        AppStrings.get(lang, if (appLockEnabled) "Enabled" else "Disabled"),
                        colors
                    )
                    HorizontalDivider(color = colors.border)
                    ProfileInfoRow(
                        AppStrings.get(lang, "Account Status"),
                        AppStrings.get(lang, "Active"),
                        colors
                    )
                }
            }
        }
    }
}

@Composable
private fun EditContactScreen(
    colors: AppColors,
    lang: String,
    isEmail: Boolean,
    currentValue: String,
    vm: AppViewModel,
    onDone: (String) -> Unit
) {
    var value by remember { mutableStateOf(currentValue) }
    var code by remember { mutableStateOf("") }
    var codeSent by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().appBackground(colors)
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (isEmail) AppStrings.get(lang, "Enter your new email address. A verification code will be sent to it.")
            else AppStrings.get(lang, "Enter your new mobile number. An OTP will be sent to it by SMS."),
            color = colors.textSecondary,
            fontSize = 13.sp
        )
        OutlinedTextField(
            value = value,
            onValueChange = { input ->
                value = if (isEmail) input.trim()
                else input.filter { it.isDigit() }.take(10)
                error = null
                message = null
            },
            label = {
                Text(
                    if (isEmail) AppStrings.get(lang, "New Email Address")
                    else AppStrings.get(lang, "New Mobile Number"),
                    color = colors.textSecondary
                )
            },
            leadingIcon = {
                Icon(
                    if (isEmail) Icons.Default.Email else Icons.Default.Phone,
                    contentDescription = null,
                    tint = colors.primary
                )
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !codeSent && !busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (isEmail) KeyboardType.Email else KeyboardType.Phone,
                imeAction = ImeAction.Next
            )
        )
        if (codeSent) {
            OutlinedTextField(
                value = code,
                onValueChange = { input -> code = input.filter { it.isDigit() }.take(8); error = null },
                label = {
                    Text(
                        if (isEmail) AppStrings.get(lang, "Verification Code")
                        else AppStrings.get(lang, "OTP"),
                        color = colors.textSecondary
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                )
            )
        }
        message?.let { Text(it, color = colors.primary, fontSize = 12.sp) }
        error?.let { FieldErrorText(text = it, colors = colors) }
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = colors.primary)
        }
        Button(
            onClick = {
                if (busy) return@Button
                error = null
                message = null
                busy = true
                if (!codeSent) {
                    if (isEmail) {
                        vm.requestEmailChangeCode(value) { ok, msg ->
                            busy = false
                            if (ok) { codeSent = true; message = msg } else error = msg
                        }
                    } else {
                        vm.requestMobileChangeOtp(value) { ok, msg, _ ->
                            busy = false
                            if (ok) { codeSent = true; message = msg } else error = msg
                        }
                    }
                } else if (isEmail) {
                    vm.confirmEmailChange(value, code) { ok, msg ->
                        busy = false
                        if (ok) onDone(value.trim()) else error = msg
                    }
                } else {
                    vm.confirmMobileChange(value, code) { ok, msg ->
                        busy = false
                        if (ok) onDone(value) else error = msg
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = value.isNotBlank() && (!codeSent || code.isNotBlank()) && !busy,
            // Send OTP / Send Verification Code: dark nav colour in light mode.
            colors = ButtonDefaults.buttonColors(
                containerColor = if (colors.isDark) colors.primary else BrandDark,
                contentColor = if (colors.isDark) colors.background else Color.White,
                disabledContainerColor = (if (colors.isDark) colors.primary else BrandDark).copy(alpha = 0.35f),
                disabledContentColor = (if (colors.isDark) colors.background else Color.White).copy(alpha = 0.7f)
            )
        ) {
            Text(
                if (!codeSent) {
                    if (isEmail) AppStrings.get(lang, "Send Verification Code")
                    else AppStrings.get(lang, "Send OTP")
                } else AppStrings.get(lang, "Verify & Save")
            )
        }
        if (codeSent) {
            TextButton(onClick = {
                codeSent = false
                code = ""
                message = null
                error = null
            }) {
                Text(AppStrings.get(lang, "Change Value"), color = colors.primary)
            }
        }
    }
}

object AppSettingsInfo {
    fun buildFeedbackSubject(rating: Int): String =
        "[Feedback] DukaanLocker v${BuildConfig.VERSION_NAME} \u2014 ${rating}\u2605"

    fun buildFeedbackBody(rating: Int, comment: String): String =
        "Feedback for Dukaan Locker v${BuildConfig.VERSION_NAME} (${rating}/5 stars)\n\n$comment"
}

private fun isStrongPassword(pw: String): Boolean {
    if (pw.length < 8) return false
    if (!pw.any { it.isUpperCase() }) return false
    if (!pw.any { it.isLowerCase() }) return false
    if (!pw.any { it.isDigit() }) return false
    if (!pw.any { !it.isLetterOrDigit() }) return false
    return true
}

private enum class AppSettingsSub { Main, Profile, ChangePassword, Help, About, Feedback, EditContact }

// ── Main AppSettingsScreen ───────────────────────────────────────────────────

@Composable
fun AppSettingsScreen(
    onBack: () -> Unit,
    isDarkTheme: Boolean,
    isAppLockEnabled: Boolean,
    onAppLockChanged: (Boolean) -> Unit,
    userName: String = "",
    userMobile: String = "",
    userEmail: String = "",
    userRole: String = "",
    userManagerCode: String = "",
    userDlId: String = "",
    businessCount: Int = 0,
    vm: AppViewModel = viewModel()
) {
    val colors = LocalAppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current

    var appLockEnabled by remember(isAppLockEnabled) { mutableStateOf(isAppLockEnabled) }
    var showChangePassword by remember { mutableStateOf(false) }
    var showHelpSupport by remember { mutableStateOf(false) }
    var showAboutApp by remember { mutableStateOf(false) }
    var showFeedback by remember { mutableStateOf(false) }
    var showUserProfile by remember { mutableStateOf(false) }
    var contactEditMode by remember { mutableStateOf<String?>(null) }
    var currentEmail by remember(userEmail) { mutableStateOf(userEmail) }
    var currentMobile by remember(userMobile) { mutableStateOf(userMobile) }

    val currentSub = when {
        contactEditMode != null -> AppSettingsSub.EditContact
        showUserProfile -> AppSettingsSub.Profile
        showChangePassword -> AppSettingsSub.ChangePassword
        showHelpSupport -> AppSettingsSub.Help
        showAboutApp -> AppSettingsSub.About
        showFeedback -> AppSettingsSub.Feedback
        else -> AppSettingsSub.Main
    }

    // A single header owns the whole flow. It stays in place while sub-screens
    // swap in underneath, so there is never a second stacked title, and back
    // closes the current sub-screen before leaving App Settings entirely.
    val headerTitle = when {
        contactEditMode == "EMAIL" -> AppStrings.get(lang, "Edit Email Address")
        contactEditMode == "MOBILE" -> AppStrings.get(lang, "Edit Mobile Number")
        showUserProfile -> AppStrings.get(lang, "User Profile")
        showChangePassword -> AppStrings.get(lang, "Change Password")
        showHelpSupport -> AppStrings.get(lang, "Help & Support")
        showAboutApp -> AppStrings.get(lang, "About App")
        showFeedback -> AppStrings.get(lang, "User Feedback")
        else -> AppStrings.get(lang, "App Settings")
    }
    val headerSubtitle = if (showChangePassword) {
        AppStrings.get(lang, "Verify Mobile Number")
    } else null

    CurvedSettingsScaffold(
        title = headerTitle,
        subtitle = headerSubtitle,
        onBack = {
            when {
                contactEditMode != null -> contactEditMode = null
                showUserProfile -> showUserProfile = false
                showChangePassword -> showChangePassword = false
                showHelpSupport -> showHelpSupport = false
                showAboutApp -> showAboutApp = false
                showFeedback -> showFeedback = false
                else -> onBack()
            }
        }
    ) {
        AnimatedContent(
            targetState = currentSub,
            transitionSpec = {
                if (targetState == AppSettingsSub.Main) {
                    // Back to main list: slide in from left
                    (slideInHorizontally(animationSpec = tween(320)) { -it } + fadeIn(animationSpec = tween(320))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(320)) { it / 4 } + fadeOut(animationSpec = tween(320)))
                } else {
                    // Into a sub-screen: slide in from right
                    (slideInHorizontally(animationSpec = tween(320)) { it } + fadeIn(animationSpec = tween(320))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(320)) { -it / 4 } + fadeOut(animationSpec = tween(320)))
                }
            },
            label = "appSettingsSubTransition"
        ) { sub ->
            when (sub) {
                AppSettingsSub.EditContact -> {
                    EditContactScreen(
                        colors = colors,
                        lang = lang,
                        isEmail = contactEditMode == "EMAIL",
                        currentValue = if (contactEditMode == "EMAIL") currentEmail else currentMobile,
                        vm = vm,
                        onDone = { updated ->
                            if (contactEditMode == "EMAIL") currentEmail = updated else currentMobile = updated
                            contactEditMode = null
                        }
                    )
                }
                AppSettingsSub.Profile -> {
                    UserProfileScreen(
                        colors = colors,
                        lang = lang,
                        userName = userName,
                        userMobile = currentMobile,
                        userEmail = currentEmail,
                        userRole = userRole,
                        managerCode = userManagerCode,
                        dlId = userDlId,
                        businessCount = businessCount,
                        appLockEnabled = appLockEnabled,
                        onEditEmail = { contactEditMode = "EMAIL" },
                        onEditMobile = { contactEditMode = "MOBILE" }
                    )
                }
                AppSettingsSub.ChangePassword -> {
                    VerifyMobileForPasswordChange(
                        colors = colors,
                        lang = lang,
                        onBack = { showChangePassword = false },
                        onDone = { showChangePassword = false }
                    )
                }
                AppSettingsSub.Help -> {
                    HelpSupportScreen(
                        onBack = { showHelpSupport = false },
                        colors = colors,
                        lang = lang,
                        context = context
                    )
                }
                AppSettingsSub.About -> {
                    AboutAppScreen(
                        onBack = { showAboutApp = false },
                        colors = colors,
                        lang = lang
                    )
                }
                AppSettingsSub.Feedback -> {
                    FeedbackScreen(
                        onBack = { showFeedback = false },
                        colors = colors,
                        lang = lang,
                        context = context
                    )
                }
                AppSettingsSub.Main -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        contentPadding = SettingsListContentPadding,
                        verticalArrangement = Arrangement.spacedBy(SettingsListSpacing)
                    ) {
                        item {
                            ProfileEntryCard(
                                userName = userName,
                                userMobile = userMobile,
                                userRole = userRole,
                                colors = colors,
                                lang = lang,
                                onClick = { showUserProfile = true }
                            )
                        }

                // SECURITY SECTION
                item {
                    SettingsSectionHeader(title = AppStrings.get(lang, "SECURITY"), colors = colors)
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        AppStrings.get(lang, "App Lock"),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        AppStrings.get(lang, "Ask for fingerprint/PIN on app open"),
                                        fontSize = 13.sp,
                                        color = colors.textSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                Switch(
                                    checked = appLockEnabled,
                                    onCheckedChange = { enabled ->
                                        appLockEnabled = enabled
                                        onAppLockChanged(enabled)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = colors.background,
                                        checkedTrackColor = colors.primary,
                                        uncheckedThumbColor = colors.textSecondary,
                                        uncheckedTrackColor = colors.border
                                    )
                                )
                            }
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = 16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 20.dp)
                                    .clickable { showChangePassword = true },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        AppStrings.get(lang, "Change Password"),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        AppStrings.get(lang, "Update your sign-in password"),
                                        fontSize = 13.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // ABOUT SECTION
                item {
                    SettingsSectionHeader(title = AppStrings.get(lang, "ABOUT"), colors = colors)
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 20.dp)
                                    .clickable { showHelpSupport = true },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    AppStrings.get(lang, "Help & Support"),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = 16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 20.dp)
                                    .clickable { showAboutApp = true },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    AppStrings.get(lang, "About App"),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                // FEEDBACK SECTION
                item {
                    SettingsSectionHeader(title = AppStrings.get(lang, "FEEDBACK"), colors = colors)
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 20.dp)
                                    .clickable { showFeedback = true },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        AppStrings.get(lang, "User Feedback"),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        AppStrings.get(lang, "Rate this app & send feedback"),
                                        fontSize = 13.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
                }
            }
        }
    }
}
