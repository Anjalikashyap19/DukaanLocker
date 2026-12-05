package com.iadv.dukaanlocker.ui.navigation

import com.iadv.dukaanlocker.api.ShopResponse
import com.iadv.dukaanlocker.DocumentItem

/**
 * Type-safe navigation routes for the app.
 * Replaces string-based navigation with sealed class routes.
 */
sealed class Screen(val route: String) {
    data object Onboarding : Screen("onboarding")
    data object Login : Screen("login")
    data object Register : Screen("register")
    data object MsmeLogin : Screen("msme_login")
    data object Wizard : Screen("wizard")
    data object AddBusiness : Screen("add_business")
    data object OwnerHome : Screen("owner_home")
    data object ManagerHome : Screen("manager_home")
    data object Notifications : Screen("notifications")
    data object Bin : Screen("bin")
    data object AppSettings : Screen("app_settings")
    data class CategoryDocuments(val categoryName: String) : Screen("category_documents")
    data class RenewalPayment(val doc: DocumentItem) : Screen("renewal_payment")
    data class FssaCompliance(val shopId: Long) : Screen("fssa_compliance")
    data class WaterTestingPayment(val shopId: Long, val documentId: Long?) : Screen("water_testing_payment")
}

/**
 * Which surface the host should paint behind the status-bar strip for a screen.
 * A closed set: adding a screen never adds a branch to the app host, it only
 * picks one of these tones (or keeps the default).
 */
enum class TopBarTone {
    /** Solid brand colour, e.g. the landing screen's navbar. */
    SolidPrimary,
    /** The screen's own page background, for screens with no header band. */
    PageBackground,
    /** Default: the header tint used by the screens that draw a header band. */
    HeaderTint
}

val Screen.topBarTone: TopBarTone
    get() = when (this) {
        is Screen.Onboarding -> TopBarTone.SolidPrimary
        is Screen.CategoryDocuments -> TopBarTone.PageBackground
        else -> TopBarTone.HeaderTint
    }

/**
 * Bottom navigation routes (tabs within home screens).
 */
sealed class BottomTab(val route: String) {
    data object Home : BottomTab("home")
    data object Business : BottomTab("business")
    data object Docs : BottomTab("docs")
    data object Team : BottomTab("team")
    data object Settings : BottomTab("settings")
}
