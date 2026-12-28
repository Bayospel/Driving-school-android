package com.eu.drivingschool.data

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
import kotlinx.coroutines.flow.StateFlow

object SupabaseProvider {
    val isConfigured: Boolean =
        BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    val client: SupabaseClient by lazy {
        createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) {
            install(Auth)
            install(Postgrest)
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

    suspend fun attendance(): List<AttendanceRecord> {
        val uid = userId()
        return client.from("class_attendance")
            .select(Columns.list("id", "class_date", "status", "note")) {
                filter { eq("user_id", uid) }
                order("class_date", Order.DESCENDING)
            }
            .decodeList()
    }

    suspend fun books(): List<Book> =
        client.from("driving_books")
            .select {
                filter { eq("published", true) }
                order("title", Order.ASCENDING)
            }
            .decodeList()

    suspend fun bookProgress(): Map<Long, Float> =
        client.from("book_progress")
            .select()
            .decodeList<BookProgress>()
            .associate { it.bookId to it.readProgress }

    suspend fun saveProgress(bookId: Long, progress: Float) {
        client.from("book_progress").upsert(BookProgress(userId(), bookId, progress)) {
            onConflict = "student_id,book_id"
        }
    }

    suspend fun examQuestions(): List<ExamQuestion> =
        client.from("exam_questions")
            .select {
                filter { eq("published", true) }
                order("position", Order.ASCENDING)
            }
            .decodeList()

    suspend fun gradeExam(answers: Map<Long, Int>): GradeResult =
        client.postgrest
            .rpc("grade_exam", GradeRequest(answers.mapKeys { it.key.toString() }))
            .decodeAs()
}
