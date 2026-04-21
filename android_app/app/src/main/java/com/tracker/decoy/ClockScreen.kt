package com.tracker.decoy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

val Lavender = Color(0xFFB19CD9)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClockScreen(onUnlock: () -> Unit, onExternalActivityStateChange: (Boolean) -> Unit) {
    val tabs = listOf("HOME", "SLEEP", "ALARM", "TIMER", "STOPWATCH", "PROFILE")
    val icons = listOf(Icons.Filled.Home, Icons.Filled.Bedtime, Icons.Filled.Notifications, Icons.Filled.Timer, Icons.Filled.History, Icons.Filled.Person)
    
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()
    
    val midnightPurple = Color(0xFF110B24)
    val glassBg = Color(0xFF1E1738).copy(alpha = 0.6f)

    val bgGradient = Brush.verticalGradient(
        listOf(midnightPurple, Color.Black)
    )

    Scaffold(
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .background(glassBg, RoundedCornerShape(32.dp))
                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(32.dp))
                    .padding(vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val isSelected = pagerState.currentPage == index
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { coroutineScope.launch { pagerState.animateScrollToPage(index) } }
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = icons[index],
                                contentDescription = tab,
                                tint = if (isSelected) Color.White else Color.Gray.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .size(24.dp)
                                    .then(if (isSelected) Modifier.background(Lavender.copy(alpha = 0.2f), CircleShape).padding(6.dp) else Modifier)
                            )
                            if (isSelected) {
                                Text(tab, color = Lavender, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier
            .fillMaxSize()
            .background(bgGradient)
            .padding(innerPadding)) {
            HorizontalPager(state = pagerState) { page ->
                when (page) {
                    0 -> HomeTab(onUnlock)
                    1 -> SleepTrackTab(onExternalActivityStateChange)
                    2 -> AlarmTab()
                    3 -> TimerTab()
                    4 -> StopwatchTab()
                    5 -> ProfileTab()
                }
            }
        }
    }
}

@Composable
fun ClockTab(onUnlock: () -> Unit, isLightMode: Boolean) {
    var isManualMode by remember { mutableStateOf(false) }
    var manualHours by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var manualMinutes by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.MINUTE)) }
    var clockOffset by remember { mutableLongStateOf(SecureStorage.getClockOffset()) }
    val context = LocalContext.current
    val textColor = if (isLightMode) Color.Black else Color.White

    if (isManualMode) {
        ManualTimeView(
            hours = manualHours,
            minutes = manualMinutes,
            onHoursChange = { manualHours = it },
            onMinutesChange = { manualMinutes = it },
            onUnlock = {
                val selectedTimeStr = String.format(Locale.getDefault(), "%02d:%02d", manualHours, manualMinutes)
                val passwordTime = SecureStorage.getPasswordTime()
                if (selectedTimeStr == passwordTime) {
                    onUnlock()
                } else {
                    IntruderManager.capture(context)
                }
            },
            onBack = { isManualMode = false },
            onSync = {
                SecureStorage.setClockOffset(0L)
                clockOffset = 0L
                isManualMode = false
            },
            isLightMode = isLightMode
        )
        return
    }

    var currentTimeStr by remember { mutableStateOf("") }
    var currentDateStr by remember { mutableStateOf("") }
    var tapTimes by remember { mutableStateOf(listOf<Long>()) }
    var isBioReady by remember { mutableStateOf(false) }

    LaunchedEffect(isBioReady) {
        if (isBioReady) {
            delay(5000)
            isBioReady = false
        }
    }

    var cal by remember { mutableStateOf(Calendar.getInstance()) }
    var showDummySettings by remember { mutableStateOf(false) }
    var is24HourFormat by remember { mutableStateOf(SecureStorage.is24HourFormat()) }
    var showSeconds by remember { mutableStateOf(SecureStorage.isShowSeconds()) }

    LaunchedEffect(is24HourFormat, showSeconds, clockOffset) {
        while (true) {
            val effectiveTime = System.currentTimeMillis() + clockOffset
            val date = Date(effectiveTime)
            val timePattern = if (is24HourFormat) {
                if (showSeconds) "HH:mm:ss" else "HH:mm"
            } else {
                if (showSeconds) "hh:mm:ss a" else "hh:mm a"
            }
            currentTimeStr = SimpleDateFormat(timePattern, Locale.getDefault()).format(date)
            currentDateStr = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(date)
            cal = Calendar.getInstance().apply { timeInMillis = effectiveTime }
            delay(if (showSeconds) 100 else 1000)
        }
    }

    if (showDummySettings) {
        AlertDialog(
            onDismissRequest = { showDummySettings = false },
            title = { Text("Clock Settings") },
            text = {
                Column {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("24-Hour Format")
                        Switch(checked = is24HourFormat, onCheckedChange = { is24HourFormat = it; SecureStorage.set24HourFormat(it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Seconds")
                        Switch(checked = showSeconds, onCheckedChange = { showSeconds = it; SecureStorage.setShowSeconds(it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto-Sync Time")
                        Switch(checked = clockOffset == 0L, onCheckedChange = { if(it) { SecureStorage.setClockOffset(0L); clockOffset = 0L } })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDummySettings = false }) { Text("OK", color = Lavender) } },
            containerColor = if (isLightMode) Color.White else Color(0xFF1E1E1E),
            titleContentColor = textColor,
            textContentColor = textColor
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(48.dp))
            Box(
                modifier = Modifier
                    .size(280.dp)
                    .background(brush = Brush.radialGradient(colors = if (isLightMode) listOf(Color.White, Color(0xFFE6E6FA)) else listOf(Color(0xFF282828), Color(0xFF101010)), radius = 400f), shape = RoundedCornerShape(32.dp))
                    .border(width = 2.dp, brush = Brush.linearGradient(listOf(Color(0xFF404040), Color(0xFF151515))), shape = RoundedCornerShape(32.dp))
                    .padding(4.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = {
                            val now = System.currentTimeMillis()
                            val recentTaps = tapTimes.filter { now - it < 2000 }.toMutableList()
                            val lastTap = recentTaps.lastOrNull()
                            if (lastTap != null && now - lastTap <= 600) {
                                isBioReady = true
                            }
                            recentTaps.add(now)
                            tapTimes = recentTaps
                            if (tapTimes.size >= 3) {
                                val passwordTime = SecureStorage.getPasswordTime()
                                val checkTimeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(cal.time)
                                if (checkTimeStr == passwordTime) onUnlock() else IntruderManager.capture(context)
                                tapTimes = listOf()
                            }
                        })
                    },
                contentAlignment = Alignment.Center
            ) {
                AnalogClockView(cal, showSeconds, isLightMode)
            }
            Spacer(modifier = Modifier.height(48.dp))
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(text = currentTimeStr, fontSize = if (currentTimeStr.length > 8) 54.sp else if (currentTimeStr.length > 5) 72.sp else 110.sp, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, letterSpacing = (-2).sp, color = Lavender, maxLines = 1)
            }
            Text(text = currentDateStr, fontSize = 20.sp, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, color = textColor.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 24.dp), letterSpacing = 2.sp)
            if (isBioReady) {
                Text("Double tap received. Long-press the gear icon for biometric unlock.", color = Lavender.copy(alpha = 0.9f), fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
            }
            Button(onClick = { 
                manualHours = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                manualMinutes = Calendar.getInstance().get(Calendar.MINUTE)
                isManualMode = true 
            }, colors = ButtonDefaults.buttonColors(containerColor = textColor.copy(alpha = 0.05f)), shape = RoundedCornerShape(24.dp), modifier = Modifier.border(1.dp, textColor.copy(0.1f), RoundedCornerShape(24.dp))) {
                Text("Set Time", color = textColor)
            }
        }
        Icon(
            imageVector = Icons.Filled.Settings, contentDescription = "Settings", tint = textColor.copy(alpha = 0.5f),
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).size(28.dp).pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitFirstDown()
                        val startTime = System.currentTimeMillis()
                        val delayMs = (SecureStorage.getBiometricDelaySeconds() * 1000L).coerceAtLeast(500L)
                        val up = withTimeoutOrNull(delayMs) { waitForUpOrCancellation() }

                        if (up == null) {
                            if (isBioReady) {
                                triggerBiometricUnlock(context, onUnlock)
                                isBioReady = false
                            }
                            waitForUpOrCancellation()
                        } else {
                            if (System.currentTimeMillis() - startTime < 400) showDummySettings = true
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun AnalogClockView(cal: Calendar, showSeconds: Boolean = true, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val rectRadius = size.width / 2

        for (i in 0..11) {
            val angle = Math.PI * 2 * i / 12 - Math.PI / 2
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val maxDist = rectRadius / max(abs(cosA), abs(sinA))
            val markerDist = (maxDist * 0.8f + rectRadius * 0.2f)
            val startRadius = if (i % 3 == 0) markerDist * 0.85f else markerDist * 0.92f
            drawLine(
                color = if (i % 3 == 0) Lavender else Color.Gray.copy(alpha = 0.5f),
                start = Offset(center.x + cosA * startRadius, center.y + sinA * startRadius),
                end = Offset(center.x + cosA * markerDist, center.y + sinA * markerDist),
                strokeWidth = if (i % 3 == 0) 5.dp.toPx() else 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        val hourAngle = Math.PI * 2 * (cal.get(Calendar.HOUR) + cal.get(Calendar.MINUTE) / 60f + cal.get(Calendar.SECOND) / 3600f) / 12 - Math.PI / 2
        val minAngle = Math.PI * 2 * (cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60f) / 60 - Math.PI / 2
        val secAngle = Math.PI * 2 * cal.get(Calendar.SECOND) / 60 - Math.PI / 2

        fun drawHand(angle: Double, length: Float, width: Float, color: Color) {
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            drawLine(color, center, Offset(center.x + cosA * length, center.y + sinA * length), strokeWidth = width, cap = StrokeCap.Round)
        }
        
        drawHand(hourAngle, rectRadius * 0.5f, 8.dp.toPx(), textColor)
        drawHand(minAngle, rectRadius * 0.7f, 5.dp.toPx(), textColor.copy(alpha = 0.7f))
        if (showSeconds) {
            val secCos = cos(secAngle).toFloat()
            val secSin = sin(secAngle).toFloat()
            drawLine(Lavender, center, Offset(center.x + secCos * rectRadius * 0.85f, center.y + secSin * rectRadius * 0.85f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
        drawCircle(textColor, 6.dp.toPx(), center)
        drawCircle(Lavender, 3.dp.toPx(), center)
    }
}

@Composable
fun ManualTimeView(hours: Int, minutes: Int, onHoursChange: (Int) -> Unit, onMinutesChange: (Int) -> Unit, onUnlock: () -> Unit, onBack: () -> Unit, onSync: () -> Unit, isLightMode: Boolean) {
    var tapTimes by remember { mutableStateOf(listOf<Long>()) }
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF121212)

    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Manual Time Calibration", color = Lavender, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 32.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = { onHoursChange((hours + 1) % 24) }) { Icon(Icons.Default.KeyboardArrowUp, null, tint = Color.Gray) }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.background(cardBg, RoundedCornerShape(16.dp)).size(100.dp)) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = String.format(Locale.getDefault(), "%02d", hours),
                        onValueChange = { 
                            val newVal = it.takeLast(2).toIntOrNull()
                            if (newVal != null && newVal in 0..23) onHoursChange(newVal)
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(color = Lavender, fontSize = 72.sp, fontWeight = FontWeight.Light, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(onClick = { onHoursChange(if (hours <= 0) 23 else hours - 1) }) { Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.Gray) }
            }
            Text(":", color = Lavender, fontSize = 72.sp, modifier = Modifier.padding(8.dp).pointerInput(Unit) { detectTapGestures(onTap = {
                val now = System.currentTimeMillis()
                val recentTaps = tapTimes.filter { now - it < 2000 }.toMutableList()
                recentTaps.add(now)
                tapTimes = recentTaps
                if (tapTimes.size >= 3) { onUnlock(); tapTimes = listOf() }
            })})
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = { onMinutesChange((minutes + 1) % 60) }) { Icon(Icons.Default.KeyboardArrowUp, null, tint = Color.Gray) }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.background(cardBg, RoundedCornerShape(16.dp)).size(100.dp)) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = String.format(Locale.getDefault(), "%02d", minutes),
                        onValueChange = { 
                            val newVal = it.takeLast(2).toIntOrNull()
                            if (newVal != null && newVal in 0..59) onMinutesChange(newVal)
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(color = Lavender, fontSize = 72.sp, fontWeight = FontWeight.Light, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(onClick = { onMinutesChange(if (minutes <= 0) 59 else minutes - 1) }) { Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.Gray) }
            }
        }
        Spacer(modifier = Modifier.height(48.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = onSync, colors = ButtonDefaults.buttonColors(containerColor = textColor.copy(alpha = 0.05f)), shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth(0.7f).border(1.dp, Lavender.copy(alpha = 0.3f), RoundedCornerShape(24.dp))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = Lavender, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync with System Time", color = textColor, fontSize = 14.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(0.7f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedButton(onClick = onBack, shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f)) { Text("Cancel", color = textColor) }
                Button(onClick = { val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hours); set(Calendar.MINUTE, minutes) }; SecureStorage.setClockOffset(cal.timeInMillis - System.currentTimeMillis()); onBack() }, colors = ButtonDefaults.buttonColors(containerColor = Lavender), shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1.2f)) { Text("Set Time", color = Color.Black) }
            }
        }
    }
}

fun triggerBiometricUnlock(context: android.content.Context, onUnlock: () -> Unit) {
    val activity = context as? FragmentActivity ?: return
    val biometricManager = BiometricManager.from(context)
    if (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) != BiometricManager.BIOMETRIC_SUCCESS) return
    val executor = ContextCompat.getMainExecutor(context)
    val biometricPrompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { super.onAuthenticationSucceeded(result); onUnlock() }
        override fun onAuthenticationFailed() { super.onAuthenticationFailed(); IntruderManager.capture(context) }
    })
    val promptInfo = BiometricPrompt.PromptInfo.Builder().setTitle("Verify Identity").setSubtitle("Authenticate to access hidden data").setNegativeButtonText("Cancel").build()
    biometricPrompt.authenticate(promptInfo)
}
