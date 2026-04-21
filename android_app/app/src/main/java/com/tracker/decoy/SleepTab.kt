package com.tracker.decoy

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.HealthConnectClient
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import java.io.File
import androidx.compose.ui.graphics.Brush

enum class SleepConnectionState {
    CHECKING,
    NOT_INSTALLED,
    NOT_CONNECTED,
    CONNECTED
}

@Composable
fun SleepTrackTab(onExternalActivityStateChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val healthManager = remember { SleepHealthManager(context) }
    
    var connectionState by remember { mutableStateOf(SleepConnectionState.CHECKING) }
    var sleepHistory by remember { mutableStateOf(healthManager.getMockSleepHistory()) }
    var isLoading by remember { mutableStateOf(false) }
    var lastSyncTime by remember { mutableStateOf(Instant.now()) }

    val requestPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grantedMap ->
        onExternalActivityStateChange(false)
        scope.launch {
            if (grantedMap.values.all { it }) {
                connectionState = SleepConnectionState.CONNECTED
                syncData(healthManager) { history ->
                    sleepHistory = history
                    lastSyncTime = Instant.now()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val status = healthManager.checkAvailability()
        when (status) {
            HealthConnectClient.SDK_AVAILABLE -> {
                if (healthManager.hasAllPermissions()) {
                    connectionState = SleepConnectionState.CONNECTED
                    syncData(healthManager) { history ->
                        sleepHistory = history
                    }
                } else {
                    connectionState = SleepConnectionState.NOT_CONNECTED
                }
            }
            else -> {
                connectionState = SleepConnectionState.NOT_INSTALLED
            }
        }
    }

    val moonBitmap = remember {
        try {
            val file = File("C:\\Users\\tejas\\.gemini\\antigravity\\brain\\74248f36-a321-403e-a98f-7a41d5ad0980\\premium_lunar_moon_1776524447577.png")
            if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            } else null
        } catch (_: Exception) {
            null
        }
    }
    
    val latest = if (sleepHistory.isNotEmpty()) sleepHistory.last() else healthManager.getMockSleepHistory().last()
    val lavender = Color(0xFFB19CD9)
    val cardBg = Color(0xFF1E1738).copy(alpha = 0.6f)

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(24.dp))
                Text("Sleep Track", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(24.dp))
            }

            // 1. Connection Banner (If not fully connected)
            if (connectionState != SleepConnectionState.CONNECTED) {
                item {
                    ConnectionBanner(
                        state = connectionState,
                        onAction = {
                            when (connectionState) {
                                SleepConnectionState.NOT_INSTALLED -> {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        data = Uri.parse("market://details?id=com.google.android.apps.healthdata")
                                        setPackage("com.android.vending")
                                    }
                                    onExternalActivityStateChange(true)
                                    context.startActivity(intent)
                                }
                                SleepConnectionState.NOT_CONNECTED -> {
                                    onExternalActivityStateChange(true)
                                    requestPermissionLauncher.launch(healthManager.permissions.toTypedArray())
                                }
                                else -> {}
                            }
                        }
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }

            // 2. Premium Sleep Track Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(32.dp),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(modifier = Modifier.size(140.dp), contentAlignment = Alignment.Center) {
                            if (moonBitmap != null) {
                                Image(bitmap = moonBitmap, contentDescription = "Premium Moon", modifier = Modifier.fillMaxSize().clip(CircleShape))
                            } else {
                                LunarIllustration(modifier = Modifier.size(120.dp))
                            }
                        }
                        
                        Spacer(Modifier.height(16.dp))
                        Text("Total Sleep Duration", color = Color.Gray, fontSize = 14.sp)
                        Row(verticalAlignment = Alignment.Bottom) {
                            val hours = latest.totalDurationMinutes / 60
                            val mins = latest.totalDurationMinutes % 60
                            Text("${hours}h ${mins}m", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Surface(color = lavender.copy(alpha = 0.15f), shape = RoundedCornerShape(12.dp)) {
                            Text(
                                text = if (latest.score > 85) "Optimal Recovery" else "Steady Growth",
                                color = lavender,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        
                        Spacer(Modifier.height(24.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SleepStageChip("Light", "${latest.lightSleepMinutes / 60}h", Color(0xFF81D4FA))
                            SleepStageChip("Deep", "${latest.deepSleepMinutes / 60}h", Color(0xFF9575CD))
                            SleepStageChip("REM", "${latest.remSleepMinutes / 60}h", Color(0xFFF48FB1))
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }

            // 3. Sleep Analytics
            item {
                Text("ANALYTICS", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), letterSpacing = 2.sp)
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Card(modifier = Modifier.weight(1.2f).height(180.dp), colors = CardDefaults.cardColors(containerColor = cardBg), shape = RoundedCornerShape(26.dp)) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(progress = { latest.score / 100f }, modifier = Modifier.size(110.dp), color = lavender, strokeWidth = 12.dp, strokeCap = StrokeCap.Round, trackColor = Color.White.copy(0.05f))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${latest.score}%", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Efficiency", color = Color.Gray, fontSize = 10.sp)
                            }
                        }
                    }
                    
                    Card(modifier = Modifier.weight(1.8f).height(180.dp), colors = CardDefaults.cardColors(containerColor = cardBg), shape = RoundedCornerShape(26.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Weekly Trend", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.weight(1f))
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceEvenly) {
                                sleepHistory.takeLast(7).forEach { day ->
                                    Box(modifier = Modifier.width(10.dp).fillMaxHeight(day.totalDurationMinutes / 600f).background(brush = Brush.verticalGradient(listOf(lavender.copy(alpha = if(day.date == latest.date) 1f else 0.4f), Color.Transparent)), shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(32.dp)) }

            // 4. Sync Button
            item {
                Button(
                    onClick = { 
                        if (connectionState == SleepConnectionState.CONNECTED) {
                            isLoading = true
                            scope.launch {
                                syncData(healthManager) { history ->
                                    sleepHistory = history
                                    lastSyncTime = Instant.now()
                                    isLoading = false
                                }
                            }
                        } else {
                            // Trigger connection flow
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lavender, disabledContainerColor = lavender.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(20.dp),
                    enabled = connectionState == SleepConnectionState.CONNECTED && !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Sync, null, tint = Color.Black)
                        Spacer(Modifier.width(8.dp))
                        Text(text = "Sync with Google Health", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    }
                }
                Text(
                    "Last data extraction: ${DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault()).format(lastSyncTime)}",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
fun ConnectionBanner(state: SleepConnectionState, onAction: () -> Unit) {
    val lavender = Color(0xFFB19CD9)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = lavender.copy(alpha = 0.1f),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, lavender.copy(alpha = 0.2f))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when(state) {
                        SleepConnectionState.NOT_INSTALLED -> "Health Connect Required"
                        SleepConnectionState.NOT_CONNECTED -> "Connect Google Health"
                        else -> ""
                    },
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when(state) {
                        SleepConnectionState.NOT_INSTALLED -> "Install the Health Connect app to sync your real data."
                        SleepConnectionState.NOT_CONNECTED -> "Authorize the app to read your sleep records."
                        else -> ""
                    },
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            }
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = lavender),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Text(
                    text = when(state) {
                        SleepConnectionState.NOT_INSTALLED -> "Install"
                        SleepConnectionState.NOT_CONNECTED -> "Connect"
                        else -> ""
                    },
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

suspend fun syncData(manager: SleepHealthManager, onResult: (List<SleepSummary>) -> Unit) {
    val history = manager.fetchLast7DaysSummary()
    onResult(history)
}

@Composable
fun SleepStageChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.height(4.dp))
        Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color.Gray, fontSize = 11.sp)
    }
}

@Composable
fun LunarIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val moonRadius = size.width * 0.35f
        drawCircle(color = Color(0xFFFFB347), radius = moonRadius, center = center.copy(x = center.x - 10.dp.toPx()))
        drawCircle(color = Color(0xFF110B24), radius = moonRadius * 1.05f, center = center.copy(x = center.x + 20.dp.toPx(), y = center.y - 15.dp.toPx()))
    }
}
