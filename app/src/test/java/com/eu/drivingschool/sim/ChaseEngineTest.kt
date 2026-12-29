package com.eu.drivingschool.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DT = 1f / 60f

private fun drive(start: ChaseState, controls: Controls, seconds: Float): ChaseState {
    var state = start
    repeat((seconds / DT).toInt()) { state = ChaseEngine.step(state, controls, DT) }
    return state
}

class ChaseEngineTest {
    @Test
    fun standingStillGetsYouCaught() {
        assertTrue(drive(ChaseState(), Controls(), 10f).caught)
    }

    @Test
    fun fullThrottleEscapes() {
        val end = drive(ChaseState(), Controls(gas = true), 90f)
        assertTrue(end.escaped)
    }

    @Test
    fun roadblockBreaksOnce() {
        val end = drive(ChaseState(s = 250f, speed = 40f), Controls(gas = true), 1f)
        assertEquals(1, end.smashed)
    }

    @Test
    fun trafficSwervesAway() {
        val state = ChaseState(speed = 20f, traffic = listOf(ChaseCar(2, 0f, 30f)))
        assertTrue(drive(state, Controls(gas = true), 0.3f).traffic.first().x != 0f)
    }
}
