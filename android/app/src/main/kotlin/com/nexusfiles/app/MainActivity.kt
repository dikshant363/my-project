package com.nexusfiles.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.ExperimentalMaterial3AdaptiveNavigationSuiteApi
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nexusfiles.app.ui.main.MainViewModel
import com.nexusfiles.app.ui.navigation.BottomNavDestination
import com.nexusfiles.app.ui.navigation.NexusNavGraph
import com.nexusfiles.app.ui.theme.NexusFilesTheme
import com.nexusfiles.app.ui.theme.NexusIndigo
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // System-level splash via androidx.core:core-splashscreen. The splash
        // is held visible until [MainViewModel.startDestination] emits a real
        // value (model extraction done, prefs loaded), then Compose takes over.
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { mainViewModel.startDestination.value == null }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NexusFilesTheme {
                val startDest by mainViewModel.startDestination.collectAsState()
                // Crossfade the in-app splash → root shell so the transition
                // from system splash to Compose content feels continuous
                // instead of "blank flash → content."
                Crossfade(
                    targetState = startDest,
                    animationSpec = tween(durationMillis = 400),
                    label = "splash-crossfade",
                ) { dest ->
                    if (dest == null) {
                        AppSplashContent()
                    } else {
                        val navController = rememberNavController()
                        NexusRootShell(
                            navController    = navController,
                            startDestination = dest,
                        )
                    }
                }
            }
        }
    }
}

/**
 * In-app splash placeholder shown for the brief window between the system
 * splash (handled by core-splashscreen) and the first real screen. Matches
 * the brand background and centers a small logo mark so the transition
 * doesn't feel like a blank gap.
 */
@Composable
private fun AppSplashContent() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color    = NexusIndigo,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)),
            )
        }
    }
}

/**
 * Root composable: wraps the `NexusNavGraph` in a [NavigationSuiteScaffold]
 * so the four primary destinations (Home / Organize / Search / Vault) are
 * reachable in one tap. The suite hides on full-screen flows (Onboarding,
 * ModelExtraction) so they keep their immersive presentation.
 */
@OptIn(
    ExperimentalMaterial3AdaptiveNavigationSuiteApi::class,
    ExperimentalMaterial3Api::class,
)
@Composable
private fun NexusRootShell(
    navController: NavHostController,
    startDestination: String,
) {
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    val currentTab = BottomNavDestination.fromRoute(currentRoute)
    val onFullscreenRoute = currentRoute?.substringBefore("?") in BottomNavDestination.fullscreenRoutes

    NavigationSuiteScaffold(
        layoutType = if (onFullscreenRoute) NavigationSuiteType.None
                     else NavigationSuiteType.NavigationBar,
        navigationSuiteItems = {
            BottomNavDestination.entries.forEach { dest ->
                item(
                    selected = currentTab == dest,
                    onClick = {
                        navController.navigate(dest.route) {
                            // Pop everything up to the start so each tab has a
                            // single-entry back stack and tapping the active
                            // tab returns the user to its root.
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = null,
                            modifier = Modifier.semantics {
                                contentDescription = dest.contentDescription
                            },
                        )
                    },
                    label = { Text(dest.label) },
                )
            }
        },
    ) {
        NexusNavGraph(
            navController = navController,
            startDestination = startDestination,
        )
    }
}
