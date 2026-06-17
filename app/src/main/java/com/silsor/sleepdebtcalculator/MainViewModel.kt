package com.silsor.sleepdebtcalculator

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.silsor.sleepdebtcalculator.data.HealthConnectManager
import com.silsor.sleepdebtcalculator.data.LocalSleepDatabase
import com.silsor.sleepdebtcalculator.data.SleepApiManager
import com.silsor.sleepdebtcalculator.data.SleepSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val healthConnectManager = HealthConnectManager(application)
    private val sleepApiManager = SleepApiManager(application)
    private val localDb = LocalSleepDatabase(application)
    private val sharedPrefs = application.getSharedPreferences("sleep_prefs", android.content.Context.MODE_PRIVATE)
    
    private val _sleepGoalHours = MutableStateFlow(sharedPrefs.getFloat("sleep_goal", 8.0f))
    val sleepGoalHours: StateFlow<Float> = _sleepGoalHours.asStateFlow()

    private val _useHealthConnect = MutableStateFlow(sharedPrefs.getBoolean("use_hc", true))
    val useHealthConnect: StateFlow<Boolean> = _useHealthConnect.asStateFlow()

    private val _sleepDebt = MutableStateFlow(0.0f)
    val sleepDebt: StateFlow<Float> = _sleepDebt.asStateFlow()

    private val _sleepSessions = MutableStateFlow<List<SleepSession>>(emptyList())
    val sleepSessions: StateFlow<List<SleepSession>> = _sleepSessions.asStateFlow()

    private val _hasPermissions = MutableStateFlow(false)
    val hasPermissions: StateFlow<Boolean> = _hasPermissions.asStateFlow()

    private val _lastWakeUpTime = MutableStateFlow<Float?>(null)
    val lastWakeUpTime: StateFlow<Float?> = _lastWakeUpTime.asStateFlow()

    init {
        checkPermissionsAndLoadData()
        // Zapewnij subskrypcję do Sleep API przy starcie
        sleepApiManager.subscribeToSleepUpdates()
    }

    fun checkPermissionsAndLoadData() {
        viewModelScope.launch {
            try {
                if (healthConnectManager.isHealthConnectAvailable()) {
                    val has = healthConnectManager.hasAllPermissions()
                    _hasPermissions.value = has
                    if (has) {
                        loadSleepData()
                    }
                } else {
                    // Jeśli Health Connect nie jest dostępny, przełączamy się
                    // wyłącznie na dane z urządzenia/sensorów
                    _hasPermissions.value = true // Udajemy uprawnienia dla sensora
                    loadSleepData()
                }
            } catch (e: Exception) {
                android.util.Log.e("MainViewModel", "Error checking permissions", e)
                // W razie błędu spróbuj chociaż załadować co się da
                loadSleepData()
            }
        }
    }

    private suspend fun loadSleepData() {
        val sessions = mutableListOf<SleepSession>()
        
        // Jeśli Health Connect jest włączony, dodaj też te dane
        if (_useHealthConnect.value) {
            val hcSessions = healthConnectManager.readSleepSessions(14)
            sessions.addAll(hcSessions)
        }
        
        // Dodaj dane lokalne (Sleep API), unikając duplikatów z Health Connect
        val localSessions = localDb.getAllSessions()
        localSessions.forEach { local ->
            // Jeśli Health Connect nie ma tej sesji (z marginesem 10 min), dodaj ją
            if (sessions.none { Math.abs(it.startTimeMillis - local.startTimeMillis) < 600000 }) {
                sessions.add(local)
            }
        }
        
        var finalSessions: List<SleepSession> = sessions
        
        if (finalSessions.isEmpty()) {
            finalSessions = generateMockData()
        }
        
        _sleepSessions.value = finalSessions.sortedBy { it.startTimeMillis }
        _sleepDebt.value = calculateDebt(finalSessions)
        
        // Wyciągamy ostatnią pobudkę
        val lastSession = finalSessions.maxByOrNull { it.endTimeMillis }
        lastSession?.let {
            val wakeUpTime = ZonedDateTime.ofInstant(
                Instant.ofEpochMilli(it.endTimeMillis),
                ZoneId.systemDefault()
            )
            _lastWakeUpTime.value = wakeUpTime.hour + (wakeUpTime.minute / 60f)
        }
    }

    private fun generateMockData(): List<SleepSession> {
        val mockSessions = mutableListOf<SleepSession>()
        val baseCalendar = java.util.Calendar.getInstance()
        
        // Generuj dane z ostatnich 14 dni
        for (i in 1..14) {
            val calendar = java.util.Calendar.getInstance().apply {
                timeInMillis = baseCalendar.timeInMillis
                add(java.util.Calendar.DAY_OF_YEAR, -i)
                // Ustaw pobudkę na około 7:15 rano
                set(java.util.Calendar.HOUR_OF_DAY, 7)
                set(java.util.Calendar.MINUTE, 15)
                set(java.util.Calendar.SECOND, 0)
                // Dodaj trochę losowości (+/- 30 min)
                add(java.util.Calendar.MINUTE, (-30..30).random())
            }

            val endTime = calendar.timeInMillis
            // Losowy sen między 6.5 a 8.5 godzin
            val sleepDurationHours = 6.5f + (Math.random() * 2.0).toFloat()
            val startTime = endTime - (sleepDurationHours * 60 * 60 * 1000L).toLong()
            
            mockSessions.add(SleepSession(
                startTimeMillis = startTime,
                endTimeMillis = endTime,
                source = com.silsor.sleepdebtcalculator.data.SleepSource.MOCK
            ))
        }
        return mockSessions
    }

    /**
     * Oblicza dług senny: (Suma celu dla nocy z danymi) - (Suma faktycznego snu)
     * Przesuwa granicę dnia na 12:00, aby sesje po północy wpadały do właściwej nocy.
     */
    private fun calculateDebt(sessions: List<SleepSession>): Float {
        if (sessions.isEmpty()) return 0f
        
        val totalActualSleep = sessions.sumOf { it.durationHours.toDouble() }.toFloat()
        
        // Mapujemy sesje na "noce". Sen o 00:30 w piątek to noc czwartkowa.
        val uniqueNights = sessions.map { session ->
            val zdt = ZonedDateTime.ofInstant(
                Instant.ofEpochMilli(session.startTimeMillis),
                ZoneId.systemDefault()
            )
            // Jeśli sen zaczął się przed 12:00, przypisz go do dnia poprzedniego
            if (zdt.hour < 12) zdt.toLocalDate().minusDays(1) 
            else zdt.toLocalDate()
        }.distinct().size.coerceAtMost(14)

        val totalGoalSleep = uniqueNights * _sleepGoalHours.value
        
        return (totalGoalSleep - totalActualSleep).coerceAtLeast(-99f)
    }
    
    fun setSleepGoal(hours: Float) {
        _sleepGoalHours.value = hours
        sharedPrefs.edit().putFloat("sleep_goal", hours).apply()
        viewModelScope.launch { loadSleepData() }
    }

    fun setUseHealthConnect(use: Boolean) {
        _useHealthConnect.value = use
        sharedPrefs.edit().putBoolean("use_hc", use).apply()
        
        // Zawsze subskrybuj do Sleep API, aby zbierać dane w tle,
        // niezależnie od tego czy używamy Health Connect jako głównego źródła.
        sleepApiManager.subscribeToSleepUpdates()

        viewModelScope.launch { loadSleepData() }
    }
    
    fun getPermissionsList() = healthConnectManager.permissions

    fun clearLocalData() {
        localDb.clearAll()
        viewModelScope.launch { loadSleepData() }
    }
}
