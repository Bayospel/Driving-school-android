package com.eu.drivingschool.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DT = 1f / 60f

private fun run(start: SimState, controls: Controls, seconds: Float): SimState {
    var state = start
    repeat((seconds / DT).toInt()) { state = SimulatorEngine.step(state, controls, DT).state }
    return state
}

class SimulatorEngineTest {
    @Test
    fun parkDoesNotMove() {
        assertEquals(0f, run(SimState(), Controls(gas = true), 2f).s, 0f)
    }

    @Test
    fun reverseMovesBackwards() {
        val start = SimState(s = 100f, gear = Gear.REVERSE)
        assertTrue(run(start, Controls(gas = true), 1f).s < 100f)
    }

    @Test
    fun gearIsLockedWhileMoving() {
        val moving = SimState(gear = Gear.DRIVE, speed = 5f)
        assertEquals(Gear.DRIVE, SimulatorEngine.selectGear(moving, Gear.REVERSE).gear)
    }

    @Test
    fun rollingThroughStopSignIsOneFault() {
        val end = run(SimState(s = 50f, gear = Gear.DRIVE), Controls(gas = true), 3f)
        assertEquals(1, end.stopSignFaults)
    }

    @Test
    fun stoppingAtSignIsNotAFault() {
        var state = run(SimState(s = 53f, gear = Gear.DRIVE), Controls(), 0.1f)
        assertTrue(state.stopSatisfied)
        state = run(state, Controls(gas = true), 3f)
        assertEquals(0, state.stopSignFaults)
    }

    @Test
    fun crossingOnRedIsAFault() {
        val start = SimState(s = 156f, gear = Gear.DRIVE, speed = 8f, lightClock = 8f, stopJudged = true)
        assertEquals(Light.RED, start.light)
        assertEquals(1, run(start, Controls(gas = true), 1f).redLightFaults)
    }

    @Test
    fun leavingTheLaneCountsOncePerExcursion() {
        val start = SimState(x = 0.5f, s = 100f, gear = Gear.DRIVE, stopJudged = true)
        assertEquals(1, run(start, Controls(gas = true), 1f).laneFaults)
    }

    @Test
    fun hittingOncomingCarCountsOnce() {
        val car = Course.oncoming(0f).first()
        val start = SimState(x = -1.75f, s = car.sMin - 3f, gear = Gear.DRIVE, stopJudged = true)
        assertEquals(1, run(start, Controls(), 0.2f).collisions)
    }

    @Test
    fun parkingTimesOut() {
        val start = SimState(s = 220f, stopJudged = true, signalJudged = true)
        val end = run(start, Controls(), Course.PARKING_SECONDS + 1f)
        assertEquals(ParkingResult.FAILED, end.parking)
    }

    @Test
    fun carInsideBayInParkPasses() {
        val start = SimState(x = 4.7f, s = 233.5f, stopJudged = true, signalJudged = true)
        assertEquals(ParkingResult.PASSED, run(start, Controls(), 0.1f).parking)
    }

    /** Proves the bay can actually be parked in with the on-screen controls. */
    @Test
    fun aParallelParkManoeuvreExists() {
        assertTrue(findReversePark() != null)
    }

    private fun findReversePark(): SimState? {
        fun reverse(state: SimState, right: Boolean, left: Boolean, ticks: Int) =
            run(state, Controls(gas = true, steer = (if (right) 1f else 0f) - (if (left) 1f else 0f)), ticks * 0.1f)

        for (startS in 2360..2420 step 5) {
            val start = SimState(s = startS / 10f, gear = Gear.REVERSE, stopJudged = true, signalJudged = true)
            for (a in 5..40) {
                val first = reverse(start, right = true, left = false, ticks = a)
                if (first.collisions > 0) break
                for (b in 0..20) {
                    val middle = reverse(first, right = false, left = false, ticks = b)
                    for (c in 5..40) {
                        var s = reverse(middle, right = false, left = true, ticks = c)
                        if (s.collisions > 0) break
                        s = run(s, Controls(brake = true), 1f)
                        s = SimulatorEngine.selectGear(s, Gear.PARK)
                        s = run(s, Controls(), 0.1f)
                        if (s.parking == ParkingResult.PASSED && s.collisions == 0) return s
                    }
                }
            }
        }
        return null
    }
}
