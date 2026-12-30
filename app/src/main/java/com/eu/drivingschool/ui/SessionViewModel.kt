package com.eu.drivingschool.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eu.drivingschool.data.DrivingSchoolRepository
import com.eu.drivingschool.data.Student
import com.eu.drivingschool.data.SupabaseProvider
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

sealed interface GateState {
    data object Loading : GateState
    data object Misconfigured : GateState
    data class SignedOut(val message: String? = null, val busy: Boolean = false) : GateState
    data class Unreachable(val message: String) : GateState
    data class NeedsCode(val message: String? = null, val busy: Boolean = false) : GateState
    /** Signed in, but this account has no course access. */
    data class Free(val message: String? = null, val busy: Boolean = false) : GateState
    data class Active(
        val student: Student,
        val showDetails: Boolean = false,
        val saving: Boolean = false,
        val detailsError: String? = null,
    ) : GateState
}

private const val NO_ACCESS = "This account has no course access. Sign in with the email you gave the school, or ask the school office."
private const val OFFLINE = "Could not check your enrolment. Check your internet connection."

class SessionViewModel : ViewModel() {
    val repository: DrivingSchoolRepository? =
        if (SupabaseProvider.isConfigured) DrivingSchoolRepository() else null

    private val _state = MutableStateFlow<GateState>(
        if (repository == null) GateState.Misconfigured else GateState.Loading
    )
    val state: StateFlow<GateState> = _state.asStateFlow()
    private var signOutMessage: String? = null
    private var detailsSkipped = false

    init {
        repository?.let { repo ->
            viewModelScope.launch {
                repo.sessionStatus.collectLatest { status ->
                    when (status) {
                        SessionStatus.Initializing -> Unit
                        is SessionStatus.Authenticated -> verify()
                        is SessionStatus.NotAuthenticated -> {
                            detailsSkipped = false
                            _state.value = GateState.SignedOut(signOutMessage)
                            signOutMessage = null
                        }
                        is SessionStatus.RefreshFailure ->
                            if (_state.value !is GateState.Active) {
                                _state.value = GateState.Unreachable(OFFLINE)
                            }
                    }
                }
            }
        }
    }

    fun signIn(email: String, password: String) {
        val repo = repository ?: return
        if (email.isBlank() || password.isEmpty()) {
            _state.value = GateState.SignedOut("Enter your email and password")
            return
        }
        _state.value = GateState.SignedOut(busy = true)
        viewModelScope.launch {
            try {
                repo.signIn(email.trim(), password)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RestException) {
                _state.value = GateState.SignedOut("Wrong email or password")
            } catch (e: Exception) {
                _state.value = GateState.SignedOut("No connection. Try again.")
            }
        }
    }

    /** Re-run on every app resume so a deactivated student loses access. */
    fun recheck() {
        val status = repository?.sessionStatus?.value
        if (status is SessionStatus.Authenticated) viewModelScope.launch { verify() }
    }

    private suspend fun verify() {
        val repo = repository ?: return
        // Keep the current screen on resume, so a half-typed code or form survives.
        val keep = _state.value
        if (keep !is GateState.Active && keep !is GateState.NeedsCode && keep !is GateState.Free) {
            _state.value = GateState.Loading
        }
        try {
            val student = repo.student()
            val current = _state.value
            when {
                !student.eligible -> _state.value = GateState.Free((current as? GateState.Free)?.message)
                !student.unlocked ->
                    if (current !is GateState.NeedsCode) _state.value = GateState.NeedsCode()
                current is GateState.Active -> _state.value = current.copy(student = student)
                else -> _state.value = GateState.Active(
                    student,
                    showDetails = !detailsSkipped && student.missing.isNotEmpty(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val shown = _state.value
            if (shown is GateState.NeedsCode && shown.busy) {
                _state.value = GateState.NeedsCode("No connection. Try again.")
            }
            // Someone already verified keeps the app (and the offline simulator).
            val now = _state.value
            if (now !is GateState.Active && now !is GateState.NeedsCode && now !is GateState.Free) {
                _state.value = GateState.Unreachable(OFFLINE)
            }
        }
    }

    fun signUp(email: String, password: String) {
        val repo = repository ?: return
        if (email.isBlank() || password.length < 8) {
            _state.value = GateState.SignedOut("Enter your email and a password of at least 8 characters")
            return
        }
        _state.value = GateState.SignedOut(busy = true)
        viewModelScope.launch {
            try {
                if (!repo.signUp(email.trim(), password)) {
                    _state.value = GateState.SignedOut("Check your email to confirm your account, then sign in.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = GateState.SignedOut("Could not create the account. You may already have one.")
            }
        }
    }

    fun requestDeletion(done: (Boolean) -> Unit) {
        val repo = repository ?: return
        viewModelScope.launch {
            try {
                repo.requestDeletion()
                done(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                done(false)
            }
        }
    }

    fun submitCode(code: String) {
        val repo = repository ?: return
        if (code.isBlank()) return
        _state.value = GateState.NeedsCode(busy = true)
        viewModelScope.launch {
            try {
                when (repo.redeemCode(code.trim())) {
                    "ok" -> verify()
                    "locked" -> _state.value =
                        GateState.NeedsCode("Too many wrong tries. Wait 15 minutes.")
                    "not_paid" -> _state.value = GateState.Free(NO_ACCESS)
                    "no_code" -> _state.value =
                        GateState.NeedsCode("No code on this account. Contact the school office.")
                    else -> _state.value = GateState.NeedsCode("That code is not correct for this account.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = GateState.NeedsCode("No connection. Try again.")
            }
        }
    }

    fun openDetails() = updateActive { it.copy(showDetails = true, detailsError = null) }

    fun skipDetails() {
        detailsSkipped = true
        updateActive { it.copy(showDetails = false, detailsError = null) }
    }

    fun saveDetails(details: Map<String, String>) {
        val repo = repository ?: return
        updateActive { it.copy(saving = true, detailsError = null) }
        viewModelScope.launch {
            try {
                repo.completeDetails(details.filterValues { it.isNotBlank() })
                detailsSkipped = true
                val student = repo.student()
                updateActive { it.copy(student = student, showDetails = false, saving = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateActive {
                    it.copy(saving = false, detailsError = "Not saved. Check your entries and connection.")
                }
            }
        }
    }

    private fun updateActive(change: (GateState.Active) -> GateState.Active) {
        val current = _state.value
        if (current is GateState.Active) _state.value = change(current)
    }

    fun signOut(message: String? = null) {
        val repo = repository ?: return
        signOutMessage = message
        _state.value = GateState.Loading
        viewModelScope.launch {
            try {
                repo.signOut()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The local session is cleared regardless.
            }
            _state.value = GateState.SignedOut(message)
        }
    }
}
