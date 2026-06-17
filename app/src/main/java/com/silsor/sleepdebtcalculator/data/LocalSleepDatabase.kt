package com.silsor.sleepdebtcalculator.data

import android.content.Context
import android.content.SharedPreferences

class LocalSleepDatabase(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("local_sleep_db", Context.MODE_PRIVATE)

    fun saveSession(startTime: Long, endTime: Long) {
        val current = prefs.getStringSet("sessions", emptySet()) ?: emptySet()
        val newSession = "$startTime|$endTime"
        
        if (!current.contains(newSession)) {
            val updated = current.toMutableSet()
            updated.add(newSession)
            prefs.edit().putStringSet("sessions", updated).apply()
        }
    }

    fun getAllSessions(): List<SleepSession> {
        val raw = prefs.getStringSet("sessions", emptySet()) ?: emptySet()
        return raw.mapNotNull {
            val parts = it.split("|")
            if (parts.size == 2) {
                SleepSession(
                    startTimeMillis = parts[0].toLong(),
                    endTimeMillis = parts[1].toLong(),
                    source = SleepSource.PHONE_SENSOR
                )
            } else null
        }
    }

    fun clearAll() {
        prefs.edit().remove("sessions").apply()
    }
}
