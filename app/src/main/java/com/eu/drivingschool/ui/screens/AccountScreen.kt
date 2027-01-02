package com.eu.drivingschool.ui.screens

import com.eu.drivingschool.ui.motion.ActionButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.GateState
import com.eu.drivingschool.ui.SessionViewModel

/** Optional account: sign in, create one, enter the school's code, sign out. */
@Composable
fun AccountScreen(gate: GateState, session: SessionViewModel) {
    when (gate) {
        is GateState.SignedOut -> AuthScreen(gate, session::signIn, session::signUp)
        is GateState.NeedsCode -> CodeScreen(gate, session::submitCode) { session.signOut() }
        is GateState.Free -> CodeScreen(GateState.NeedsCode(gate.message, gate.busy), session::submitCode) { session.signOut() }
        GateState.Loading -> Page { CircularProgressIndicator() }
        GateState.Misconfigured -> Page { Text("This build has no Supabase settings.") }
        is GateState.Unreachable -> Page {
            Text(gate.message)
            Button(onClick = session::recheck) { Text("Try again") }
            TextButton(onClick = { session.signOut() }) { Text("Sign out") }
        }
        is GateState.Active -> Page {
            Text(gate.student.fullName, style = MaterialTheme.typography.headlineSmall)
            gate.student.email?.let { Text(it) }
            Text("Course access is active.")
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Student ID" to gate.student.studentCode,
                        "Package" to gate.student.packageLabel,
                        "Class schedule" to gate.student.classSchedule,
                        "Transmission" to gate.student.transmission,
                        "Branch" to gate.student.branch,
                        "Balance due" to gate.student.balanceDue?.let { "₦%,.0f".format(it) },
                    ).forEach { (label, value) ->
                        if (!value.isNullOrBlank()) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value)
                        }
                    }
                }
            }
            if (gate.student.missing.isNotEmpty()) {
                ActionButton("Finish your registration", session::openDetails, Modifier.fillMaxWidth())
            }
            OutlinedButton(onClick = { session.signOut() }, Modifier.fillMaxWidth()) { Text("Sign out") }
            var confirm by remember { mutableStateOf(false) }
            var note by remember { mutableStateOf<String?>(null) }
            TextButton(onClick = { confirm = true }) { Text("Delete my account") }
            if (confirm) {
                Text("Ask the school to delete this account and its app records?")
                Button(onClick = {
                    confirm = false
                    session.requestDeletion { sent ->
                        note = if (sent) "Request sent. The school will delete your account." else "Not sent. Try again."
                    }
                }) { Text("Yes, send the request") }
            }
            note?.let { Text(it) }
        }
    }
}

@Composable
private fun Page(content: @Composable () -> Unit) =
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
