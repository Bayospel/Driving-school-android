package com.eu.drivingschool.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eu.drivingschool.MainActivity
import com.eu.drivingschool.data.ClassNote
import com.eu.drivingschool.data.DrivingSchoolRepository
import com.eu.drivingschool.data.SupabaseProvider
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/**
 * Tells the student when the supervisor has marked a class or written a comment. The phone checks
 * in the background about every 15 minutes, and each time the app is opened.
 */
object ClassNotifier {
    private const val CHANNEL = "class_notes"
    private const val WORK = "class-notes"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<ClassNoteWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    suspend fun check(context: Context, repository: DrivingSchoolRepository) {
        val uid = repository.restoredUserId() ?: return
        val notes = repository.classNotes()
        val store = context.getSharedPreferences("class_notes", Context.MODE_PRIVATE)
        val seen = store.getStringSet(uid, null)
        val keys = notes.map { "${it.id}:${it.updated}" }.toSet()
        if (keys == seen) return
        // The first check only remembers what is already there.
        if (seen != null && !post(context, notes.filter { "${it.id}:${it.updated}" !in seen })) return
        store.edit().putStringSet(uid, keys).apply()
    }

    /** False when the phone will not show notifications yet, so they are tried again later. */
    private fun post(context: Context, fresh: List<ClassNote>): Boolean {
        val note = fresh.firstOrNull() ?: return true
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Class attendance", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = note.comment.ifBlank { if (note.present) "You were marked present." else "You were marked absent." }
        manager.notify(
            note.id.toInt(),
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Class of ${note.date}: ${if (note.present) "Present" else "Absent"}")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        return true
    }
}

class ClassNoteWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!SupabaseProvider.isConfigured) return Result.success()
        return try {
            ClassNotifier.check(applicationContext, DrivingSchoolRepository())
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.success() // the next run tries again
        }
    }
}
