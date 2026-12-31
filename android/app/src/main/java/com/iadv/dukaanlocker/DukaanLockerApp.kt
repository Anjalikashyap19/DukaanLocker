package com.iadv.dukaanlocker

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iadv.dukaanlocker.ui.components.appBackground
import com.iadv.dukaanlocker.ToastType
import com.iadv.dukaanlocker.api.*
import com.iadv.dukaanlocker.ui.navigation.BottomTab
import com.iadv.dukaanlocker.ui.navigation.Screen
import com.iadv.dukaanlocker.ui.navigation.TopBarTone
import com.iadv.dukaanlocker.ui.navigation.topBarTone
import com.iadv.dukaanlocker.ui.screens.*
import com.iadv.dukaanlocker.ui.strings.LocalAppLanguage
import com.iadv.dukaanlocker.ui.theme.*
import com.iadv.dukaanlocker.ui.components.ToastOverlay
import com.iadv.dukaanlocker.ui.components.headerBarOver

@Composable
fun DukaanLockerApp(
    onLanguageChanged: (String) -> Unit = {},
    onGoogleSignIn: () -> Unit = {},
    registerGoogleAuthHandlers: ((onSuccess: (token: String, userId: Long, userName: String, email: String, mobileNumber: String, role: String, dlId: String?) -> Unit, onError: (Exception) -> Unit, onCancel: () -> Unit) -> Unit)? = null,
    onAppUnlock: ((onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    onBiometricLogin: ((onSuccess: (androidx.biometric.BiometricPrompt.CryptoObject) -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    onEnableBiometricLogin: ((cipher: javax.crypto.Cipher, token: String, userId: Long, userName: String, email: String, role: String) -> Boolean)? = null,
    onAuthenticateForEnable: ((onSuccess: (androidx.biometric.BiometricPrompt.CryptoObject) -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    vm: AppViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsState()

    // File picker launcher for document upload
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && vm.pendingUploadDoc != null) {
            vm.uploadDocument(vm.pendingUploadDoc!!, uri)
            vm.setPendingUpload(null)
        } else {
            vm.setPendingUpload(null)
        }
    }

    // Launch file picker when pendingUploadDoc is set
    LaunchedEffect(vm.pendingUploadDoc) {
        vm.pendingUploadDoc?.let {
            filePickerLauncher.launch("application/pdf")
        }
    }

    // Custom document upload: file picker + dialog state
    var customDocFileName by remember { mutableStateOf<String?>(null) }
    var customDocFileUri by remember { mutableStateOf<Uri?>(null) }
    var showCustomDocPicker by remember { mutableStateOf(false) }

    val customDocFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            customDocFileUri = uri
            customDocFileName = uri.lastPathSegment?.substringAfterLast("/") ?: "document.pdf"
        }
    }

    LaunchedEffect(showCustomDocPicker) {
        if (showCustomDocPicker) {
            customDocFilePickerLauncher.launch("application/pdf")
            showCustomDocPicker = false
        }
    }

    // The custom document dialog is drawn inside the theme below, so it picks
    // up dark mode colours instead of the default light ones.

    // ── GOOGLE SIGN-IN ──
    LaunchedEffect(Unit) {
        registerGoogleAuthHandlers?.invoke(
            { token, userId, userName, email, mobileNumber, role, dlId ->
                vm.updateState { it.copy(isGoogleSigningIn = false) }
                val auth = AuthResponse(token = token, tokenType = "Bearer", userId = userId, userName = userName, mobileNumber = mobileNumber, emailId = email, role = role, dlId = dlId)
                vm.saveAuth(auth, sendWelcomePush = true)
                vm.navigateToHome()
                vm.showToast("Welcome, $userName!", ToastType.SUCCESS)
            },
            { exception ->
                vm.updateState { it.copy(isGoogleSigningIn = false) }
                vm.showToast("Google Sign-In failed: ${exception.message}", ToastType.ERROR)
            },
            {
                // Account picker dismissed: clear the spinner, no error toast.
                vm.updateState { it.copy(isGoogleSigningIn = false) }
            }
        )
    }

    // ── APP UNLOCK ──
    LaunchedEffect(Unit) {
        if (onAppUnlock != null && state.appLockEnabled) {
            vm.updateState { it.copy(showAppUnlockPrompt = true) }
        } else {
            vm.updateState { it.copy(isAppUnlocked = true) }
        }
    }

    LaunchedEffect(state.showAppUnlockPrompt) {
        if (state.showAppUnlockPrompt && onAppUnlock != null && !state.isAppUnlocked) {
            onAppUnlock(
                { vm.updateState { it.copy(showAppUnlockPrompt = false, isAppUnlocked = true) } },
                { vm.updateState { it.copy(showAppUnlockPrompt = false, showAppUnlockFailedDialog = true) } }
            )
        }
    }

    // ── NOTIFICATION TAP ROUTING ──
    // Consume the route captured by MainActivity (content tap or Renew action)
    // once the user is logged in and the app is unlocked.
    LaunchedEffect(state.isLoggedIn, state.isAppUnlocked, state.currentScreen) {
        if (state.isLoggedIn && state.isAppUnlocked) {
            vm.consumePendingNotificationRoute()
            vm.consumePendingPaymentRoute()
        }
    }

// Consume payment deep-link route on initial composition (fresh start from deep link)
    LaunchedEffect(Unit) {
        vm.consumePendingPaymentRoute()
    }

    // ── BIOMETRIC LOGIN ──
    LaunchedEffect(state.showBiometricLoginPrompt) {
        if (state.showBiometricLoginPrompt && onBiometricLogin != null) {
            onBiometricLogin(
                { cryptoObject ->
                    vm.updateState { it.copy(showBiometricLoginPrompt = false) }
                    val cipher = cryptoObject.cipher
                    if (cipher != null) {
                        val credentials = BiometricCredentialManager.getCredentialsWithCipher(context, cipher)
                        if (credentials != null) {
                            vm.biometricLogin(credentials) { success, _ ->
                                if (!success) vm.updateState { it.copy(biometricLoginFailed = true) }
                            }
                        } else {
                            vm.updateState { it.copy(biometricLoginFailed = true) }
                            vm.showToast("Biometric login unavailable. Please sign in normally.", ToastType.WARNING)
                        }
                    } else {
                        vm.updateState { it.copy(biometricLoginFailed = true) }
                        vm.showToast("Biometric authentication failed.", ToastType.ERROR)
                    }
                },
                { vm.updateState { it.copy(showBiometricLoginPrompt = false, biometricLoginFailed = true) } }
            )
        }
    }

    // Resolved active theme: while the preference is System Default the app
    // follows the device setting and reacts to device theme changes live.
    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (state.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // Status bar strip only (time / battery / network area). It takes whatever
    // colour the current screen paints at its very top, so the strip always
    // reads as part of that screen instead of a band pasted above it.
    val appColors = if (isDarkTheme) DarkAppColors else LightAppColors

    // Root window background behind the edge-to-edge insets (unchanged behavior).
    val windowBg = if (isDarkTheme) BgDark else Color(0xFFF8FAFC)

    // Each screen declares its tone (see [topBarTone]); this maps the closed set
    // to colours, so new screens never add a branch here.
    val statusBarTarget = when (state.currentScreen.topBarTone) {
        // The landing navbar is the card surface in dark mode, so the strip
        // follows it instead of staying a solid blue band.
        TopBarTone.SolidPrimary -> if (isDarkTheme) headerBarOver(appColors, appColors.background) else appColors.primary
        TopBarTone.PageBackground -> appColors.background
        TopBarTone.HeaderTint -> headerBarOver(appColors, appColors.background)
    }
    // Animate the strip so moving between the landing page and the tinted
    // screens reads as one continuous surface instead of the colour snapping.
    val statusBarColor by animateColorAsState(
        targetValue = statusBarTarget,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "statusBarBg"
    )

    // The strip is not always pale: the landing screen (Onboarding) has a solid
    // primary navbar, so its strip is dark and the clock / battery icons must
    // turn white there. Drive the icon appearance from the strip colour itself
    // instead of the theme, or those icons end up dark-on-dark.
    val darkStatusBarIcons =
        if (!isDarkTheme && state.currentScreen is Screen.Onboarding) true
        else statusBarTarget.luminance() > 0.5f

    val activity = context as? Activity
    LaunchedEffect(isDarkTheme, darkStatusBarIcons) {
        activity?.let { act ->
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            controller.isAppearanceLightStatusBars = darkStatusBarIcons
            controller.isAppearanceLightNavigationBars = !isDarkTheme
        }
    }

    CompositionLocalProvider(LocalAppLanguage provides state.language) {
        DukaanLockerTheme(darkTheme = isDarkTheme) {
            if (state.showCustomDocDialog) {
                CustomDocumentDialog(
                    onDismiss = {
                        vm.dismissCustomDocDialog()
                        customDocFileName = null
                        customDocFileUri = null
                    },
                    onUpload = { docName ->
                        val uri = customDocFileUri
                        if (uri != null && docName.isNotBlank()) {
                            vm.uploadCustomDocument(docName, uri)
                            customDocFileName = null
                            customDocFileUri = null
                        }
                    },
                    selectedFileName = customDocFileName,
                    onChooseFile = { showCustomDocPicker = true }
                )
            }
            Surface(modifier = Modifier.fillMaxSize(), color = windowBg) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (state.currentScreen is Screen.Onboarding) {
                        // Let the onboarding header extend under the status bar so
                        // the strip and the header read as one layer (no double padding).
                        Spacer(modifier = Modifier.fillMaxWidth().height(0.dp))
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth().background(statusBarColor).statusBarsPadding()
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (state.isAppUnlocked) {
                            BackHandler(enabled = state.viewDocumentId != null && vm.renewalPaymentDoc == null) {
                                vm.closeDocumentViewer()
                            }
                            // System back on the sign-in screen returns to the main
                            // screen instead of finishing the activity.
                            BackHandler(enabled = state.currentScreen == Screen.Login) {
                                vm.backToOnboarding()
                            }
BackHandler(
    enabled = state.currentScreen != Screen.Onboarding && state.currentScreen != Screen.Login && state.viewDocumentId == null && vm.renewalPaymentDoc == null
            && !(state.navigationHistory.isEmpty() && (state.currentScreen is Screen.OwnerHome || state.currentScreen is Screen.ManagerHome) && state.selectedBottomTab == BottomTab.Home)
                        ) {
                            if (state.navigationHistory.isNotEmpty()) {
                                vm.goBack()
                            } else if (state.currentScreen is Screen.OwnerHome || state.currentScreen is Screen.ManagerHome) {
                                if (state.selectedBottomTab != BottomTab.Home) {
                                    if (state.bottomTabHistory.isNotEmpty()) {
                                        vm.goBackTab()
                                    } else {
                                        vm.setBottomTab(BottomTab.Home)
                                    }
                                }
                            }
                        }

                        val handleLogout: () -> Unit = { vm.logout() }

                        // Back for bottom-tab screens (Docs / Settings): previous tab, else Home
                        val handleTabBack: () -> Unit = {
                            if (state.bottomTabHistory.isNotEmpty()) {
                                vm.goBackTab()
                            } else {
                                vm.setBottomTab(BottomTab.Home)
                            }
                        }

                        val docsTabContent: @Composable () -> Unit = {
                            val selectedBusinessId = state.selectedBusinessIdForDocs
                            val filteredDocuments = if (selectedBusinessId != null) {
                                vm.toDocumentItems(state.shopDocuments).filter { it.businessId == selectedBusinessId }
                            } else {
                                vm.toDocumentItems(state.shopDocuments)
                            }
                            val filteredBusinesses = if (selectedBusinessId != null) {
                                state.shops.filter { it.id.toString() == selectedBusinessId }
                            } else {
                                state.shops
                            }
                            DocsScreen(
                                documents = filteredDocuments,
                                onFetchDoc = { doc -> vm.showFetchDialog(doc) },
                                onUploadDoc = { doc -> vm.setPendingUpload(doc) },
                                onViewDoc = { doc -> vm.openDocument(doc) },
                                onRenewDoc = { doc -> vm.startRenewalPayment(doc) },
                                onApplyNewLicence = { doc -> vm.startApplyNewLicence(doc) },
                                businesses = filteredBusinesses,
                                isLoadingDocuments = state.isLoadingDocuments,
                                onAddCustomDoc = { shopId -> vm.showCustomDocDialog(shopId.toLongOrNull() ?: return@DocsScreen) },
                                targetMissingDocumentType = state.targetMissingDocumentType,
                                onBack = handleTabBack
                            )
                        }

                        val settingsTabContent: @Composable () -> Unit = {
                            SettingsScreen(
                                themeMode = state.themeMode,
                                onThemeModeChange = { mode -> vm.setThemeMode(mode) },
                                        user = UserAccount(mobile = ApiClient.getUserMobile(context), name = state.currentUserName, email = state.currentUserEmail, role = state.currentUserRole, dlId = state.currentDlId),
                                onLogout = handleLogout,
                                businesses = if (state.currentUserRole == "MANAGER") state.shops else emptyList(),
                                isLoadingShops = state.isLoadingShops,
                                onBack = handleTabBack,
                                onOpenAppSettings = { vm.navigateTo(Screen.AppSettings) }
                            )
                        }

                        val manageManagersContent: @Composable () -> Unit = {
                            ManageManagersScreen(
                                managers = state.managers.map { mgr ->
                                    ManagerAccess(code = mgr.managerCode ?: mgr.id.toString(), managerName = mgr.userName, id = mgr.id.toString(), assignedBusinessIds = state.managerShopAssignments[mgr.id] ?: emptyList(), enabled = mgr.enabled)
                                },
                                businesses = state.shops.map { vm.shopToBusiness(it) },
                                managerShopAssignments = state.managerShopAssignments.mapKeys { it.key.toString() }.mapValues { it.value },
                                onAddManager = { name, bizList -> vm.createManager(name, bizList) },
                                onDeleteManager = { managerId -> vm.deleteManager(managerId) },
                                onDisableManager = { managerId -> vm.disableManager(managerId) },
                                onEnableManager = { managerId -> vm.enableManager(managerId) },
                                onAssignBusiness = { managerId, shopId -> vm.assignBusinessToManager(managerId, shopId) },
                                onBack = { vm.setBottomTab(BottomTab.Business) },
                                isLoadingManagers = state.isLoadingManagers
                            )
                        }

                        // Only the incoming screen is composed during a transition, so the
                        // first frame never pays for re-measuring the outgoing screen
                        // (which is what made the push look stepped). The slide itself
                        // runs at ~7ms/frame.
                        val prevHistorySize = remember { mutableIntStateOf(state.navigationHistory.size) }
                        val forward = state.navigationHistory.size >= prevHistorySize.intValue
                        val isPreLogin = state.currentScreen is Screen.Onboarding || state.currentScreen is Screen.Login || state.currentScreen is Screen.Register || state.currentScreen is Screen.MsmeLogin || state.currentScreen is Screen.CategoryDocuments
                        LaunchedEffect(state.navigationHistory.size) { prevHistorySize.intValue = state.navigationHistory.size }

                        val slideAnim = remember(state.currentScreen) { Animatable(if (forward) 1f else -1f) }
                        val alphaAnim = remember(state.currentScreen) { Animatable(0f) }
                        val scaleAnim = remember(state.currentScreen) { Animatable(0.96f) }
                        LaunchedEffect(state.currentScreen) {
                            slideAnim.snapTo(if (forward) 1f else -1f)
                            alphaAnim.snapTo(0f)
                            scaleAnim.snapTo(0.96f)
                            launch { slideAnim.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
                            launch { alphaAnim.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
                            launch { scaleAnim.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (isPreLogin) {
                                        translationX = slideAnim.value * size.width
                                    } else {
                                        translationY = slideAnim.value * size.height
                                    }
                                    alpha = alphaAnim.value
                                    if (!isPreLogin) {
                                        scaleX = scaleAnim.value
                                        scaleY = scaleAnim.value
                                    } else {
                                        scaleX = 1f
                                        scaleY = 1f
                                    }
                                }
                        ) {

                                val screen = state.currentScreen
                                when (screen) {
                                is Screen.Onboarding -> {
                                    MainScreen(
                                        onGetStarted = { vm.navigateTo(Screen.Login) },
                                        onLanguageChanged = { code -> vm.setLanguage(code); onLanguageChanged(code) },
                                        onCategoryClick = { category -> vm.navigateTo(Screen.CategoryDocuments(category)) }
                                    )
                                }

                                is Screen.Login -> {
                                    LoginScreen(
                                        onBackToMain = { vm.backToOnboarding() },
                                        isBiometricLoginEnabled = state.isBiometricLoginEnabled && BiometricCredentialManager.hasStoredCredentials(context),
                                        onBiometricLogin = { if (!state.biometricLoginFailed) vm.updateState { it.copy(showBiometricLoginPrompt = true) } },
                                        isGoogleSigningIn = state.isGoogleSigningIn,
                                        onGoogleSignIn = {
                                            // Show progress from the tap, not only once the
                                            // backend call starts: the account picker and the
                                            // Firebase exchange also take time.
                                            if (!state.isGoogleSigningIn) {
                                                vm.updateState { it.copy(isGoogleSigningIn = true) }
                                                onGoogleSignIn()
                                            }
                                        },
                                        onOwnerLogin = { email, password, onDone -> vm.login(email, password, onDone) },
                                        onRegister = { vm.navigateTo(Screen.Register) },
                                        onInitMsmeCaptcha = { onResult -> vm.initUdyamCaptcha(onResult) },
                                        onMsmeLoginRequest = { msmeNumber, onResult -> vm.msmeLoginRequest(msmeNumber, onResult) },
                                        onMsmeLoginVerify = { msmeNumber, otp, onResult -> vm.msmeLoginVerify(msmeNumber, otp, onResult) },
                                        onForgotPasswordRequest = { email, mobile, onResult -> vm.forgotPasswordRequest(email, mobile, onResult) },
                                        onForgotPasswordReset = { email, mobile, otp, password, onResult -> vm.resetPassword(email, mobile, otp, password, onResult) },
                                        onMobileHint = { email, onResult -> vm.mobileHint(email, onResult) },
                                        onManagerLogin = { code, onDone -> vm.loginByCode(code, onDone) },
                                        onMobileLoginTap = {},
                                        onMobileLoginByPassword = { mobile, password, onResult -> vm.loginByMobile(mobile, password, onResult) },
                                        onMobileLoginSendOtp = { mobile, onResult -> vm.mobileLoginSendOtp(mobile, onResult) },
                                        onMobileLoginVerifyAndSetPassword = { mobile, otp, password, confirmPassword, onResult ->
                                            vm.mobileLoginVerifyAndSetPassword(mobile, otp, password, confirmPassword) { success, msg ->
                                                onResult(success, msg)
                                            }
                                        }
                                    )
                                }

                                is Screen.Register -> {
                                    RegisterForm(
                                        colors = LocalAppColors.current,
                                        lang = LocalAppLanguage.current,
                                        onBack = { vm.navigateTo(Screen.Login) },
                                        onRegister = { name, email, password, mobile, onDone ->
                                            vm.register(name, email, password, mobile, onDone)
                                        },
                                        onGoogleSignIn = onGoogleSignIn,
                                        onInitMsmeCaptcha = { onResult -> vm.initUdyamCaptcha(onResult) },
                                        onMsmeLoginRequest = { msmeNumber, onResult -> vm.msmeLoginRequest(msmeNumber, onResult) },
                                        onRegisterWithMsme = { msmeNumber, mobile, sessionId, captchaText, onDone ->
                                            vm.registerWithMsme(msmeNumber, mobile, sessionId, captchaText, onDone)
                                        },
                                    )
                                }

                                is Screen.MsmeLogin -> {
                                    MsmeLoginForm(
                                        colors = LocalAppColors.current,
                                        lang = LocalAppLanguage.current,
                                        onMsmeLoginRequest = { msmeNumber, onResult -> vm.msmeLoginRequest(msmeNumber, onResult) },
                                        onMsmeLoginVerify = { msmeNumber, otp, onResult -> vm.msmeLoginVerify(msmeNumber, otp, onResult) },
                                        onBack = { vm.navigateTo(Screen.Login) }
                                    )
                                }

                                is Screen.Wizard -> {
                                    WizardScreen(
                                        onComplete = { wizard -> vm.saveWizardProfile(wizard) },
                                        onSkip = { vm.skipWizard() },
                                        onBackToLogin = { vm.skipWizardAndLogout() }
                                    )
                                }

                                is Screen.AddBusiness -> {
                                    val currentShopId = state.editShopTarget?.id?.toString()
                                    val currentManagerId = if (currentShopId != null) {
                                        state.managerShopAssignments.entries.find { currentShopId in it.value }?.key?.toString()
                                    } else null
                                    var pendingManagerId by remember { mutableStateOf<String?>(currentManagerId) }

                                    AddBusinessScreen(
                                        initial = state.editShopTarget?.let { vm.shopToBusiness(it) },
                                        managers = state.managers.map { mgr ->
    ManagerAccess(id = mgr.id.toString(), code = mgr.managerCode ?: mgr.id.toString(), managerName = mgr.userName, assignedBusinessIds = state.managerShopAssignments[mgr.id] ?: emptyList(), enabled = mgr.enabled)
                                        },
                                        assignedManagerId = currentManagerId,
                                        defaultOwnerName = state.currentUserName,
                                        isLoading = state.isLoading,
                                        onManagerSelected = { managerId -> pendingManagerId = managerId },
                                        onSave = { biz ->
                                            if (state.editShopTarget != null) {
                                                vm.updateShop(state.editShopTarget!!.id, biz, pendingManagerId) {}
                                            } else {
                                                vm.createShop(biz, pendingManagerId) {}
                                            }
                                        },
                                        onCancel = { vm.cancelAddBusiness() }
                                    )
                                }

                                is Screen.OwnerHome -> {
                                    val ownerHome: @Composable (BottomTab) -> Unit = { tab ->
                                        val allBusinesses = state.shops.map { vm.shopToBusiness(it) }
                                        // New profiles flag their first shop as primary and Home shows only
                                        // that one; legacy accounts have no flag → every shop, as before.
                                        val homeBusinesses =
                                            if (state.shops.any { it.isPrimary }) allBusinesses.filter { it.isPrimary }
                                            else allBusinesses
                                        OwnerHomeScreen(
                                            isBiometricLoginEnabled = state.isBiometricLoginEnabled && BiometricCredentialManager.hasStoredCredentials(context),
                                            isBiometricAvailable = onBiometricLogin != null,
                                            onAuthenticateForBiometric = {
                                                onAuthenticateForEnable?.invoke(
                                                    { cryptoObject ->
                                                        val cipher = cryptoObject.cipher
                                                        if (cipher != null) {
                                                            vm.enableBiometricLogin(cipher, state.authToken ?: "", state.currentUserId, state.currentUserName, state.currentUserEmail, state.currentUserRole)
                                                        } else {
                                                            vm.showToast("Biometric authentication failed. Cipher is null.", ToastType.ERROR)
                                                        }
                                                    },
                                                    { errorMessage -> vm.showToast("Authentication failed: $errorMessage", ToastType.ERROR) }
                                                )
                                            },
                                            onBiometricLoginToggle = { enabled -> if (!enabled) vm.disableBiometricLogin() },
                                            showAddBusiness = state.currentUserRole == "ADMIN",
                                            showManageManagers = state.currentUserRole == "ADMIN",
                                    user = UserAccount(mobile = ApiClient.getUserMobile(context), name = state.currentUserName, email = state.currentUserEmail, role = state.currentUserRole, dlId = state.currentDlId),
                                            businesses = if (tab == BottomTab.Business) allBusinesses else homeBusinesses,
                                            businessCount = state.shops.size,
                                            onBusinessSelected = { bizId -> vm.loadDocuments(bizId.toLongOrNull() ?: return@OwnerHomeScreen) },
                                            documents = vm.toDocumentItems(state.shopDocuments),
                                            managers = state.managers.map { mgr -> ManagerAccess(id = mgr.id.toString(), code = mgr.managerCode ?: mgr.id.toString(), managerName = mgr.userName, assignedBusinessIds = state.managerShopAssignments[mgr.id] ?: emptyList()) },
                                            onAddBusiness = { vm.addBusiness() },
                                            onEditBusiness = { biz -> vm.editBusiness(biz) },
                                            onManageManagers = { vm.setBottomTab(BottomTab.Team) },
                                            onFetchDoc = { doc -> vm.showFetchDialog(doc) },
                                            onUploadDoc = { doc -> vm.setPendingUpload(doc) },
                                            onViewDoc = { doc -> vm.openDocument(doc) },
                                            onDeleteDoc = { doc -> vm.showToast("${doc.name} - delete via API", ToastType.INFO) },
                                            onRenewDoc = { doc -> vm.startRenewalPayment(doc) },
                                            onApplyNew = { doc -> vm.startApplyNewLicence(doc) },
                                            onAddCustomDoc = { shopId -> vm.showCustomDocDialog(shopId.toLongOrNull() ?: return@OwnerHomeScreen) },
                                            isLoadingShops = state.isLoadingShops,
                                            isLoadingDocuments = state.isLoadingDocuments,
                                            unreadNotificationCount = state.unreadNotificationCount,
                                            onLogout = { vm.logout() },
                                            onNotifications = { vm.navigateTo(Screen.Notifications) }
                                        )
                                    }

                                    TabContentHost(state.selectedBottomTab) { tab ->
                                        when (tab) {
                                            BottomTab.Docs -> docsTabContent()
                                            BottomTab.Settings -> settingsTabContent()
                                            BottomTab.Team -> manageManagersContent()
                                            else -> ownerHome(tab)
                                        }
                                    }
                                }

                                is Screen.ManagerHome -> {
                                    val managerHome: @Composable () -> Unit = {
                                        ManagerHomeScreen(
                                            user = UserAccount(mobile = ApiClient.getUserMobile(context), name = state.currentUserName, email = state.currentUserEmail, role = state.currentUserRole, managerCode = state.currentUserManagerCode, dlId = state.currentDlId),
                                            managerAccess = ManagerAccess(id = state.currentUserId.toString(), code = state.currentUserManagerCode, managerName = state.currentUserName, assignedBusinessIds = state.shops.map { it.id.toString() }),
                                            businesses = state.shops.map { vm.shopToBusiness(it) },
                                            documents = vm.toDocumentItems(state.shopDocuments),
                                            onFetchDoc = { doc -> vm.showFetchDialog(doc) },
                                            onUploadDoc = { doc -> vm.setPendingUpload(doc) },
                                            onViewDoc = { doc -> vm.openDocument(doc) },
                                            onDeleteDoc = { },
                                            onRenewDoc = { doc -> vm.startRenewalPayment(doc) },
                                            onApplyNew = { doc -> vm.startApplyNewLicence(doc) },
                                            onLogout = { vm.logoutManager() },
                                            isLoadingShops = state.isLoadingShops
                                        )
                                    }

                                    TabContentHost(state.selectedBottomTab) { tab ->
                                        when (tab) {
                                            BottomTab.Docs -> docsTabContent()
                                            BottomTab.Settings -> settingsTabContent()
                                            BottomTab.Team -> manageManagersContent()
                                            else -> managerHome()
                                        }
                                    }
                                }

                                is Screen.Notifications -> {
                                    var binConfirm by remember { mutableStateOf(false) }
                                    NotificationScreen(
                                        notifications = state.notifications,
                                        onBack = { vm.goBack() },
                                        onClearAll = { binConfirm = true },
                                        onOpenBin = { vm.navigateTo(Screen.Bin) },
                                        onNotificationClick = { notification ->
                                            // Leave the notifications screen and land on the
                                            // Documents tab with the missing doc section open
                                            vm.openNotificationFromList(notification)
                                        },
                                        onMoveToBin = { notification ->
                                            vm.moveNotificationToBin(notification.id)
                                        },
                                        onMarkAllRead = { vm.markNotificationsRead() },
                                        onRenew = { notification ->
                                            vm.requestRenewal(notification)
                                        }
                                    )
                                    // Bin confirmation dialog
                                    if (binConfirm) {
                                        AlertDialog(
                                            onDismissRequest = { binConfirm = false },
                                            shape = RoundedCornerShape(20.dp),
                                            icon = {
                                                Icon(
                                                    Icons.Default.Warning,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            },
                                            title = {
                                                Text(
                                                    "Move to bin?",
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            },
                                            text = {
                                                Text(
                                                    "All notifications will be moved to the bin. You can restore them later from Bin.",
                                                    textAlign = TextAlign.Center
                                                )
                                            },
                                            confirmButton = {
                                                Button(
                                                    onClick = {
                                                        binConfirm = false
                                                        vm.moveToBin()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                                ) {
                                                    Text("OK", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onError)
                                                }
                                            },
                                            dismissButton = {
                                                Button(
                                                    onClick = { binConfirm = false },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface)
                                                ) {
                                                    Text("Cancel", fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface)
                                                }
                                            }
                                        )
                                    }
                                }

                                is Screen.Bin -> {
                                    var deleteConfirm by remember { mutableStateOf(false) }
                                    var restoreConfirm by remember { mutableStateOf(false) }
                                    LaunchedEffect(Unit) { vm.loadBinNotifications() }
                                    BinScreen(
                                        onBack = { vm.goBack() },
                                        notifications = state.binNotifications,
                                        onDeletePermanent = {
                                            deleteConfirm = true
                                        },
                                        onRestore = { notification ->
                                            vm.restoreNotification(notification.id)
                                        },
                                        onRestoreAll = {
                                            restoreConfirm = true
                                        },
                                        onDeleteNotification = { notification ->
                                            vm.deleteNotification(notification.id)
                                        }
                                    )
                                    // Restore all confirmation
                                    if (restoreConfirm) {
                                        AlertDialog(
                                            onDismissRequest = { restoreConfirm = false },
                                            shape = RoundedCornerShape(20.dp),
                                            icon = {
                                                Icon(
                                                    Icons.Default.Info,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            },
                                            title = {
                                                Text(
                                                    "Restore all notifications?",
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            },
                                            text = {
                                                Text(
                                                    "Are you sure you want to restore all your notifications from the bin?",
                                                    textAlign = TextAlign.Center
                                                )
                                            },
                                            confirmButton = {
                                                Button(
                                                    onClick = {
                                                        restoreConfirm = false
                                                        vm.restoreAllFromBin()
                                                    }
                                                ) {
                                                    Text("OK", fontWeight = FontWeight.Bold)
                                                }
                                            },
                                            dismissButton = {
                                                Button(
                                                    onClick = { restoreConfirm = false },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface)
                                                ) {
                                                    Text("Cancel", fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface)
                                                }
                                            }
                                        )
                                    }
                                    // Delete permanently confirmation
                                    if (deleteConfirm) {
                                        AlertDialog(
                                            onDismissRequest = { deleteConfirm = false },
                                            shape = RoundedCornerShape(20.dp),
                                            icon = {
                                                Icon(
                                                    Icons.Default.Warning,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            },
                                            title = {
                                                Text(
                                                    "Delete permanently?",
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            },
                                            text = {
                                                Text(
                                                    "Are you sure you want to delete all notifications in the bin permanently? This cannot be undone.",
                                                    textAlign = TextAlign.Center
                                                )
                                            },
                                            confirmButton = {
                                                Button(
                                                    onClick = {
                                                        deleteConfirm = false
                                                        vm.permanentDeleteAll()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                                ) {
                                                    Text("OK", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onError)
                                                }
                                            },
                                            dismissButton = {
                                                Button(
                                                    onClick = { deleteConfirm = false },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surface)
                                                ) {
                                                    Text("Cancel", fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface)
                                                }
                                            }
                                        )
                                    }
                                }

                            // ── Category Documents Screen ────────────────────────────
                            is Screen.CategoryDocuments -> {
                                CategoryDocumentsScreen(
                                    categoryName = screen.categoryName,
                                    onBack = { vm.goBack() }
                                )
                            }

                            // ── FSSAI Compliance Screen ────────────────────────────────
                            is Screen.FssaCompliance -> {
                                val shopId = screen.shopId
                                val complianceList = state.fssaCompliance.filter { it.shopId == shopId }

                                LaunchedEffect(Unit) {
                                    vm.loadFssaCompliance()
                                }

                                FssaComplianceScreen(
                                    onBack = { vm.goBack() },
                                    complianceList = complianceList,
                                    isLoading = state.isLoadingFssaCompliance,
                                    onMarkFiled = { id ->
                                        vm.markFssaReturnFiled(id)
                                    },
                                    vm = vm
                                )
                            }

                            // ── Water Testing Payment Screen ────────────────────────
                            is Screen.WaterTestingPayment -> {
                                val shopId = screen.shopId
                                val documentId = screen.documentId

                                WaterTestingPaymentScreen(
                                    shopId = shopId,
                                    documentId = documentId,
                                    onBack = { vm.goBack() },
                                    onPaySuccess = { vm.onWaterTestingPaymentSuccess() },
                                    vm = vm
                                )
                            }

                            // ── AppSettings Screen ────────────────────────────────────
                            is Screen.AppSettings -> {
                                AppSettingsScreen(
                                    onBack = { vm.goBack() },
                                    isDarkTheme = isDarkTheme,
                                    isAppLockEnabled = state.appLockEnabled,
                                    onAppLockChanged = { enabled ->
                                        vm.setAppLock(enabled)
                                    },
                                    userName = state.currentUserName,
                                    userMobile = ApiClient.getUserMobile(context),
                                    userEmail = state.currentUserEmail,
                                    userRole = state.currentUserRole,
                                    userManagerCode = state.currentUserManagerCode,
                                    userDlId = state.currentDlId,
                                    businessCount = state.shops.size,
                                    vm = vm
                                )
                            }
                            is Screen.RenewalPayment -> {
                                // Handled via overlay below
                            }
                            }

                            }

                        // ── Document Viewer overlay ──
                        if (state.viewDocumentId != null) {
                            DocumentViewerScreen(
                                documentId = state.viewDocumentId!!,
                                documentName = state.viewDocumentName,
                                onBack = { vm.closeDocumentViewer() }
                            )
                        }

                        // ── Renewal Payment overlay ──
                        val renewalDoc = vm.renewalPaymentDoc
                        if (renewalDoc != null) {
                            val colors = LocalAppColors.current
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .appBackground(colors),
                                contentAlignment = Alignment.TopStart
                            ) {
                                BackHandler(enabled = true) {
                                    vm.cancelRenewalPayment()
                                }
                                RenewalPaymentScreen(
                                    doc = renewalDoc,
                                    onBack = { vm.cancelRenewalPayment() },
                                    onPaySuccess = { vm.onRenewalPaymentSuccess() }
                                )
                            }
                        }

                        // ── Loading overlay ──
                        if (state.isLoading) {
                            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = appColors.primary)
                            }
                        }

                        // ── Fetch Document Dialog / Unsupported-type popup ──
                        val fetchDoc = vm.fetchTargetDoc
                        if (fetchDoc != null) {
                            val shop = state.shops.find { it.id.toString() == fetchDoc.businessId }
                            if (fetchDoc.type in SUPPORTED_FETCH_TYPES || fetchDoc.type == "DRUG_LICENSE") {
                                FetchDocumentDialog(
                                    doc = fetchDoc,
                                    shopName = shop?.shopName ?: "Business",
                                    toasts = state.toastQueue,
                                    onDismissToast = { vm.dismissToast(it) },
                                    onDismiss = { vm.dismissFetchDialog() },
                                    onSuccess = { regNum, issue, expiry ->
                                        vm.dismissFetchDialog()
                                        if (shop != null) {
                                            vm.loadDocuments(shop.id)
                                        }
                                    },
                                    onFetchGst = { shopId, gstin, result ->
                                        vm.fetchGst(shopId, gstin) { success, response ->
                                            result(success, response)
                                        }
                                    },
                                    onInitMsmeCaptcha = { onResult ->
                                        vm.initUdyamCaptcha(onResult)
                                    },
                                    onFetchMsme = { shopId, udyamNumber, sessionId, captchaText, result ->
                                        vm.fetchMsme(shopId, udyamNumber, sessionId, captchaText) { success, response ->
                                            result(success, response)
                                        }
                                    },
                                    onFetchFssai = { shopId, licenseNumber, result ->
                                        vm.fetchFssai(shopId, licenseNumber) { success, response ->
                                            result(success, response)
                                        }
                                    },
                                    onFetchDrugLicense = { shopId, licenseNumber, result ->
                                        vm.fetchDrugLicense(shopId, licenseNumber) { success, response ->
                                            result(success, response)
                                        }
                                    }
                                )
                            } else {
                                // Auto-fetch is only wired up for GST / MSME / FSSAI — tell the user
                                // instead of opening a dialog that can never finish.
                                AlertDialog(
                                    onDismissRequest = { vm.dismissFetchDialog() },
                                    containerColor = if (isDarkTheme) SurfaceDark else Color.White,
                                    shape = RoundedCornerShape(20.dp),
                                    title = {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                            Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text("Coming Soon", fontWeight = FontWeight.Bold, color = if (isDarkTheme) Color.White else Color.Black)
                                        }
                                    },
                                    text = {
                                        Text(
                                            "We are unable to serve this service currently.\nAuto-fetch for ${fetchDoc.name} will be available soon.",
                                            color = if (isDarkTheme) TextSecondaryDark else Color(0xFF64748B),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    },
                                    confirmButton = {
                                        Button(
                                            onClick = { vm.dismissFetchDialog() },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                        ) {
                                            Text("OK", fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    dismissButton = null
                                )
                            }
                        }

                        // ── Certificate Viewer Dialog ──
                        val viewDoc = vm.docForView
                        if (viewDoc != null) {
                            CertificateViewerDialog(doc = viewDoc, business = vm.findBusinessFor(viewDoc) ?: BusinessProfile(name = state.currentUserName), onDismiss = { vm.dismissCertDialog() })
                        }

                        } // close if (state.isAppUnlocked)

                        // ── App Unlock Failed Dialog ──
                        if (state.showAppUnlockFailedDialog) {
                            AlertDialog(
                                onDismissRequest = { vm.updateState { it.copy(showAppUnlockFailedDialog = false, showAppUnlockPrompt = true) } },
                                containerColor = if (isDarkTheme) SurfaceDark else Color.White,
                                shape = RoundedCornerShape(20.dp),
                                title = {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text("Authentication Failed", fontWeight = FontWeight.Bold, color = if (isDarkTheme) Color.White else Color.Black)
                                    }
                                },
                                text = {
                                    // Dark mode has no red, so the failure sits on the
                                    // solid light plate with dark text: the loudest
                                    // treatment the six palette colours allow.
                                    Text(
                                        "Authentication failed. Please try again.",
                                        color = if (isDarkTheme) BgDark else Color(0xFF64748B),
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (isDarkTheme) {
                                                    Modifier
                                                        .background(TextPrimaryDark, RoundedCornerShape(10.dp))
                                                        .padding(vertical = 10.dp, horizontal = 12.dp)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    )
                                },
                                confirmButton = {
                                    Button(onClick = { vm.updateState { it.copy(showAppUnlockFailedDialog = false, showAppUnlockPrompt = true) } }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                                        Text("Try Again", fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = null
                            )
                        }

                        // ── Biometric Login Failed Dialog ──
                        if (state.showBiometricLoginFailedDialog) {
                            AlertDialog(
                                onDismissRequest = { vm.updateState { it.copy(showBiometricLoginFailedDialog = false) } },
                                containerColor = if (isDarkTheme) SurfaceDark else Color.White,
                                shape = RoundedCornerShape(20.dp),
                                title = { Text("Biometric Login Unavailable", fontWeight = FontWeight.Bold, color = if (isDarkTheme) Color.White else Color.Black) },
                                text = { Text("Please sign in with your email and password.", color = if (isDarkTheme) TextSecondaryDark else Color(0xFF64748B), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                                confirmButton = {
                                    Button(onClick = { vm.updateState { it.copy(showBiometricLoginFailedDialog = false) } }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                                        Text("OK", fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = null
                            )
                        }

                        // ── Renewal Requested Dialog ──
                        if (state.isAppUnlocked && state.renewalSuccessOrder != null) {
                            val order = state.renewalSuccessOrder!!
                            AlertDialog(
                                onDismissRequest = { vm.dismissRenewalSuccess() },
                                containerColor = if (isDarkTheme) SurfaceDark else Color.White,
                                shape = RoundedCornerShape(20.dp),
                                title = {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text("Renewal Requested", fontWeight = FontWeight.Bold, color = if (isDarkTheme) Color.White else Color.Black)
                                    }
                                },
                                text = {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            "Your license will be uploaded to your Dukaan Locker within 24 hours.",
                                            color = if (isDarkTheme) TextPrimaryDark else Color(0xFF64748B),
                                            textAlign = TextAlign.Center,
                                            // A confirmation reads as an inset panel in dark mode.
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (isDarkTheme) {
                                                        Modifier
                                                            .background(BgDark, RoundedCornerShape(10.dp))
                                                            .padding(vertical = 10.dp, horizontal = 12.dp)
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                        )
                                        if (!order.dlId.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                "DL ID: ${order.dlId}",
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                "Use this DL ID to find your locker folder",
                                                fontSize = 12.sp,
                                                color = if (isDarkTheme) TextSecondaryDark else Color(0xFF64748B),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                },
                                confirmButton = {
                                    Button(onClick = { vm.dismissRenewalSuccess() }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                                        Text("Done", fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = null
                            )
                        }

                        // ── Toast Overlay (bottom notifications) ──
                        // Lives inside the screen box, at its bottom: a message is drawn
                        // over whatever is there (e.g. the sign-in footer) and is not
                        // measured by the column around it, so showing or hiding a toast
                        // never resizes the screen or shifts its layout.
                        // While the fetch dialog (its own window) is open the toast is
                        // rendered inside that dialog instead to avoid a dimmed duplicate.
                        // The app is edge-to-edge, so the IME paints over the bottom of
                        // this box; lift the stack by exactly the keyboard height (a layer
                        // translation, so nothing else moves) instead of leaving messages
                        // such as "Login failed" hidden behind the keyboard.
                        if (state.isAppUnlocked) {
                            val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
                            ToastOverlay(
                                toasts = if (vm.fetchTargetDoc != null) emptyList() else state.toastQueue,
                                onDismiss = { vm.dismissToast(it) },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .then(
                                        if (imeBottomPx > 0) {
                                            Modifier.graphicsLayer { translationY = -imeBottomPx.toFloat() }
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                        }
                    }

                    // ── Bottom Navigation Bar ──
                    // Hidden while the renewal payment overlay is active so it doesn't
                    // paint on top of the payment screen.
                    if (state.isAppUnlocked && state.isLoggedIn && state.viewDocumentId == null && vm.renewalPaymentDoc == null
                            && (state.currentScreen is Screen.OwnerHome || state.currentScreen is Screen.ManagerHome)) {
                        BottomNavBar(
                            currentTab = state.selectedBottomTab,
                            onNavigate = { tab ->
                                if (state.selectedBottomTab == BottomTab.Docs && tab != BottomTab.Docs) {
                                    vm.setSelectedBusinessForDocs(null)
                                    vm.clearTargetMissingDocument()
                                }
                                vm.setBottomTab(tab)
                            },
                            showTeam = state.currentUserRole != "MANAGER"
                        )
                    }
                }
            }
        }
    }
}

// ── Bottom-nav tab host ──
// Position of each tab, used only to pick the slide direction.
private fun BottomTab.position(): Int = when (this) {
    BottomTab.Home -> 0
    BottomTab.Business -> 1
    BottomTab.Docs -> 2
    BottomTab.Team -> 3
    BottomTab.Settings -> 4
}

/**
 * Bottom-nav tabs use the same single-layer bottom-to-top slide as screen
 * pushes: only the incoming tab is composed, so switching tabs never pays
 * for re-measuring the outgoing one.
 */
@Composable
private fun TabContentHost(
    tab: BottomTab,
    content: @Composable (BottomTab) -> Unit
) {
    val prevPos = remember { mutableIntStateOf(tab.position()) }
    val forward = tab.position() >= prevPos.intValue
    LaunchedEffect(tab) { prevPos.intValue = tab.position() }

    val slideAnim = remember(tab) { Animatable(if (forward) 1f else -1f) }
    val alphaAnim = remember(tab) { Animatable(0f) }
    val scaleAnim = remember(tab) { Animatable(0.96f) }
    LaunchedEffect(tab) {
        slideAnim.snapTo(if (forward) 1f else -1f)
        alphaAnim.snapTo(0f)
        scaleAnim.snapTo(0.96f)
        delay(60)
        launch { slideAnim.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }
        launch { alphaAnim.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
        launch { scaleAnim.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = slideAnim.value * size.height
                alpha = alphaAnim.value
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            }
    ) {
        content(tab)
    }
}
