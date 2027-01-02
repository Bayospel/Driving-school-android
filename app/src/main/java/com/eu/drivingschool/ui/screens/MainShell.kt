package com.eu.drivingschool.ui.screens

import com.eu.drivingschool.ui.motion.GlassBar
import com.eu.drivingschool.ui.motion.IconShape
import com.eu.drivingschool.ui.motion.ThemeSwitch
import com.eu.drivingschool.ui.motion.ActionButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import com.eu.drivingschool.ui.motion.touchRing
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

private enum class Tab(val route: String, val label: String, val icon: IconShape) {
    HOME("dashboard", "Dashboard", IconShape.HOME),
    BOOKINGS("bookings", "Bookings", IconShape.CALENDAR),
    LAB("lab", "3D Lab", IconShape.WHEEL),
    ACCOUNT("account", "Account", IconShape.PERSON),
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
        modifier = Modifier.touchRing(MaterialTheme.colorScheme.tertiary),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (!fullScreen) Column {
                if (showAd) AdBanner()
                GlassBar(Tab.entries.map { it.label to it.icon }, Tab.entries.indexOfFirst { it.route == route }) { index ->
                    val tab = Tab.entries[index]
                    // Dashboard always means the dashboard itself, not the last page opened from it.
                    if (tab == Tab.HOME) nav.popBackStack("dashboard", false) else nav.open(tab.route)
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
            composable("account") { AccountTab(gate, session, onRegister = { nav.navigate("supervisor") }) }
            composable("supervisor") {
                Column {
                    TopBar("Take attendance", back)
                    session.repository?.let { SupervisorScreen(it) }
                }
            }
            composable("licence") { LicenceScreen(student, state.dashboard, back) }
            composable("register") {
                Column {
                    TopBar("Register record", back)
                    RegisterScreen(student, onFinish = session::openDetails)
                }
            }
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

/** The account page, with the theme switch and, for supervisors, the way to the register. */
@Composable
private fun AccountTab(gate: GateState, session: SessionViewModel, onRegister: () -> Unit) {
    val signedIn = gate is GateState.Active || gate is GateState.Free || gate is GateState.NeedsCode
    var branch by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(signedIn) {
        branch = if (!signedIn) null else try {
            session.repository?.supervisorBranch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Appearance", Modifier.weight(1f))
            ThemeSwitch()
        }
        branch?.let {
            ActionButton(
                if (it == "*") "Take attendance (all branches)" else "Take attendance ($it)",
                onRegister,
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Box(Modifier.weight(1f)) { AccountScreen(gate, session) }
    }
}
