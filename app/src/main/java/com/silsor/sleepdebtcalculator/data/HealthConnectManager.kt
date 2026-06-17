package com.silsor.sleepdebtcalculator.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class HealthConnectManager(private val context: Context) {
    
    fun isHealthConnectAvailable(): Boolean {
        return HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }

    private val healthConnectClient by lazy { 
        if (isHealthConnectAvailable()) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }

    // Lista uprawnień, o które musimy poprosić
    val permissions = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class)
    )

    /**
     * Sprawdza, czy mamy przyznane uprawnienia.
     */
    suspend fun hasAllPermissions(): Boolean {
        val client = healthConnectClient ?: return false
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(permissions)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Pobiera sesje snu z ostatnich [days] dni.
     */
    suspend fun readSleepSessions(days: Int = 14): List<SleepSession> {
        val client = healthConnectClient ?: return emptyList()
        
        return try {
            val start = Instant.now().minus(days.toLong(), ChronoUnit.DAYS)
            val end = Instant.now()
            
            val request = ReadRecordsRequest(
                recordType = SleepSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end)
            )
            
            val response = client.readRecords(request)
            response.records.map { record ->
                SleepSession(
                    startTimeMillis = record.startTime.toEpochMilli(),
                    endTimeMillis = record.endTime.toEpochMilli(),
                    source = SleepSource.HEALTH_CONNECT
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
