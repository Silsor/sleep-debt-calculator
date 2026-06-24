package com.silsor.sleepdebtcalculator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.health.connect.client.PermissionController
import com.silsor.sleepdebtcalculator.data.SleepSession
import com.silsor.sleepdebtcalculator.ui.theme.SleepDebtCalculatorTheme
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SleepDebtCalculatorTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SleepDebtCalculatorApp()
                }
            }
        }
    }
}

@Composable
fun SleepDebtCalculatorApp(mainViewModel: MainViewModel = viewModel()) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.SUMMARY) }
    val hasPermissions by mainViewModel.hasPermissions.collectAsState()
    val sessions by mainViewModel.sleepSessions.collectAsState()
    
    // Launcher do prośby o uprawnienia
    val permissionsLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        mainViewModel.checkPermissionsAndLoadData()
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            AppDestinations.entries.forEach {
                item(
                    icon = { Icon(painterResource(it.icon), contentDescription = it.label) },
                    label = { Text(it.label) },
                    selected = it == currentDestination,
                    onClick = { currentDestination = it }
                )
            }
        }
    ) {
        if (!hasPermissions) {
            PermissionRequestScreen {
                permissionsLauncher.launch(mainViewModel.getPermissionsList())
            }
        } else {
            when (currentDestination) {
                AppDestinations.SUMMARY -> DashboardScreen(mainViewModel)
                AppDestinations.HISTORY -> HistoryScreen(mainViewModel)
                AppDestinations.SETTINGS -> SettingsScreen(mainViewModel)
            }
        }
    }
}

@Composable
fun DashboardScreen(viewModel: MainViewModel) {
    val sleepDebt by viewModel.sleepDebt.collectAsState()
    val sessions by viewModel.sleepSessions.collectAsState()
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(48.dp))
        
        val daysCount = remember(sessions) {
            sessions.map { 
                val zdt = java.time.ZonedDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(it.startTimeMillis),
                    java.time.ZoneId.systemDefault()
                )
                if (zdt.hour < 12) zdt.toLocalDate().minusDays(1) 
                else zdt.toLocalDate()
            }.distinct().size
        }

        Text(
            text = if (daysCount > 0) "DŁUG SENNY (OSTATNIE $daysCount DNI)" else "DŁUG SENNY",
            style = MaterialTheme.typography.labelLarge,
            color = Color.Gray
        )
        
        // Wielka liczba długu
        Text(
            text = "${if (sleepDebt >= 0) "+" else ""}${String.format(Locale.getDefault(), "%.1f", sleepDebt)} h",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 80.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (sleepDebt > 2.0f) Color.Red else Color(0xFFFFB74D)
        )
        
        val sleepGoal by viewModel.sleepGoalHours.collectAsState()
        Text(
            text = "Twój cel: ${String.format(Locale.getDefault(), "%.1f", sleepGoal)}h / noc",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.LightGray
        )
        
        Spacer(modifier = Modifier.height(64.dp))
        
        EnergyGraph(sessions, sleepGoal)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        val lastWakeUpTime by viewModel.lastWakeUpTime.collectAsState()
        DailyEnergyGraph(lastWakeUpTime, sleepDebt)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { viewModel.checkPermissionsAndLoadData() }) {
                Text("Odśwież")
            }
            OutlinedButton(onClick = { viewModel.clearLocalData() }) {
                Text("Wyczyść dane lokalne")
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun PermissionRequestScreen(onRequestPermissions: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Potrzebujemy dostępu do Twojego snu",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Aby obliczyć Twój dług senny, musimy pobrać dane z Health Connect.",
            color = Color.Gray,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(onClick = onRequestPermissions) {
            Text("Daj dostęp")
        }
    }
}

@Composable
fun EnergyGraph(sessions: List<SleepSession>, sleepGoal: Float) {
    if (sessions.isEmpty()) {
        EnergyGraphPlaceholder()
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .background(Color.DarkGray.copy(alpha = 0.2f), shape = MaterialTheme.shapes.medium)
            .padding(16.dp)
    ) {
        Text(
            "Ostatnie 14 dni (h)",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxSize()
        ) {
            val maxDuration = 12f // Max skala 12h
            val minDuration = 0f
            val range = maxDuration - minDuration
            
            val width = size.width
            val height = size.height
            val stepX = width / (sessions.size - 1).coerceAtLeast(1)
            
            val points = sessions.mapIndexed { index, session ->
                val x = index * stepX
                val y = height - ((session.durationHours - minDuration) / range * height)
                androidx.compose.ui.geometry.Offset(x, y)
            }

            // Rysuj linię siatki dla celu
            val goalY = height - ((sleepGoal - minDuration) / range * height)
            drawLine(
                color = Color.White.copy(alpha = 0.2f),
                start = androidx.compose.ui.geometry.Offset(0f, goalY),
                end = androidx.compose.ui.geometry.Offset(width, goalY),
                strokeWidth = 2.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            )

            // Rysuj ścieżkę wykresu
            if (points.size > 1) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = path,
                    color = Color(0xFFFFB74D),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 3.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                
                // Kropki na końcach
                points.forEach { point ->
                    drawCircle(
                        color = Color(0xFFFFB74D),
                        radius = 4.dp.toPx(),
                        center = point
                    )
                }
            }
        }
    }
}

@Composable
fun DailyEnergyGraph(wakeUpTime: Float?, sleepDebt: Float) {
    val actualWakeTime = wakeUpTime ?: 7f
    val scrollState = androidx.compose.foundation.rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    
    val gateStart = (actualWakeTime + 14f) % 24f
    val gateEnd = (actualWakeTime + 16f) % 24f
    val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) + 
                     java.util.Calendar.getInstance().get(java.util.Calendar.MINUTE) / 60f

    // Płynne obliczanie koloru szczytu na podstawie długu
    val peakColor = remember(sleepDebt) {
        val d = sleepDebt.coerceIn(0f, 6f)
        when {
            d <= 2f -> lerp(Color(0xFF4CAF50), Color(0xFFFFEB3B), d / 2f)
            d <= 4f -> lerp(Color(0xFFFFEB3B), Color(0xFFFF9800), (d - 2f) / 2f)
            else -> lerp(Color(0xFFFF9800), Color(0xFFF44336), (d - 4f) / 2f)
        }
    }

    val energyColors = listOf(peakColor, Color(0xFFFFEB3B).copy(alpha = 0.6f), Color(0xFFF44336).copy(alpha = 0.3f))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.DarkGray.copy(alpha = 0.2f), shape = MaterialTheme.shapes.medium)
            .padding(vertical = 16.dp)
    ) {
        Text(
            "Dzisiejszy cykl energii",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        
        Spacer(modifier = Modifier.height(16.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val screenWidth = constraints.maxWidth.toFloat()
            val hourWidthPx = screenWidth / 6f
            val totalWidthPx = hourWidthPx * 24f
            val totalWidthDp = with(density) { totalWidthPx.toDp() }
            val hourWidthDp = with(density) { hourWidthPx.toDp() }

            LaunchedEffect(Unit) {
                val centerOffset = screenWidth / 2f
                val targetScroll = (currentHour * hourWidthPx) - centerOffset
                scrollState.scrollTo(targetScroll.toInt().coerceIn(0, (totalWidthPx - screenWidth).toInt()))
            }

            Column(
                modifier = Modifier.horizontalScroll(scrollState)
            ) {
                Box(modifier = Modifier.width(totalWidthDp).height(200.dp)) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        val height = size.height
                        val width = size.width
                        
                        // 1. Sleep Gate
                        val gateStartX = (gateStart / 24f) * width
                        val gateEndX = (gateEnd / 24f) * width
                        if (gateStartX < gateEndX) {
                            drawRect(color = Color(0xFF81C784).copy(alpha = 0.08f), size = androidx.compose.ui.geometry.Size(gateEndX - gateStartX, height), topLeft = androidx.compose.ui.geometry.Offset(gateStartX, 0f))
                        } else {
                            drawRect(color = Color(0xFF81C784).copy(alpha = 0.08f), size = androidx.compose.ui.geometry.Size(width - gateStartX, height), topLeft = androidx.compose.ui.geometry.Offset(gateStartX, 0f))
                            drawRect(color = Color(0xFF81C784).copy(alpha = 0.08f), size = androidx.compose.ui.geometry.Size(gateEndX, height), topLeft = androidx.compose.ui.geometry.Offset(0f, 0f))
                        }

                        // 2. Siatka
                        for (h in 0..24) {
                            val x = (h / 24f) * width
                            drawLine(
                                color = if (h % 6 == 0) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.03f),
                                start = androidx.compose.ui.geometry.Offset(x, 0f),
                                end = androidx.compose.ui.geometry.Offset(x, height),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        // 3. Linia energii (Wersja z "zadziorem" i dwoma pikami)
                        val points = mutableListOf<androidx.compose.ui.geometry.Offset>()
                        val steps = 1000
                        for (i in 0..steps) {
                            val t = i.toFloat() / steps * 24f
                            
                            // Proces C (Rytm dobowy) - Główne wahanie (2 piki)
                            val circadian = Math.sin((t - (actualWakeTime + 3.0)) * Math.PI / 12.0).toFloat() * 0.38f +
                                            Math.sin((t - (actualWakeTime + 10.0)) * Math.PI / 6.0).toFloat() * 0.12f
                            
                            // Proces S (Ciśnienie snu) - Oryginalna wersja z "zadziorem" przy pobudce
                            val sleepPressure = if (t >= actualWakeTime) {
                                (1f - Math.exp(-(t - actualWakeTime).toDouble() / 15.0)).toFloat()
                            } else {
                                (Math.exp(-(t + 24f - actualWakeTime).toDouble() / 15.0)).toFloat()
                            }
                            
                            // Wpływ długu sennego na amplitudę energii
                            val debtImpact = (sleepDebt.coerceIn(0f, 8f) / 10f) * 0.3f
                            
                            val energy = (circadian - sleepPressure * 0.35f) - debtImpact + 0.65f
                            val x = (t / 24f) * width
                            val y = height * 0.9f - (energy * height * 0.8f)
                            points.add(androidx.compose.ui.geometry.Offset(x, y))
                        }
                        
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(points.first().x, points.first().y)
                            points.forEach { lineTo(it.x, it.y) }
                        }
                        
                        // Gradient pionowy dla linii (Zielony na górze, Czerwony na dole)
                        drawPath(
                            path = path,
                            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                colors = energyColors,
                                startY = 0f,
                                endY = height
                            ),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 4.dp.toPx(),
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                join = androidx.compose.ui.graphics.StrokeJoin.Round
                            )
                        )

                        // 4. Teraz (Linia)
                        val nowX = (currentHour / 24f) * width
                        drawLine(color = Color.Red.copy(alpha = 0.6f), start = androidx.compose.ui.geometry.Offset(nowX, 0f), end = androidx.compose.ui.geometry.Offset(nowX, height), strokeWidth = 2.dp.toPx())
                        
                        // 5. Kropka Pobudki
                        val wakeX = (actualWakeTime / 24f) * width
                        val wakeY = points.minByOrNull { Math.abs(it.x - wakeX) }?.y ?: 0f
                        drawCircle(color = energyColors.first(), radius = 6.dp.toPx(), center = androidx.compose.ui.geometry.Offset(wakeX, wakeY))
                        drawCircle(color = Color.White, radius = 2.dp.toPx(), center = androidx.compose.ui.geometry.Offset(wakeX, wakeY))
                    }

                    TimeLabel(time = actualWakeTime, label = "Pobudka", color = energyColors.first(), hourWidth = hourWidthDp)
                    TimeLabel(time = currentHour, label = "Teraz", color = Color.Red, hourWidth = hourWidthDp)
                    TimeLabel(time = gateStart, label = "", color = Color(0xFF81C784), hourWidth = hourWidthDp)
                    TimeLabel(time = gateEnd, label = "", color = Color(0xFF81C784), hourWidth = hourWidthDp)
                }

                // Oś godzinowa na dole
                Row(modifier = Modifier.width(totalWidthDp)) {
                    for (h in 0..23) {
                        Box(modifier = Modifier.width(hourWidthDp), contentAlignment = Alignment.CenterStart) {
                            Text(
                                text = String.format(Locale.getDefault(), "%02d:00", h),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))

        // Legenda i Info
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                EnergyLegendItem("Pobudka", Color(0xFF64B5F6))
                EnergyLegendItem("Sleep Gate", Color(0xFF81C784))
                EnergyLegendItem("Teraz", Color.Red)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF81C784).copy(alpha = 0.1f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF81C784).copy(alpha = 0.2f))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painter = painterResource(id = R.drawable.ic_favorite), contentDescription = null, tint = Color(0xFF81C784), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = String.format(Locale.getDefault(), "Optymalna pora na sen: %02d:%02d - %02d:%02d", 
                            gateStart.toInt(), ((gateStart % 1) * 60).toInt(), 
                            gateEnd.toInt(), ((gateEnd % 1) * 60).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF81C784),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun TimeLabel(time: Float, label: String, color: Color, hourWidth: androidx.compose.ui.unit.Dp) {
    val offsetX = hourWidth * time
    Column(
        modifier = Modifier
            .offset(x = offsetX - 25.dp, y = 10.dp)
            .width(50.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = String.format(Locale.getDefault(), "%02d:%02d", time.toInt(), ((time % 1) * 60).toInt()),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = color.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun EnergyLegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).background(color, shape = androidx.compose.foundation.shape.CircleShape))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
    }
}

@Composable
fun HistoryScreen(viewModel: MainViewModel) {
    val sessions by viewModel.sleepSessions.collectAsState()
    val sleepGoal by viewModel.sleepGoalHours.collectAsState()
    
    val sortedSessions = remember(sessions) {
        sessions.sortedByDescending { it.startTimeMillis }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (sortedSessions.isEmpty()) {
            Text(
                text = "Historia snu",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 16.dp)
            )
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Brak zarejestrowanych sesji", color = Color.Gray)
            }
        } else {
            val avgSleep = sortedSessions.map { it.durationHours }.average()
            val bestNight = sortedSessions.maxBy { it.durationHours }

            androidx.compose.foundation.lazy.LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                item {
                    Text(
                        text = "Historia snu",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                    HistoryStatsHeader(avgSleep.toFloat(), bestNight.durationHours)
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "Ostatnie 14 dni",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                items(sortedSessions.size) { index ->
                    val session = sortedSessions[index]
                    SleepSessionItem(session, sleepGoal)
                }
            }
        }
    }
}

@Composable
fun HistoryStatsHeader(avgSleep: Float, bestSleep: Float) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatCard(
            title = "Średni sen",
            value = String.format(Locale.getDefault(), "%.1f h", avgSleep),
            color = Color(0xFF64B5F6),
            modifier = Modifier.weight(1f)
        )
        StatCard(
            title = "Najlepsza noc",
            value = String.format(Locale.getDefault(), "%.1f h", bestSleep),
            color = Color(0xFF81C784),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun StatCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
        }
    }
}

@Composable
fun SleepSessionItem(session: SleepSession, sleepGoal: Float) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    
    val start = java.time.Instant.ofEpochMilli(session.startTimeMillis)
        .atZone(java.time.ZoneId.systemDefault())
    val end = java.time.Instant.ofEpochMilli(session.endTimeMillis)
        .atZone(java.time.ZoneId.systemDefault())

    // Obliczamy "datę nocy" (przesunięcie o 12h)
    val nightDate = if (start.hour < 12) start.toLocalDate().minusDays(1) else start.toLocalDate()
    val nightDateZdt = nightDate.atStartOfDay(java.time.ZoneId.systemDefault())

    val isGoalReached = session.durationHours >= sleepGoal

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.05f)
        )
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = nightDateZdt.format(dateFormatter).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = if (session.source == com.silsor.sleepdebtcalculator.data.SleepSource.MOCK) 
                            painterResource(id = android.R.drawable.ic_dialog_info)
                        else 
                            painterResource(id = R.drawable.ic_favorite),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (session.source == com.silsor.sleepdebtcalculator.data.SleepSource.MOCK) Color.Yellow.copy(alpha = 0.7f) else Color.Gray
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${start.format(timeFormatter)} - ${end.format(timeFormatter)}" + 
                               if (session.source == com.silsor.sleepdebtcalculator.data.SleepSource.MOCK) " (Demo)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
            }
            
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(Locale.getDefault(), "%.1f h", session.durationHours),
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (isGoalReached) Color(0xFF81C784) else Color(0xFFFFB74D),
                    fontWeight = FontWeight.ExtraBold
                )
                if (isGoalReached) {
                    Text(
                        "Cel osiągnięty",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF81C784).copy(alpha = 0.7f)
                    )
                } else {
                    val missing = sleepGoal - session.durationHours
                    Text(
                        "-${String.format(Locale.getDefault(), "%.1f", missing)} h do celu",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFB74D).copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}
@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val sleepGoal by viewModel.sleepGoalHours.collectAsState()
    val useHealthConnect by viewModel.useHealthConnect.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Opcje",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 16.dp)
        )

        // Sekcja: Źródło danych
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.DarkGray.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Źródło danych",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Synchronizuj ze smartwatchem",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            "Pobieraj dane z Health Connect (np. zegarek, pierścień). Dane z telefonu są zbierane automatycznie.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    Switch(
                        checked = useHealthConnect,
                        onCheckedChange = { viewModel.setUseHealthConnect(it) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Sekcja: Cel snu
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.DarkGray.copy(alpha = 0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Cel snu",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Ustaw ile godzin snu potrzebujesz każdej nocy, aby czuć się wypoczętym.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Text(
                    text = String.format(Locale.getDefault(), "%.1f h", sleepGoal),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFB74D),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                
                Slider(
                    value = sleepGoal,
                    onValueChange = { viewModel.setSleepGoal(it) },
                    valueRange = 4f..12f,
                    steps = 15,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFFFFB74D),
                        activeTrackColor = Color(0xFFFFB74D)
                    )
                )
            }
        }
    }
}

@Composable
fun EnergyGraphPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .background(Color.DarkGray.copy(alpha = 0.3f), shape = MaterialTheme.shapes.medium),
        contentAlignment = Alignment.Center
    ) {
        Text("Tutaj pojawi się Twoja linia energii", color = Color.Gray)
    }
}

enum class AppDestinations(val label: String, val icon: Int) {
    SUMMARY("Dziś", R.drawable.ic_app_logo),
    HISTORY("Historia", R.drawable.ic_favorite),
    SETTINGS("Opcje", R.drawable.ic_account_box),
}
