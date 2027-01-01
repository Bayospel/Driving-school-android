package com.eu.drivingschool.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eu.drivingschool.data.AttendanceRecord
import com.eu.drivingschool.data.DashboardInfo
import com.eu.drivingschool.data.DrivingSchoolRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PortalState(
    val loading: Boolean = false,
    val error: String? = null,
    val attendance: List<AttendanceRecord> = emptyList(),
    val dashboard: DashboardInfo = DashboardInfo(),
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
                val info = repo.dashboard()
                _state.update { it.copy(dashboard = info) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The dashboard still works without it.
            }
        }
        jobs += viewModelScope.launch {
            try {
                val attendance = repo.attendance()
                _state.update { it.copy(loading = false, attendance = attendance) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = "Could not load your records") }
            }
        }
    }
}
