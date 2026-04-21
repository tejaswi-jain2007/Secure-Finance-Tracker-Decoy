package com.tracker.decoy

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val permissions = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS, Manifest.permission.CAMERA)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        
        if (permissions.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
            ActivityCompat.requestPermissions(this, permissions.toTypedArray(), 101)
        }
        
        // Prevent screenshots and show blank screen in Recents menu
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE
        )
        
        // Initialize Security components
        SecureStorage.init(applicationContext)

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    var isUnlocked by remember { mutableStateOf(false) }
    var showOnboarding by remember { mutableStateOf(!SecureStorage.hasSeenOnboarding()) }
    var isExternalActivityRunning by remember { mutableStateOf(false) }
    
    // Auth State
    var isAuthenticated by remember { 
        mutableStateOf(SecureStorage.getAccessToken() != null) 
    }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current

    // Panic wipe immediately on minimize -> use Activity lifecycle directly
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _: LifecycleOwner, event: Lifecycle.Event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    if (isUnlocked && !isExternalActivityRunning) {
                        SecureStorage.panicWipe()
                        isUnlocked = false
                        // Optional: sign out from Supabase on panic if desired
                        // SupabaseAuth.auth.signOut()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    // Reset the flag when we return to the app
                    isExternalActivityRunning = false
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (!isUnlocked) {
        ClockScreen(
            onUnlock = {
                isUnlocked = true
            },
            onExternalActivityStateChange = { isExternalActivityRunning = it }
        )
    } else if (!isAuthenticated) {
        LoginScreen(onLoginSuccess = { 
            isAuthenticated = true 
        })
    } else if (showOnboarding) {
        OnboardingScreen(onComplete = {
            SecureStorage.setSeenOnboarding(true)
            showOnboarding = false
        })
    } else {
        val context = LocalContext.current
        FinanceTrackerScreen(
            onPanic = {
                SecureStorage.panicWipe()
                isUnlocked = false
                isAuthenticated = false // Require login again on panic
                redirectPanicApp(context)
            },
            onExternalActivityStateChange = { isExternalActivityRunning = it }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var passwordTime by remember { mutableStateOf(SecureStorage.getPasswordTime()) }
    var biometricDelay by remember { mutableIntStateOf(SecureStorage.getBiometricDelaySeconds()) }
    val isPasswordValid = passwordTime.matches(Regex("^([01]\\d|2[0-3]):([0-5]\\d)$"))
    val accent = Color(0xFFB19CD9)
    val bg = Brush.verticalGradient(listOf(Color(0xFF070B1C), Color(0xFF13183F)))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(20.dp))
            Text("Welcome to ShadowSafe", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .background(Color(0xFF1E1E46), shape = RoundedCornerShape(32.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Pets,
                    contentDescription = "Fox Guide",
                    tint = Color(0xFFFFC107),
                    modifier = Modifier.size(140.dp)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            when (step) {
                0 -> {
                    Text("This secure finance tracker hides inside a clock lock. The fox will guide you through setup.", color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp, textAlign = TextAlign.Center)
                }
                1 -> {
                    Text("How it works", color = accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("1. Set a secret TIME password.", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                    Text("2. Tap the analog clock 3 times to unlock when the clock matches your secret time.", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                    Text("3. Double-tap the analog clock, then long-press the gear icon for biometrics.", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                }
                2 -> {
                    Text("Set your secret time password", color = accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = passwordTime,
                        onValueChange = { passwordTime = it },
                        label = { Text("Password Time (HH:MM)", color = Color.White.copy(alpha = 0.7f)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = TextFieldDefaults.outlinedTextFieldColors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedBorderColor = accent,
                            containerColor = Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Example: 03:33", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    if (!isPasswordValid) {
                        Text("Enter time in 24-hour HH:MM format.", color = Color(0xFFEF4444), fontSize = 12.sp)
                    }
                }
                3 -> {
                    Text("Set biometric hold delay", color = accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("After double-tapping the clock, long-press the gear icon for this many seconds to open biometric login.", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(1, 2, 3, 4, 5).forEach { seconds ->
                            Button(
                                onClick = { biometricDelay = seconds },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (biometricDelay == seconds) accent else Color.White.copy(alpha = 0.08f),
                                    contentColor = if (biometricDelay == seconds) Color.Black else Color.White
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Text("${seconds}s")
                            }
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                repeat(4) { index ->
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(if (index == step) accent else Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                            .padding(4.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (step > 0) {
                    OutlinedButton(onClick = { step -= 1 }, modifier = Modifier.weight(1f)) {
                        Text("Back")
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Button(
                    onClick = {
                        if (step < 3) {
                            step += 1
                        } else if (isPasswordValid) {
                            SecureStorage.setPasswordTime(passwordTime)
                            SecureStorage.setBiometricDelaySeconds(biometricDelay)
                            onComplete()
                        }
                    },
                    enabled = step < 3 || isPasswordValid,
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text(if (step < 3) "Next" else "Finish")
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private fun redirectPanicApp(context: Context) {
    val apps = listOf(
        "com.instagram.android",
        "com.google.android.youtube",
        "com.snapchat.android",
        "com.google.android.apps.photos",
        "in.amazon.mShop.android.shopping",
        "com.flipkart.android",
        "com.meesho.supply",
        "com.myntra.android",
        "com.fsn.nykaa",
        "com.ril.ajio",
        "com.netflix.mediaclient",
        "com.amazon.avod.thirdpartyclient",
        "com.twitter.android",
        "com.facebook.katana"
    ).shuffled()

    val pm = context.packageManager
    var launched = false
    for (packageName in apps) {
        try {
            val intent = pm.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                // Clear backstack logic
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                context.startActivity(intent)
                launched = true
                break
            }
        } catch (e: Exception) {
            // Skip and try next
        }
    }

    // Always finish and remove from task to ensure it's gone from Recents
    if (context is Activity) {
        context.finishAndRemoveTask()
    }

    if (!launched) {
        // Fallback to home screen if no app launched
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(homeIntent)
    }
}
