package com.eu.drivingschool.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.PortalState

@Composable
fun ExamsScreen(
    state: PortalState,
    onAnswer: (Long, Int) -> Unit,
    onSubmit: () -> Unit,
    onRetake: () -> Unit,
) {
    val result = state.result
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Theory test", style = MaterialTheme.typography.headlineSmall) }
        if (result != null) {
            item {
                val percent = if (result.total > 0) result.score * 100 / result.total else 0
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${result.score} / ${result.total}", style = MaterialTheme.typography.displaySmall)
                        Text("You scored $percent%")
                        Button(onClick = onRetake) { Text("Retake test") }
                    }
                }
            }
        } else if (state.questions.isEmpty()) {
            item { Text(if (state.loading) "Loading..." else state.error ?: "No questions published yet") }
        } else {
            item {
                LinearProgressIndicator(
                    progress = { state.answers.size.toFloat() / state.questions.size },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            itemsIndexed(state.questions, key = { _, q -> q.id }) { number, question ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${number + 1}. ${question.prompt}", style = MaterialTheme.typography.titleMedium)
                        question.options.forEachIndexed { index, option ->
                            val selected = state.answers[question.id] == index
                            Row(
                                Modifier.fillMaxWidth()
                                    .selectable(selected, role = Role.RadioButton) { onAnswer(question.id, index) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = selected, onClick = null)
                                Text(option, Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
            }
            item {
                Column {
                    state.examError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Text("${state.answers.size} of ${state.questions.size} answered")
                    Button(
                        onClick = onSubmit,
                        enabled = !state.grading && state.answers.size >= state.questions.size,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (state.grading) "Grading..." else "Submit answers") }
                }
            }
        }
    }
}
