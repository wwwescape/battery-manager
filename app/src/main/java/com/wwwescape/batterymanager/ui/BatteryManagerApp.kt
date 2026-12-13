package com.wwwescape.batterymanager.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.ui.components.CenteredCollapsingTopBar
import com.wwwescape.batterymanager.ui.navigation.Destination
import com.wwwescape.batterymanager.ui.screens.apps.AppDetailScreen
import com.wwwescape.batterymanager.ui.screens.apps.AppsScreen
import com.wwwescape.batterymanager.ui.screens.detailed.DetailedScreen
import com.wwwescape.batterymanager.ui.screens.fixes.FixText
import com.wwwescape.batterymanager.ui.screens.fixes.FixesScreen
import com.wwwescape.batterymanager.ui.screens.health.HealthScreen
import com.wwwescape.batterymanager.ui.screens.overview.OverviewScreen
import com.wwwescape.batterymanager.ui.screens.settings.LicensesScreen
import com.wwwescape.batterymanager.ui.screens.settings.SettingsScreen

private val Tabs = listOf(Destination.Overview, Destination.Apps, Destination.Fixes, Destination.Health)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryManagerApp(
    openApps: Boolean = false,
    onAppsOpened: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
) {
    // Activity-scoped: every screen reads the same snapshot.
    val main: MainViewModel = viewModel()
    val snapshot by main.snapshot.collectAsStateWithLifecycle()
    val loading by main.loading.collectAsStateWithLifecycle()
    val fixes by main.fixes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }

    val entry by navController.currentBackStackEntryAsState()
    val current = Destination.fromRoute(entry?.destination?.route)
    val isTab = current in Tabs

    // Coming back from a settings page is the moment a change shows.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { main.refresh() }

    fun openTab(tab: Destination) = navController.navigate(tab.route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    fun openPage(route: String) = navController.navigate(route) { launchSingleTop = true }

    LaunchedEffect(openApps) {
        if (openApps) {
            openTab(Destination.Apps)
            onAppsOpened()
        }
    }

    LaunchedEffect(main) {
        main.applied.collect { applied ->
            if (applied.previous == null) {
                snackbar.showSnackbar(resources.getString(R.string.applied_failed))
            } else {
                val result = snackbar.showSnackbar(
                    message = resources.getString(R.string.applied, FixText.title(context, applied.kind, null)),
                    actionLabel = resources.getString(R.string.action_undo),
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) main.undo(applied)
            }
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val title = if (current == Destination.App) {
        val pkg = entry?.arguments?.getString(Destination.PACKAGE_ARG)
        snapshot?.installed?.find { it.packageName == pkg }?.label ?: stringResource(R.string.title_apps)
    } else {
        stringResource(current.titleRes)
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CenteredCollapsingTopBar(
                title = title,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (isTab) {
                        Image(
                            painter = painterResource(R.drawable.ic_logo_mark),
                            contentDescription = null,
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .size(28.dp),
                        )
                    } else {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    }
                },
                actions = {
                    if (isTab) {
                        IconButton(onClick = { openPage(Destination.Settings.route) }) {
                            Icon(imageVector = Icons.Rounded.Settings, contentDescription = stringResource(R.string.title_settings))
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (isTab) {
                NavigationBar {
                    Tabs.forEach { tab ->
                        val count = if (tab == Destination.Fixes) fixes.fixes.size else 0
                        NavigationBarItem(
                            selected = tab == current,
                            onClick = { openTab(tab) },
                            icon = {
                                BadgedBox(badge = { if (count > 0) Badge { Text("$count") } }) {
                                    Icon(tab.icon(), contentDescription = null)
                                }
                            },
                            label = {
                                Text(stringResource(if (tab == Destination.Overview) R.string.title_overview else tab.titleRes))
                            },
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = Destination.Overview.route,
                enterTransition = { slideInHorizontally(tween(320)) { it / 6 } + fadeIn(tween(320)) },
                exitTransition = { fadeOut(tween(200)) },
                popEnterTransition = { fadeIn(tween(320)) },
                popExitTransition = { slideOutHorizontally(tween(260)) { it / 6 } + fadeOut(tween(260)) },
            ) {
                composable(Destination.Overview.route) {
                    OverviewScreen(
                        viewModel = main,
                        onOpenApps = { openTab(Destination.Apps) },
                        onOpenApp = { openPage(Destination.appRoute(it)) },
                        onOpenFixes = { openTab(Destination.Fixes) },
                        onOpenDetailed = { openPage(Destination.Detailed.route) },
                    )
                }
                composable(Destination.Apps.route) {
                    AppsScreen(viewModel = main, onOpenApp = { openPage(Destination.appRoute(it)) })
                }
                composable(Destination.Fixes.route) {
                    FixesScreen(
                        viewModel = main,
                        onOpenApp = { openPage(Destination.appRoute(it)) },
                        onOpenApps = { openTab(Destination.Apps) },
                    )
                }
                composable(Destination.Health.route) { HealthScreen(viewModel = main) }
                composable(
                    route = Destination.App.route,
                    arguments = listOf(navArgument(Destination.PACKAGE_ARG) { type = NavType.StringType }),
                ) {
                    AppDetailScreen(
                        packageName = it.arguments?.getString(Destination.PACKAGE_ARG).orEmpty(),
                        viewModel = main,
                        onOpenApps = { openTab(Destination.Apps) },
                    )
                }
                composable(Destination.Detailed.route) { DetailedScreen(viewModel = main) }
                composable(Destination.Settings.route) {
                    SettingsScreen(
                        onNavigateToLicenses = { openPage(Destination.Licenses.route) },
                        onNavigateToDetailed = { openPage(Destination.Detailed.route) },
                        onHistoryCleared = { main.refresh() },
                    )
                }
                composable(Destination.Licenses.route) { LicensesScreen() }
            }
            // Only the first read has nothing to show meanwhile.
            if (loading && snapshot == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun Destination.icon(): ImageVector = when (this) {
    Destination.Apps -> Icons.Rounded.Apps
    Destination.Fixes -> Icons.Rounded.Savings
    Destination.Health -> Icons.Rounded.HealthAndSafety
    else -> Icons.Rounded.BatteryStd
}
