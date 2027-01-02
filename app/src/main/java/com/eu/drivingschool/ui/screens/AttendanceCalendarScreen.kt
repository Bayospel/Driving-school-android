package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.data.AttendanceRecord
import com.eu.drivingschool.ui.PortalState
import com.eu.drivingschool.ui.motion.ExpandRow
import com.eu.drivingschool.ui.motion.PenHeading
import com.eu.drivingschool.ui.motion.tracingLine
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Present = Color(0xFF34C77B)

@Composable
private fun statusColor(status: String): Color = when (status) {
    "confirmed" -> Present
    "rejected", "absent" -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.tertiary
}

private fun statusWord(status: String) = when (status) {
    "confirmed" -> "Present"
    "rejected" -> "Rejected"
    "absent" -> "Absent"
    else -> "Pending"
}

private fun dateOf(record: AttendanceRecord): LocalDate? = runCatching { LocalDate.parse(record.dateIso.take(10)) }.getOrNull()

/** The class register: totals, a month at a glance and every class in order. */
@Composable
fun AttendanceCalendarScreen(state: PortalState) {
    val records = state.attendance.sortedBy { it.dateIso }
    val byDay = records.mapNotNull { record -> dateOf(record)?.let { it to record.status } }.toMap()
    val latest = byDay.keys.maxOrNull() ?: LocalDate.now()
    var shift by remember { mutableStateOf(0L) }
    val month = YearMonth.from(latest).plusMonths(shift)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Panel(Modifier.fillMaxWidth().tracingLine(MaterialTheme.colorScheme.tertiary)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    state.attendancePercent?.let { "$it% present" } ?: "No classes marked yet",
                    style = MaterialTheme.typography.headlineSmall,
                )
                LinearProgressIndicator(
                    progress = { (state.attendancePercent ?: 0) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = Present,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("confirmed", "pending", "absent", "rejected").forEach { status ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                records.count { it.status == status }.toString(),
                                style = MaterialTheme.typography.titleLarge,
                                color = statusColor(status),
                            )
                            Text(statusWord(status), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { shift-- }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Text(
                        month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)),
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    IconButton(onClick = { shift++ }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
                Row {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                        Text(
                            it, Modifier.weight(1f), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val blanks = month.atDay(1).dayOfWeek.value - 1
                val cells = List(blanks) { 0 } + (1..month.lengthOfMonth()).toList()
                cells.chunked(7).forEach { week ->
                    Row {
                        for (slot in 0 until 7) {
                            val number = week.getOrElse(slot) { 0 }
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                                if (number > 0) {
                                    val status = byDay[month.atDay(number)]
                                    if (status != null) {
                                        val color = statusColor(status)
                                        Box(
                                            Modifier.fillMaxSize().clip(CircleShape).background(color.copy(alpha = 0.25f))
                                                .border(1.5.dp, color, CircleShape),
                                        )
                                    }
                                    Text("$number", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        PenHeading("Class register")
        if (records.isEmpty()) {
            Text(if (state.loading) "Loading..." else state.error ?: "Your classes will appear here once they are recorded.")
        }
        // Newest first, numbered from the first class.
        records.indices.reversed().forEach { index ->
            val record = records[index]
            Panel(Modifier.fillMaxWidth()) {
                ExpandRow(
                    title = "Class ${index + 1}",
                    detail = dateOf(record)?.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK)) ?: record.dateIso,
                    trailing = {
                        Text(statusWord(record.status), color = statusColor(record.status), style = MaterialTheme.typography.labelLarge)
                    },
                ) {
                    Text(
                        record.note?.takeIf { it.isNotBlank() } ?: "No comment from the supervisor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
