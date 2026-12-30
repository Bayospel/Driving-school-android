package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.R
import com.eu.drivingschool.data.Student

@Composable
fun HomeScreen(
    student: Student?,
    classes: String?,
    onOpen: (String) -> Unit,
    onCompleteDetails: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.eu_logo), contentDescription = null, modifier = Modifier.size(40.dp))
            Text("E&U Driving School", Modifier.padding(start = 10.dp).weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { onOpen("account") }) { Text(if (student == null) "Sign in" else "Account") }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (student == null) "Get ready for your driving test"
                else "Welcome back, ${student.fullName.substringBefore(' ')}",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                "Practise the theory, drive the course and learn the road signs before you sit behind the wheel.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Sheet {
            Item("Theory test", "50 questions, 45 minutes") { onOpen("exams") }
            HorizontalDivider()
            Item("Driving test", "Seven levels, from a quiet street to city traffic") { onOpen("simulator") }
            HorizontalDivider()
            Item("Course videos", if (student == null) "For enrolled students" else "Watch your lessons") { onOpen("videos") }
        }

        if (student != null) {
            Text("Your course", style = MaterialTheme.typography.titleLarge)
            Sheet {
                Fact("Student ID", student.studentCode)
                Fact("Package", student.packageLabel)
                Fact("Class schedule", student.classSchedule)
                Fact("Transmission", student.transmission)
                Fact("Branch", student.branch)
                Fact("Balance due", student.balanceDue?.let { "₦%,.0f".format(it) })
                HorizontalDivider()
                Item("Attendance", classes ?: "No classes recorded yet") { onOpen("attendance") }
                if (student.missing.isNotEmpty()) {
                    HorizontalDivider()
                    Item("Finish your registration", "Some details are still blank", onCompleteDetails)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Sheet(content: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
) { Column { content() } }

@Composable
private fun Item(title: String, detail: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

@Composable
private fun Fact(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}
