package com.eu.drivingschool.game

import android.content.Context
import org.godotengine.godot.GodotActivity
import org.json.JSONObject
import java.io.File

/**
 * The 3D simulator. The Godot project is in /game and its exported files in assets/.
 * It runs in its own process (see the manifest), so quitting it never closes the app.
 */
class GameActivity : GodotActivity()

data class GameProgress(val coins: Int = 0, val stars: Map<Int, Int> = emptyMap()) {
    val passed: Int get() = stars.count { it.value > 0 }

    companion object {
        /** Same order as game/scripts/missions.gd. */
        val MISSIONS = listOf(
            "First drive", "Stop signs", "Town drive", "Cone weave",
            "Parallel parking", "Roundabout", "First passenger", "Market day",
            "School run", "Expressway overtake", "Parcel over the bridge", "Bad road",
            "Village and mud", "Hill climb", "Rainy day", "Rush hour",
            "Night taxi", "Emergency run", "Truck in the rain", "Full licence test",
        )

        /** The game saves to the app's private files folder. */
        fun read(context: Context): GameProgress = runCatching {
            val data = JSONObject(File(context.filesDir, "save.json").readText())
            val stars = data.optJSONObject("stars") ?: JSONObject()
            GameProgress(
                coins = data.optInt("coins"),
                stars = stars.keys().asSequence().associate { it.toInt() to stars.getInt(it) },
            )
        }.getOrDefault(GameProgress())
    }
}
