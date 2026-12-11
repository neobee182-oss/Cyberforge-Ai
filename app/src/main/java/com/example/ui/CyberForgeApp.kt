package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.AiSecurityRepository
import com.example.data.CyberForgeDatabase
import com.example.data.LocalScanRepository
import com.example.security.LiveSecurityScanner
import com.example.security.ScanRateLimiter
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberNavyContainer
import com.example.ui.theme.CyberNavySurface
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberTextMuted

const val ROUTE_SCANNER = "scanner"
const val ROUTE_HISTORY = "history"
const val ROUTE_AI_ASSISTANT = "ai_assistant"
const val ROUTE_LEARN = "learn"
const val ROUTE_ENGINE_PLANS = "engine_plans"

private data class CyberNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    CyberNavItem(ROUTE_SCANNER, "Scanner", Icons.Filled.Shield, Icons.Outlined.Shield, "nav_scanner"),
    CyberNavItem(ROUTE_HISTORY, "History", Icons.Filled.History, Icons.Outlined.History, "nav_history"),
    CyberNavItem(ROUTE_AI_ASSISTANT, "AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    CyberNavItem(ROUTE_LEARN, "Learn", Icons.Filled.School, Icons.Outlined.School, "nav_learn"),
    CyberNavItem(ROUTE_ENGINE_PLANS, "Engine", Icons.Filled.Tune, Icons.Outlined.Tune, "nav_engine")
)

@Composable
fun CyberForgeRoot() {
    val viewModel: CyberForgeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app: Application = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = CyberForgeDatabase.getInstance(app)
                CyberForgeViewModel(
                    localRepository = LocalScanRepository(db.scanDao()),
                    aiRepository = AiSecurityRepository(),
                    scanner = LiveSecurityScanner(),
                    rateLimiter = ScanRateLimiter()
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_SCANNER
    val snackbarHostState = remember { SnackbarHostState() }

    val historyState by viewModel.scanHistory.collectAsStateWithLifecycle()
    val activePlan by viewModel.activePlan.collectAsStateWithLifecycle()
    val dailyUsed by viewModel.dailyScansUsed.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val remediationState by viewModel.remediationState.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isChatStreaming by viewModel.isChatStreaming.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val remainingScansInMinute by viewModel.remainingScansInMinute.collectAsStateWithLifecycle()
    val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()

    LaunchedEffect(actionFeedback) {
        val msg = actionFeedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = CyberObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = CyberNavySurface) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyberCyan,
                                    selectedTextColor = CyberCyan,
                                    indicatorColor = CyberNavyContainer,
                                    unselectedIconColor = CyberTextMuted,
                                    unselectedTextColor = CyberTextMuted
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = CyberNavySurface) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyberCyan,
                                    selectedTextColor = CyberCyan,
                                    indicatorColor = CyberNavyContainer,
                                    unselectedIconColor = CyberTextMuted,
                                    unselectedTextColor = CyberTextMuted
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_SCANNER,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_SCANNER) {
                        ScannerScreen(
                            scannerState = scannerState,
                            remediationState = remediationState,
                            activePlan = activePlan,
                            dailyUsed = dailyUsed,
                            remainingInMinute = remainingScansInMinute,
                            onRunScan = viewModel::runLiveScan,
                            onRequestRemediation = viewModel::requestFindingRemediation,
                            onDismissRemediation = viewModel::dismissRemediation,
                            onOpenAiWithContext = { prompt ->
                                viewModel.sendChatMessage(prompt, includeLatestScan = true)
                                navigateTo(ROUTE_AI_ASSISTANT)
                            }
                        )
                    }
                    composable(ROUTE_HISTORY) {
                        HistoryScreen(
                            historyState = historyState,
                            onRescanUrl = { url ->
                                viewModel.runLiveScan(url)
                                navigateTo(ROUTE_SCANNER)
                            },
                            onDeleteScan = viewModel::deleteScan
                        )
                    }
                    composable(ROUTE_AI_ASSISTANT) {
                        AiAssistantScreen(
                            messages = chatMessages,
                            isStreaming = isChatStreaming,
                            errorMessage = chatError,
                            latestScan = (scannerState as? ScannerUiState.Result)?.scan,
                            onSendMessage = { prompt ->
                                viewModel.sendChatMessage(prompt, includeLatestScan = true)
                            }
                        )
                    }
                    composable(ROUTE_LEARN) {
                        LearnScreen(
                            onAskAiTutor = { prompt ->
                                viewModel.sendChatMessage(prompt, includeLatestScan = false)
                                navigateTo(ROUTE_AI_ASSISTANT)
                            }
                        )
                    }
                    composable(ROUTE_ENGINE_PLANS) {
                        EnginePlansScreen(
                            activePlan = activePlan,
                            dailyUsed = dailyUsed,
                            historyState = historyState,
                            onSelectPlan = viewModel::selectPlan,
                            onClearHistory = viewModel::clearAllHistory
                        )
                    }
                }
            }
        }
    }
}
