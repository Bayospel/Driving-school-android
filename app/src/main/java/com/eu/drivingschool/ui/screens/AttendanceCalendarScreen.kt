package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.PortalState

@Composable
fun AttendanceCalendarScreen(state: PortalState) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val dates = state.attendance.map { it.dateIso }.distinct()
    val shown = state.attendance.filter { selected == null || it.dateIso == selected }

    Column(Modifier.fillMaxSize()) {
        Text(
            "Attendance",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { FilterChip(selected == null, { selected = null }, label = { Text("All") }) }
            items(dates) { date ->
                FilterChip(selected == date, { selected = date }, label = { Text(date) })
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (shown.isEmpty()) {
                item { Text(if (state.loading) "Loading..." else state.error ?: "No attendance records yet") }
            }
            items(shown, key = { it.id }) { record ->
                Card {
                    ListItem(
                        headlineContent = { Text("Class") },
                        supportingContent = { Text(listOfNotNull(record.dateIso, record.note).joinToString("  •  ")) },
                        trailingContent = {
                            Text(
                                record.status.replaceFirstChar { it.uppercase() },
                                color = if (record.status == "rejected") {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}
