package com.eu.drivingschool.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** Two separate modes: the 3D driving test, and an arcade game that does not count towards it. */
@Composable
fun DrivingSimulatorScreen(
    studentId: String,
    chase: Boolean,
    onChase: (Boolean) -> Unit,
    onOpenTab: (String) -> Unit,
) {
    if (chase) {
        Column(Modifier.fillMaxSize()) {
            FilterChip(
                selected = false,
                onClick = { onChase(false) },
                label = { Text("Back to driving test") },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
            Box(Modifier.weight(1f)) { ChaseScreen() }
        }
    } else {
        DrivingTest3d(studentId, onOpenChase = { onChase(true) }, onOpenTab = onOpenTab)
    }
}

/** What the 3D page can ask the app to do. Calls arrive on a background thread. */
class DriveBridge(
    private val studentId: String,
    private val onOpenChase: () -> Unit,
    private val onOpenTab: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun studentId(): String = studentId

    @JavascriptInterface
    fun openChase() {
        main.post(onOpenChase)
    }

    @JavascriptInterface
    fun openTab(route: String) {
        main.post { onOpenTab(route) }
    }
}

/** Shows the bundled 3D scene (built from web3d/) in landscape. It works without internet. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DrivingTest3d(studentId: String, onOpenChase: () -> Unit, onOpenTab: (String) -> Unit) {
    val activity = LocalContext.current as? Activity
    val openChase by rememberUpdatedState(onOpenChase)
    val openTab by rememberUpdatedState(onOpenTab)
    var web by remember { mutableStateOf<WebView?>(null) }
    // A new number builds a new WebView if Android shuts the old renderer down.
    var generation by remember { mutableStateOf(0) }

    DisposableEffect(activity) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        web?.evaluateJavascript("window.dispatchEvent(new Event('eu-pause'))", null)
        web?.onPause()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { web?.onResume() }

    Box(
        Modifier.fillMaxSize()
            .background(Color(0xFF15171B))
            .windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        androidx.compose.runtime.key(generation) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        // Without this the page can be laid out with zero height and stay blank.
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true // level progress
                        settings.allowFileAccess = false // the app's own assets still load
                        settings.mediaPlaybackRequiresUserGesture = false
                        setBackgroundColor(android.graphics.Color.rgb(21, 23, 27))
                        webViewClient = object : WebViewClient() {
                            // Only the bundled page may run here, because it can call the bridge.
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                web = null
                                generation++
                                return true
                            }
                        }
                        addJavascriptInterface(
                            DriveBridge(studentId, { openChase() }, { openTab(it) }),
                            "EUBridge",
                        )
                        loadUrl("file:///android_asset/drive3d/index.html")
                        web = this
                    }
                },
                onRelease = { it.destroy() },
            )
        }
    }
}
