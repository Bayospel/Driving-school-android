package com.eu.drivingschool.ui

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eu.drivingschool.data.DrivingSchoolRepository
import com.eu.drivingschool.data.ExamQuestion
import com.eu.drivingschool.data.ExamResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** READY is the start page, UNSENT means the answers are saved on the phone but not yet marked. */
enum class ExamPhase { READY, STARTING, RUNNING, SENDING, UNSENT, DONE }

data class ExamState(
    val phase: ExamPhase = ExamPhase.READY,
    val questions: List<ExamQuestion> = emptyList(),
    /** For each question, the order its options are shown in (original positions). */
    val optionOrder: Map<Long, List<Int>> = emptyMap(),
    val answers: Map<Long, Int> = emptyMap(),
    /** On the SystemClock.elapsedRealtime() clock, which the user cannot change. */
    val deadline: Long = 0,
    val result: ExamResult? = null,
    val message: String? = null,
)

class ExamViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(ExamState())
    val state: StateFlow<ExamState> = _state.asStateFlow()

    private val store = application.getSharedPreferences("exam", Context.MODE_PRIVATE)
    private var owner: String? = null
    private var repository: DrivingSchoolRepository? = null
    private var job: Job? = null
    private var sessionId = 0L
    private var reason = "closed"
    private var member = false
    private var ids = emptyList<Long>()

    private val key get() = "pending_$owner"

    /** ownerId is the student's id, or "guest" for someone practising without access. */
    fun bind(ownerId: String, isMember: Boolean, repo: DrivingSchoolRepository) {
        if (owner == ownerId) return
        clear()
        owner = ownerId
        member = isMember
        repository = repo
        // An exam cut off by closing the app is handed in with the answers it had.
        if (loadPending()) send()
    }

    fun clear() {
        job?.cancel()
        owner = null
        repository = null
        _state.value = ExamState()
    }

    fun start() {
        val repo = repository ?: return
        if (_state.value.phase != ExamPhase.READY && _state.value.phase != ExamPhase.DONE) return
        _state.value = ExamState(phase = ExamPhase.STARTING)
        job = viewModelScope.launch {
            try {
                val seen = store.getString("seen", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }
                val session = if (member) repo.startExam() else repo.startGuestExam(seen)
                ids = session.questions.map { it.id }
                store.edit().putString("seen", (seen + ids).takeLast(1000).joinToString(",")).apply()
                sessionId = session.sessionId
                reason = "closed"
                _state.value = ExamState(
                    phase = ExamPhase.RUNNING,
                    questions = session.questions,
                    optionOrder = session.questions.associate { it.id to it.options.indices.shuffled() },
                    deadline = SystemClock.elapsedRealtime() + session.seconds * 1000L,
                )
                savePending()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val text = e.message.orEmpty()
                _state.value = ExamState(
                    message = when {
                        "too_many_attempts" in text -> "You have started 5 exams this hour. Try again later."
                        "no_published_questions" in text -> "No questions are published yet."
                        else -> "Could not start the exam. Check your internet connection."
                    },
                )
            }
        }
    }

    fun answer(questionId: Long, option: Int) {
        if (_state.value.phase != ExamPhase.RUNNING) return
        _state.update { it.copy(answers = it.answers + (questionId to option)) }
        savePending()
    }

    /** why is manual, time or left. Only the first call does anything. */
    fun submit(why: String) {
        if (_state.value.phase != ExamPhase.RUNNING) return
        reason = why
        savePending()
        send()
    }

    fun send() {
        val repo = repository ?: return
        val answers = _state.value.answers
        _state.update { it.copy(phase = ExamPhase.SENDING, message = null) }
        job = viewModelScope.launch {
            try {
                val result = if (member) repo.submitExam(sessionId, answers, reason) else repo.submitGuestExam(ids, answers)
                store.edit().remove(key).apply()
                _state.value = ExamState(phase = ExamPhase.DONE, result = result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if ("exam_not_found" in e.message.orEmpty()) {
                    store.edit().remove(key).apply()
                    _state.value = ExamState()
                } else {
                    _state.update {
                        it.copy(
                            phase = ExamPhase.UNSENT,
                            message = "Your answers are saved on this phone. Connect to the internet and send them.",
                        )
                    }
                }
            }
        }
    }

    /** Kept after every answer, as "session|reason|question:option,question:option". */
    private fun savePending() {
        val answers = _state.value.answers.entries.joinToString(",") { "${it.key}:${it.value}" }
        store.edit().putString(key, "$sessionId|$reason|$answers|${ids.joinToString(",")}").apply()
    }

    private fun loadPending(): Boolean {
        val parts = store.getString(key, null)?.split("|") ?: return false
        sessionId = parts.getOrNull(0)?.toLongOrNull() ?: return false
        reason = parts.getOrNull(1) ?: "closed"
        val answers = parts.getOrNull(2).orEmpty().split(",").mapNotNull { pair ->
            val (question, option) = pair.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
            (question.toLongOrNull() ?: return@mapNotNull null) to (option.toIntOrNull() ?: return@mapNotNull null)
        }.toMap()
        ids = parts.getOrNull(3).orEmpty().split(",").mapNotNull { it.toLongOrNull() }
        _state.value = ExamState(phase = ExamPhase.UNSENT, answers = answers)
        return true
    }
}
