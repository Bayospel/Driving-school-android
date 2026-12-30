package com.eu.drivingschool.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eu.drivingschool.data.AttendanceRecord
import com.eu.drivingschool.data.Book
import com.eu.drivingschool.data.DrivingSchoolRepository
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
                    val a = attendance.await()
                    val b = books.await()
                    val p = progress.await()
                    _state.update {
                        it.copy(loading = false, attendance = a, books = b, progress = p)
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
}
