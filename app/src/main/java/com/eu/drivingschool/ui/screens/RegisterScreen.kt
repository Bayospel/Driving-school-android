package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.data.Student
import com.eu.drivingschool.ui.motion.ActionButton
import com.eu.drivingschool.ui.motion.ExpandRow
import com.eu.drivingschool.ui.motion.PenHeading
import com.eu.drivingschool.ui.motion.tracingLine

private fun naira(amount: Double?) = amount?.let { "₦%,.0f".format(it) }

/** What the school's register holds for this student. */
@Composable
fun RegisterScreen(student: Student?, onFinish: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (student == null) {
            Text("Enrolled students can see their register record here.")
            return@Column
        }
        Panel(Modifier.fillMaxWidth().tracingLine(MaterialTheme.colorScheme.tertiary)) {
            Column(Modifier.padding(16.dp)) {
                Text(student.fullName, style = MaterialTheme.typography.headlineSmall)
                if (student.studentCode.isNotBlank()) {
                    Text("Student ID ${student.studentCode}", color = MaterialTheme.colorScheme.tertiary)
                }
                Text(
                    if (student.missing.isEmpty()) "Registration complete" else "Registration not finished",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        PenHeading("My record")
        Section("Course", listOf("Package" to student.packageLabel, "Class schedule" to student.classSchedule,
            "Transmission" to student.transmission, "Branch" to student.branch))
        Section("Contact", listOf("Email" to student.email, "Phone" to student.phone))
        Section("Payment", listOf("Amount paid" to naira(student.amountPaid), "Balance due" to naira(student.balanceDue)))
        if (student.missing.isNotEmpty()) {
            ActionButton("Finish your registration", onFinish, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Section(title: String, rows: List<Pair<String, String?>>) {
    val known = rows.filter { !it.second.isNullOrBlank() }
    Panel(Modifier.fillMaxWidth()) {
        ExpandRow(title, if (known.isEmpty()) "Nothing recorded yet" else "${known.size} recorded") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                known.forEach { (label, value) ->
                    Column {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value.orEmpty())
                    }
                }
            }
        }
    }
}
