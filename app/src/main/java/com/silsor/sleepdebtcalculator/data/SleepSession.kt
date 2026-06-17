package com.silsor.sleepdebtcalculator.data

/**
 * Reprezentuje pojedynczą sesję snu (nocną lub drzemkę).
 */
data class SleepSession(
    val id: Int = 0,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val source: SleepSource
) {
    /**
     * Zwraca długość snu w godzinach.
     */
    val durationHours: Float
        get() = (endTimeMillis - startTimeMillis) / (1000f * 60f * 60f)
}

enum class SleepSource {
    HEALTH_CONNECT,
    PHONE_SENSOR,
    MANUAL,
    MOCK
}
