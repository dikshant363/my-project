package com.nexusfiles.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Primary tabs in the persistent navigation suite (bottom bar on phones,
 * rail on wider devices). All other destinations are reached either via
 * Home's "More" actions, the top-bar Settings gear, or from these tabs.
 */
enum class BottomNavDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val contentDescription: String,
) {
    Home(
        route = NexusRoute.Home.route,
        label = "Home",
        icon = Icons.Filled.Home,
        contentDescription = "Home tab",
    ),
    Organize(
        route = NexusRoute.Suggestions.route,
        label = "Organize",
        icon = Icons.Filled.Star,
        contentDescription = "AI Organize tab",
    ),
    Search(
        route = NexusRoute.Search.route,
        label = "Search",
        icon = Icons.Filled.Search,
        contentDescription = "Search tab",
    ),
    Vault(
        route = NexusRoute.Vault.route,
        label = "Vault",
        icon = Icons.Filled.Lock,
        contentDescription = "Encrypted vault tab",
    );

    companion object {
        /**
         * Map a current NavBackStackEntry route to its owning tab, or null if
         * the current route does not belong to any tab (e.g. Onboarding,
         * Settings reached from gear, etc.). The Vault uses a route template
         * with an optional query-param, so we compare on the base.
         */
        fun fromRoute(route: String?): BottomNavDestination? {
            if (route == null) return null
            val base = route.substringBefore("?")
            return entries.firstOrNull { it.route == base }
        }

        /** Routes for which the navigation suite should be hidden entirely. */
        val fullscreenRoutes: Set<String> = setOf(
            NexusRoute.Onboarding.route,
            NexusRoute.ModelExtraction.route,
        )
    }
}
