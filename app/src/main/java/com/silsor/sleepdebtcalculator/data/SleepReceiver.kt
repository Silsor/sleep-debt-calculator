package com.silsor.sleepdebtcalculator.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.SleepSegmentEvent
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (SleepSegmentEvent.hasEvents(intent)) {
            val events = SleepSegmentEvent.extractEvents(intent)
            val db = LocalSleepDatabase(context)
            for (event in events) {
                db.saveSession(event.startTimeMillis, event.endTimeMillis)
                android.util.Log.d("SleepReceiver", "Zapisano sen: ${event.startTimeMillis} - ${event.endTimeMillis}")
            }
        }
    }
}
