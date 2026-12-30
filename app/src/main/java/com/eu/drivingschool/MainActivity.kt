package com.eu.drivingschool

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eu.drivingschool.ui.ExamViewModel
import com.eu.drivingschool.ui.GateState
import com.eu.drivingschool.ui.PortalViewModel
import com.eu.drivingschool.ui.SessionViewModel
import com.eu.drivingschool.ui.screens.AuthScreen
import com.eu.drivingschool.ui.screens.CodeScreen
import com.eu.drivingschool.ui.screens.DetailsScreen
import com.eu.drivingschool.ui.screens.MainShell
import com.eu.drivingschool.ui.theme.AppBackground
import com.eu.drivingschool.ui.theme.EUTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always light, so keep the system bar icons dark.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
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

@Composable
private fun App(
    session: SessionViewModel = viewModel(),
    portal: PortalViewModel = viewModel(),
    exam: ExamViewModel = viewModel(),
) {
    val gate by session.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { session.recheck() }

    when (val state = gate) {
        GateState.Loading -> Centered { CircularProgressIndicator() }
        GateState.Misconfigured -> Centered {
            Message("This build has no Supabase settings. Add SUPABASE_URL and SUPABASE_ANON_KEY, then rebuild.")
        }
        is GateState.SignedOut -> {
            LaunchedEffect(Unit) {
                portal.clear()
                exam.clear()
            }
            AuthScreen(state, session::signIn)
        }
        is GateState.Unreachable -> Centered {
            Message(state.message)
            Button(onClick = session::recheck) { Text("Try again") }
            TextButton(onClick = { session.signOut() }) { Text("Sign out") }
        }
        is GateState.NeedsCode -> CodeScreen(state, session::submitCode) { session.signOut() }
        is GateState.Active -> {
            val repository = checkNotNull(session.repository)
            LaunchedEffect(state.student.id) {
                portal.bind(state.student.id, repository)
                exam.bind(state.student.id, repository)
            }
            if (state.showDetails) {
                DetailsScreen(state, session::saveDetails, session::skipDetails)
            } else {
                MainShell(state.student, portal, exam, session::openDetails) { session.signOut() }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) = Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
) { content() }

@Composable
private fun Message(text: String) = Text(text, textAlign = TextAlign.Center)
