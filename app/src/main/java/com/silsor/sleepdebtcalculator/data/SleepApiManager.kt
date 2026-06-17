package com.silsor.sleepdebtcalculator.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.SleepSegmentRequest

class SleepApiManager(private val context: Context) {
    private val client = ActivityRecognition.getClient(context)

    fun subscribeToSleepUpdates() {
        try {
            val intent = Intent(context, SleepReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            client.requestSleepSegmentUpdates(
                pendingIntent,
                SleepSegmentRequest.getDefaultSleepSegmentRequest()
            )
        } catch (e: Exception) {
            android.util.Log.e("SleepApiManager", "Error subscribing to sleep updates", e)
        }
    }

    fun unsubscribeFromSleepUpdates() {
        try {
            val intent = Intent(context, SleepReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            client.removeSleepSegmentUpdates(pendingIntent)
        } catch (e: Exception) {
            android.util.Log.e("SleepApiManager", "Error unsubscribing", e)
        }
    }
}
