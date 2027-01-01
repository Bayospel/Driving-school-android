package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.eu.drivingschool.ads.AdBanner
import com.eu.drivingschool.ui.ExamPhase
import com.eu.drivingschool.ui.ExamViewModel
import com.eu.drivingschool.ui.GateState
import com.eu.drivingschool.ui.PortalViewModel
import com.eu.drivingschool.ui.SessionViewModel

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("dashboard", "Dashboard", Icons.Filled.Home),
    BOOKINGS("bookings", "Bookings", Icons.Filled.DateRange),
    LAB("lab", "3D Lab", Icons.Filled.PlayArrow),
    ACCOUNT("account", "Account", Icons.Filled.Person),
}

private fun NavHostController.open(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun MainShell(gate: GateState, session: SessionViewModel, portal: PortalViewModel, exam: ExamViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val state by portal.state.collectAsStateWithLifecycle()
    val examState by exam.state.collectAsStateWithLifecycle()
    val student = (gate as? GateState.Active)?.student

    // A running exam takes the whole screen.
    val route = entry?.destination?.route
    val fullScreen = route == "exams" && examState.phase == ExamPhase.RUNNING
    // Ads are for visitors only: enrolled students have paid for their course.
    val showAd = !fullScreen && student == null && (route == "dashboard" || route == "videos" || route == "exams")
    val go: (String) -> Unit = { to -> if (Tab.entries.any { it.route == to }) nav.open(to) else nav.navigate(to) }
    val back: () -> Unit = { nav.popBackStack() }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (!fullScreen) Column {
                if (showAd) AdBanner()
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            // Dashboard always means the dashboard itself, not the last page opened from it.
                            onClick = { if (tab == Tab.HOME) nav.popBackStack("dashboard", false) else nav.open(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label, maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.HOME.route, modifier = if (fullScreen) Modifier else Modifier.padding(padding)) {
            composable("dashboard") {
                LaunchedEffect(student?.id) { if (student != null) portal.refresh() }
                DashboardScreen(student, state, go)
            }
            composable("bookings") {
                session.repository?.let { repository ->
                    BookingsScreen(student, repository, onSignIn = { nav.open("account") })
                }
            }
            composable("lab") { LabScreen() }
            composable("account") { AccountScreen(gate, session) }
            composable("licence") { LicenceScreen(student, state.dashboard, back) }
            composable("attendance") {
                Column {
                    TopBar("Attendance", back)
                    AttendanceCalendarScreen(state)
                }
            }
            composable("videos") {
                Column {
                    TopBar("Course videos", back)
                    session.repository?.let { repository ->
                        VideosScreen(repository, hasAccess = student != null, onUnlock = { nav.open("account") })
                    }
                }
            }
            composable("exams") {
                Column {
                    if (!fullScreen) TopBar("Highway code quiz", back)
                    ExamsScreen(examState, exam, member = student != null)
                }
            }
        }
    }
}
