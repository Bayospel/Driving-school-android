package com.eu.drivingschool.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eu.drivingschool.data.AttendanceRecord
import com.eu.drivingschool.data.Book
import com.eu.drivingschool.data.DrivingSchoolRepository
import com.eu.drivingschool.data.ExamQuestion
import com.eu.drivingschool.data.GradeResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PortalState(
    val loading: Boolean = false,
    val error: String? = null,
    val attendance: List<AttendanceRecord> = emptyList(),
    val books: List<Book> = emptyList(),
    val progress: Map<Long, Float> = emptyMap(),
    val questions: List<ExamQuestion> = emptyList(),
    val answers: Map<Long, Int> = emptyMap(),
    val result: GradeResult? = null,
    val grading: Boolean = false,
    val examError: String? = null,
) {
    val confirmedLessons: Int get() = attendance.count { it.status == "confirmed" }

    /** Confirmed out of decided classes; pending ones do not count yet. */
    val attendancePercent: Int?
        get() {
            val decided = attendance.count { it.status != "pending" }
            return if (decided == 0) null else confirmedLessons * 100 / decided
        }
}

class PortalViewModel : ViewModel() {
    private val _state = MutableStateFlow(PortalState())
    val state: StateFlow<PortalState> = _state.asStateFlow()

    private var owner: String? = null
    private var repository: DrivingSchoolRepository? = null
    private val jobs = mutableListOf<Job>()

    fun bind(studentId: String, repo: DrivingSchoolRepository) {
        if (owner == studentId) return
        clear()
        owner = studentId
        repository = repo
        refresh()
    }

    /** Called on sign-out so the next student never sees this one's data. */
    fun clear() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        owner = null
        repository = null
        _state.value = PortalState()
    }

    fun refresh() {
        val repo = repository ?: return
        _state.update { it.copy(loading = true, error = null) }
        jobs += viewModelScope.launch {
            try {
                coroutineScope {
                    val attendance = async { repo.attendance() }
                    val books = async { repo.books() }
                    val progress = async { repo.bookProgress() }
                    val questions = async { repo.examQuestions() }
                    val a = attendance.await()
                    val b = books.await()
                    val p = progress.await()
                    val q = questions.await()
                    _state.update {
                        it.copy(loading = false, attendance = a, books = b, progress = p, questions = q)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = "Could not load your records") }
            }
        }
    }

    fun markRead(book: Book, chaptersRead: Int) {
        val repo = repository ?: return
        if (book.chapters.isEmpty()) return
        val value = chaptersRead.toFloat() / book.chapters.size
        val previous = _state.value.progress[book.id] ?: 0f
        _state.update { it.copy(progress = it.progress + (book.id to value)) }
        jobs += viewModelScope.launch {
            try {
                repo.saveProgress(book.id, value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(progress = it.progress + (book.id to previous), error = "Progress not saved")
                }
            }
        }
    }

    fun answer(questionId: Long, option: Int) =
        _state.update { it.copy(answers = it.answers + (questionId to option), examError = null) }

    fun retake() = _state.update { it.copy(answers = emptyMap(), result = null, examError = null) }

    fun submitExam() {
        val repo = repository ?: return
        val snapshot = _state.value
        if (snapshot.grading || snapshot.answers.size < snapshot.questions.size) return
        _state.update { it.copy(grading = true, examError = null) }
        jobs += viewModelScope.launch {
            try {
                val result = repo.gradeExam(snapshot.answers)
                _state.update { it.copy(grading = false, result = result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val text = e.message.orEmpty()
                val message = when {
                    "too_many_attempts" in text -> "You have used 5 attempts this hour. Try again later."
                    "answer_every_question" in text -> "The exam has changed. Refresh and try again."
                    else -> "Could not grade your exam. Check your connection."
                }
                _state.update { it.copy(grading = false, examError = message) }
            }
        }
    }
}
