package com.eu.drivingschool.ui.screens

import com.eu.drivingschool.ui.motion.ThemeSwitch
import com.eu.drivingschool.ui.motion.PenHeading
import com.eu.drivingschool.ui.motion.RollingText
import com.eu.drivingschool.ui.motion.liftAndTilt
import com.eu.drivingschool.ui.motion.tracingLine
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.eu.drivingschool.R
import com.eu.drivingschool.data.Student
import com.eu.drivingschool.game.GameProgress
import com.eu.drivingschool.ui.PortalState

@Composable
fun DashboardScreen(student: Student?, portal: PortalState, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    var game by remember { mutableStateOf(GameProgress.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { game = GameProgress.read(context) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(
                painterResource(R.drawable.eu_logo), contentDescription = null,
                modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(Color.White).padding(4.dp),
            )
            Column(Modifier.weight(1f)) {
                RollingText("E&U Driving School", MaterialTheme.typography.titleMedium)
                Text("Drive with confidence", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable { onOpen("account") },
                contentAlignment = Alignment.Center,
            ) {
                val initial = student?.fullName?.firstOrNull()?.uppercase()
                if (initial != null) Text(initial, style = MaterialTheme.typography.titleMedium)
                else Icon(Icons.Filled.Person, contentDescription = "Sign in")
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val branch = student?.branch?.takeIf { it.isNotBlank() }
            if (branch != null) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
            }
            Text(branch.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            ThemeSwitch()
        }

        ProgressCard(student, portal, game)

        PenHeading("Quick actions")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action(Icons.Filled.DateRange, "Book next class", Modifier.weight(1f)) { onOpen("bookings") }
            Action(Icons.Filled.PlayArrow, "Simulator", Modifier.weight(1f)) { onOpen("lab") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action(Icons.Filled.Warning, "Highway code quiz", Modifier.weight(1f)) { onOpen("exams") }
            Action(Icons.Filled.CheckCircle, "My licence status", Modifier.weight(1f)) { onOpen("licence") }
        }

        LineItem(Icons.Filled.Star, "Course videos", if (student == null) "For enrolled students" else "Watch your lessons") { onOpen("videos") }
        if (student != null) {
            LineItem(Icons.Filled.Person, "Register record", if (student.missing.isEmpty()) "Your details with the school" else "Registration not finished") {
                onOpen("register")
            }
            LineItem(Icons.Filled.DateRange, "Attendance", portal.attendancePercent?.let { "$it% attendance" } ?: "No classes recorded yet") {
                onOpen("attendance")
            }
        }
    }
}

@Composable
private fun ProgressCard(student: Student?, portal: PortalState, game: GameProgress) {
    val attended = portal.confirmedLessons
    val total = portal.dashboard.totalClasses?.takeIf { it > 0 }
    // Without course access the ring follows the simulator instead.
    val fraction = when {
        student == null -> game.passed.toFloat() / GameProgress.MISSIONS.size
        total != null -> (attended.toFloat() / total).coerceAtMost(1f)
        else -> 0f
    }
    Panel(Modifier.fillMaxWidth().tracingLine(MaterialTheme.colorScheme.tertiary)) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Your training progress", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
            val gold = MaterialTheme.colorScheme.tertiary
            val track = MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val ring = Size(size.width * 0.82f, size.height * 0.46f)
                    val at = Offset((size.width - ring.width) / 2, size.height * 0.48f)
                    val line = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(track, 0f, 360f, false, at, ring, style = line)
                    drawArc(gold, 90f, 360f * fraction, false, at, ring, style = line)
                }
                Image(painterResource(R.drawable.training_car), contentDescription = null, modifier = Modifier.height(130.dp))
            }
            Text(
                when {
                    student == null -> "${game.passed} of ${GameProgress.MISSIONS.size} simulator missions passed"
                    total != null -> "${(fraction * 100).toInt()}% completed • $attended of $total lessons"
                    else -> "$attended lessons completed"
                },
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(if (student == null) "${game.coins}" else "$attended", if (student == null) "Coins" else "Lessons", Modifier.weight(1f))
                Stat("${game.passed}", "Simulator", Modifier.weight(1f))
                Stat(portal.dashboard.theoryBest?.let { "$it%" } ?: "–", "Theory best", Modifier.weight(1f))
            }
            student?.packageLabel?.takeIf { it.isNotBlank() }?.let {
                Panel(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f),
                    edge = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f),
                ) { Text("$it package", Modifier.padding(12.dp), style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) =
    Panel(modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

@Composable
private fun Action(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) =
    Panel(modifier.height(104.dp).liftAndTilt(onClick)) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(30.dp))
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
