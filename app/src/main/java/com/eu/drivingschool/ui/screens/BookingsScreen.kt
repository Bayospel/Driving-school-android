package com.eu.drivingschool.ui.screens

import com.eu.drivingschool.ui.motion.ActionButton
import com.eu.drivingschool.ui.motion.PenHeading
import com.eu.drivingschool.ui.motion.SendButton
import com.eu.drivingschool.ui.motion.Sending
import com.eu.drivingschool.ui.motion.brackets
import kotlinx.coroutines.delay
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.R
import com.eu.drivingschool.data.BookRequest
import com.eu.drivingschool.data.Booking
import com.eu.drivingschool.data.BookingOptions
import com.eu.drivingschool.data.DrivingSchoolRepository
import com.eu.drivingschool.data.Student
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun day(date: LocalDate, pattern: String) = date.format(DateTimeFormatter.ofPattern(pattern, Locale.UK))
private fun clock(time: String) = LocalTime.parse(time).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))

@Composable
fun BookingsScreen(student: Student?, repository: DrivingSchoolRepository, onSignIn: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Book practical lesson")
        if (student == null) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Enrolled students can book lessons here.")
                ActionButton("Sign in", onSignIn, Modifier.fillMaxWidth())
            }
        } else {
            Form(student, repository)
        }
    }
}

@Composable
private fun Form(student: Student, repository: DrivingSchoolRepository) {
    var options by remember { mutableStateOf<BookingOptions?>(null) }
    var mine by remember { mutableStateOf<List<Booking>>(emptyList()) }
    var branch by remember { mutableStateOf<Long?>(null) }
    var instructor by remember { mutableStateOf<Long?>(null) }
    var date by remember { mutableStateOf<LocalDate?>(null) }
    var time by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(Sending.READY) }
    var reload by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val dates = remember {
        val today = LocalDate.now(ZoneId.of("Africa/Lagos"))
        (1L..14L).map { today.plusDays(it) }
    }

    LaunchedEffect(reload) {
        try {
            val loaded = repository.bookingOptions()
            options = loaded
            mine = repository.bookings()
            if (branch == null) {
                branch = (loaded.branches.firstOrNull { it.name.equals(student.branch, ignoreCase = true) }
                    ?: loaded.branches.firstOrNull())?.id
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = "Could not load booking. Check your internet connection."
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val loaded = options
        if (loaded == null) {
            Text(message ?: "Loading...")
            if (message != null) TextButton(onClick = { message = null; reload++ }) { Text("Try again") }
            return@Column
        }
        if (loaded.branches.isEmpty()) {
            Text("Booking is not open yet. Ask the school office.")
            return@Column
        }

        Text("Branch", style = MaterialTheme.typography.titleSmall)
        Choices(loaded.branches.map { it.id to it.name }, branch) { branch = it; instructor = null }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.training_car), contentDescription = null, modifier = Modifier.height(120.dp))
                student.transmission?.takeIf { it.isNotBlank() }?.let {
                    Text("$it transmission", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Text("Instructor", style = MaterialTheme.typography.titleSmall)
        val teachers = loaded.instructors.filter { it.branchId == null || it.branchId == branch }
        Choices(listOf<Pair<Long?, String>>(null to "Any instructor") + teachers.map { it.id to it.name }, instructor) { instructor = it }
        teachers.firstOrNull { it.id == instructor }?.about?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Text("Date", style = MaterialTheme.typography.titleSmall)
        Choices(dates.map { it to day(it, "EEE d MMM") }, date) { date = it }

        Text("Time", style = MaterialTheme.typography.titleSmall)
        Choices(loaded.times.map { it to clock(it) }, time) { time = it }

        SendButton(
            "Confirm class booking",
            state = sending,
            onClick = send@{
                val request = BookRequest(branch ?: return@send, instructor, date.toString(), time ?: return@send)
                sending = Sending.SENDING
                message = null
                scope.launch {
                    var sent = false
                    message = try {
                        when (repository.bookLesson(request)) {
                            "ok" -> {
                                sent = true
                                "Request sent. The school will confirm it."
                            }
                            "already" -> "You already have a lesson that day."
                            "taken" -> "That instructor is taken at that time."
                            else -> "That slot is not available."
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "Not sent. Try again."
                    }
                    if (sent) {
                        sending = Sending.SENT
                        delay(1800)
                    }
                    sending = Sending.READY
                    reload++
                }
            },
            enabled = branch != null && date != null && time != null,
        )
        message?.let { Text(it, color = MaterialTheme.colorScheme.tertiary) }

        if (mine.isNotEmpty()) PenHeading("Your lessons")
        mine.forEach { booking ->
            Panel(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${day(LocalDate.parse(booking.date), "EEE d MMM")}, ${clock(booking.time)}")
                        Text(
                            listOfNotNull(booking.branch, booking.instructor, booking.status.replaceFirstChar { it.uppercase() })
                                .joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = {
                        scope.launch {
                            try {
                                repository.cancelBooking(booking.id)
                                reload++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                message = "Could not cancel. Try again."
                            }
                        }
                    }) { Text("Cancel") }
                }
            }
        }
        Column(Modifier.padding(bottom = 16.dp)) {}
    }
}

/** A row of chips that scrolls sideways; the chosen one is outlined in gold. */
@Composable
private fun <T> Choices(items: List<Pair<T, String>>, chosen: T?, onChoose: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (value, label) ->
            val on = value == chosen
            Panel(
                color = if (on) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                edge = if (on) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant,
                onClick = { onChoose(value) },
                modifier = Modifier.brackets(on, MaterialTheme.colorScheme.tertiary),
            ) { Text(label, Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) }
        }
    }
}
