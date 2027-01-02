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
data class VideoItem(val id: Long, val title: String, val description: String = "")

@Serializable
data class VideoRequest(@SerialName("p_id") val id: Long)

@Serializable
data class GuestExamRequest(@SerialName("p_seen") val seen: List<Long>)

@Serializable
data class GuestSubmitRequest(
    @SerialName("p_ids") val ids: List<Long>,
    @SerialName("p_answers") val answers: Map<String, Int>,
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

@Serializable
data class DashboardInfo(
    @SerialName("total_classes") val totalClasses: Int? = null,
    @SerialName("theory_best") val theoryBest: Int? = null,
    @SerialName("licence_stage") val licenceStage: Int = 0,
    @SerialName("licence_note") val licenceNote: String = "",
)

@Serializable
data class Branch(val id: Long, val name: String, val detail: String = "")

@Serializable
data class Instructor(
    val id: Long,
    val name: String,
    val about: String = "",
    @SerialName("branch_id") val branchId: Long? = null,
)

@Serializable
data class BookingOptions(
    val branches: List<Branch> = emptyList(),
    val instructors: List<Instructor> = emptyList(),
    val times: List<String> = emptyList(),
)

@Serializable
data class Booking(
    val id: Long,
    val date: String,
    val time: String,
    val status: String,
    val branch: String,
    val instructor: String? = null,
)

@Serializable
data class BookRequest(
    @SerialName("p_branch") val branch: Long,
    @SerialName("p_instructor") val instructor: Long?,
    @SerialName("p_date") val date: String,
    @SerialName("p_time") val time: String,
)

@Serializable
data class BookingId(@SerialName("p_id") val id: Long)

/** A class the branch supervisor marked, with their comment. */
@Serializable
data class ClassNote(
    val id: Long,
    val date: String,
    val present: Boolean,
    val comment: String = "",
    val updated: String = "",
)

/** branch is null for everyone who is not a supervisor. */
@Serializable
data class SupervisorInfo(val branch: String? = null)

@Serializable
data class ClassStudent(
    val id: String,
    val name: String,
    val code: String = "",
    @SerialName("package") val packageLabel: String = "",
    /** null until marked today */
    val present: Boolean? = null,
    val comment: String = "",
)

@Serializable
data class MarkRequest(
    @SerialName("p_student") val student: String,
    @SerialName("p_present") val present: Boolean,
    @SerialName("p_comment") val comment: String,
)
