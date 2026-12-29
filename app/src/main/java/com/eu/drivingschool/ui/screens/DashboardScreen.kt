package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.R
import com.eu.drivingschool.data.Student
import com.eu.drivingschool.ui.PortalState
import com.eu.drivingschool.ui.theme.Gold
import com.eu.drivingschool.ui.theme.HeroGradient
import com.eu.drivingschool.ui.theme.Navy
import com.eu.drivingschool.ui.theme.Orange
import com.eu.drivingschool.ui.theme.Sky
import java.text.NumberFormat
import java.util.Locale

private fun naira(amount: Double?): String? =
    amount?.let { "\u20A6" + NumberFormat.getIntegerInstance(Locale.US).format(it) }

@Composable
fun DashboardScreen(
    student: Student,
    state: PortalState,
    onOpen: (String) -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onCompleteDetails: () -> Unit,
) {
    val initials = student.fullName.split(" ").filter { it.isNotBlank() }
        .take(2).joinToString("") { it.take(1).uppercase() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.eu_logo), "E&U logo", Modifier.width(44.dp))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("E&U Driving School", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Student portal", style = MaterialTheme.typography.bodySmall)
            }
            Box(Modifier.size(44.dp).background(Navy, CircleShape), contentAlignment = Alignment.Center) {
                Text(initials, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        // Student ID card
        Column(
            Modifier.fillMaxWidth().background(HeroGradient, MaterialTheme.shapes.large).padding(20.dp),
        ) {
            Text("STUDENT ID CARD", color = Gold, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(12.dp))
            Text(student.fullName, color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Text(student.studentCode.ifBlank { "ID not issued" }, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Text(student.packageLabel.ifBlank { "Package not set" }, color = Color.White, style = MaterialTheme.typography.bodySmall)
        }

        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Attendance", state.attendancePercent?.let { "$it%" } ?: "0%", Modifier.weight(1f))
            StatTile("Lessons", state.confirmedLessons.toString(), Modifier.weight(1f))
            StatTile("Books read", booksRead(state), Modifier.weight(1f))
        }

        Text("Quick actions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action("Drive", "Practice simulator", Icons.Filled.PlayArrow, Orange, Modifier.weight(1f)) { onOpen("simulator") }
            Action("Theory test", "${state.questions.size} questions", Icons.Filled.CheckCircle, Navy, Modifier.weight(1f)) { onOpen("exams") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action("Study", "${state.books.size} books", Icons.AutoMirrored.Filled.List, Sky, Modifier.weight(1f)) { onOpen("books") }
            Action("My classes", "${state.attendance.size} records", Icons.Filled.DateRange, Gold, Modifier.weight(1f)) { onOpen("attendance") }
        }

        Text("My details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Detail(Icons.Filled.Email, "Email", student.email)
                Detail(Icons.Filled.Phone, "Phone", student.phone)
                Detail(Icons.Filled.Settings, "Transmission", student.transmission)
                Detail(Icons.Filled.Place, "Branch", student.branch)
                Detail(Icons.Filled.DateRange, "Class schedule", student.classSchedule)
                Detail(Icons.Filled.ShoppingCart, "Amount paid", naira(student.amountPaid))
                Detail(Icons.Filled.Info, "Balance", naira(student.balanceDue), last = true)
            }
        }

        if (student.missing.isNotEmpty()) {
            OutlinedButton(onClick = onCompleteDetails, modifier = Modifier.fillMaxWidth()) {
                Text("Complete your details")
            }
        }
        OutlinedButton(onClick = onRefresh, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.loading) "Refreshing..." else "Refresh")
        }
        TextButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Sign Out") }
    }
}

private fun booksRead(state: PortalState): String =
    "${state.books.count { (state.progress[it.id] ?: 0f) >= 0.99f }}/${state.books.size}"

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun Action(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(40.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Color.White)
            }
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Detail(icon: ImageVector, label: String, value: String?, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Sky, modifier = Modifier.size(20.dp))
        Column(Modifier.padding(start = 14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value?.takeIf { it.isNotBlank() } ?: "Not set")
        }
    }
    if (!last) HorizontalDivider()
}
