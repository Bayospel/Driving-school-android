package com.eu.drivingschool.ui.screens

import com.eu.drivingschool.ui.motion.ActionButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.GateState

private val labels = mapOf(
    "dob" to "Date of birth (YYYY-MM-DD)",
    "gender" to "Gender",
    "phone" to "Phone number",
    "home_address" to "Home address",
    "city" to "City",
    "lga" to "Local government area",
    "state_of_origin" to "State of origin",
    "next_of_kin_phone" to "Next of kin phone",
)

/** Asks only for details that are still blank. Skipping is always allowed. */
@Composable
fun DetailsScreen(state: GateState.Active, onSave: (Map<String, String>) -> Unit, onSkip: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Finish your registration", style = MaterialTheme.typography.headlineSmall)
        Text("You can skip this and do it later from the home screen.")

        val values = state.student.missing.filter { it in labels }.associateWith { key ->
            var value by rememberSaveable(key) { mutableStateOf("") }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(labels.getValue(key)) },
                singleLine = key != "home_address",
                modifier = Modifier.fillMaxWidth(),
            )
            value
        }

        state.detailsError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        ActionButton(
            if (state.saving) "Saving..." else "Save",
            onClick = { onSave(values) },
            enabled = !state.saving && values.values.any { it.isNotBlank() },
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("Skip for now") }
    }
}
