package com.eu.drivingschool.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.scores by preferencesDataStore(name = "simulator_scores")

data class BestRun(val score: Int, val faults: Int)

/** Stored per student, so people sharing a phone keep separate records. */
class ScoreStore(private val context: Context, studentId: String) {
    private val scoreKey = intPreferencesKey("best_score_$studentId")
    private val faultsKey = intPreferencesKey("best_faults_$studentId")

    val best: Flow<BestRun?> = context.scores.data.map { prefs ->
        prefs[scoreKey]?.let { BestRun(it, prefs[faultsKey] ?: 0) }
    }

    /** Higher score wins; on a tie, fewer faults wins. */
    suspend fun record(score: Int, faults: Int) {
        context.scores.edit { prefs ->
            val oldScore = prefs[scoreKey]
            val oldFaults = prefs[faultsKey] ?: Int.MAX_VALUE
            if (oldScore == null || score > oldScore || (score == oldScore && faults < oldFaults)) {
                prefs[scoreKey] = score
                prefs[faultsKey] = faults
            }
        }
    }
}
