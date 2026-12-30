package com.eu.drivingschool.ui.screens

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay

/** True while Android has the screen pinned to this app. */
fun isScreenPinned(context: Context): Boolean {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    return manager.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
}

/** Asks the student to pin the screen. Android shows its own confirmation. */
fun pinScreen(activity: Activity?) {
    runCatching { activity?.startLockTask() }
}

fun unpinScreen(activity: Activity?) {
    if (activity != null && isScreenPinned(activity)) runCatching { activity.stopLockTask() }
}

/**
 * Anti-cheat for a running exam: full screen, no screenshots, and onLeave is called if the
 * student minimises the app, unpins the screen, splits the screen or covers the exam.
 */
@Composable
fun ExamGuard(onLeave: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val leave by rememberUpdatedState(onLeave)
    val focused = LocalWindowInfo.current.isWindowFocused

    DisposableEffect(activity) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val flags = WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        window?.addFlags(flags)
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())

        val observer = LifecycleEventObserver { _, event ->
            // A theme or font change also stops the activity, but the student has not left.
            if (event == Lifecycle.Event.ON_STOP && activity?.isChangingConfigurations == false) leave()
        }
        activity?.lifecycle?.addObserver(observer)

        onDispose {
            activity?.lifecycle?.removeObserver(observer)
            window?.clearFlags(flags)
            bars?.show(WindowInsetsCompat.Type.systemBars())
            if (activity?.isChangingConfigurations == false) unpinScreen(activity)
        }
    }

    // Unpinning and split screen are checked twice a second.
    LaunchedEffect(activity) {
        while (true) {
            delay(500)
            if (!isScreenPinned(context) || activity?.isInMultiWindowMode == true) leave()
        }
    }

    // Anything covering the exam for more than three seconds counts as leaving it.
    LaunchedEffect(focused) {
        if (!focused) {
            delay(3000)
            leave()
        }
    }
}
