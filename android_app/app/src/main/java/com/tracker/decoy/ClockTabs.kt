package com.tracker.decoy

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.provider.AlarmClock
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun StopwatchTab() {
    val textColor = Color.White
    val cardBg = Color(0xFF1E1738).copy(alpha = 0.6f)
    val lavender = Color(0xFFB19CD9)

    var isRunning by remember { mutableStateOf(false) }
    var timeMillis by remember { mutableLongStateOf(0L) }
    var laps by remember { mutableStateOf(listOf<Long>()) }

    LaunchedEffect(isRunning) {
        while (isRunning) {
            delay(10)
            timeMillis += 10
        }
    }

    val minutes = (timeMillis / 60000).toString().padStart(2, '0')
    val seconds = ((timeMillis % 60000) / 1000).toString().padStart(2, '0')
    val millis = ((timeMillis % 1000) / 10).toString().padStart(2, '0')

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(48.dp))
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(280.dp)) {
            CircularProgressIndicator(
                progress = { (timeMillis % 60000) / 60000f },
                modifier = Modifier.fillMaxSize(),
                color = lavender,
                strokeWidth = 10.dp,
                strokeCap = StrokeCap.Round,
                trackColor = Color.White.copy(alpha = 0.05f)
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$minutes:$seconds", color = textColor, fontSize = 72.sp, fontWeight = FontWeight.ExtraBold)
                Text(".$millis", color = lavender, fontSize = 28.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 12.dp))
            }
        }
        
        Spacer(modifier = Modifier.height(48.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Button(
                onClick = { if (isRunning) laps = listOf(timeMillis) + laps else { timeMillis = 0L; laps = emptyList() } },
                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                modifier = Modifier.size(80.dp).border(0.5.dp, Color.White.copy(0.12f), CircleShape),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp)
            ) { Text(if (isRunning) "LAP" else "RESET", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold) }

            Button(
                onClick = { isRunning = !isRunning },
                colors = ButtonDefaults.buttonColors(containerColor = lavender),
                modifier = Modifier.size(80.dp),
                contentPadding = PaddingValues(0.dp),
                shape = CircleShape
            ) { Icon(if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black) }
        }

        Spacer(modifier = Modifier.height(32.dp))
        
        LazyColumn(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 120.dp)) {
            items(laps.size) { i ->
                val lMinutes = (laps[i] / 60000).toString().padStart(2, '0')
                val lSeconds = ((laps[i] % 60000) / 1000).toString().padStart(2, '0')
                val lMillis = ((laps[i] % 1000) / 10).toString().padStart(2, '0')
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Lap ${laps.size - i}", color = Color.Gray, fontWeight = FontWeight.Bold)
                        Text("$lMinutes:$lSeconds.$lMillis", color = textColor, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun TimerTab() {
    val textColor = Color.White
    val cardBg = Color(0xFF1E1738).copy(alpha = 0.6f)
    val lavender = Color(0xFFB19CD9)

    var isRunning by remember { mutableStateOf(false) }
    var timeRemaining by remember { mutableLongStateOf(0L) }
    var inputMinutes by remember { mutableIntStateOf(5) }
    var inputSeconds by remember { mutableIntStateOf(0) }
    val initialTime = remember(inputMinutes, inputSeconds) { (inputMinutes * 60000L) + (inputSeconds * 1000L) }

    LaunchedEffect(isRunning) {
        while (isRunning && timeRemaining > 0) {
            delay(10)
            timeRemaining -= 10
            if (timeRemaining <= 0) { isRunning = false; timeRemaining = 0 }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (!isRunning && timeRemaining == 0L) {
            Text("SET TIMER", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, modifier = Modifier.padding(bottom = 32.dp))
            
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(280.dp)) {
                CircularProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxSize(), color = Color.White.copy(alpha = 0.05f), strokeWidth = 10.dp, strokeCap = StrokeCap.Round)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimePickerColumn(value = inputMinutes, label = "MIN", onValueChange = { inputMinutes = it }, maxValue = 99)
                    Text(":", color = lavender, fontSize = 48.sp, fontWeight = FontWeight.ExtraLight, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
                    TimePickerColumn(value = inputSeconds, label = "SEC", onValueChange = { inputSeconds = it }, maxValue = 59)
                }
            }
            Spacer(modifier = Modifier.height(64.dp))
            Button(
                onClick = { timeRemaining = initialTime; if (timeRemaining > 0) isRunning = true },
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lavender)
            ) { Text("START", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
        } else {
            val minutes = (timeRemaining / 60000).toString().padStart(2, '0')
            val seconds = ((timeRemaining % 60000) / 1000).toString().padStart(2, '0')
            
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(300.dp)) {
                CircularProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxSize(), color = Color.White.copy(alpha = 0.05f), strokeWidth = 12.dp, strokeCap = StrokeCap.Round)
                CircularProgressIndicator(
                    progress = { if (initialTime > 0) timeRemaining.toFloat() / initialTime.toFloat() else 0f },
                    modifier = Modifier.fillMaxSize(),
                    color = lavender,
                    strokeWidth = 12.dp,
                    strokeCap = StrokeCap.Round
                )
                Text("$minutes:$seconds", color = textColor, fontSize = 84.sp, fontWeight = FontWeight.ExtraLight)
            }
            Spacer(modifier = Modifier.height(64.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Button(
                    onClick = { isRunning = false; timeRemaining = 0L },
                    modifier = Modifier.size(80.dp).border(0.5.dp, Color.White.copy(0.12f), CircleShape),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    shape = CircleShape
                ) { Icon(Icons.Default.Stop, null, tint = Color.Gray) }
                
                Button(
                    onClick = { isRunning = !isRunning },
                    modifier = Modifier.size(80.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lavender),
                    shape = CircleShape
                ) { Icon(if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.Black) }
            }
        }
    }
}

@Composable
fun TimePickerColumn(value: Int, label: String, onValueChange: (Int) -> Unit, maxValue: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = { onValueChange(if (value >= maxValue) 0 else value + 1) }) { Icon(Icons.Default.KeyboardArrowUp, null, tint = Color.Gray) }
        Text(String.format(Locale.getDefault(), "%02d", value), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = { onValueChange(if (value <= 0) maxValue else value - 1) }) { Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.Gray) }
        Text(label, color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmTab() {
    val textColor = Color.White
    val cardBg = Color(0xFF1E1738).copy(alpha = 0.6f)
    val lavender = Color(0xFFB19CD9)
    val context = LocalContext.current
    var alarms by remember { mutableStateOf(listOf("07:00 AM", "08:30 AM")) }
    var showTimePicker by remember { mutableStateOf(false) }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState()
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val hour = timePickerState.hour
                    val min = timePickerState.minute
                    val amPm = if (hour >= 12) "PM" else "AM"
                    val h12 = if (hour % 12 == 0) 12 else hour % 12
                    val formatted = String.format(Locale.getDefault(), "%02d:%02d %s", h12, min, amPm)
                    alarms = alarms + formatted
                    showTimePicker = false
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply { putExtra(AlarmClock.EXTRA_HOUR, hour); putExtra(AlarmClock.EXTRA_MINUTES, min); putExtra(AlarmClock.EXTRA_MESSAGE, "Wake Up"); putExtra(AlarmClock.EXTRA_SKIP_UI, true) }
                    if (intent.resolveActivity(context.packageManager) != null) context.startActivity(intent)
                }) { Text("Confirm", color = lavender) }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel", color = Color.Gray) } },
            text = { TimePicker(state = timePickerState, colors = TimePickerDefaults.colors(periodSelectorSelectedContainerColor = lavender.copy(0.2f), periodSelectorSelectedContentColor = lavender)) },
            containerColor = cardBg,
            titleContentColor = textColor
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp), 
            colors = CardDefaults.cardColors(containerColor = lavender.copy(alpha = 0.12f)), 
            shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🌙", fontSize = 20.sp)
                    Spacer(Modifier.width(12.dp))
                    Text("Sleep Coach Active", color = lavender, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Text("Smart Wake is monitoring your circadian rhythms for optimized energy.", color = textColor.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(alarms.size) { i ->
                var isEnabled by remember { mutableStateOf(true) }
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), 
                    colors = CardDefaults.cardColors(containerColor = cardBg), 
                    shape = RoundedCornerShape(24.dp),
                    border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(alarms[i], color = if (isEnabled) textColor else Color.Gray, fontSize = 42.sp, fontWeight = FontWeight.Light)
                            Text("Once", color = Color.Gray, fontSize = 14.sp)
                        }
                        Switch(checked = isEnabled, onCheckedChange = { isEnabled = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = lavender))
                    }
                }
            }
        }

        Button(onClick = { showTimePicker = true }, modifier = Modifier.fillMaxWidth().padding(bottom = 86.dp).height(56.dp), colors = ButtonDefaults.buttonColors(containerColor = lavender), shape = CircleShape) {
            Text("Add Alarm", color = Color.Black, fontWeight = FontWeight.Bold)
        }
    }
}
