package com.eu.drivingschool.sim

data class Controls(
    /** -1 = full left, 1 = full right. */
    val steer: Float = 0f,
    val gas: Boolean = false,
    val brake: Boolean = false,
)
