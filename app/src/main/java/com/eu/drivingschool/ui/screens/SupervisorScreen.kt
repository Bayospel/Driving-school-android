package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.data.ClassStudent
import com.eu.drivingschool.data.DrivingSchoolRepository
import com.eu.drivingschool.data.MarkRequest
import com.eu.drivingschool.ui.motion.ExpandRow
import com.eu.drivingschool.ui.motion.SendButton
import com.eu.drivingschool.ui.motion.Sending
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Today's register for the supervisor's branch: present or absent, and a comment. */
@Composable
fun SupervisorScreen(repository: DrivingSchoolRepository) {
    var students by remember { mutableStateOf<List<ClassStudent>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(reload) {
        try {
            students = repository.supervisorStudents()
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Could not load the register. Check your internet connection."
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { error = null; reload++ }) { Text("Try again") }
        }
        val all = students
        if (all == null) {
            if (error == null) Text("Loading...")
            return@Column
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Find a student") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "${all.count { it.present != null }} of ${all.size} marked today",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        all.filter { it.name.contains(search, ignoreCase = true) || it.code.contains(search, ignoreCase = true) }
            .forEach { student ->
                key(student.id) {
                    Panel(Modifier.fillMaxWidth()) {
                        ExpandRow(
                            title = student.name.ifBlank { "Student" },
                            detail = listOf(student.code, student.packageLabel).filter { it.isNotBlank() }.joinToString(" • "),
                            trailing = {
                                Text(
                                    when (student.present) {
                                        true -> "Present"
                                        false -> "Absent"
                                        null -> ""
                                    },
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            },
                        ) { Mark(student, repository) { reload++ } }
                    }
                }
            }
    }
}

@Composable
private fun Mark(student: ClassStudent, repository: DrivingSchoolRepository, onSaved: () -> Unit) {
    var present by rememberSaveable(student.id) { mutableStateOf(student.present ?: true) }
    var comment by rememberSaveable(student.id) { mutableStateOf(student.comment) }
    var sending by remember { mutableStateOf(Sending.READY) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(present, { present = true }, label = { Text("Present") })
            FilterChip(!present, { present = false }, label = { Text("Absent") })
        }
        OutlinedTextField(
            value = comment,
            onValueChange = { comment = it.take(500) },
            label = { Text("Comment for the student") },
            modifier = Modifier.fillMaxWidth(),
        )
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        SendButton(
            "Save and send",
            state = sending,
            onClick = {
                sending = Sending.SENDING
                problem = null
                scope.launch {
                    val answer = try {
                        repository.supervisorMark(MarkRequest(student.id, present, comment))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "offline"
                    }
                    if (answer == "ok") {
                        sending = Sending.SENT
                        delay(1200)
                        onSaved()
                    } else {
                        problem = if (answer == "offline") "Not saved. Check your connection."
                        else "Not saved. This student is not in your branch."
                    }
                    sending = Sending.READY
                }
            },
        )
    }
}
