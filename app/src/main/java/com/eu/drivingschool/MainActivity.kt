package com.eu.drivingschool

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.eu.drivingschool.notify.ClassNotifier
import com.eu.drivingschool.ui.theme.ThemeState
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eu.drivingschool.ads.Ads
import com.eu.drivingschool.ui.ExamViewModel
import com.eu.drivingschool.ui.GateState
import com.eu.drivingschool.ui.PortalViewModel
import com.eu.drivingschool.ui.SessionViewModel
import com.eu.drivingschool.ui.screens.DetailsScreen
import com.eu.drivingschool.ui.screens.MainShell
import com.eu.drivingschool.ui.theme.AppBackground
import com.eu.drivingschool.ui.theme.EUTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeState.load(this)
        Ads.start(this)
        setContent {
            // The system bar icons follow the theme switch.
            val dark = ThemeState.dark
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            EUTheme {
                Surface(
                    modifier = Modifier.fillMaxSize().background(AppBackground),
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) { App() }
            }
        }
    }
}

/** The app is open to everyone. Signing in only unlocks what belongs to enrolled students. */
@Composable
private fun App(
    session: SessionViewModel = viewModel(),
    portal: PortalViewModel = viewModel(),
    exam: ExamViewModel = viewModel(),
) {
    val gate by session.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { session.recheck() }

    val state = gate
    val repository = session.repository
    val student = (state as? GateState.Active)?.student
    LaunchedEffect(student?.id, state == GateState.Loading) {
        if (repository == null || state == GateState.Loading) return@LaunchedEffect
        if (student != null) portal.bind(student.id, repository) else portal.clear()
        exam.bind(student?.id ?: "guest", student != null, repository)
    }

    // Class comments from the supervisor: ask once for notifications, then keep checking.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(student?.id) {
        if (student != null) {
            ClassNotifier.schedule(context.applicationContext)
            if (Build.VERSION.SDK_INT >= 33) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(state is GateState.SignedOut) {
        if (state is GateState.SignedOut) ClassNotifier.cancel(context.applicationContext)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (student != null && repository != null) {
            portal.refresh()
            scope.launch {
                try {
                    ClassNotifier.check(context.applicationContext, repository)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // No connection, or the database script has not been run. Tried again later.
                }
            }
        }
    }

    if (state is GateState.Active && state.showDetails) {
        DetailsScreen(state, session::saveDetails, session::skipDetails)
    } else {
        MainShell(state, session, portal, exam)
    }
}
