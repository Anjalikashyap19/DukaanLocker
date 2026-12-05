package com.iadv.dukaanlocker

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iadv.dukaanlocker.api.*
import com.iadv.dukaanlocker.ui.navigation.BottomTab
import com.iadv.dukaanlocker.ui.navigation.Screen
import com.iadv.dukaanlocker.ui.theme.ThemeMode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** Client-side budget for a single document auto-fetch call (UI shows a 60s countdown). */
const val FETCH_TIMEOUT_MS = 60_000L

/**
 * Budget for fetching the government CAPTCHA. The backend makes two calls to
 * udyamregistration.gov.in which routinely take 25-60s end to end, so this sits
 * above both [FETCH_TIMEOUT_MS] and the OkHttp read timeout (90s) and acts as a
 * backstop for hangs that happen before the response starts arriving.
 */
const val CAPTCHA_INIT_TIMEOUT_MS = 100_000L

data class AppUiState(
    val isLoggedIn: Boolean = false,
    val authToken: String? = null,
    val currentUserId: Long = -1,
    val currentUserName: String = "",
    val currentUserEmail: String = "",
    val currentUserRole: String = "",
    val currentUserManagerCode: String = "",
    val currentDlId: String = "",
    val shops: List<ShopResponse> = emptyList(),
    val selectedShop: ShopResponse? = null,
    val shopDocuments: List<DocumentResponse> = emptyList(),
    val managers: List<ManagerResponse> = emptyList(),
    val managerShopAssignments: Map<Long, List<String>> = emptyMap(),
    val currentScreen: Screen = Screen.Onboarding,
    val navigationHistory: List<Screen> = emptyList(),
    val editShopTarget: ShopResponse? = null,
    val selectedBottomTab: BottomTab = BottomTab.Home,
    val bottomTabHistory: List<BottomTab> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: String = "en",
    val isLoading: Boolean = false,
    val isLoadingShops: Boolean = false,
    val isLoadingManagers: Boolean = false,
    val isLoadingDocuments: Boolean = false,
    val isAppUnlocked: Boolean = false,
    val appLockEnabled: Boolean = true,
    val isBiometricLoginEnabled: Boolean = false,
    // True from the moment the Google account picker is opened until the backend
    // answers (or the picker is dismissed), so the sign-in button can show a
    // spinner instead of looking frozen while the tokens/API call run.
    val isGoogleSigningIn: Boolean = false,
    val viewDocumentId: Long? = null,
    val viewDocumentName: String = "",
    val showAppUnlockFailedDialog: Boolean = false,
    val showBiometricLoginFailedDialog: Boolean = false,
    val showBiometricLoginPrompt: Boolean = false,
    val biometricLoginFailed: Boolean = false,
    val showAppUnlockPrompt: Boolean = false,
    val notifications: List<NotificationItem> = emptyList(),
    val binNotifications: List<NotificationItem> = emptyList(),
    val unreadNotificationCount: Long = 0,
    val isLoadingNotifications: Boolean = false,
    val fssaCompliance: List<FssaComplianceStatus> = emptyList(),
    val isLoadingFssaCompliance: Boolean = false,
    val showCustomDocDialog: Boolean = false,
    val customDocShopId: Long? = null,
    val selectedBusinessIdForDocs: String? = null,
    val targetMissingDocumentType: String? = null,
    val renewalSuccessOrder: RenewalOrderItem? = null,
    val toastQueue: List<ToastMessage> = emptyList()
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application
    private val api: ApiService = ApiClient.getApiService(application)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    // Transient dialog/picker targets kept outside AppUiState so they are never
    // inferred as permanently-null by release-build optimisations.
    var pendingUploadDoc by mutableStateOf<DocumentItem?>(null)
        private set
    var fetchTargetDoc by mutableStateOf<DocumentItem?>(null)
        private set
    var docForView by mutableStateOf<DocumentItem?>(null)
        private set
    var renewalPaymentDoc: DocumentItem? by mutableStateOf<DocumentItem?>(null)
        private set

    // Payment result state
    private var _paymentCreateResult = mutableStateOf<PaymentCreateResponse?>(null)
    val paymentCreateResult: PaymentCreateResponse? by _paymentCreateResult
    private var _paymentLoading = mutableStateOf(false)
    val paymentLoading: Boolean by _paymentLoading
    private var _paymentError = mutableStateOf<String?>(null)
    val paymentError: String? by _paymentError

    private var _renewalPaymentSuccess = mutableStateOf(false)
    val renewalPaymentSuccess: Boolean by _renewalPaymentSuccess

    private var _waterTestingPaymentSuccess = mutableStateOf(false)
    val waterTestingPaymentSuccess: Boolean by _waterTestingPaymentSuccess

    // FSSAI annual-return filing payment state (separate from document renewal)
    private var _fssaReturnPaymentResult = mutableStateOf<PaymentCreateResponse?>(null)
    val fssaReturnPaymentResult: PaymentCreateResponse? by _fssaReturnPaymentResult
    private var _fssaReturnPaymentLoading = mutableStateOf(false)
    val fssaReturnPaymentLoading: Boolean by _fssaReturnPaymentLoading
    private var _fssaReturnPaymentError = mutableStateOf<String?>(null)
    val fssaReturnPaymentError: String? by _fssaReturnPaymentError

    /** KOB resolved by the backend for the current pending renewal payment (display only). */
    val renewalKobText: String?
        get() = paymentCreateResult?.kob

    /**
     * Serialises notification traffic. Without this a list response could land
     * after the read-marking update and restore an unread count that was just
     * cleared, which is why the badge only went away on the second visit.
     *
     * Declared before the `init` block on purpose: initialisation runs in
     * declaration order and `init` calls [loadNotifications].
     */
    private val notificationsLock = Mutex()

    init {
        val isLoggedIn = ApiClient.isLoggedIn(application)
        val role = ApiClient.getUserRole(application)
        val homeScreen = when {
            !isLoggedIn -> Screen.Onboarding
            role == "MANAGER" -> Screen.ManagerHome
            else -> Screen.OwnerHome
        }
        // Biometric login is disabled by default and stays disabled until the user
        // explicitly enables it. A pref without valid stored credentials is stale
        // (credentials were wiped on key invalidation/decrypt failure) -> heal to OFF.
        LockerStorage.ensureBiometricLoginDefaultDisabled(application)
        val biometricPrefEnabled = LockerStorage.isBiometricLoginEnabled(application)
        val biometricLoginEnabled = biometricPrefEnabled &&
            BiometricCredentialManager.hasStoredCredentials(application)
        if (biometricPrefEnabled && !biometricLoginEnabled) {
            LockerStorage.clearBiometricLoginPreference(application)
        }
        val appLockEnabled = LockerStorage.isAppLockEnabled(application)
        _uiState.value = AppUiState(
            isLoggedIn = isLoggedIn,
            currentScreen = homeScreen,
            authToken = ApiClient.getToken(application),
            currentUserId = ApiClient.getUserId(application),
            currentUserName = ApiClient.getUserName(application),
            currentUserEmail = ApiClient.getUserEmail(application),
            currentUserRole = role,
            currentUserManagerCode = ApiClient.getManagerCode(application),
            currentDlId = ApiClient.getDlId(application),
            themeMode = LockerStorage.getThemeMode(application),
            language = LockerStorage.getLanguage(application),
            isBiometricLoginEnabled = biometricLoginEnabled,
            appLockEnabled = appLockEnabled
        )
        if (isLoggedIn) {
            loadShops()
            if (role == "ADMIN") loadManagers()
            loadNotifications()
        }
    }

    fun updateState(update: (AppUiState) -> AppUiState) {
        _uiState.value = update(_uiState.value)
    }

    fun showToast(message: String, type: ToastType = ToastType.INFO, duration: Long = 3000) {
        val toast = ToastMessage(message = message, type = type, duration = duration)
        // Keep at most three toasts on screen at once.
        updateState { it.copy(toastQueue = (it.toastQueue + toast).takeLast(3)) }
        // Auto-dismiss after duration
        viewModelScope.launch {
            kotlinx.coroutines.delay(duration)
            updateState { state ->
                state.copy(toastQueue = state.toastQueue.filterNot { it.id == toast.id })
            }
        }
    }

    fun dismissToast(toastId: Long) {
        updateState { it.copy(toastQueue = it.toastQueue.filterNot { it.id == toastId }) }
    }

    fun setScreen(screen: Screen) {
        updateState { it.copy(currentScreen = screen) }
    }

    fun navigateTo(screen: Screen) {
        val current = _uiState.value.currentScreen
        if (current != screen) {
            updateState {
                it.copy(
                    navigationHistory = it.navigationHistory + current,
                    currentScreen = screen
                )
            }
        }
    }

    fun goBack() {
        val history = _uiState.value.navigationHistory
        if (history.isNotEmpty()) {
            val previous = history.last()
            updateState {
                it.copy(
                    navigationHistory = it.navigationHistory.dropLast(1),
                    currentScreen = previous
                )
            }
        }
    }

    /**
     * Leaves the sign-in screen for the main (onboarding) screen. Pops the history
     * like [goBack] so the host animates it as a back step; if there is nothing to
     * pop (e.g. restored straight into Login) the screen is pushed normally.
     */
    fun backToOnboarding() {
        if (_uiState.value.navigationHistory.isEmpty()) {
            navigateTo(Screen.Onboarding)
        } else {
            updateState {
                it.copy(
                    navigationHistory = it.navigationHistory.dropLast(1),
                    currentScreen = Screen.Onboarding
                )
            }
        }
    }

    fun setBottomTab(tab: BottomTab) {
        val current = _uiState.value.selectedBottomTab
        if (current != tab) {
            updateState {
                it.copy(
                    bottomTabHistory = it.bottomTabHistory + current,
                    selectedBottomTab = tab
                )
            }
        }
    }

    fun goBackTab() {
        val history = _uiState.value.bottomTabHistory
        if (history.isNotEmpty()) {
            val previous = history.last()
            updateState {
                it.copy(
                    bottomTabHistory = it.bottomTabHistory.dropLast(1),
                    selectedBottomTab = previous
                )
            }
        }
    }

    fun setSelectedBusinessForDocs(businessId: String?) {
        updateState { it.copy(selectedBusinessIdForDocs = businessId) }
    }

    fun setTargetMissingDocument(documentType: String) {
        updateState { it.copy(targetMissingDocumentType = documentType) }
    }

    fun clearTargetMissingDocument() {
        updateState { it.copy(targetMissingDocumentType = null) }
    }

    fun openNotificationFromList(notification: NotificationItem) {
        when (notification.type) {
            "MISSING_DOCUMENT" ->
                openMissingDocumentRoute(notification.referenceId, notification.metadata)
            "FSSAI_RETURN_REMINDER", "FSSAI_RETURN_FINE" ->
                notification.referenceId?.let { navigateTo(Screen.FssaCompliance(it)) }
            "WATER_TESTING_RENEWAL" ->
                notification.referenceId?.let { shopId ->
                    notification.metadata?.let { documentId ->
                        documentId.toLongOrNull()?.let { docId ->
                            navigateTo(Screen.WaterTestingPayment(shopId, docId))
                        }
                    }
                }
        }
    }

    private fun openMissingDocumentRoute(shopId: Long?, documentType: String?) {
        // Return to the screen we came from (Owner/Manager home) so the user lands on Docs
        if (_uiState.value.navigationHistory.isNotEmpty()) goBack() else navigateToHome()
        setBottomTab(BottomTab.Docs)
        if (shopId != null) {
            setSelectedBusinessForDocs(shopId.toString())
            loadDocuments(shopId)
            if (_uiState.value.shops.isEmpty()) loadShops()
        }
        documentType?.let { setTargetMissingDocument(it) }
    }

    /**
     * Routes the app based on a tapped notification (extras captured by
     * MainActivity before composition). Safe to call repeatedly — the pending
     * route is consumed only when the user is logged in and unlocked.
     */
    fun consumePendingNotificationRoute() {
        if (!uiState.value.isLoggedIn) return
        val pending = MainActivity.pendingNotificationRoute ?: return
        MainActivity.clearPendingNotificationRoute()
        when (pending.type) {
            "MISSING_DOCUMENT" -> openMissingDocumentRoute(pending.shopId, pending.documentType)
            "EXPIRING_SOON", "EXPIRED", "RENEWAL_REQUESTED", "RENEWAL_COMPLETED" ->
                if (uiState.value.currentScreen != Screen.Notifications) navigateTo(Screen.Notifications)
            "FSSAI_RETURN_REMINDER", "FSSAI_RETURN_FINE" ->
                pending.shopId?.let { navigateTo(Screen.FssaCompliance(it)) }
            "WATER_TESTING_RENEWAL" ->
                pending.shopId?.let { shopId ->
                    pending.documentType?.let { documentType ->
                        documentType.toLongOrNull()?.let { docId ->
                            navigateTo(Screen.WaterTestingPayment(shopId, docId))
                        }
                    }
                }
        }
    }

    /** Consumes the Easebuzz payment return deep-link and verifies payment with backend before marking success. */
    fun consumePendingPaymentRoute() {
        val pending = MainActivity.pendingPaymentRoute ?: return
        MainActivity.clearPendingPaymentRoute()
        if (pending.type == "PAYMENT_SUCCESS") {
            pending.paymentId?.let { verifyPayment(it) }
                ?: run { _renewalPaymentSuccess.value = true }
        } else if (pending.type == "PAYMENT_CANCEL") {
            pending.paymentId?.let { cancelRenewalPayment(it) }
            resetRenewalPayment()
        }
    }

    /** Verifies a payment with the backend before marking renewal success. Never trusts client-only result. */
    fun verifyPayment(paymentId: Long) {
        viewModelScope.launch {
            try {
                val response = api.getPayment(paymentId)
                if (response.isSuccessful) {
                    val status = response.body()?.status
                    if (status == "COMPLETED") {
                        _renewalPaymentSuccess.value = true
                    } else {
                        _paymentError.value = "Payment not yet completed: $status"
                    }
                } else {
                    _paymentError.value = "Failed to verify payment: ${response.parseErrorMessage()}"
                }
            } catch (e: Exception) {
                _paymentError.value = "Network error verifying payment: ${e.message}"
            }
        }
    }

    /** Verifies a water testing payment with the backend before marking success. Never trusts client-only result. */
    fun verifyWaterTestingPayment(paymentId: Long) {
        viewModelScope.launch {
            try {
                val response = api.getPayment(paymentId)
                if (response.isSuccessful) {
                    val status = response.body()?.status
                    if (status == "COMPLETED") {
                        _waterTestingPaymentSuccess.value = true
                    } else {
                        _paymentError.value = "Payment not yet completed: $status"
                    }
                } else {
                    _paymentError.value = "Failed to verify payment: ${response.parseErrorMessage()}"
                }
} catch (e: Exception) {
            _paymentError.value = "Network error verifying payment: ${e.message}"
        }
    }

    // FSSAI annual-return filing payment state (separate from document renewal)
        val history = _uiState.value.bottomTabHistory
        if (history.isNotEmpty()) {
            val previous = history.last()
            updateState {
                it.copy(
                    bottomTabHistory = it.bottomTabHistory.dropLast(1),
                    selectedBottomTab = previous
                )
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        LockerStorage.saveThemeMode(context, mode)
        updateState { it.copy(themeMode = mode) }
    }

    fun setLanguage(code: String) {
        LockerStorage.saveLanguage(context, code)
        updateState { it.copy(language = code) }
    }

    fun setAppLock(enabled: Boolean) {
        LockerStorage.saveAppLockEnabled(context, enabled)
        updateState { it.copy(appLockEnabled = enabled) }
    }

    fun navigateToHome() {
        val role = _uiState.value.currentUserRole
        clearTransientDocumentTargets()
        updateState {
            it.copy(
                currentScreen = if (role == "MANAGER") Screen.ManagerHome else Screen.OwnerHome,
                selectedBottomTab = BottomTab.Home,
                bottomTabHistory = emptyList(),
                navigationHistory = emptyList(),
                shops = emptyList(),
                shopDocuments = emptyList(),
                managers = emptyList(),
                managerShopAssignments = emptyMap(),
                selectedShop = null,
                editShopTarget = null,
                viewDocumentId = null,
                viewDocumentName = ""
            )
        }
        loadShops()
        if (role == "ADMIN") loadManagers()
        loadNotifications()
    }

    fun navigateToLogin() {
        updateState {
            it.copy(
                currentScreen = Screen.Login,
                biometricLoginFailed = false,
                showBiometricLoginPrompt = false
            )
        }
    }

    fun logout() {
        // Capture JWT before clearAuth; unregister runs async with this snapshot.
        val jwtSnapshot = ApiClient.getToken(context)
        viewModelScope.launch { ApiClient.unregisterDeviceToken(context, jwtSnapshot) }
        ApiClient.clearAuth(context)
        clearTransientDocumentTargets()
        updateState {
            it.copy(
                isLoggedIn = false,
                authToken = null,
                currentUserId = -1,
                currentUserName = "",
                currentUserEmail = "",
                currentUserRole = "",
                currentUserManagerCode = "",
                currentDlId = "",
                shops = emptyList(),
                shopDocuments = emptyList(),
                managers = emptyList(),
                managerShopAssignments = emptyMap(),
                selectedShop = null,
                editShopTarget = null,
                viewDocumentId = null,
                viewDocumentName = "",
                currentScreen = Screen.Login,
                navigationHistory = emptyList(),
                bottomTabHistory = emptyList(),
                selectedBottomTab = BottomTab.Home
            )
        }
        showToast("Logged out", ToastType.INFO)
    }

    fun logoutManager() {
        // Capture JWT before clearAuth; unregister runs async with this snapshot.
        val jwtSnapshot = ApiClient.getToken(context)
        viewModelScope.launch { ApiClient.unregisterDeviceToken(context, jwtSnapshot) }
        ApiClient.clearAuth(context)
        clearTransientDocumentTargets()
        updateState {
            it.copy(
                isLoggedIn = false,
                authToken = null,
                currentUserId = -1,
                currentUserName = "",
                currentUserEmail = "",
                currentUserRole = "",
                currentUserManagerCode = "",
                currentDlId = "",
                shops = emptyList(),
                shopDocuments = emptyList(),
                managers = emptyList(),
                managerShopAssignments = emptyMap(),
                selectedShop = null,
                editShopTarget = null,
                viewDocumentId = null,
                viewDocumentName = "",
                currentScreen = Screen.Login,
                navigationHistory = emptyList(),
                bottomTabHistory = emptyList(),
                selectedBottomTab = BottomTab.Home
            )
        }
    }

    fun saveAuth(auth: AuthResponse, sendWelcomePush: Boolean = false) {
        ApiClient.saveAuth(context, auth)
        updateState {
            it.copy(
                authToken = auth.token,
                currentUserId = auth.userId,
                currentUserName = auth.userName,
                currentUserEmail = auth.emailId,
                currentUserRole = auth.role,
                currentUserManagerCode = auth.managerCode ?: it.currentUserManagerCode,
                currentDlId = auth.dlId ?: it.currentDlId,
                isLoggedIn = true
            )
        }
        registerCurrentFcmToken(sendWelcomePush)
    }

    /**
     * Registers the current FCM token only after auth has been persisted. Token
     * generation can complete before login, so registration from Activity startup
     * alone is not sufficient.
     */
    private fun registerCurrentFcmToken(sendWelcomePush: Boolean) {
        com.google.firebase.messaging.FirebaseMessaging.getInstance().token
            .addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    android.util.Log.e("FCM", "Unable to obtain FCM token", task.exception)
                    return@addOnCompleteListener
                }
                val token = task.result
                if (token.isNullOrBlank()) {
                    android.util.Log.e("FCM", "Firebase returned an empty FCM token")
                    return@addOnCompleteListener
                }
                viewModelScope.launch {
                    ApiClient.registerDeviceToken(context, token, sendWelcomePush = sendWelcomePush)
                }
}
    }

    fun moveToBin() {
        viewModelScope.launch {
            try {
                val response = api.moveToBin()
                if (response.isSuccessful) {
                    updateState { it.copy(notifications = emptyList(), unreadNotificationCount = 0) }
                    loadNotifications()
                    showToast("All notifications moved to bin", ToastType.SUCCESS)
                } else {
                    showToast("Failed to move notifications to bin: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("Notifications", "Failed to move to bin: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun openDocument(doc: DocumentItem) {
        val docId = doc.id.toLongOrNull()
        if (docId != null) {
            updateState { it.copy(viewDocumentId = docId, viewDocumentName = doc.name) }
        } else {
            docForView = doc
        }
    }

    fun closeDocumentViewer() {
        updateState { it.copy(viewDocumentId = null, viewDocumentName = "") }
    }

    fun showFetchDialog(doc: DocumentItem) {
        fetchTargetDoc = doc
    }

    fun dismissFetchDialog() {
        fetchTargetDoc = null
    }

    fun dismissCertDialog() {
        docForView = null
    }

    fun setPendingUpload(doc: DocumentItem?) {
        pendingUploadDoc = doc
    }

    private fun clearTransientDocumentTargets() {
        pendingUploadDoc = null
        fetchTargetDoc = null
        docForView = null
        renewalPaymentDoc = null
    }

    fun startRenewalPayment(doc: DocumentItem) {
        renewalPaymentDoc = doc
        _paymentCreateResult.value = null
        _paymentError.value = null
    }

    fun startApplyNewLicence(doc: DocumentItem) {
        // For cancelled licence (>180 days expired), open the IndiaAdvocacy apply page
        val applyUrl = "https://indiaadvocacy.in/license/food-license/"
        try {
            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(applyUrl))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            showToast("Opening FSSAI licence application page", ToastType.INFO)
        } catch (e: Exception) {
            showToast("Could not open application page: ${e.message}", ToastType.ERROR)
        }
    }

    fun cancelRenewalPayment() {
        renewalPaymentDoc = null
        _paymentCreateResult.value = null
        _paymentError.value = null
        navigateToHome()
    }

    fun onRenewalPaymentSuccess() {
        renewalPaymentDoc = null
        _paymentCreateResult.value = null
        _paymentError.value = null
        _renewalPaymentSuccess.value = false
        showToast("Renewal payment initiated successfully", ToastType.SUCCESS)
        navigateToHome()
    }

    fun onWaterTestingPaymentSuccess() {
        _paymentCreateResult.value = null
        _paymentError.value = null
        showToast("Water testing payment initiated successfully", ToastType.SUCCESS)
        navigateToHome()
    }

    fun createRenewalPayment(doc: DocumentItem, durationYears: Int, kob: String? = null) {
        val shopId = doc.businessId.toLongOrNull()
        if (shopId == null) {
            _paymentError.value = "Invalid shop"
            return
        }
        viewModelScope.launch {
            _paymentLoading.value = true
            _paymentError.value = null
            try {
                val response = api.createRenewalPayment(
                    PaymentCreateRequest(shopId = shopId, documentType = doc.type, durationYears = durationYears, kob = kob)
                )
                if (response.isSuccessful) {
                    val result = response.body()
                    if (result != null) {
                        _paymentCreateResult.value = result
                    } else {
                        _paymentError.value = "Failed to create payment"
                    }
                } else {
                    _paymentError.value = response.parseErrorMessage()
                }
            } catch (e: Exception) {
                _paymentError.value = "Network error: ${e.message}"
            }
            _paymentLoading.value = false
        }
    }

    /** Clear a pending renewal payment result so the Pay button can be shown again (retry). */
    fun resetRenewalPayment() {
        _paymentCreateResult.value = null
        _paymentError.value = null
    }

    /**
     * Cancel a pending payment transaction on the server when the user aborts
     * checkout on the Easebuzz gateway. Marks the transaction FAILED so the next
     * {@link #createRenewalPayment} call creates a brand-new transaction with a
     * fresh access key instead of reusing the cancelled one.
     */
    fun cancelRenewalPayment(paymentId: Long?) {
        paymentId?.let { id ->
            viewModelScope.launch {
                try {
                    api.cancelRenewalPayment(id)
                } catch (e: Exception) {
                    // Best-effort cancel; retry will still work after the 15-min server expiry
                }
            }
        }
    }

    /**
     * Create a water testing payment via the backend. Returns the Easebuzz
     * access key and checkout URL for the selected test type.
     */
    fun createWaterTestingPayment(shopId: Long, documentId: Long?, testType: String) {
        viewModelScope.launch {
            _paymentLoading.value = true
            _paymentError.value = null
            try {
                val response = api.createWaterTestingPayment(
                    WaterTestingPaymentRequest(shopId = shopId, documentId = documentId, testType = testType)
                )
                if (response.isSuccessful) {
                    val result = response.body()
                    if (result != null) {
                        _paymentCreateResult.value = result
                    } else {
                        _paymentError.value = "Failed to create payment"
                    }
                } else {
                    _paymentError.value = response.parseErrorMessage()
                }
            } catch (e: Exception) {
                _paymentError.value = "Network error: ${e.message}"
            }
            _paymentLoading.value = false
        }
    }

    /** Start an FSSAI annual-return filing payment (late fee + service charge). */
    fun createFssaReturnPayment(
        shopId: Long,
        financialYear: String?,
        annualTurnover: Double,
        employeeCount: Int?,
        foodCategory: String?,
        notes: String?
    ) {
        viewModelScope.launch {
            _fssaReturnPaymentLoading.value = true
            _fssaReturnPaymentError.value = null
            _fssaReturnPaymentResult.value = null
            try {
                val response = api.createFssaReturnPayment(
                    FssaReturnPaymentRequest(
                        shopId = shopId,
                        financialYear = financialYear,
                        annualTurnover = annualTurnover,
                        employeeCount = employeeCount,
                        kindOfBusiness = null,
                        foodCategory = foodCategory,
                        notes = notes
                    )
                )
                val result = response.body()
                if (response.isSuccessful && result != null) {
                    _fssaReturnPaymentResult.value = result
                } else if (response.isSuccessful) {
                    _fssaReturnPaymentError.value = "Failed to create payment"
                } else {
                    _fssaReturnPaymentError.value = response.parseErrorMessage()
                }
            } catch (e: Exception) {
                _fssaReturnPaymentError.value = "Network error: ${e.message}"
            }
            _fssaReturnPaymentLoading.value = false
        }
    }

    /** Verify an FSSAI annual-return payment with the backend (never trust the SDK alone). */
    fun verifyFssaReturnPayment(paymentId: Long) {
        viewModelScope.launch {
            try {
                val response = api.getPayment(paymentId)
                val status = response.body()?.status
                if (response.isSuccessful && status == "COMPLETED") {
                    _fssaReturnPaymentResult.value = null
                    _fssaReturnPaymentError.value = null
                    loadFssaCompliance()
                    showToast("Payment received. Our team will file your FSSAI return.", ToastType.SUCCESS)
                } else {
                    _fssaReturnPaymentError.value =
                        "Payment not completed yet: ${status ?: response.parseErrorMessage()}"
                }
            } catch (e: Exception) {
                _fssaReturnPaymentError.value = "Network error verifying payment: ${e.message}"
            }
        }
    }

    fun resetFssaReturnPayment() {
        _fssaReturnPaymentResult.value = null
        _fssaReturnPaymentError.value = null
    }

    fun findBusinessFor(doc: DocumentItem): BusinessProfile? {
        return _uiState.value.shops.find { it.id.toString() == doc.businessId }?.let { shopToBusiness(it) }
    }

    fun shopToBusiness(shop: ShopResponse): BusinessProfile = BusinessProfile(
        id = shop.id.toString(),
        name = shop.shopName,
        ownerName = shop.ownerName,
        category = shop.category,
        scale = shop.scale,
        state = shop.state,
        city = shop.city,
        branchName = shop.branchName ?: "",
        isPrimary = shop.isPrimary
    )

    fun toDocumentItems(docs: List<DocumentResponse>): List<DocumentItem> = docs.map { doc ->
        DocumentItem(
            id = doc.id.toString(),
            businessId = doc.shopId.toString(),
            type = doc.documentType,
            name = mapDocumentName(doc.documentType),
            status = when (doc.status) {
                "UPLOADED", "VALID" -> "UPLOADED"
                "NOT_UPLOADED" -> "MISSING"
                else -> doc.status
            },
            regNumber = doc.documentNumber ?: "",
            expiryDate = doc.expiryDate ?: "",
            issueDate = doc.issueDate ?: "",
            fileUrl = doc.fileUrl,
            kindOfBusiness = doc.kindOfBusiness
        )
    }

    private fun mapDocumentName(type: String): String = when (type) {
        "MSME_CERTIFICATE" -> "MSME Certificate"
        "GST" -> "GST Registration"
        "PAN" -> "PAN Card"
        "FSSAI_FOOD_LICENSE" -> "FSSAI Food License"
        "TRADE_LICENSE" -> "Trade License"
        "SHOP_ESTABLISHMENT" -> "Shop & Establishment"
        "PROFESSIONAL_TAX" -> "Professional Tax"
        "TRADEMARK" -> "Trademark"
        "PROPERTY_TAX" -> "Property Tax"
        "IEC" -> "Import Export Code"
        "POLLUTION_CONTROL" -> "Pollution Control"
        "FIRE_SAFETY" -> "Fire Safety"
        "LABOUR_LICENSE" -> "Labour License"
        "SHOP_INSURANCE" -> "Shop Insurance"
        "DRUG_LICENSE" -> "Drug License"
        else -> type.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
    }

    fun loadShops() {
        viewModelScope.launch {
            updateState { it.copy(isLoadingShops = true) }
            try {
                val role = _uiState.value.currentUserRole.trim().uppercase()
                val token = ApiClient.getToken(context)
                android.util.Log.d("AppViewModel", "loadShops: role=$role, token present: ${token != null}, token prefix: ${token?.substring(0, Math.min(20, token.length)) ?: "null"}...")
                android.util.Log.d("AppViewModel", "loadShops: calling ${if (role == "MANAGER") "getMyAssignedShops" else "getMyShops"}")
                val response = if (role == "MANAGER") {
                    api.getMyAssignedShops()
                } else {
                    api.getMyShops()
                }
                if (response.isSuccessful) {
                    val shopList = (response.body() ?: emptyList()).toList()
                    updateState { it.copy(shops = shopList) }
                    android.util.Log.d("AppViewModel", "loadShops: loaded ${shopList.size} shops")
                    supervisorScope {
                        shopList.forEach { shop ->
                            async { loadDocuments(shop.id) }
                        }
                    }
                } else {
                    val errorBody = response.errorBody()?.string() ?: "no body"
                    android.util.Log.e("AppViewModel", "loadShops: HTTP ${response.code()} body=$errorBody")
                    showToast("Failed to load assigned shops (HTTP ${response.code()})", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("AppViewModel", "Failed to load shops: ${e.message}", e)
                showToast("Network error loading shops: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoadingShops = false) }
        }
    }

    fun loadDocuments(shopId: Long) {
        viewModelScope.launch {
            updateState { it.copy(isLoadingDocuments = true) }
            try {
                val response = api.getShopDocuments(shopId)
                if (response.isSuccessful) {
                    val docs = response.body() ?: emptyList()
                    _uiState.update { state ->
                        state.copy(shopDocuments = state.shopDocuments.filter { d -> d.shopId != shopId } + docs)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("AppViewModel", "Failed to load documents for shop $shopId", e)
            }
            updateState { it.copy(isLoadingDocuments = false) }
        }
    }

    fun loadManagers() {
        viewModelScope.launch {
            updateState { it.copy(isLoadingManagers = true) }
            try {
                val response = api.getManagers()
                if (response.isSuccessful) {
                    val mgrs = (response.body() ?: emptyList()).toList()
                    updateState { it.copy(managers = mgrs) }
                    val assignments = mutableMapOf<Long, List<String>>()
                    supervisorScope {
                        mgrs.map { mgr ->
                            async {
                                try {
                                    val shopsResponse = api.getManagerShops(mgr.id)
                                    if (shopsResponse.isSuccessful) {
                                        mgr.id to (shopsResponse.body() ?: emptyList()).map { it.id.toString() }
                                    } else {
                                        mgr.id to emptyList<String>()
                                    }
                                } catch (e: Exception) {
                                    mgr.id to emptyList<String>()
                                }
                            }
                        }.forEach { deferred ->
                            val (mgrId, shopIds) = deferred.await()
                            assignments[mgrId] = shopIds
                        }
                    }
                    updateState { it.copy(managerShopAssignments = assignments) }
                }
            } catch (e: Exception) {
                android.util.Log.e("AppViewModel", "Failed to load managers", e)
            }
            updateState { it.copy(isLoadingManagers = false) }
        }
    }

    fun login(email: String, password: String, onDone: (success: Boolean) -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            var success = false
            try {
                val response = api.login(LoginRequest(emailId = email, password = password))
                val auth = response.body()
                if (response.isSuccessful && auth != null) {
                    success = true
                    saveAuth(auth, sendWelcomePush = true)
                    navigateToHome()
                    showToast("Welcome, ${_uiState.value.currentUserName}!", ToastType.SUCCESS)
                } else {
                    showToast("Login failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
            onDone(success)
        }
    }

    fun loginByMobile(mobileNumber: String, password: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.loginByMobile(MobileLoginRequest(mobileNumber = mobileNumber.trim(), password = password))
                if (response.isSuccessful) {
                    val auth = response.body() ?: return@launch
                    saveAuth(auth, sendWelcomePush = true)
                    navigateToHome()
                    showToast("Welcome, ${auth.userName}!", ToastType.SUCCESS)
                    onResult(true, null)
                } else {
                    onResult(false, response.parseErrorMessage())
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}")
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    fun register(name: String, email: String, password: String, mobile: String, onDone: () -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.register(RegisterRequest(userName = name, mobileNumber = mobile, emailId = email, password = password))
                if (response.isSuccessful) {
                    val auth = response.body() ?: return@launch
                    saveAuth(auth, sendWelcomePush = false)
                    updateState { it.copy(currentScreen = Screen.Wizard) }
                    showToast("Account created! Welcome, ${_uiState.value.currentUserName}!", ToastType.SUCCESS)
                } else {
                    showToast("Registration failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
            onDone()
        }
    }

    fun registerWithMsme(msmeNumber: String, mobile: String, sessionId: String, captchaText: String, onDone: () -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.registerWithMsme(RegisterWithMsmeRequest(msmeNumber = msmeNumber, mobileNumber = mobile, sessionId = sessionId, captchaText = captchaText))
                if (response.isSuccessful) {
                    val auth = response.body() ?: return@launch
                    val authResponse = AuthResponse(
                        token = auth.token, tokenType = auth.tokenType, userId = auth.userId,
                        userName = auth.userName, mobileNumber = auth.mobileNumber, emailId = auth.emailId,
                        role = auth.role, dlId = auth.dlId, certificatePdfUrl = auth.certificatePdfUrl,
                        shopId = auth.shopId, shopName = auth.shopName
                    )
                    saveAuth(authResponse, sendWelcomePush = false)
                    updateState { it.copy(currentScreen = Screen.OwnerHome) }
                    loadShops()
                    if (auth.role == "ADMIN") loadManagers()
                    loadNotifications()
                    showToast("MSME verified! Welcome, ${auth.userName}!", ToastType.SUCCESS)
                } else {
                    showToast("MSME registration failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
            onDone()
        }
    }

    fun loginByCode(code: String, onDone: (success: Boolean) -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            var success = false
            try {
                val response = api.loginByCode(ManagerCodeLoginRequest(managerCode = code))
                val auth = response.body()
                if (response.isSuccessful && auth != null) {
                    success = true
                    saveAuth(auth, sendWelcomePush = true)
                    updateState { it.copy(currentScreen = Screen.ManagerHome) }
                    loadShops()
                    loadNotifications()
                    showToast("Welcome, ${auth.userName}!", ToastType.SUCCESS)
                } else {
                    showToast("Login failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
            onDone(success)
        }
    }

    /**
     * Requests an OTP for the given Udyam number.
     *
     * [onResult] receives the outcome plus the server's rate-limit state, so the caller
     * can start a countdown. On a 429 the state describes the retry wait; on success it
     * carries the post-send cooldown and how many sends remain before the lockout.
     */
    fun msmeLoginRequest(
        msmeNumber: String,
        onResult: (Boolean, String?, RateLimitInfo?) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val response = api.msmeLoginRequest(MsmeOtpRequest(msmeNumber = msmeNumber))
                if (response.isSuccessful) {
                    val body = response.body()
                    onResult(
                        true,
                        body?.message,
                        RateLimitInfo(
                            retryAfterSeconds = body?.resendAvailableInSeconds ?: 0,
                            remainingSends = body?.remainingSends ?: 0
                        )
                    )
                } else {
                    val parsed = response.parseOtpError()
                    onResult(false, parsed.message, parsed.limit)
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}", null)
            }
        }
    }

    fun msmeLoginVerify(msmeNumber: String, otp: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.msmeLoginVerify(MsmeOtpVerifyRequest(msmeNumber = msmeNumber, otp = otp))
                if (response.isSuccessful) {
                    val auth = response.body() ?: return@launch
                    val authResponse = AuthResponse(
                        token = auth.token, tokenType = auth.tokenType, userId = auth.userId,
                        userName = auth.userName, mobileNumber = auth.mobileNumber, emailId = auth.emailId,
                        role = auth.role, dlId = auth.dlId, certificatePdfUrl = auth.certificatePdfUrl,
                        shopId = auth.shopId, shopName = auth.shopName
                    )
                    saveAuth(authResponse, sendWelcomePush = true)
                    updateState { it.copy(currentScreen = Screen.OwnerHome) }
                    loadShops()
                    if (auth.role == "ADMIN") loadManagers()
                    loadNotifications()
                    showToast("Welcome back, ${auth.userName}!", ToastType.SUCCESS)
                    onResult(true, null)
                } else {
                    onResult(false, response.parseErrorMessage())
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}")
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    /**
     * Whether [email] belongs to an owner account that can reset its password, plus
     * the last three digits of its registered mobile so the reset screen can say
     * which number it is asking for.
     *
     * The three outcomes stay distinct: a matching account, a non-matching email, and
     * "could not ask" (throttled or offline). Only the first may open the reset flow;
     * the third must not be shown as "email not registered".
     */
    fun mobileHint(email: String, onResult: (MobileHintResult) -> Unit) {
        viewModelScope.launch {
            try {
                val response = api.mobileHint(MobileHintRequest(emailId = email.trim()))
                if (response.isSuccessful) {
                    val body = response.body()
                    if (body == null) {
                        onResult(MobileHintResult(failed = true))
                    } else {
                        // A server older than the email gate omits `registered` (prod
                        // can still be one release behind the app). Such a server only
                        // returns the mobile tail for an account that may reset, and
                        // null for every other address, so the tail itself is the
                        // answer — never assume "registered" just because a 200 came
                        // back, or dummy emails would open the reset flow.
                        val registered = body.registered
                            ?: !body.mobileEnding.isNullOrBlank()
                        onResult(
                            MobileHintResult(
                                registered = registered,
                                mobileEnding = body.mobileEnding
                            )
                        )
                    }
                } else if (response.code() == 429) {
                    val parsed = response.parseOtpError()
                    onResult(
                        MobileHintResult(retryAfterSeconds = parsed.limit?.retryAfterSeconds ?: 60)
                    )
                } else {
                    onResult(MobileHintResult(failed = true))
                }
            } catch (e: Exception) {
                onResult(MobileHintResult(failed = true))
            }
        }
    }

    /**
     * Requests a password-reset OTP for a registered owner mobile number.
     *
     * The server answers identically whether or not the number holds an eligible
     * account, so [onResult] success means "the request was accepted", not "an OTP
     * was sent to a real account" — the UI must never claim otherwise.
     */
    fun forgotPasswordRequest(
        email: String,
        mobileNumber: String,
        onResult: (Boolean, String?, RateLimitInfo?) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val response = api.forgotPassword(
                    ForgotPasswordRequest(emailId = email.trim(), mobileNumber = mobileNumber)
                )
                if (response.isSuccessful) {
                    val body = response.body()
                    onResult(
                        true,
                        body?.message,
                        RateLimitInfo(
                            retryAfterSeconds = body?.resendAvailableInSeconds ?: 0,
                            remainingSends = body?.remainingSends ?: 0
                        )
                    )
                } else {
                    val parsed = response.parseOtpError()
                    onResult(false, parsed.message, parsed.limit)
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}", null)
            }
        }
    }

    /** Verifies the reset OTP and stores the new password. Success means sign in. */
    fun resetPassword(
        email: String,
        mobileNumber: String,
        otp: String,
        password: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.resetPassword(
                    ResetPasswordRequest(
                        emailId = email.trim(),
                        mobileNumber = mobileNumber,
                        otp = otp,
                        password = password
                    )
                )
                if (response.isSuccessful) {
                    val msg = response.body()?.message
                    showToast(msg ?: "Password updated. Sign in with your new password.", ToastType.SUCCESS)
                    onResult(true, msg)
                } else {
                    onResult(false, response.parseErrorMessage())
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}")
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    /** Step 1 of mobile login: send OTP to a registered mobile number. */
    fun mobileLoginSendOtp(
        mobileNumber: String,
        onResult: (Boolean, String?, MobileLoginSendOtpResponse?) -> Unit
    ) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.mobileLoginSendOtp(
                    MobileLoginSendOtpRequest(mobileNumber = mobileNumber.trim())
                )
                if (response.isSuccessful) {
                    val body = response.body()
                    onResult(body?.sent ?: false, body?.message, body)
                } else {
                    val parsed = response.parseOtpError()
                    onResult(false, parsed.message, null)
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}", null)
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    /** Step 2 of mobile login: verify OTP + set a new password, then sign in with the JWT. */
    fun mobileLoginVerifyAndSetPassword(
        mobileNumber: String,
        otp: String,
        password: String,
        confirmPassword: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.mobileLoginVerifyAndSetPassword(
                    MobileLoginSetPasswordRequest(
                        mobileNumber = mobileNumber.trim(),
                        otp = otp.trim(),
                        password = password,
                        confirmPassword = confirmPassword
                    )
                )
                if (response.isSuccessful) {
                    val body = response.body() ?: return@launch
                    if (body.success && body.token != null) {
                        val auth = AuthResponse(
                            token = body.token,
                            tokenType = body.tokenType ?: "Bearer",
                            userId = body.userId ?: -1,
                            userName = body.userName ?: "",
                            mobileNumber = body.mobileNumber ?: "",
                            emailId = body.emailId ?: "",
                            role = body.role ?: "",
                            dlId = null
                        )
                        saveAuth(auth, sendWelcomePush = true)
                        navigateToHome()
                        showToast("Welcome, ${auth.userName}!", ToastType.SUCCESS)
                        onResult(true, body.message)
                    } else {
                        onResult(false, body.message ?: "Password could not be set.")
                    }
                } else {
                    onResult(false, response.parseErrorMessage())
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}")
            }
            updateState { it.copy(isLoading = false) }
        }
    }
    fun requestEmailChangeCode(email: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.requestEmailChangeCode(
                    EmailVerificationRequest(email = email.trim())
                )
                if (response.isSuccessful) {
                    onResult(true, "Verification code sent to ${email.trim()}")
                } else {
                    onResult(false, response.parseErrorMessage())
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}")
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    /** Step 2: verify the emailed code and persist the new email address. */
    fun confirmEmailChange(email: String, code: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.updateEmail(
                    EmailUpdateRequest(email = email.trim(), code = code.trim())
                )
                if (response.isSuccessful) {
                    val newEmail = response.body()?.emailId ?: email.trim()
                    ApiClient.updateProfileContact(context, email = newEmail)
                    updateState { it.copy(currentUserEmail = newEmail) }
                    showToast("Email address updated", ToastType.SUCCESS)
                    onResult(true, null)
                } else {
                    onResult(false, response.parseErrorMessage())
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}")
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    /** Step 1 of changing the account mobile: Fast2SMS OTP to the new number. */
    fun requestMobileChangeOtp(
        mobile: String,
        onResult: (Boolean, String?, RateLimitInfo?) -> Unit
    ) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.requestMobileChangeOtp(
                    MobileVerificationRequest(mobile = mobile.trim())
                )
                if (response.isSuccessful) {
                    val body = response.body()
                    onResult(
                        true,
                        body?.devOtp?.let { "Dev OTP: $it" } ?: "OTP sent to ${mobile.trim()}",
                        RateLimitInfo(
                            retryAfterSeconds = body?.resendAvailableInSeconds ?: 0,
                            remainingSends = body?.remainingSends ?: 0
                        )
                    )
                } else {
                    val parsed = response.parseOtpError()
                    onResult(false, parsed.message, parsed.limit)
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}", null)
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    /** Step 2: verify the Fast2SMS OTP and persist the new mobile number. */
    fun confirmMobileChange(mobile: String, otp: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.updateMobile(
                    MobileUpdateRequest(mobile = mobile.trim(), otp = otp.trim())
                )
                if (response.isSuccessful) {
                    val newMobile = response.body()?.mobileNumber ?: mobile.trim()
                    ApiClient.updateProfileContact(context, mobile = newMobile)
                    showToast("Mobile number updated", ToastType.SUCCESS)
                    onResult(true, null)
                } else {
                    onResult(false, response.parseErrorMessage())
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}")
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    fun biometricLogin(credentials: BiometricCredentials, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val response = api.biometricLogin(BiometricLoginRequest(userId = credentials.userId, emailId = credentials.email, token = credentials.token))
                if (response.isSuccessful) {
                    val auth = response.body() ?: return@launch
                    saveAuth(auth, sendWelcomePush = true)
                    navigateToHome()
                    showToast("Welcome back, ${_uiState.value.currentUserName}!", ToastType.SUCCESS)
                    onResult(true, null)
                } else {
                    onResult(false, response.parseErrorMessage())
                }
            } catch (e: Exception) {
                onResult(false, "Network error: ${e.message}")
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    fun createManager(name: String, bizList: List<String>) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val timestamp = System.currentTimeMillis() % 10000000L
                val uniqueMobile = "9${timestamp.toString().padStart(9, '0')}"
                val uniqueSuffix = (1000..9999).random()
                val emailPrefix = name.lowercase().replace(" ", ".")
                val uniqueEmail = "${emailPrefix}${uniqueSuffix}@dukaanlocker.com"
                val response = api.createManager(CreateManagerRequest(userName = name, mobileNumber = uniqueMobile, emailId = uniqueEmail))
                if (response.isSuccessful) {
                    val newMgr = response.body() ?: return@launch
                    for (bizId in bizList) {
                        val shopId = bizId.toLongOrNull()
                        if (shopId != null) api.assignShopToManager(newMgr.id, shopId)
                    }
                    loadManagers()
                    showToast("Manager '$name' created!\nCode: ${newMgr.managerCode}", ToastType.SUCCESS)
                } else {
                    showToast("Failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    fun deleteManager(managerId: String) {
        viewModelScope.launch {
            val id = managerId.toLongOrNull()
            if (id != null) {
                var failedCount = 0
                for (shop in _uiState.value.shops) {
                    try {
                        val resp = api.deactivateAssignment(id, shop.id)
                        if (!resp.isSuccessful) failedCount++
                    } catch (_: Exception) { failedCount++ }
                }
                loadManagers()
                if (failedCount > 0) {
                    showToast("Manager access revoked ($failedCount shops failed)", ToastType.WARNING)
                } else {
                    showToast("Manager access revoked", ToastType.SUCCESS)
                }
            }
        }
    }

    fun assignBusinessToManager(managerId: String, shopId: String) {
        viewModelScope.launch {
            try {
                val mgrId = managerId.toLongOrNull() ?: return@launch
                val sId = shopId.toLongOrNull() ?: return@launch
                val response = api.assignShopToManager(mgrId, sId)
                if (response.isSuccessful) {
                    showToast("Business assigned to manager", ToastType.SUCCESS)
                    loadManagers()
                } else {
                    showToast("Failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun disableManager(managerId: String) {
        viewModelScope.launch {
            val id = managerId.toLongOrNull() ?: return@launch
            try {
                val resp = api.disableManager(id)
                if (resp.isSuccessful) {
                    showToast("Manager disabled", ToastType.SUCCESS)
                    loadManagers()
                } else {
                    showToast("Failed: ${resp.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun enableManager(managerId: String) {
        viewModelScope.launch {
            val id = managerId.toLongOrNull() ?: return@launch
            try {
                val resp = api.enableManager(id)
                if (resp.isSuccessful) {
                    showToast("Manager enabled", ToastType.SUCCESS)
                    loadManagers()
                } else {
                    showToast("Failed: ${resp.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    /**
     * Normalized duplicate key mirroring the server rule (ShopService.assertNoDuplicateShop):
     * the shop NAME only — branch is a display label, not an identity. Folds the
     * name the same way the server does (strip accents, punctuation -> space,
     * collapse whitespace, lowercase) so the instant pre-check agrees with the
     * 409 the server would send anyway.
     */
    private fun shopDuplicateKey(name: String?): String {
        if (name.isNullOrBlank()) return ""
        return java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")
    }

    /** Words of an already-folded name; mirrors ShopService.tokens(). */
    private fun shopDuplicateTokens(name: String?): List<String> {
        val folded = shopDuplicateKey(name)
        return if (folded.isEmpty()) emptyList() else folded.split(" ")
    }

    /**
     * Mirrors ShopService.isSameBusinessName(): the two names are the same
     * business when their word sets are equal, or when one set is contained in
     * the other. So "Sehgal" collides with "Sehgal Automobiles" in either
     * direction — which is exactly the hole the exact-match check left open —
     * while "Anjali General Store" and "Anjali Electronics" still do not, since
     * neither word set contains the other. A name that folds to nothing never
     * matches anything.
     */
    private fun isSameBusinessName(left: String?, right: String?): Boolean {
        val leftTokens = shopDuplicateTokens(left)
        val rightTokens = shopDuplicateTokens(right)
        if (leftTokens.isEmpty() || rightTokens.isEmpty()) return false
        return leftTokens == rightTokens ||
            leftTokens.containsAll(rightTokens) ||
            rightTokens.containsAll(leftTokens)
    }

    /**
     * Returns the display name of the shop that already claims [name], or null
     * when the name is free. Used both to decide "duplicate" and to tell the
     * user *which* existing business they collided with — a subset match such as
     * "Sehgal" against "Sehgal Automobiles" reads as a mistake otherwise.
     */
    private fun findDuplicateShopName(name: String?, excludeShopId: Long? = null): String? {
        if (shopDuplicateKey(name).isEmpty()) return null
        return _uiState.value.shops
            .firstOrNull { it.id != excludeShopId && isSameBusinessName(name, it.shopName) }
            ?.shopName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun duplicateShopToast(name: String?, excludeShopId: Long? = null): String? {
        val clash = findDuplicateShopName(name, excludeShopId) ?: return null
        return "A business named \"$clash\" already exists"
    }

    fun createShop(biz: BusinessProfile, pendingManagerId: String?, onDone: () -> Unit) {
        viewModelScope.launch {
            // Flip isLoading first: the AddBusiness Save latch is released when
            // isLoading drops, so every exit path below must clear it too.
            updateState { it.copy(isLoading = true) }
            // Instant pre-check against the shops already in memory so the user
            // gets feedback without a server round-trip (server re-checks anyway).
            duplicateShopToast(biz.name)?.let { toast ->
                showToast(toast, ToastType.ERROR)
                updateState { it.copy(isLoading = false) }
                onDone()
                return@launch
            }
            try {
                val response = api.createShop(CreateShopRequest(
                    shopName = biz.name, ownerName = biz.ownerName,
                    mobile = ApiClient.getUserMobile(context).ifBlank { "0000000000" },
                    category = biz.category, scale = biz.scale, state = biz.state, city = biz.city,
                    branchName = biz.branchName.ifBlank { null }
                ))
                if (response.isSuccessful) {
                    val shopId = response.body()?.id
                    if (shopId != null && pendingManagerId != null) {
                        try {
                            val assignResp = api.assignShopToManager(pendingManagerId.toLong(), shopId)
                            if (!assignResp.isSuccessful) {
                                showToast("Shop created but manager assignment failed", ToastType.WARNING)
                            }
                            loadManagers()
                        } catch (e: Exception) {
                            showToast("Shop created but manager assignment failed: ${e.message}", ToastType.WARNING)
                        }
                    }
                    // Home only lists the primary (first) shop, so from the 2nd
                    // shop onwards bouncing back to Home makes the new business
                    // look like it vanished. Land on the Business tab instead,
                    // where every shop is listed, and say so in the toast.
                    val isFirstShop = _uiState.value.shops.isEmpty()
                    showToast(
                        if (isFirstShop) "${biz.name} created!"
                        else "${biz.name} created! Find it in the Business tab",
                        ToastType.SUCCESS
                    )
                    loadShops()
                    updateState {
                        if (isFirstShop) {
                            it.copy(currentScreen = Screen.OwnerHome, navigationHistory = emptyList())
                        } else {
                            it.copy(
                                currentScreen = Screen.OwnerHome,
                                selectedBottomTab = BottomTab.Business,
                                navigationHistory = emptyList()
                            )
                        }
                    }
                } else {
                    // Surface the server error (e.g. "Invalid scale") instead of
                    // bouncing back to Home as if the save had succeeded.
                    showToast(response.parseErrorMessage(), ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
            onDone()
        }
    }

    fun updateShop(shopId: Long, biz: BusinessProfile, pendingManagerId: String?, onDone: () -> Unit) {
        viewModelScope.launch {
            // Same ordering as createShop: latch the loader before the pre-check
            // so every return path clears it.
            updateState { it.copy(isLoading = true) }
            duplicateShopToast(biz.name, excludeShopId = shopId)?.let { toast ->
                showToast(toast, ToastType.ERROR)
                updateState { it.copy(isLoading = false) }
                onDone()
                return@launch
            }
            try {
                val response = api.updateShop(shopId, UpdateShopRequest(
                    // shopName intentionally omitted: the business name is immutable
                    // after creation (the edit form keeps it disabled).
                    ownerName = biz.ownerName, category = biz.category,
                    scale = biz.scale, state = biz.state, city = biz.city,
                    branchName = biz.branchName.ifBlank { null }
                ))
                if (!response.isSuccessful) {
                    // e.g. invalid scale — stay on the edit screen and show why
                    showToast(response.parseErrorMessage(), ToastType.ERROR)
                } else {
                    try {
                        val currentManagerId = _uiState.value.managerShopAssignments.entries.find { shopId.toString() in it.value }?.key
                        if (currentManagerId != null) {
                            api.deactivateAssignment(currentManagerId, shopId)
                        }
                        if (pendingManagerId != null) {
                            api.assignShopToManager(pendingManagerId.toLong(), shopId)
                        }
                    } catch (e: Exception) {
                        showToast("Shop updated but manager assignment failed: ${e.message}", ToastType.WARNING)
                    }
                    loadManagers()
                    showToast("${biz.name} updated!", ToastType.SUCCESS)
                    loadShops()
                    updateState { it.copy(editShopTarget = null, currentScreen = Screen.OwnerHome) }
                }
            } catch (e: Exception) {
                showToast("Error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
            onDone()
        }
    }

    fun editBusiness(biz: BusinessProfile) {
        val shop = _uiState.value.shops.find { it.id.toString() == biz.id }
        updateState { it.copy(editShopTarget = shop) }
        navigateTo(Screen.AddBusiness)
    }

    fun addBusiness() {
        updateState { it.copy(editShopTarget = null) }
        navigateTo(Screen.AddBusiness)
    }

    fun cancelAddBusiness() {
        updateState { it.copy(editShopTarget = null) }
        goBack()
    }

    fun saveWizardProfile(wizard: WizardAnswers) {
        viewModelScope.launch {
            try {
                api.createOrUpdateProfile(BusinessProfileRequest(
                    businessCount = wizard.businessCount, crossCategory = wizard.crossCategory,
                    multipleBranches = wizard.multipleBranches, operationScope = wizard.operationScope,
                    businessPresence = wizard.digitalReadiness
                ))
            } catch (e: Exception) {
                android.util.Log.e("AppViewModel", "Failed to save wizard profile", e)
            }
            updateState { it.copy(currentScreen = Screen.AddBusiness) }
        }
    }

    fun skipWizard() {
        viewModelScope.launch {
            try {
                api.createOrUpdateProfile(BusinessProfileRequest(businessCount = "ONE", operationScope = "CITY", businessPresence = "PHYSICAL"))
            } catch (e: Exception) {
                android.util.Log.e("AppViewModel", "Failed to save wizard profile (skip)", e)
            }
            updateState { it.copy(currentScreen = Screen.AddBusiness) }
        }
    }

    fun skipWizardAndLogout() {
        val jwtSnapshot = ApiClient.getToken(context)
        viewModelScope.launch { ApiClient.unregisterDeviceToken(context, jwtSnapshot) }
        ApiClient.clearAuth(context)
        updateState {
            it.copy(
                isLoggedIn = false,
                shops = emptyList(),
                shopDocuments = emptyList(),
                managers = emptyList(),
                managerShopAssignments = emptyMap(),
                currentScreen = Screen.Login,
                navigationHistory = emptyList()
            )
        }
    }

    fun enableBiometricLogin(cipher: javax.crypto.Cipher, token: String, userId: Long, userName: String, email: String, role: String): Boolean {
        val success = BiometricCredentialManager.storeCredentials(context, cipher, token, userId, userName, email, role)
        if (success) {
            LockerStorage.saveBiometricLoginEnabled(context, true)
            updateState { it.copy(isBiometricLoginEnabled = true) }
            showToast("Biometric login enabled!", ToastType.SUCCESS)
        } else {
            showToast("Failed to enable biometric login", ToastType.ERROR)
        }
        return success
    }

    fun disableBiometricLogin() {
        BiometricCredentialManager.clearCredentials(context)
        LockerStorage.saveBiometricLoginEnabled(context, false)
        updateState { it.copy(isBiometricLoginEnabled = false) }
        showToast("Biometric login disabled", ToastType.INFO)
    }

    fun uploadDocument(doc: DocumentItem, uri: Uri) {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@launch
                if (bytes.size > 10 * 1024 * 1024) {
                    showToast("File too large (max 10MB)", ToastType.ERROR)
                    updateState { it.copy(isLoading = false) }
                    return@launch
                }
                val mimeType = context.contentResolver.getType(uri) ?: "application/pdf"
                val requestBody = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
                val fileName = "${doc.type.lowercase()}.pdf"
                val filePart = MultipartBody.Part.createFormData("file", fileName, requestBody)
                val shopId = doc.businessId.toLongOrNull() ?: return@launch
                // DocumentType enum on the backend expects uppercase with underscores (e.g., "SHOP_ESTABLISHMENT")
                val urlDocType = doc.type.uppercase()
                val response = api.uploadDocument(shopId = shopId, documentType = urlDocType, file = filePart, documentNumber = null, issueDate = null, expiryDate = null)
                if (response.isSuccessful) {
                    showToast("${doc.name} uploaded!", ToastType.SUCCESS)
                    loadDocuments(shopId)
                } else {
                    showToast("Upload failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Upload error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    fun showCustomDocDialog(shopId: Long) {
        updateState { it.copy(showCustomDocDialog = true, customDocShopId = shopId) }
    }

    fun dismissCustomDocDialog() {
        updateState { it.copy(showCustomDocDialog = false, customDocShopId = null) }
    }

    fun uploadCustomDocument(documentName: String, uri: Uri) {
        val shopId = _uiState.value.customDocShopId ?: return
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@launch
                if (bytes.size > 10 * 1024 * 1024) {
                    showToast("File too large (max 10MB)", ToastType.ERROR)
                    updateState { it.copy(isLoading = false) }
                    return@launch
                }
                val urlDocType = "CUSTOM"
                val mimeType = context.contentResolver.getType(uri) ?: "application/pdf"
                val requestBody = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
                val filePart = MultipartBody.Part.createFormData("file", "${documentName.trim()}.pdf", requestBody)
                val response = api.uploadDocument(shopId = shopId, documentType = urlDocType, file = filePart, documentNumber = null, issueDate = null, expiryDate = null)
                if (response.isSuccessful) {
                    showToast("'$documentName' uploaded!", ToastType.SUCCESS)
                    dismissCustomDocDialog()
                    loadDocuments(shopId)
                } else {
                    showToast("Upload failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                showToast("Upload error: ${e.message}", ToastType.ERROR)
            }
            updateState { it.copy(isLoading = false) }
        }
    }

    /**
     * Loads the government CAPTCHA for MSME registration.
     *
     * The backend makes two slow calls to udyamregistration.gov.in, so this is
     * budgeted at [CAPTCHA_INIT_TIMEOUT_MS] rather than the shorter document-fetch
     * budget. [onResult] is always invoked — with empty strings on failure — so the
     * caller can never be left waiting on a spinner forever.
     */
    fun initUdyamCaptcha(onResult: (String, String) -> Unit) {
        viewModelScope.launch {
            try {
                val response = withTimeoutOrNull(CAPTCHA_INIT_TIMEOUT_MS) {
                    api.initUdyamSession()
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (response == null) {
                        showToast("Captcha request timed out. Tap refresh to try again.", ToastType.ERROR)
                        onResult("", "")
                    } else if (response.isSuccessful) {
                        val body = response.body()
                        if (body == null || body.captchaBase64.isBlank()) {
                            showToast("Captcha response was empty. Tap refresh to retry.", ToastType.ERROR)
                            onResult("", "")
                        } else {
                            onResult(body.sessionId, body.captchaBase64)
                        }
                    } else {
                        showToast("Failed to load captcha: ${response.parseErrorMessage()}", ToastType.ERROR)
                        onResult("", "")
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    showToast("Network error loading captcha: ${e.message}", ToastType.ERROR)
                    onResult("", "")
                }
            }
        }
    }

    fun fetchGst(shopId: String, gstin: String, onResult: (Boolean, GstVerificationResponse?) -> Unit) {
        viewModelScope.launch {
            try {
                android.util.Log.d("GST_FETCH", ">>> REQUEST: shopId=$shopId, gstin=$gstin")
                val response = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                    api.fetchGst(GstFetchRequest(shopId = shopId, gstin = gstin))
                }
                if (response == null) {
                    android.util.Log.w("GST_FETCH", "<<< TIMED OUT after ${FETCH_TIMEOUT_MS}ms")
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        onResult(false, null)
                    }
                    return@launch
                }
                android.util.Log.d("GST_FETCH", "<<< RESPONSE CODE: ${response.code()}")
                android.util.Log.d("GST_FETCH", "<<< RESPONSE BODY: ${response.body()}")
                if (BuildConfig.DEBUG && !response.isSuccessful) {
                    android.util.Log.e("GST_FETCH", "<<< ERROR BODY: ${response.errorBody()?.string()}")
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body != null && body.success) {
                            onResult(true, body)
                        } else {
                            onResult(false, body)
                        }
                    } else {
                        showToast("GST verification failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                        onResult(false, null)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("GST_FETCH", "<<< EXCEPTION: ${e.javaClass.simpleName}: ${e.message}", e)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    showToast("Network error: ${e.message}", ToastType.ERROR)
                    onResult(false, null)
                }
            }
        }
    }

    fun fetchMsme(shopId: String, udyamNumber: String, sessionId: String, captchaText: String, onResult: (Boolean, UdyamVerifyResponse?) -> Unit) {
        viewModelScope.launch {
            try {
                val response = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                    api.fetchUdyam(UdyamFetchRequest(shopId = shopId, udyamNumber = udyamNumber, sessionId = sessionId, captchaText = captchaText))
                }
                if (response == null) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        onResult(false, null)
                    }
                    return@launch
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body != null && body.success) {
                            onResult(true, body)
                        } else {
                            onResult(false, body)
                        }
                    } else {
                        showToast("MSME verification failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                        onResult(false, null)
                    }
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    showToast("Network error: ${e.message}", ToastType.ERROR)
                    onResult(false, null)
                }
            }
        }
    }

    fun fetchFssai(shopId: String, licenseNumber: String, onResult: (Boolean, FssaiVerificationResponse?) -> Unit) {
        viewModelScope.launch {
            try {
                android.util.Log.d("FSSAI_FETCH", ">>> REQUEST: shopId=$shopId, licenseNumber=$licenseNumber")
                val response = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                    api.fetchFssai(FssaiFetchRequest(shopId = shopId, licenseNumber = licenseNumber))
                }
                if (response == null) {
                    android.util.Log.w("FSSAI_FETCH", "<<< TIMED OUT after ${FETCH_TIMEOUT_MS}ms")
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        showToast("FSSAI fetch timed out. Please try again.", ToastType.ERROR)
                        onResult(false, null)
                    }
                    return@launch
                }
                android.util.Log.d("FSSAI_FETCH", "<<< RESPONSE CODE: ${response.code()}")
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body != null && body.success) {
                            onResult(true, body)
                        } else {
                            showToast(
                                body?.errorMessage
                                    ?: "FSSAI verification failed. Please check the license number and try again.",
                                ToastType.ERROR
                            )
                            onResult(false, body)
                        }
                    } else {
                        showToast("FSSAI verification failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                        onResult(false, null)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("FSSAI_FETCH", "<<< EXCEPTION: ${e.javaClass.simpleName}: ${e.message}", e)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    showToast("Network error: ${e.message}", ToastType.ERROR)
                    onResult(false, null)
                }
            }
        }
    }

    fun fetchDrugLicense(shopId: String, licenseNumber: String, onResult: (Boolean, DrugLicenseVerificationResponse?) -> Unit) {
        viewModelScope.launch {
            try {
                android.util.Log.d("DRUG_LICENSE_FETCH", ">>> REQUEST: shopId=$shopId, licenseNumber=$licenseNumber")
                val response = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                    api.fetchDrugLicense(DrugLicenseFetchRequest(shopId = shopId, licenseNumber = licenseNumber))
                }
                if (response == null) {
                    android.util.Log.w("DRUG_LICENSE_FETCH", "<<< TIMED OUT after ${FETCH_TIMEOUT_MS}ms")
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        onResult(false, null)
                    }
                    return@launch
                }
                android.util.Log.d("DRUG_LICENSE_FETCH", "<<< RESPONSE CODE: ${response.code()}")
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body != null && body.isSuccess) {
                            onResult(true, body)
                        } else {
                            onResult(false, body)
                        }
                    } else {
                        showToast("Drug license verification failed: ${response.parseErrorMessage()}", ToastType.ERROR)
                        onResult(false, null)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("DRUG_LICENSE_FETCH", "<<< EXCEPTION: ${e.javaClass.simpleName}: ${e.message}", e)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    showToast("Network error: ${e.message}", ToastType.ERROR)
                    onResult(false, null)
                }
            }
        }
    }

    fun loadNotifications() {
        viewModelScope.launch {
            notificationsLock.withLock { refreshNotifications() }
        }
    }

    /**
     * Called when the Notifications screen opens: mark everything read on the
     * server, clear the badge, then reload the list. The PUT always finishes
     * before the GET, and the badge is only cleared once the server confirmed
     * the write, so a failed call leaves the real unread count in place.
     */
    fun markNotificationsRead() {
        viewModelScope.launch {
            notificationsLock.withLock {
                val hadUnread = _uiState.value.let { state ->
                    state.unreadNotificationCount > 0 || state.notifications.any { !it.isRead }
                }
                if (hadUnread) {
                    val markedOnServer = try {
                        api.markNotificationsAsRead().isSuccessful
                    } catch (e: Exception) {
                        android.util.Log.e("Notifications", "Failed to mark as read: ${e.message}")
                        false
                    }
                    if (markedOnServer) {
                        updateState {
                            it.copy(
                                notifications = it.notifications.map { item -> item.copy(isRead = true) },
                                unreadNotificationCount = 0
                            )
                        }
                    }
                }
                // Reload in both cases so the badge mirrors the stored status.
                refreshNotifications()
            }
        }
    }

    private suspend fun refreshNotifications() {
        updateState { it.copy(isLoadingNotifications = true) }
        try {
            val response = api.getNotifications()
            if (response.isSuccessful) {
                val notifications = (response.body() ?: emptyList()).toList()
                updateState {
                    it.copy(
                        notifications = notifications,
                        unreadNotificationCount = notifications.count { !it.isRead }.toLong()
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("Notifications", "Failed to load: ${e.message}")
        }
        updateState { it.copy(isLoadingNotifications = false) }
    }

    fun loadFssaCompliance() {
        viewModelScope.launch {
            updateState { it.copy(isLoadingFssaCompliance = true) }
            try {
                val response = api.getFssaCompliance()
                if (response.isSuccessful) {
                    val compliance = (response.body() ?: emptyList()).toList()
                    updateState { it.copy(fssaCompliance = compliance) }
                }
            } catch (e: Exception) {
                android.util.Log.e("FSSAI", "Failed to load compliance: ${e.message}")
            }
            updateState { it.copy(isLoadingFssaCompliance = false) }
        }
    }

    fun markFssaReturnFiled(shopId: Long) {
        viewModelScope.launch {
            try {
                val response = api.markFssaReturnFiled(shopId)
                if (response.isSuccessful) {
                    updateState { it.copy(
                        fssaCompliance = it.fssaCompliance.map {
                            if (it.shopId == shopId) it.copy(filed = true) else it
                        }
                    )}
                    loadFssaCompliance()
                    showToast("FSSAI return marked as filed", ToastType.SUCCESS)
                } else {
                    showToast("Failed to mark as filed: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("FSSAI", "Failed to mark as filed: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun clearNotifications() {
        viewModelScope.launch {
            try {
                val response = api.clearNotifications()
                if (response.isSuccessful) {
                    updateState { it.copy(notifications = emptyList(), unreadNotificationCount = 0) }
                    showToast("Notifications cleared", ToastType.SUCCESS)
                } else {
                    showToast("Failed to clear notifications: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("Notifications", "Failed to clear: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun loadBinNotifications() {
        viewModelScope.launch {
            try {
                val response = api.getBinNotifications()
                if (response.isSuccessful) {
                    val binNotifications = (response.body() ?: emptyList()).toList()
                    updateState { it.copy(binNotifications = binNotifications) }
                }
            } catch (e: Exception) {
                android.util.Log.e("Notifications", "Failed to load bin: ${e.message}")
            }
        }
    }

    fun restoreNotification(notificationId: Long) {
        viewModelScope.launch {
            try {
                val response = api.restoreFromBin(notificationId)
                if (response.isSuccessful) {
                    updateState { state ->
                        state.copy(binNotifications = state.binNotifications.filterNot { it.id == notificationId })
                    }
                    loadNotifications()
                    showToast("Notification restored", ToastType.SUCCESS)
                } else {
                    android.util.Log.e("Notifications", "Failed to restore: ${response.code()}")
                    showToast("Failed to restore notification: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("Notifications", "Failed to restore: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun restoreAllFromBin() {
        viewModelScope.launch {
            try {
                val response = api.restoreAllFromBin()
                if (response.isSuccessful) {
                    updateState { it.copy(binNotifications = emptyList()) }
                    loadNotifications()
                    showToast("All notifications restored", ToastType.SUCCESS)
                } else {
                    android.util.Log.e("Notifications", "Failed to restore all: ${response.code()}")
                    showToast("Failed to restore notifications: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("Notifications", "Failed to restore all: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun permanentDeleteAll() {
        viewModelScope.launch {
            try {
                val response = api.permanentDelete()
                if (response.isSuccessful) {
                    updateState {
                        it.copy(notifications = emptyList(), binNotifications = emptyList(), unreadNotificationCount = 0)
                    }
                    showToast("Notifications deleted permanently", ToastType.SUCCESS)
                } else {
                    showToast("Failed to delete notifications: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("Notifications", "Failed to permanently delete: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun moveNotificationToBin(notificationId: Long) {
        viewModelScope.launch {
            try {
                val response = api.moveNotificationToBin(notificationId)
                if (response.isSuccessful) {
                    updateState { state ->
                        val remaining = state.notifications.filterNot { it.id == notificationId }
                        state.copy(
                            notifications = remaining,
                            unreadNotificationCount = remaining.count { !it.isRead }.toLong()
                        )
                    }
                    showToast("Notification moved to bin", ToastType.SUCCESS)
                } else {
                    android.util.Log.e("Notifications", "Failed to move notification to bin: ${response.code()}")
                    showToast("Failed to move to bin: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("Notifications", "Failed to move notification to bin: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun deleteNotification(notificationId: Long) {
        viewModelScope.launch {
            try {
                val response = api.deleteNotification(notificationId)
                if (response.isSuccessful) {
                    updateState { state ->
                        state.copy(binNotifications = state.binNotifications.filterNot { it.id == notificationId })
                    }
                    showToast("Notification deleted", ToastType.SUCCESS)
                } else {
                    android.util.Log.e("Notifications", "Failed to delete notification: ${response.code()}")
                    showToast("Failed to delete notification: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("Notifications", "Failed to delete notification: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun registerDeviceToken(token: String) {
        viewModelScope.launch {
            ApiClient.registerDeviceToken(context, token)
        }
    }

    fun requestRenewal(notification: NotificationItem) {
        val shopId = notification.referenceId
        val documentType = notification.metadata
        if (shopId == null || documentType.isNullOrBlank()) {
            showToast("Cannot start renewal for this alert", ToastType.ERROR)
            return
        }
        viewModelScope.launch {
            try {
                val response = api.requestRenewal(CreateRenewalRequest(shopId, documentType))
                if (response.isSuccessful) {
                    updateState { it.copy(renewalSuccessOrder = response.body()) }
                    showToast("Renewal requested", ToastType.SUCCESS)
                    loadNotifications()
                } else {
                    showToast("Failed to request renewal: ${response.parseErrorMessage()}", ToastType.ERROR)
                }
            } catch (e: Exception) {
                android.util.Log.e("Renewal", "Failed to request renewal: ${e.message}")
                showToast("Network error: ${e.message}", ToastType.ERROR)
            }
        }
    }

    fun dismissRenewalSuccess() {
        updateState { it.copy(renewalSuccessOrder = null) }
    }
}
