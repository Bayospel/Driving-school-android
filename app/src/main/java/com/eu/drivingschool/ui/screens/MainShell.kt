package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
    HOME("dashboard", "Home", Icons.Filled.Home),
    VIDEOS("videos", "Videos", Icons.Filled.Star),
    EXAMS("exams", "Exam", Icons.Filled.CheckCircle),
    SIMULATOR("simulator", "Drive", Icons.Filled.PlayArrow),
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

    // The driving test and a running exam take the whole screen, without tabs or ads.
    var chase by rememberSaveable { mutableStateOf(false) }
    val route = entry?.destination?.route
    val fullScreen = (route == Tab.SIMULATOR.route && !chase) ||
        (route == Tab.EXAMS.route && examState.phase == ExamPhase.RUNNING)
    // No ad beside an enrolled student's exam: the screen is locked there.
    val showAd = !fullScreen && (route == Tab.HOME.route || route == Tab.VIDEOS.route ||
        (route == Tab.EXAMS.route && student == null))

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (!fullScreen) Column {
                if (showAd) AdBanner()
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { nav.open(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label, maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.HOME.route, modifier = if (fullScreen) Modifier else Modifier.padding(padding)) {
            composable(Tab.HOME.route) {
                HomeScreen(
                    student = student,
                    classes = state.attendancePercent?.let { "$it% attendance" },
                    onOpen = { nav.open(it) },
                    onCompleteDetails = session::openDetails,
                )
            }
            composable("account") { AccountScreen(gate, session) }
            composable("attendance") { AttendanceCalendarScreen(state) }
            composable(Tab.VIDEOS.route) {
                session.repository?.let { repository ->
                    VideosScreen(repository, hasAccess = student != null, onUnlock = { nav.open("account") })
                }
            }
            composable(Tab.EXAMS.route) { ExamsScreen(examState, exam, member = student != null) }
            composable(Tab.SIMULATOR.route) {
                DrivingSimulatorScreen(
                    studentId = student?.id ?: "guest",
                    chase = chase,
                    onChase = { chase = it },
                    onOpenTab = { nav.open(it) },
                )
            }
        }
    }
}
