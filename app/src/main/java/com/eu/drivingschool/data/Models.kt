package com.eu.drivingschool.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What app_student() returns. Only fields the screens show. */
@Serializable
data class Student(
    val eligible: Boolean,
    val unlocked: Boolean = false,
    val id: String = "",
    @SerialName("full_name") val fullName: String = "",
    @SerialName("student_code") val studentCode: String = "",
    @SerialName("package") val packageLabel: String = "",
    @SerialName("class_schedule") val classSchedule: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val transmission: String? = null,
    val branch: String? = null,
    @SerialName("amount_paid") val amountPaid: Double? = null,
    @SerialName("balance_due") val balanceDue: Double? = null,
    /** Registration details still blank, by column name. */
    val missing: List<String> = emptyList(),
)

@Serializable
data class AttendanceRecord(
    val id: String,
    @SerialName("class_date") val dateIso: String,
    /** pending, confirmed or rejected */
    val status: String,
    val note: String? = null,
)

@Serializable
data class CodeRequest(@SerialName("p_code") val code: String)

@Serializable
data class DetailsRequest(@SerialName("p_details") val details: Map<String, String>)

@Serializable
data class Book(
    val id: Long,
    val title: String,
    val category: String = "",
    val description: String = "",
    val chapters: List<String> = emptyList(),
)

@Serializable
data class BookProgress(
    @SerialName("student_id") val studentId: String,
    @SerialName("book_id") val bookId: Long,
    @SerialName("read_progress") val readProgress: Float,
)

/** Deliberately has no answer field: the key never leaves the server. */
@Serializable
data class ExamQuestion(
    val id: Long,
    val prompt: String,
    val options: List<String>,
)

/** A new set of questions from start_exam(). */
@Serializable
data class ExamSession(
    @SerialName("session_id") val sessionId: Long,
    val seconds: Int,
    val questions: List<ExamQuestion>,
)

@Serializable
data class SubmitExamRequest(
    @SerialName("p_session") val sessionId: Long,
    @SerialName("p_answers") val answers: Map<String, Int>,
    @SerialName("p_reason") val reason: String,
)

@Serializable
data class ExamResult(val score: Int, val total: Int, val reason: String? = null)
