package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.data.Student
import com.eu.drivingschool.ui.PortalState
import com.eu.drivingschool.ui.theme.HeroGradient

@Composable
fun DashboardScreen(
    student: Student,
    state: PortalState,
    onLaunchSimulator: () -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onCompleteDetails: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .background(HeroGradient, MaterialTheme.shapes.large)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(student.fullName, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text("${student.studentCode}  •  ${student.packageLabel}", color = Color.White)
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Stat("Attendance", state.attendancePercent?.let { "$it%" } ?: "No records yet")
        Stat("Lessons confirmed", state.confirmedLessons.toString())
        Stat("Class schedule", student.classSchedule ?: "Not scheduled")
        if (student.missing.isNotEmpty()) {
            OutlinedButton(onClick = onCompleteDetails, modifier = Modifier.fillMaxWidth()) {
                Text("Complete your details")
            }
        }

        Button(onClick = onLaunchSimulator, modifier = Modifier.fillMaxWidth()) {
            Text("Launch driving simulator")
        }
        OutlinedButton(onClick = onRefresh, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.loading) "Refreshing..." else "Refresh")
        }
        TextButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Sign Out") }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}
