// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dr.Red

package org.droidtravel.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import org.droidtravel.app.R

private const val ROUTE_HOME = "home"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_VERIFY = "verify"
private const val ROUTE_RESULTS = "results"

private data class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(ROUTE_HOME, R.string.tab_my_phone, Icons.Filled.Home),
    Tab(ROUTE_SEARCH, R.string.tab_search, Icons.Filled.Search),
    Tab(ROUTE_VERIFY, R.string.tab_verify, Icons.Filled.CheckCircle),
)

@Composable
fun DroidTravelApp(vm: AppViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val showBar = tabs.any { it.route == route }

    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(ROUTE_HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .then(if (showBar) Modifier else Modifier.navigationBarsPadding()),
        ) {
            NavHost(nav, startDestination = ROUTE_HOME) {
                composable(ROUTE_HOME) {
                    HomeScreen(
                        state = state,
                        onCheck = {
                            vm.checkMyDevice()
                            nav.navigate(ROUTE_RESULTS)
                        },
                        onOnlineChange = vm::setOnline,
                    )
                }
                composable(ROUTE_SEARCH) {
                    SearchScreen(
                        directory = state.directory,
                        onPick = { entry ->
                            vm.checkEntry(entry)
                            nav.navigate(ROUTE_RESULTS)
                        },
                        onPickCodename = { code ->
                            vm.checkCodename(code)
                            nav.navigate(ROUTE_RESULTS)
                        },
                    )
                }
                composable(ROUTE_VERIFY) { VerifyScreen() }
                composable(ROUTE_RESULTS) {
                    ResultsScreen(check = state.check, onBack = { nav.popBackStack() })
                }
            }
        }
    }
}
