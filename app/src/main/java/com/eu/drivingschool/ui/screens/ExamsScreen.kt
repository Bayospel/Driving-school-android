package com.eu.drivingschool.ui.screens

import android.app.Activity
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eu.drivingschool.ui.ExamPhase
import com.eu.drivingschool.ui.ExamState
import com.eu.drivingschool.ui.ExamViewModel
import kotlinx.coroutines.delay

private const val PASS_PERCENT = 70

@Composable
/** member = enrolled student: the recorded exam with anti-cheat. Everyone else practises. */
fun ExamsScreen(state: ExamState, exam: ExamViewModel, member: Boolean) {
    when (state.phase) {
        ExamPhase.RUNNING -> RunningExam(state, exam, member)
        ExamPhase.SENDING, ExamPhase.STARTING -> Page {
            Text(if (state.phase == ExamPhase.STARTING) "Preparing your questions..." else "Handing in your exam...")
        }
        ExamPhase.UNSENT -> Page {
            state.message?.let { Text(it) }
            Button(onClick = exam::send) { Text("Send my answers") }
        }
        ExamPhase.READY, ExamPhase.DONE -> StartPage(state, member, exam::start)
    }
}

@Composable
private fun Page(content: @Composable () -> Unit) = LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    item { Text("Theory test", style = MaterialTheme.typography.headlineSmall) }
    item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() } }
}

/** Rules and last result. The screen is pinned before any question is shown. */
@Composable
private fun StartPage(state: ExamState, member: Boolean, onBegin: () -> Unit) {
    val context = LocalContext.current
    var pinned by remember { mutableStateOf(isScreenPinned(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            pinned = isScreenPinned(context)
            delay(300)
        }
    }
    Page {
        state.result?.let { result ->
            val percent = if (result.total > 0) result.score * 100 / result.total else 0
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${result.score} / ${result.total}", style = MaterialTheme.typography.displaySmall)
                    Text(if (percent >= PASS_PERCENT) "Passed with $percent%" else "Not passed: $percent%. You need $PASS_PERCENT%.")
                    when (result.reason) {
                        "left", "closed" -> Text("It was handed in for you because you left the exam.")
                        "time" -> Text("Time ran out.")
                    }
                }
            }
        }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (member) "Before you start" else "Practice test", style = MaterialTheme.typography.titleMedium)
                Text("• 50 questions in 45 minutes, a new set each time")
                if (member) {
                    Text("• The screen is locked to the exam until you submit")
                    Text("• If you minimise, unpin, split the screen or switch off the screen, the exam is submitted at once")
                    Text("• Turn on Do Not Disturb and charge your phone first")
                } else {
                    Text("• Free to use. No account needed")
                }
            }
        }
        if (!member) {
            Button(onClick = onBegin, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.result == null) "Start practice" else "Try a new set")
            }
        } else if (!pinned) {
            Text("Step 1: lock the screen, then accept Android's message.")
            Button(onClick = { pinScreen(context as? Activity) }, modifier = Modifier.fillMaxWidth()) {
                Text("Lock screen for exam")
            }
        } else {
            Text("Step 2: the screen is locked. Start when you are ready.")
            Button(onClick = onBegin, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.result == null) "Start exam" else "Start a new set")
            }
            OutlinedButton(onClick = { unpinScreen(context as? Activity) }, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel and unlock")
            }
        }
    }
}

@Composable
private fun RunningExam(state: ExamState, exam: ExamViewModel, member: Boolean) {
    var confirm by remember { mutableStateOf(false) }
    var remaining by remember { mutableStateOf(state.deadline - SystemClock.elapsedRealtime()) }
    if (member) ExamGuard { exam.submit("left") }
    BackHandler { confirm = true }
    LaunchedEffect(state.deadline) {
        while (true) {
            remaining = state.deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) {
                exam.submit("time")
                break
            }
            delay(500)
        }
    }
    val total = state.questions.size
    val answered = state.answers.size
    val seconds = (remaining.coerceAtLeast(0) / 1000).toInt()

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$answered of $total", style = MaterialTheme.typography.titleMedium)
            Text(
                "%d:%02d".format(seconds / 60, seconds % 60),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (seconds < 300) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
            )
            Button(onClick = { confirm = true }) { Text("Submit") }
        }
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else answered.toFloat() / total },
            modifier = Modifier.fillMaxWidth(),
        )
        // Drawn in the page, not as a dialog: a dialog would take focus from the exam window.
        if (confirm) {
            Card(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Submit now? ${total - answered} question(s) are not answered.")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { exam.submit("manual") }) { Text("Yes, submit") }
                        OutlinedButton(onClick = { confirm = false }) { Text("Keep working") }
                    }
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(state.questions, key = { _, q -> q.id }) { number, question ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${number + 1}. ${question.prompt}", style = MaterialTheme.typography.titleMedium)
                        val order = state.optionOrder[question.id] ?: question.options.indices.toList()
                        order.forEach { index ->
                            val selected = state.answers[question.id] == index
                            Row(
                                Modifier.fillMaxWidth()
                                    .selectable(selected, role = Role.RadioButton) { exam.answer(question.id, index) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = selected, onClick = null)
                                Text(question.options[index], Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
