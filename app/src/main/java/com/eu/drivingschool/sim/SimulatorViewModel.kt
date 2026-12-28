package com.eu.drivingschool.sim

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eu.drivingschool.data.BestRun
import com.eu.drivingschool.data.ScoreStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** No network access anywhere in the simulator. */
class SimulatorViewModel(private val store: ScoreStore) : ViewModel() {
    private val _state = MutableStateFlow(SimState())
    val state: StateFlow<SimState> = _state.asStateFlow()

    val best: StateFlow<BestRun?> =
        store.best.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun tick(controls: Controls, dt: Float): List<SimEvent> {
        val before = _state.value
        val result = SimulatorEngine.step(before, controls, dt)
        _state.value = result.state
        if (!before.finished && result.state.finished) {
            viewModelScope.launch { store.record(result.state.score, result.state.faults) }
        }
        return result.events
    }

    fun selectGear(gear: Gear) {
        _state.value = SimulatorEngine.selectGear(_state.value, gear)
    }

    fun restart() {
        _state.value = SimState()
    }
}
