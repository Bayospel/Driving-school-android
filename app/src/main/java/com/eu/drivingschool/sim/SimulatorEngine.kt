package com.eu.drivingschool.sim

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tan

/*
 * Pure Kotlin driving course, no Android imports, so it can be unit tested.
 * Units are metres and seconds. s = distance along the road, x = across it.
 * Nigeria drives on the right: the player's lane is x in 0..LANE_WIDTH,
 * x < 0 is the oncoming lane and the parking bay is off the right edge.
 */

enum class Gear { PARK, DRIVE, REVERSE }
enum class Light { GREEN, YELLOW, RED }
enum class Segment(val label: String) {
    STOP_SIGN("Stop sign ahead"),
    SIGNAL("Traffic signal junction"),
    PARKING("Parallel parking bay"),
}
enum class ParkingResult { PENDING, PASSED, FAILED }
enum class SimEvent { FAULT, CHECKPOINT, PASS, FAIL }

data class Controls(
    /** -1 = full left, 1 = full right. */
    val steer: Float = 0f,
    val gas: Boolean = false,
    val brake: Boolean = false,
)

data class Rect(val xMin: Float, val xMax: Float, val sMin: Float, val sMax: Float) {
    fun contains(x: Float, s: Float) = x in xMin..xMax && s in sMin..sMax
}

object Course {
    const val LANE_WIDTH = 3.5f
    const val CAR_LENGTH = 4.2f
    const val CAR_WIDTH = 1.8f
    const val STOP_LINE = 60f
    const val SIGNAL_LINE = 160f
    const val SIGNAL_APPROACH = 110f
    const val PARKING_APPROACH = 215f
    const val PARKING_LIMIT = 265f
    const val PARKING_SECONDS = 60f
    const val KERB_X = 6.0f
    val BAY = Rect(xMin = 3.4f, xMax = KERB_X, sMin = 229.5f, sMax = 237.5f)
    val PARKED_CARS = listOf(
        Rect(3.9f, 5.7f, 224.8f, 229.0f),
        Rect(3.9f, 5.7f, 238.0f, 242.2f),
    )
    private val TRAFFIC_STARTS = listOf(75f, 150f, 215f)
    const val TRAFFIC_SPEED = 7f

    /** Oncoming cars in the other lane. A pure function of time, ending before the parking area. */
    fun oncoming(elapsed: Float): List<Rect> = TRAFFIC_STARTS.map { start ->
        val s = (start - TRAFFIC_SPEED * elapsed + 20f).mod(230f) - 20f
        Rect(-2.65f, -0.85f, s, s + CAR_LENGTH)
    }

    /** Stretch where leaving the lane to the right is allowed. */
    val PARKING_ZONE = 218f..252f
}

data class SimState(
    val x: Float = Course.LANE_WIDTH / 2,
    val s: Float = 0f,
    /** Radians, 0 = straight up the road, positive = nose to the right. */
    val heading: Float = 0f,
    /** Metres per second, negative when reversing. */
    val speed: Float = 0f,
    val gear: Gear = Gear.PARK,
    val elapsed: Float = 0f,
    val lightClock: Float = 0f,
    val stopSatisfied: Boolean = false,
    val stopJudged: Boolean = false,
    val signalJudged: Boolean = false,
    val outOfLane: Boolean = false,
    val touching: Boolean = false,
    val touchingTraffic: Boolean = false,
    val parkingTimeLeft: Float = Course.PARKING_SECONDS,
    val parking: ParkingResult = ParkingResult.PENDING,
    val laneFaults: Int = 0,
    val redLightFaults: Int = 0,
    val stopSignFaults: Int = 0,
    val collisions: Int = 0,
    val message: String = "Select Drive to begin",
) {
    val finished: Boolean get() = parking != ParkingResult.PENDING
    val faults: Int get() = laneFaults + redLightFaults + stopSignFaults + collisions
    val score: Int
        get() = (100 - 10 * laneFaults - 30 * redLightFaults - 20 * stopSignFaults -
            10 * collisions - if (parking == ParkingResult.FAILED) 25 else 0).coerceAtLeast(0)
    val segment: Segment
        get() = when {
            s < Course.STOP_LINE + 5 -> Segment.STOP_SIGN
            s < Course.SIGNAL_LINE + 5 -> Segment.SIGNAL
            else -> Segment.PARKING
        }
    val light: Light
        get() {
            val t = lightClock % (GREEN_S + YELLOW_S + RED_S)
            return when {
                t < GREEN_S -> Light.GREEN
                t < GREEN_S + YELLOW_S -> Light.YELLOW
                else -> Light.RED
            }
        }

    companion object {
        const val GREEN_S = 5f
        const val YELLOW_S = 2f
        const val RED_S = 5f
    }
}

data class StepResult(val state: SimState, val events: List<SimEvent> = emptyList())

object SimulatorEngine {
    private const val MAX_FORWARD = 12f
    private const val MAX_REVERSE = 3f
    private const val ACCEL = 3.5f
    private const val BRAKE = 8f
    private const val FRICTION = 1.2f
    private const val WHEELBASE = 2.6f
    private const val MAX_WHEEL = 0.61f // 35 degrees
    private const val MAX_HEADING = 1.2f
    private const val STOPPED = 0.05f

    fun selectGear(state: SimState, gear: Gear): SimState = when {
        state.finished || gear == state.gear -> state
        abs(state.speed) > STOPPED -> state.copy(message = "Stop fully before changing gear")
        else -> state.copy(gear = gear, speed = 0f, message = "${gear.name.lowercase().replaceFirstChar { it.uppercase() }} selected")
    }

    /** Corners of the car as (x, s) pairs. */
    fun corners(x: Float, s: Float, heading: Float): List<Pair<Float, Float>> {
        val hl = Course.CAR_LENGTH / 2
        val hw = Course.CAR_WIDTH / 2
        val fx = sin(heading)
        val fs = cos(heading)
        return listOf(hl to hw, hl to -hw, -hl to hw, -hl to -hw).map { (along, side) ->
            (x + along * fx + side * fs) to (s + along * fs - side * fx)
        }
    }

    fun step(state: SimState, controls: Controls, dt: Float): StepResult {
        if (state.finished || dt <= 0f) return StepResult(state)
        val events = mutableListOf<SimEvent>()

        // Speed
        var v = state.speed
        val direction = when (state.gear) {
            Gear.DRIVE -> 1f
            Gear.REVERSE -> -1f
            Gear.PARK -> 0f
        }
        v = when {
            state.gear == Gear.PARK -> 0f
            controls.brake -> towardZero(v, BRAKE * dt)
            controls.gas -> (v + direction * ACCEL * dt).coerceIn(-MAX_REVERSE, MAX_FORWARD)
            else -> towardZero(v, FRICTION * dt)
        }

        // Steering: less lock at speed. The same maths handles reversing, since v is signed.
        val steer = controls.steer.coerceIn(-1f, 1f)
        val wheel = steer * MAX_WHEEL / (1f + abs(v) / 3f)
        var heading = state.heading + v * tan(wheel) / WHEELBASE * dt
        // Lane-keeping help on the open road only, so two-button steering stays drivable.
        if (steer == 0f && v > 0f && state.s < Course.PARKING_ZONE.start) {
            heading *= exp(-1.5f * dt)
        }
        heading = heading.coerceIn(-MAX_HEADING, MAX_HEADING)

        var x = state.x + v * sin(heading) * dt
        var s = (state.s + v * cos(heading) * dt).coerceAtLeast(0f)

        var next = state.copy(elapsed = state.elapsed + dt)

        // Collisions with parked cars or the kerb: stay put and count once per contact.
        val hit = corners(x, s, heading).any { (cx, cs) ->
            cx > Course.KERB_X || Course.PARKED_CARS.any { it.contains(cx, cs) }
        }
        if (hit) {
            x = state.x
            s = state.s
            heading = state.heading
            v = 0f
            if (!state.touching) {
                next = next.copy(collisions = next.collisions + 1, message = "Collision")
                events += SimEvent.FAULT
            }
        }
        // Contact ends only once the car has actually moved clear.
        val moved = abs(x - state.x) + abs(s - state.s) > 0.001f
        next = next.copy(x = x, s = s, heading = heading, speed = v, touching = hit || (state.touching && !moved))

        // Oncoming traffic: a crash stops the car and counts once per contact.
        val body = corners(x, s, heading)
        val crash = Course.oncoming(next.elapsed).any { car ->
            body.maxOf { it.first } > car.xMin && body.minOf { it.first } < car.xMax &&
                body.maxOf { it.second } > car.sMin && body.minOf { it.second } < car.sMax
        }
        if (crash && !state.touchingTraffic) {
            next = next.copy(speed = 0f, collisions = next.collisions + 1, message = "Crash with oncoming car")
            events += SimEvent.FAULT
        }
        next = next.copy(touchingTraffic = crash)
        if (state.gear == Gear.PARK && controls.gas && state.s < Course.PARKING_APPROACH) {
            next = next.copy(message = "Shift to D, then hold GAS")
        }

        // Lane departure, counted once per excursion.
        val points = corners(x, s, heading)
        val overCentre = points.any { it.first < -0.05f }
        val overEdge = s !in Course.PARKING_ZONE && points.any { it.first > Course.LANE_WIDTH + 0.05f }
        val out = overCentre || overEdge
        if (out && !state.outOfLane) {
            next = next.copy(laneFaults = next.laneFaults + 1, message = "Lane departure")
            events += SimEvent.FAULT
        }
        next = next.copy(outOfLane = out)

        val front = s + Course.CAR_LENGTH / 2 * cos(heading)

        // Stop sign: a full stop within 6 m before the line.
        if (!next.stopJudged) {
            if (abs(v) <= STOPPED && front in (Course.STOP_LINE - 6f)..(Course.STOP_LINE + 0.2f) &&
                !next.stopSatisfied
            ) {
                next = next.copy(stopSatisfied = true, message = "Good stop. Proceed when clear")
                events += SimEvent.CHECKPOINT
            }
            if (front > Course.STOP_LINE + 0.2f) {
                next = next.copy(stopJudged = true)
                if (!next.stopSatisfied) {
                    next = next.copy(stopSignFaults = next.stopSignFaults + 1, message = "You did not stop at the sign")
                    events += SimEvent.FAULT
                }
            }
        }

        // Signal: the cycle starts when the car enters the approach.
        if (s >= Course.SIGNAL_APPROACH) next = next.copy(lightClock = next.lightClock + dt)
        if (!next.signalJudged && front > Course.SIGNAL_LINE) {
            next = next.copy(signalJudged = true)
            if (next.light == Light.RED) {
                next = next.copy(redLightFaults = next.redLightFaults + 1, message = "You ran a red light")
                events += SimEvent.FAULT
            } else {
                next = next.copy(message = "Junction cleared. Parking bay ahead on the right")
                events += SimEvent.CHECKPOINT
            }
        }

        // Timed parallel parking.
        if (s >= Course.PARKING_APPROACH) {
            next = next.copy(parkingTimeLeft = (next.parkingTimeLeft - dt).coerceAtLeast(0f))
            val inBay = corners(x, s, heading).all { (cx, cs) -> Course.BAY.contains(cx, cs) }
            val parked = inBay && next.gear == Gear.PARK && abs(v) <= STOPPED && abs(heading) <= 0.18f
            if (parked) {
                next = next.copy(parking = ParkingResult.PASSED, message = "Parking passed")
                events += SimEvent.PASS
            } else if (next.parkingTimeLeft <= 0f || s > Course.PARKING_LIMIT) {
                val why = if (next.parkingTimeLeft <= 0f) "time ran out" else "you drove past the bay"
                next = next.copy(parking = ParkingResult.FAILED, message = "Parking failed: $why")
                events += SimEvent.FAIL
            }
        }

        return StepResult(next, events)
    }

    private fun towardZero(v: Float, amount: Float) = when {
        v > amount -> v - amount
        v < -amount -> v + amount
        else -> 0f
    }
}
