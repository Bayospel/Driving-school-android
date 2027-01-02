package com.eu.drivingschool.data

import kotlin.coroutines.cancellation.CancellationException
import com.eu.drivingschool.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.StateFlow

object SupabaseProvider {
    val isConfigured: Boolean =
        BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    val client: SupabaseClient by lazy {
        createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) {
            install(Auth)
            install(Postgrest)
            install(Storage)
        }
    }
}

/** The only class that talks to Supabase. Row Level Security is the real gate. */
class DrivingSchoolRepository(private val client: SupabaseClient = SupabaseProvider.client) {

    val sessionStatus: StateFlow<SessionStatus> get() = client.auth.sessionStatus

    suspend fun signIn(email: String, password: String) {
        client.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    /** Always clears the local session, even when the server cannot be reached. */
    suspend fun signOut() {
        try {
            client.auth.signOut()
        } finally {
            client.auth.clearSession()
        }
    }

    private fun userId(): String =
        checkNotNull(client.auth.currentUserOrNull()?.id) { "Not signed in" }

    /** eligible = false means no payment on this account, or access revoked. */
    suspend fun student(): Student =
        client.postgrest.rpc("app_student").decodeAs()

    /** Returns ok, wrong, locked, no_code or not_paid. */
    suspend fun redeemCode(code: String): String =
        client.postgrest.rpc("redeem_app_code", CodeRequest(code)).decodeAs()

    suspend fun completeDetails(details: Map<String, String>) {
        client.postgrest.rpc("complete_details", DetailsRequest(details))
    }

    suspend fun dashboard(): DashboardInfo = client.postgrest.rpc("app_dashboard").decodeAs()

    suspend fun bookingOptions(): BookingOptions = client.postgrest.rpc("booking_options").decodeAs()

    suspend fun bookings(): List<Booking> = client.postgrest.rpc("my_bookings").decodeAs()

    /** ok, already, taken, bad_date, unavailable or not_student. */
    suspend fun bookLesson(request: BookRequest): String =
        client.postgrest.rpc("book_lesson", request).decodeAs()

    suspend fun cancelBooking(id: Long) {
        client.postgrest.rpc("cancel_booking", BookingId(id))
    }

    /** The portal's own records, with the supervisor's record taking the place of the same day. */
    suspend fun attendance(): List<AttendanceRecord> {
        val uid = userId()
        val portal: List<AttendanceRecord> = client.from("class_attendance")
            .select(Columns.list("id", "class_date", "status", "note")) {
                filter { eq("user_id", uid) }
                order("class_date", Order.DESCENDING)
            }
            .decodeList()
        val notes = try {
            classNotes()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList() // attendance_v10.sql has not been run yet
        }
        val marked = notes.map { it.date }.toSet()
        val fromSupervisor = notes.map {
            AttendanceRecord("note-${it.id}", it.date, if (it.present) "confirmed" else "absent", it.comment)
        }
        return (fromSupervisor + portal.filter { it.dateIso.take(10) !in marked }).sortedByDescending { it.dateIso }
    }

    suspend fun classNotes(): List<ClassNote> = client.postgrest.rpc("my_class_notes").decodeAs()

    suspend fun supervisorBranch(): String? =
        client.postgrest.rpc("supervisor_me").decodeAs<SupervisorInfo>().branch

    suspend fun supervisorStudents(): List<ClassStudent> = client.postgrest.rpc("supervisor_students").decodeAs()

    /** ok, not_supervisor, not_in_branch or bad_input. */
    suspend fun supervisorMark(request: MarkRequest): String =
        client.postgrest.rpc("supervisor_mark", request).decodeAs()

    /** The signed-in account, after any saved session has loaded. Used by the background check. */
    suspend fun restoredUserId(): String? {
        client.auth.awaitInitialization()
        return client.auth.currentUserOrNull()?.id
    }

    /** Returns false when Supabase wants the email address confirmed first. */
    suspend fun signUp(email: String, password: String): Boolean {
        client.auth.signUpWith(Email) {
            this.email = email
            this.password = password
        }
        return client.auth.currentSessionOrNull() != null
    }

    suspend fun requestDeletion() {
        client.postgrest.rpc("request_account_deletion")
    }

    /** Titles are public. */
    suspend fun videos(): List<VideoItem> =
        client.from("app_videos")
            .select(Columns.list("id", "title", "description")) {
                filter { eq("published", true) }
                order("position", Order.ASCENDING)
            }
            .decodeList()

    /** A link that works for two hours. The server refuses it to anyone without access. */
    suspend fun videoUrl(id: Long): String {
        val path = client.postgrest.rpc("video_path", VideoRequest(id)).decodeAs<String>()
        return client.storage.from("course-videos").createSignedUrl(path, 2.hours)
    }

    suspend fun startGuestExam(seen: List<Long>): ExamSession =
        client.postgrest.rpc("start_guest_exam", GuestExamRequest(seen)).decodeAs()

    suspend fun submitGuestExam(ids: List<Long>, answers: Map<Long, Int>): ExamResult =
        client.postgrest
            .rpc("submit_guest_exam", GuestSubmitRequest(ids, answers.mapKeys { it.key.toString() }))
            .decodeAs()

    /** A random set chosen by the server. The answers stay there. */
    suspend fun startExam(): ExamSession =
        client.postgrest.rpc("start_exam").decodeAs()

    suspend fun submitExam(sessionId: Long, answers: Map<Long, Int>, reason: String): ExamResult =
        client.postgrest
            .rpc("submit_exam", SubmitExamRequest(sessionId, answers.mapKeys { it.key.toString() }, reason))
            .decodeAs()
}
