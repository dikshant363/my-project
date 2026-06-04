package com.nexusfiles.app.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.nexusfiles.app.ui.chat.ChatScreen
import com.nexusfiles.app.ui.duplicates.DuplicatesScreen
import com.nexusfiles.app.ui.history.HistoryScreen
import com.nexusfiles.app.ui.home.HomeScreen
import com.nexusfiles.app.ui.kg.KnowledgeGraphScreen
import com.nexusfiles.app.ui.modelsetup.ModelSetupScreen
import com.nexusfiles.app.ui.onboarding.OnboardingScreen
import com.nexusfiles.app.ui.scan.ScanScreen
import com.nexusfiles.app.ui.search.SearchScreen
import com.nexusfiles.app.ui.settings.SettingsScreen
import com.nexusfiles.app.ui.startup.ModelExtractionScreen
import com.nexusfiles.app.ui.suggestions.SuggestionsScreen
import com.nexusfiles.app.ui.trash.TrashScreen
import com.nexusfiles.app.ui.vault.VaultScreen

sealed class NexusRoute(val route: String) {
    data object ModelExtraction : NexusRoute("model_extraction")  // first-launch extraction
    data object Onboarding : NexusRoute("onboarding")
    data object Home : NexusRoute("home")
    data object Scan : NexusRoute("scan")
    data object Suggestions : NexusRoute("suggestions")
    data object Search : NexusRoute("search")
    data object Duplicates : NexusRoute("duplicates")
    data object History : NexusRoute("history")
    data object Settings : NexusRoute("settings")
    data object ModelSetup : NexusRoute("model_setup")
    data object Chat : NexusRoute("chat")
    data object KnowledgeGraph : NexusRoute("knowledge_graph")
    data object Vault          : NexusRoute("vault")
    data object Trash          : NexusRoute("trash")
}

@Composable
fun NexusNavGraph(
    navController: NavHostController,
    startDestination: String,
) {
    NavHost(navController = navController, startDestination = startDestination) {
        composable(NexusRoute.ModelExtraction.route) {
            ModelExtractionScreen(onComplete = {
                navController.navigate(NexusRoute.Onboarding.route) {
                    popUpTo(NexusRoute.ModelExtraction.route) { inclusive = true }
                }
            })
        }
        composable(NexusRoute.Onboarding.route) {
            OnboardingScreen(onComplete = {
                navController.navigate(NexusRoute.Home.route) {
                    popUpTo(NexusRoute.Onboarding.route) { inclusive = true }
                }
            })
        }

        composable(NexusRoute.Home.route) {
            HomeScreen(
                onScanClick = { navController.navigate(NexusRoute.Scan.route) },
                onDuplicatesClick = { navController.navigate(NexusRoute.Duplicates.route) },
                onHistoryClick = { navController.navigate(NexusRoute.History.route) },
                onSettingsClick = { navController.navigate(NexusRoute.Settings.route) },
                onAiSetupClick = { navController.navigate(NexusRoute.ModelSetup.route) },
                onChatClick = { navController.navigate(NexusRoute.Chat.route) },
                onKgClick = { navController.navigate(NexusRoute.KnowledgeGraph.route) },
                onTrashClick = { navController.navigate(NexusRoute.Trash.route) },
            )
        }

        composable(NexusRoute.Scan.route) {
            ScanScreen(
                onBack = { navController.popBackStack() },
                onSuggestionsReady = {
                    navController.navigate(NexusRoute.Suggestions.route)
                },
            )
        }

        composable(NexusRoute.Suggestions.route) {
            SuggestionsScreen(
                onBack = { navController.popBackStack() },
                onNavigateToSettings = { navController.navigate(NexusRoute.Settings.route) },
            )
        }

        composable(NexusRoute.Search.route) {
            SearchScreen(
                onBack = { navController.popBackStack() },
                // Seal a file from the search results: navigate to Vault with the path
                // encoded as a query-parameter so VaultViewModel can initiate enrollment.
                onVaultSeal = { filePath ->
                    val encoded = Uri.encode(filePath)
                    navController.navigate("${NexusRoute.Vault.route}?pendingPath=$encoded")
                },
            )
        }

        composable(NexusRoute.Duplicates.route) {
            DuplicatesScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(NexusRoute.History.route) {
            HistoryScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(NexusRoute.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable(NexusRoute.ModelSetup.route) {
            ModelSetupScreen(
                onBack = { navController.popBackStack() },
                onContinue = {
                    navController.navigate(NexusRoute.Home.route) {
                        popUpTo(NexusRoute.ModelSetup.route) { inclusive = true }
                    }
                }
            )
        }

        composable(NexusRoute.Chat.route) {
            ChatScreen(
                onBack = { navController.popBackStack() },
                onNavigateToModelSetup = {
                    navController.navigate(NexusRoute.ModelSetup.route)
                }
            )
        }

        composable(NexusRoute.KnowledgeGraph.route) {
            KnowledgeGraphScreen(onBack = { navController.popBackStack() })
        }

        // Vault route supports an optional pendingPath query-param for "Add to Vault" flows.
        composable("${NexusRoute.Vault.route}?pendingPath={pendingPath}") {
            VaultScreen(onBack = { navController.popBackStack() })
        }

        composable(NexusRoute.Trash.route) {
            TrashScreen(onBack = { navController.popBackStack() })
        }
    }
}
