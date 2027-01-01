package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.data.DashboardInfo
import com.eu.drivingschool.data.Student

private val STAGES = listOf("Registered", "Learner's permit", "Driving test", "Licence processing", "Licence ready")

@Composable
fun LicenceScreen(student: Student?, info: DashboardInfo, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar("My licence status", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (student == null) {
                Text("Sign in with your student account to see your licence status.")
                return@Column
            }
            STAGES.forEachIndexed { index, stage ->
                val reached = index <= info.licenceStage
                Panel(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            Icons.Filled.CheckCircle, contentDescription = if (reached) "Done" else "Not yet",
                            tint = if (reached) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant,
                        )
                        Text(stage)
                    }
                }
            }
            if (info.licenceNote.isNotBlank()) Text(info.licenceNote)
            Text("The school updates this. It is not an official FRSC record.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
