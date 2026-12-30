package com.eu.drivingschool.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.eu.drivingschool.data.DrivingSchoolRepository
import com.eu.drivingschool.data.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Everyone sees the list. Only students with access can play, and the server enforces that. */
@Composable
fun VideosScreen(repository: DrivingSchoolRepository, hasAccess: Boolean, onUnlock: () -> Unit) {
    var videos by remember { mutableStateOf<List<VideoItem>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Pair<VideoItem, String>?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(attempt, hasAccess) {
        if (!hasAccess) playing = null
        try {
            videos = repository.videos()
            message = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = "Could not load the videos. Check your internet connection."
        }
    }
    BackHandler(enabled = playing != null) { playing = null }

    Column(Modifier.fillMaxSize()) {
        Text("Course videos", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
        playing?.let { (video, url) ->
            androidx.compose.runtime.key(url) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    factory = { context ->
                        VideoView(context).apply {
                            setMediaController(MediaController(context).also { it.setAnchorView(this) })
                            setVideoURI(Uri.parse(url))
                            setOnPreparedListener { start() }
                            setOnErrorListener { _, _, _ ->
                                message = "This video could not be played."
                                true
                            }
                        }
                    },
                    onRelease = { it.stopPlayback() },
                )
            }
            Text(video.title, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        }
        message?.let {
            Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { attempt++ }, Modifier.padding(16.dp)) { Text("Try again") }
        }
        if (!hasAccess) {
            OutlinedButton(onClick = onUnlock, Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                Text("Enrolled student? Sign in or enter your code")
            }
        }
        if (videos?.isEmpty() == true) Text("Videos are coming soon.", Modifier.padding(16.dp))
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(videos.orEmpty(), key = { it.id }) { video ->
                Card(
                    Modifier.fillMaxWidth().clickable {
                        if (!hasAccess) {
                            onUnlock()
                        } else {
                            scope.launch {
                                try {
                                    playing = video to repository.videoUrl(video.id)
                                    message = null
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    message = "Could not open this video."
                                }
                            }
                        }
                    },
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(video.title, style = MaterialTheme.typography.titleMedium)
                        if (video.description.isNotBlank()) Text(video.description)
                        Text(
                            if (hasAccess) "Play" else "Locked",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
