package com.eu.drivingschool.sim

import kotlin.math.abs
import kotlin.math.sign

/* Arcade "Night Chase": pure Kotlin, separate from the driving test and its scores. */

data class ChaseCar(val id: Int, val x: Float, val s: Float)

/** A roadblock at distance s. brokenAt is the time it was smashed, or null. */
data class Roadblock(val s: Float, val brokenAt: Float? = null)

data class ChaseState(
    val x: Float = 0f,
    val s: Float = 0f,
    /** Metres per second. */
    val speed: Float = 0f,
    val time: Float = 0f,
    /** Distance between the car and the fire behind it. */
    val fireGap: Float = 60f,
    val traffic: List<ChaseCar> = (1..24).map { ChaseEngine.spawn(it) },
    val roadblocks: List<Roadblock> = (1..7).map { Roadblock(it * 260f) },
    val hit: Set<Int> = emptySet(),
    val crashes: Int = 0,
) {
    val caught: Boolean get() = fireGap <= 0f
    val escaped: Boolean get() = s >= ChaseEngine.FINISH
    val over: Boolean get() = caught || escaped
    val smashed: Int get() = roadblocks.count { it.brokenAt != null }
    val score: Int get() = (s.toInt() + smashed * 100 - crashes * 50).coerceAtLeast(0)
}

object ChaseEngine {
    const val FINISH = 2000f
    /** 200 km/h. */
    const val TOP_SPEED = 55.6f
    const val ROAD_HALF = 5.5f
    private const val TRAFFIC_SPEED = 12f
    private val LANES = listOf(-3.6f, 0f, 3.6f)

    fun spawn(id: Int) = ChaseCar(id, LANES[(id * 7) % 3], 40f + id * 80f)

    fun step(state: ChaseState, controls: Controls, dt: Float): ChaseState {
        if (state.over || dt <= 0f) return state

        var speed = when {
            controls.brake -> state.speed - 30f * dt
            controls.gas -> state.speed + 14f * dt
            else -> state.speed - 5f * dt
        }.coerceIn(0f, TOP_SPEED)
        val x = (state.x + controls.steer.coerceIn(-1f, 1f) * 9f * dt * (speed / 25f).coerceAtMost(1f))
            .coerceIn(-ROAD_HALF + 0.9f, ROAD_HALF - 0.9f)
        val s = state.s + speed * dt
        val time = state.time + dt

        // Drivers ahead swerve out of your way, but not instantly.
        var crashes = state.crashes
        val hit = state.hit.toMutableSet()
        val traffic = state.traffic.map { car ->
            val ahead = car.s - s
            var carX = car.x
            if (ahead in 0f..35f && abs(carX - x) < 2.4f) {
                val away = if (abs(carX - x) > 0.1f) sign(carX - x) else if (car.id % 2 == 0) 1f else -1f
                // Against the edge there is nowhere to go, so cross the other way.
                val direction = if (abs(carX + away) > ROAD_HALF - 0.9f) -away else away
                carX = (carX + direction * 4f * dt).coerceIn(-ROAD_HALF + 0.9f, ROAD_HALF - 0.9f)
            }
            val moved = car.copy(x = carX, s = car.s + TRAFFIC_SPEED * dt)
            if (car.id !in hit && abs(moved.x - x) < 1.8f && abs(moved.s - s) < 4.2f) {
                hit += car.id
                crashes++
                speed *= 0.4f
            }
            moved
        }

        val roadblocks = state.roadblocks.map {
            if (it.brokenAt == null && s + 2.1f >= it.s) {
                speed *= 0.85f
                it.copy(brokenAt = time)
            } else {
                it
            }
        }

        // The blast front speeds up over time, to a little below top speed.
        val fireSpeed = (18f + time * 0.8f).coerceAtMost(44f)
        val fireGap = (state.fireGap + (speed - fireSpeed) * dt).coerceIn(0f, 90f)

        return state.copy(
            x = x, s = s, speed = speed, time = time, fireGap = fireGap,
            traffic = traffic, roadblocks = roadblocks, hit = hit, crashes = crashes,
        )
    }
}
