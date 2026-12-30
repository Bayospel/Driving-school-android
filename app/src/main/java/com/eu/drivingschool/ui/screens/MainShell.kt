package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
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
import com.eu.drivingschool.data.Student
import com.eu.drivingschool.ui.ExamPhase
import com.eu.drivingschool.ui.ExamViewModel
import com.eu.drivingschool.ui.PortalViewModel

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("dashboard", "Home", Icons.Filled.Home),
    ATTENDANCE("attendance", "Classes", Icons.Filled.DateRange),
    BOOKS("books", "Books", Icons.AutoMirrored.Filled.List),
    EXAMS("exams", "Exams", Icons.Filled.CheckCircle),
    SIMULATOR("simulator", "Drive", Icons.Filled.PlayArrow),
}

private fun NavHostController.openTab(tab: Tab) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun MainShell(
    student: Student,
    portal: PortalViewModel,
    exam: ExamViewModel,
    onCompleteDetails: () -> Unit,
    onSignOut: () -> Unit,
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val state by portal.state.collectAsStateWithLifecycle()

    // The 3D driving test takes the whole screen in landscape and draws its own tab bar.
    var chase by rememberSaveable { mutableStateOf(false) }
    val examState by exam.state.collectAsStateWithLifecycle()
    val route = entry?.destination?.route
    // A running exam also takes the whole screen, so there are no tabs to leave by.
    val fullScreen = (route == Tab.SIMULATOR.route && !chase) ||
        (route == Tab.EXAMS.route && examState.phase == ExamPhase.RUNNING)

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (!fullScreen) NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = entry?.destination?.route == tab.route,
                        onClick = { nav.openTab(tab) },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.HOME.route, modifier = if (fullScreen) Modifier else Modifier.padding(padding)) {
            composable(Tab.HOME.route) {
                DashboardScreen(
                    student = student,
                    state = state,
                    onOpen = { route -> nav.openTab(Tab.entries.first { it.route == route }) },
                    onRefresh = portal::refresh,
                    onSignOut = onSignOut,
                    onCompleteDetails = onCompleteDetails,
                )
            }
            composable(Tab.ATTENDANCE.route) { AttendanceCalendarScreen(state) }
            composable(Tab.BOOKS.route) { BooksScreen(state, portal::markRead) }
            composable(Tab.EXAMS.route) {
                ExamsScreen(examState, exam)
            }
            composable(Tab.SIMULATOR.route) {
                DrivingSimulatorScreen(
                    studentId = student.id,
                    chase = chase,
                    onChase = { chase = it },
                    onOpenTab = { route -> Tab.entries.firstOrNull { it.route == route }?.let { nav.openTab(it) } },
                )
            }
        }
    }
}
