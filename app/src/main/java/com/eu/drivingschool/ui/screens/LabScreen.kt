package com.eu.drivingschool.ui.screens

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.eu.drivingschool.R
import com.eu.drivingschool.game.GameActivity
import com.eu.drivingschool.game.GameProgress

@Composable
fun LabScreen() {
    val context = LocalContext.current
    var game by remember { mutableStateOf(GameProgress.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { game = GameProgress.read(context) }
    val names = GameProgress.MISSIONS
    val next = names.indices.firstOrNull { (game.stars[it] ?: 0) == 0 }

    Column(Modifier.fillMaxSize()) {
        TopBar("3D Driving Lab")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        if (next == null) "All missions passed" else "Mission ${next + 1}: ${names[next]}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text("${game.passed} of ${names.size} passed • ${game.coins} coins", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Image(
                painterResource(R.drawable.lab_scene), contentDescription = "The practice town",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).clip(MaterialTheme.shapes.large),
            )
            Button(
                onClick = { context.startActivity(Intent(context, GameActivity::class.java)) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
            ) { Text("Start 3D simulation") }
            names.forEachIndexed { index, name ->
                val stars = game.stars[index] ?: 0
                Panel(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}. $name", Modifier.weight(1f))
                        Text(
                            when {
                                stars > 0 -> "★".repeat(stars) + "☆".repeat(3 - stars)
                                index == next -> "Next"
                                else -> "Locked"
                            },
                            color = if (stars > 0 || index == next) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
