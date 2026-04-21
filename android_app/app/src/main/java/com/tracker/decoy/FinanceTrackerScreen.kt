package com.tracker.decoy

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tracker.decoy.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

data class TransactionItemData(
    val desc: String,
    val amount: String,
    val category: String,
    val type: String,
    val date: String,
    val bank: String = "Unknown"
)

data class FixedChargeItem(
    val name: String,
    val logoUrl: String,
    val brandColor: Color,
    val drawableRes: Int? = null
)

fun parseTransactions(jsonStr: String): List<TransactionItemData> {
    val list = mutableListOf<TransactionItemData>()
    try {
        if (jsonStr.startsWith("[")) {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    TransactionItemData(
                        desc = obj.optString("party", obj.optString("desc", "")),
                        amount = obj.optString("amount", "0.0"),
                        category = obj.optString("category", "General"),
                        type = obj.optString("tx_type", obj.optString("type", "Expense")),
                        date = obj.optString("date", "Today"),
                        bank = obj.optString("bank", "Unknown")
                    )
                )
            }
        }
    } catch (e: Exception) {
        Log.e("FinanceTracker", "Parse error: ${e.message}")
    }
    return list
}

fun saveTransactions(list: List<TransactionItemData>): String {
    val array = JSONArray()
    for (transaction in list) {
        val obj = JSONObject().apply {
            put("desc", transaction.desc)
            put("amount", transaction.amount)
            put("category", transaction.category)
            put("type", transaction.type)
            put("date", transaction.date)
            put("bank", transaction.bank)
        }
        array.put(obj)
    }
    return array.toString()
}

suspend fun syncWithServer(data: String) {
    withContext(Dispatchers.IO) {
        try {
            val baseUrl = SecureStorage.getServerUrl() // Defaults to http://10.0.2.2:8000
            val userId = SecureStorage.getUserId() ?: "unknown_user"
            val url = java.net.URL("$baseUrl/sync/$userId")
            val connection = url.openConnection() as java.net.HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true
            val payload = JSONObject().apply { put("encryptedBlob", data) }
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }
            Log.d("FinanceTracker", "Sync response: ${connection.responseCode}")
            connection.disconnect()
        } catch (e: Exception) {
            Log.e("FinanceTracker", "Sync failed: ${e.message}")
        }
    }
}

@Composable
fun FinanceTrackerScreen(
    onPanic: () -> Unit,
    onExternalActivityStateChange: (Boolean) -> Unit = {}
) {
    var selectedTab by remember { mutableStateOf("DASHBOARD") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    var isLightMode by remember { mutableStateOf(SecureStorage.isLightMode()) }
    var preSelectedCategory by remember { mutableStateOf<String?>(null) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val context = LocalContext.current
    val lavender = Color(0xFFB19CD9)
    val textColor = if (isLightMode) Color.Black else Color.White
    val surfaceColor = if (isLightMode) Color(0xFFF5F5F7) else Color(0xFF121212)

    var transactions by remember { mutableStateOf(listOf<TransactionItemData>()) }
    var isUploading by remember { mutableStateOf(false) }
    var chatHistory by remember { mutableStateOf(JSONArray()) }
    var isChatLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val filePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        // Reset the flag when returning
        onExternalActivityStateChange(false)
        uri?.let {
            coroutineScope.launch {
                isUploading = true
                val result = NetworkClient.uploadPdf(context, it)
                if (result != null) {
                    Toast.makeText(context, "Upload successful!", Toast.LENGTH_LONG).show()
                    val jsonStr = NetworkClient.getTransactions()
                    transactions = parseTransactions(jsonStr)
                } else {
                    Toast.makeText(context, "Upload failed. Check server logs.", Toast.LENGTH_SHORT).show()
                }
                isUploading = false
            }
        }
    }

    LaunchedEffect(lastInteractionTime) {
        delay(25000)
        SecureStorage.panicWipe()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(homeIntent)
        if (context is Activity) {
            context.finishAndRemoveTask()
        }
    }

    LaunchedEffect(Unit) {
        coroutineScope.launch {
            // First fetch from server (Real Data)
            val jsonStr = NetworkClient.getTransactions()
            val serverTxs = parseTransactions(jsonStr)
            
            // Then fetch from local storage (Encrypted Blob)
            val encryptedData = SecureStorage.getEncryptedData()
            val localTxs = parseTransactions(encryptedData)
            
            // Merge or choose source (Prefer server for "Real Data")
            transactions = if (serverTxs.isNotEmpty()) serverTxs else localTxs
            
            if (serverTxs.isEmpty() && localTxs.isEmpty()) {
                Log.d("FinanceTracker", "No transactions found locally or on server.")
            }
        }
    }

    val bgGradient = if (isLightMode) {
        Brush.verticalGradient(listOf(Color(0xFFF8F9FF), Color(0xFFE6E6FA)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF121212), Color(0xFF000000)))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastInteractionTime = System.currentTimeMillis()
                    }
                }
            }
    ) {
        Scaffold(
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent)
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Welcome Back", color = textColor.copy(alpha = 0.6f), fontSize = 12.sp)
                        Text("ShadowSafe", color = textColor, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
                    }
                    Button(
                        onClick = onPanic,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFEF4444).copy(alpha = 0.2f),
                            contentColor = Color(0xFFEF4444)
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("PANIC", fontWeight = FontWeight.Bold)
                    }
                }
            },
            bottomBar = {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(surfaceColor.copy(alpha = 0.95f), RoundedCornerShape(32.dp))
                            .border(1.dp, textColor.copy(alpha = 0.1f), RoundedCornerShape(32.dp))
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tabs = listOf(
                            "DASHBOARD" to Icons.Default.Home,
                            "TRANSACTIONS" to Icons.AutoMirrored.Filled.List,
                            "CHAT" to Icons.Default.Chat,
                            "SETTINGS" to Icons.Default.Settings
                        )
                        tabs.forEach { (tabName, iconRes) ->
                            IconButton(onClick = { selectedTab = tabName }) {
                                Icon(
                                    iconRes,
                                    contentDescription = tabName,
                                    tint = if (selectedTab == tabName) lavender else Color.Gray.copy(alpha = 0.6f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { 
                        onExternalActivityStateChange(true)
                        filePicker.launch("application/pdf") 
                    },
                    containerColor = lavender,
                    contentColor = Color.Black,
                    shape = RoundedCornerShape(20.dp),
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp)
                ) {
                    if (isUploading) {
                        CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(24.dp))
                    } else {
                        Icon(Icons.Default.Upload, contentDescription = "Upload PDF", modifier = Modifier.size(28.dp))
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgGradient)
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    "DASHBOARD" -> DashboardTab(transactions, isLightMode, onTabChange = { selectedTab = it })
                    "CATEGORY_BREAKDOWN" -> CategoryBreakdownTab(transactions, isLightMode, onBack = { selectedTab = "DASHBOARD" })
                    "TRANSACTIONS" -> TransactionsTab(transactions, isLightMode)
                    "CHAT" -> ChatTab(
                        chatHistory = chatHistory,
                        isLoading = isChatLoading,
                        isLightMode = isLightMode,
                        onSendMessage = { msg ->
                            coroutineScope.launch {
                                isChatLoading = true
                                val response = NetworkClient.sendChatMessage(msg, chatHistory)
                                val newUserMsg = JSONObject().apply { put("role", "user"); put("content", msg) }
                                val newAiMsg = JSONObject().apply { put("role", "assistant"); put("content", response) }
                                chatHistory = chatHistory.put(newUserMsg).put(newAiMsg)
                                isChatLoading = false
                            }
                        }
                    )
                    "SETTINGS" -> SettingsTab(
                        isLightMode = isLightMode,
                        onThemeToggle = { newTheme ->
                            isLightMode = newTheme
                            SecureStorage.setLightMode(newTheme)
                        },
                        onChangePasswordClick = { showSettingsDialog = true },
                        onChangeServerClick = { showServerDialog = true },
                        onSyncSmsClick = {
                            coroutineScope.launch {
                                val jsonStr = NetworkClient.getTransactions()
                                val serverTxs = parseTransactions(jsonStr)
                                if (serverTxs.isNotEmpty()) {
                                    transactions = serverTxs
                                    Toast.makeText(context, "Real Data Synced!", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "No data found on server. Try uploading a PDF.", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onWipeDataClick = {
                            SecureStorage.setEncryptedData("[]")
                            SecureStorage.panicWipe()
                            transactions = listOf()
                            Toast.makeText(context, "All Local Tracking Data Wiped!", Toast.LENGTH_SHORT).show()
                        }
                    )
                    "ANALYSIS" -> AdvancedAnalyticsTab(transactions, isLightMode)
                    "INTRUDER_LOGS" -> IntruderLogsTab(isLightMode, onBack = { selectedTab = "DASHBOARD" })
                    "CALENDAR" -> CalendarTab(transactions, isLightMode, onBack = { selectedTab = "DASHBOARD" })
                }
            }

            if (showAddDialog) {
                AddTransactionDialog(
                    onDismiss = { showAddDialog = false },
                    preSelectedCategory = preSelectedCategory,
                    onAdd = { type, category, desc, amount ->
                        val date = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date())
                        val newTx = TransactionItemData(desc, amount, category, type, date)
                        val updatedList = transactions + newTx
                        transactions = updatedList
                        val serialized = saveTransactions(updatedList)
                        SecureStorage.setEncryptedData(serialized)
                        coroutineScope.launch { syncWithServer(serialized) }
                        showAddDialog = false
                    }
                )
            }

            if (showSettingsDialog) {
                val pass = remember { SecureStorage.getPasswordTime() }
                PasswordSettingsDialog(
                    onDismiss = { showSettingsDialog = false },
                    currentPass = pass,
                    onSave = { newPass ->
                        SecureStorage.setPasswordTime(newPass)
                        showSettingsDialog = false
                    }
                )
            }

            if (showServerDialog) {
                ServerSettingsDialog(
                    onDismiss = { showServerDialog = false },
                    currentUrl = SecureStorage.getServerUrl(),
                    onSave = { newUrl ->
                        SecureStorage.setServerUrl(newUrl)
                        showServerDialog = false
                    }
                )
            }
        }
    }
}

@Composable
fun DashboardTab(transactions: List<TransactionItemData>, isLightMode: Boolean, onTabChange: (String) -> Unit) {
    var selectedSubTab by remember { mutableStateOf("Income") }
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF151515)
    val lavender = Color(0xFFB19CD9)
    val context = LocalContext.current

    val weeklyData = remember(transactions, selectedSubTab) {
        val result = mutableListOf(0.0, 0.0, 0.0, 0.0)
        val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        val cal = Calendar.getInstance()
        val currentMonth = cal.get(Calendar.MONTH)
        val currentYear = cal.get(Calendar.YEAR)

        transactions.filter { it.type.equals(selectedSubTab, true) }.forEach { tx ->
            try {
                val d = sdf.parse(tx.date) ?: return@forEach
                cal.time = d
                if (cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear) {
                    val day = cal.get(Calendar.DAY_OF_MONTH)
                    val weekIndex = ((day - 1) / 7).coerceIn(0, 3)
                    result[weekIndex] += tx.amount.toDoubleOrNull() ?: 0.0
                }
            } catch (e: Exception) {}
        }
        result
    }

    val totalAmount = weeklyData.sum()
    val maxVal = (weeklyData.maxOrNull() ?: 1.0) * 1.2
    var showMonthDropdown by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Spacer(modifier = Modifier.height(16.dp))
            SubTabSwitcher(selectedSubTab, onSelect = { selectedSubTab = it }, isLightMode)
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, textColor.copy(alpha = 0.05f))
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text("Total $selectedSubTab", color = Color.Gray, fontSize = 12.sp)
                            Text("₹${String.format(Locale.getDefault(), "%,.0f", totalAmount)}", color = textColor, fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                        }
                        Box {
                            Surface(
                                color = if (isLightMode) Color.White.copy(0.5f) else Color.White.copy(0.05f),
                                shape = RoundedCornerShape(12.dp),
                                onClick = { showMonthDropdown = true }
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Month", color = textColor, fontSize = 12.sp)
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = textColor, modifier = Modifier.size(16.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = showMonthDropdown,
                                onDismissRequest = { showMonthDropdown = false },
                                modifier = Modifier.background(cardBg)
                            ) {
                                listOf("Current Month", "Last Month", "Last 3 Months").forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option, color = textColor) },
                                        onClick = {
                                            showMonthDropdown = false
                                            Toast.makeText(context, "Filtered by $option", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    ThreeDBarChart(data = weeklyData, maxVal = maxVal, barColor = if (selectedSubTab == "Expenses") Color(0xFFEF4444) else if (selectedSubTab == "Savings") Color(0xFF6366F1) else lavender, isLightMode = isLightMode, labels = listOf("week 1", "week 2", "week 3", "week 4"))
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }

        item {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text("Quick Actions", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val actions = listOf(
                        Triple("Dashboard", Icons.Default.Dashboard, "CATEGORY_BREAKDOWN"),
                        Triple("Analytic", Icons.Default.PieChart, "ANALYSIS"),
                        Triple("Intruder", Icons.Default.Security, "INTRUDER_LOGS"),
                        Triple("Calendar", Icons.Default.CalendarToday, "CALENDAR")
                    )
                    actions.forEach { action ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .background(cardBg, RoundedCornerShape(20.dp))
                                .border(0.5.dp, textColor.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                                .clickable { onTabChange(action.third) }
                                .padding(vertical = 16.dp, horizontal = 4.dp)
                        ) {
                            Icon(action.second, contentDescription = action.first, tint = lavender, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(action.first, color = textColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }

        if (selectedSubTab == "Expenses") {
            item {
                FixedChargesSection(isLightMode)
                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        item {
            Text("Recent Activity", color = textColor, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                transactions.takeLast(7).reversed().forEach { tx ->
                    val isIncome = tx.type.equals("Income", true) || tx.type.equals("Savings", true)
                    val amountStr = if (isIncome) "+₹${tx.amount}" else "-₹${tx.amount}"
                    TransactionItem(tx.desc, amountStr, tx.category, tx.date, if (isIncome) lavender else Color.Red, tx.bank, isLightMode)
                }
            }
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
fun CategoryBreakdownTab(transactions: List<TransactionItemData>, isLightMode: Boolean, onBack: () -> Unit) {
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF151515)
    val lavender = Color(0xFFB19CD9)

    val categoryItems = listOf(
        Triple("Groceries", Icons.Default.ShoppingCart, "Groceries"),
        Triple("Education", Icons.Default.School, "Education"),
        Triple("Food & Dining", Icons.Default.Restaurant, "Food and Dining"),
        Triple("Personal Transfer", Icons.Default.Payments, "Personal Transfer"),
        Triple("Travel", Icons.Default.Flight, "Travel"),
        Triple("Fuel", Icons.Default.LocalGasStation, "Fuel"),
        Triple("Sweet & Bakery", Icons.Default.BakeryDining, "Sweet and Bakery"),
        Triple("Health & Medical", Icons.Default.MedicalServices, "Health and Medical"),
        Triple("Home & Hardware", Icons.Default.HomeRepairService, "Home and Hardware"),
        Triple("Other", Icons.Default.MoreHoriz, "Other")
    )

    var selectedCategory by remember { mutableStateOf<String?>(null) }
    
    val categoryTransactions = remember(transactions, selectedCategory) {
        if (selectedCategory == null) emptyList()
        else transactions.filter { it.category.equals(selectedCategory, true) }.reversed()
    }

    val expenseTotals = transactions.filter { it.type.equals("Expenses", true) || it.type.equals("Expense", true) }
        .groupBy { tx ->
            categoryItems.find { it.first.equals(tx.category, true) || it.third.equals(tx.category, true) }?.third ?: "Other"
        }
        .mapValues { it.value.sumOf { tx -> tx.amount.toDoubleOrNull() ?: 0.0 } }

    Column(modifier = Modifier.fillMaxSize().background(if (isLightMode) Color.White else Color.Black)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = textColor)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text("Expense Breakdown", color = textColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            item {
                Text("Detailed spending analysis. Tap a category to see specific recipients and amounts.", color = Color.Gray, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(24.dp))
            }

            for (row in 0 until 5) {
                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (col in 0 until 2) {
                            val idx = row * 2 + col
                            if (idx < categoryItems.size) {
                                val cat = categoryItems[idx]
                                val amt = expenseTotals[cat.third] ?: 0.0
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(if(selectedCategory == cat.third) lavender.copy(alpha = 0.2f) else cardBg, RoundedCornerShape(20.dp))
                                        .border(if(selectedCategory == cat.third) 1.5.dp else 0.5.dp, if(selectedCategory == cat.third) lavender else textColor.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                                        .clickable { selectedCategory = if (selectedCategory == cat.third) null else cat.third }
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier.size(36.dp).background(lavender.copy(alpha = 0.12f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(cat.second, null, tint = lavender, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(cat.first, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("₹${String.format(Locale.getDefault(), "%,.0f", amt)}", color = Color.Gray, fontSize = 10.sp)
                                    }
                                }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (selectedCategory != null) {
                item {
                    Spacer(modifier = Modifier.height(32.dp))
                    Text("Payment History: $selectedCategory", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                }
                
                if (categoryTransactions.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                            Text("No transactions found in this category.", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                } else {
                    items(categoryTransactions) { tx ->
                        val isIncome = tx.type.equals("Income", true) || tx.type.equals("Savings", true)
                        TransactionItem(tx.desc, "${if(isIncome) "+" else "-"}₹${tx.amount}", tx.category, tx.date, if(isIncome) lavender else Color.Red, tx.bank, isLightMode)
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(100.dp))
            }
        }
    }
}

@Composable
fun IntruderLogsTab(isLightMode: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF151515)
    val lavender = Color(0xFFB19CD9)
    
    var expandedIndex by remember { mutableIntStateOf(-1) }
    var intruderPhotos by remember { mutableStateOf(listOf<File>()) }
    
    LaunchedEffect(Unit) {
        intruderPhotos = IntruderManager.getCapturedPhotos(context)
        SecureStorage.setHasNewIntruders(false)
    }

    Column(modifier = Modifier.fillMaxSize().background(if (isLightMode) Color.White else Color.Black)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = textColor)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text("Security Logs", color = textColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            if (intruderPhotos.isNotEmpty()) {
                TextButton(onClick = { 
                    intruderPhotos.forEach { IntruderManager.deletePhoto(it) }
                    intruderPhotos = emptyList()
                }) {
                    Text("Clear All", color = Color.Red)
                }
            }
        }

        if (intruderPhotos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.VerifiedUser, null, tint = lavender.copy(alpha = 0.3f), modifier = Modifier.size(80.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Safe Haven", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("No unauthorized access attempts detected.", color = Color.Gray, fontSize = 14.sp)
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                items(intruderPhotos.size) { index ->
                    val file = intruderPhotos[index]
                    val isExpanded = expandedIndex == index
                    val timestamp = file.name.removePrefix("intruder_").removeSuffix(".jpg").toLongOrNull() ?: file.lastModified()
                    val dateFormatted = SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault()).format(Date(timestamp))

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .animateContentSize(),
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        shape = RoundedCornerShape(24.dp),
                        onClick = { expandedIndex = if (isExpanded) -1 else index }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(40.dp).background(Color.Red.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Security, null, tint = Color.Red, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(Modifier.width(16.dp))
                                    Column {
                                        Text("Failed Attempt", color = Color.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(dateFormatted, color = textColor, fontSize = 14.sp)
                                    }
                                }
                                Icon(if(isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = Color.Gray)
                            }
                            
                            if (isExpanded) {
                                Spacer(modifier = Modifier.height(16.dp))
                                AsyncImage(
                                    model = file,
                                    contentDescription = "Intruder",
                                    modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(16.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        IntruderManager.deletePhoto(file)
                                        intruderPhotos = intruderPhotos.filter { it != file }
                                        expandedIndex = -1
                                    },
                                    modifier = Modifier.align(Alignment.End),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(alpha = 0.1f), contentColor = Color.Red),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Delete Log")
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(100.dp)) }
            }
        }
    }
}

@Composable
fun CalendarTab(transactions: List<TransactionItemData>, isLightMode: Boolean, onBack: () -> Unit) {
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF151515)
    val lavender = Color(0xFFB19CD9)
    
    val calendar = Calendar.getInstance()
    val monthName = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(calendar.time)
    
    val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    calendar.set(Calendar.DAY_OF_MONTH, 1)
    val firstDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK) // 1=Sun, 2=Mon
    
    val dailySpending = remember(transactions) {
        val map = mutableMapOf<Int, Double>()
        val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        val cal = Calendar.getInstance()
        val curMonth = cal.get(Calendar.MONTH)
        val curYear = cal.get(Calendar.YEAR)
        
        transactions.filter { it.type.equals("Expense", true) }.forEach { tx ->
            try {
                val d = sdf.parse(tx.date) ?: return@forEach
                cal.time = d
                if (cal.get(Calendar.MONTH) == curMonth && cal.get(Calendar.YEAR) == curYear) {
                    val day = cal.get(Calendar.DAY_OF_MONTH)
                    map[day] = (map[day] ?: 0.0) + (tx.amount.toDoubleOrNull() ?: 0.0)
                }
            } catch (e: Exception) {}
        }
        map
    }

    Column(modifier = Modifier.fillMaxSize().background(if (isLightMode) Color.White else Color.Black)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = textColor)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text("Spend Calendar", color = textColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cardBg), shape = RoundedCornerShape(24.dp)) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            Text(monthName, color = textColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                                Text(it, color = Color.Gray, fontSize = 12.sp, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        // Calendar Grid
                        var currentDay = 1
                        for (week in 0 until 6) {
                            if (currentDay > daysInMonth) break
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                for (dayOfWeek in 1..7) {
                                    if ((week == 0 && dayOfWeek < firstDayOfWeek) || currentDay > daysInMonth) {
                                        Spacer(modifier = Modifier.width(40.dp))
                                    } else {
                                        val spend = dailySpending[currentDay] ?: 0.0
                                        val dotColor = when {
                                            spend > 1500 -> Color.Red
                                            spend > 500 -> Color(0xFFF59E0B) // Yellow
                                            spend > 0 -> Color(0xFF10B981) // Green
                                            else -> Color.Transparent
                                        }
                                        
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(40.dp)) {
                                            Box(modifier = Modifier.size(32.dp).background(if(dotColor != Color.Transparent) dotColor.copy(alpha = 0.05f) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                                                Text("$currentDay", color = textColor, fontSize = 14.sp)
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Box(modifier = Modifier.size(6.dp).background(dotColor, CircleShape))
                                        }
                                        currentDay++
                                    }
                                }
                            }
                        }
                    }
                }
            }
            
            item {
                Spacer(modifier = Modifier.height(32.dp))
                Text("Legend", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendItem("Low (<₹500)", Color(0xFF10B981), textColor)
                    LegendItem("Moderate", Color(0xFFF59E0B), textColor)
                    LegendItem("High (>₹1500)", Color.Red, textColor)
                }
            }
        }
    }
}

@Composable
fun LegendItem(label: String, color: Color, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(label, color = textColor, fontSize = 11.sp)
    }
}

@Composable
fun AdvancedAnalyticsTab(transactions: List<TransactionItemData>, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    val pageBg = if (isLightMode) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val cardBg = if (isLightMode) Color.White else Color(0xFF1E293B)
    val primary = if (isLightMode) Color(0xFF6366F1) else Color(0xFF8B5CF6)
    val context = LocalContext.current
    
    var selectedPeriod by remember { mutableStateOf("THIS_MONTH") }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    
    val (periodLabel, periodData) = getPeriodData(transactions, selectedPeriod)
    
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .padding(vertical = 16.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Budgeting", color = textColor, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Analytics", color = Color.Gray, fontSize = 14.sp)
                    }
                    IconButton(onClick = { showSaveDialog = true }, modifier = Modifier.size(42.dp).background(cardBg, RoundedCornerShape(14.dp))) {
                        Icon(Icons.Default.FileDownload, contentDescription = "Save", tint = primary)
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                
                PeriodSelector(selectedPeriod, onPeriodChange = { selectedPeriod = it }, isLightMode = isLightMode, textColor = textColor, primary = primary, cardBg = cardBg)
                
                Spacer(modifier = Modifier.height(20.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(30.dp),
                    colors = CardDefaults.cardColors(containerColor = if (isLightMode) Color(0xFFEFF6FF) else Color(0xFF111827))
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(periodLabel, color = Color.Gray, fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("₹${String.format(Locale.getDefault(), "%,.0f", periodData["budgetAmount"] ?: 15000.0)}", color = textColor, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date()), color = Color.Gray, fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Expense", color = Color.Gray, fontSize = 12.sp)
                                Text("₹${String.format(Locale.getDefault(), "%,.0f", periodData["totalExpense"] ?: 0.0)}", color = primary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        val progress = ((periodData["totalExpense"] as? Double) ?: 0.0) / ((periodData["budgetAmount"] as? Double) ?: 1.0)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(12.dp)
                                .background(Color.Gray.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress.toFloat().coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .background(primary, RoundedCornerShape(12.dp))
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            SummaryMetric("Budget", "₹${String.format(Locale.getDefault(), "%,.0f", periodData["budgetAmount"] ?: 15000.0)}", Color(0xFF3B82F6), isLightMode)
                            SummaryMetric("Expense", "-₹${String.format(Locale.getDefault(), "%,.0f", periodData["totalExpense"] ?: 0.0)}", Color(0xFFEF4444), isLightMode)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Top Categories", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("View all", color = primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    @Suppress("UNCHECKED_CAST")
                    val topCategories = (periodData["topCategories"] as? List<Pair<String, Double>>) ?: emptyList()
                    topCategories.forEachIndexed { index, pair ->
                        CategorySummaryCard(
                            title = pair.first,
                            amount = pair.second,
                            percentChange = when (index) {
                                0 -> 2.34
                                1 -> -34.0
                                else -> 5.2
                            },
                            isPositive = index != 1,
                            background = if (isLightMode) Color.White else Color(0xFF111827),
                            tint = listOf(Color(0xFF0EA5E9), Color(0xFFF97316), Color(0xFF8B5CF6))[index % 3],
                            isLightMode = isLightMode
                        )
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Highest Expenses", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("View all", color = primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Column(modifier = Modifier.fillMaxWidth()) {
                    @Suppress("UNCHECKED_CAST")
                    val topExpenses = (periodData["topExpenses"] as? List<TransactionItemData>) ?: emptyList()
                    if (topExpenses.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                            Text("No expenses found", color = Color.Gray, fontSize = 14.sp)
                        }
                    } else {
                        topExpenses.forEach { tx ->
                            ExpenseRow(tx = tx, isLightMode = isLightMode)
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(40.dp))
            }
        }
    }
    
    if (showSaveDialog) {
        SaveAnalyticsDialog(
            period = selectedPeriod,
            periodLabel = periodLabel,
            onDismiss = { showSaveDialog = false },
            onSave = { fileName ->
                val summary = buildAnalyticsSummary(fileName, periodLabel, periodData)
                Toast.makeText(context, "Analysis saved: $fileName", Toast.LENGTH_SHORT).show()
                showSaveDialog = false
                saveName = ""
            },
            isLightMode = isLightMode
        )
    }
}

@Composable
fun PeriodSelector(
    selectedPeriod: String,
    onPeriodChange: (String) -> Unit,
    isLightMode: Boolean,
    textColor: Color,
    primary: Color,
    cardBg: Color
) {
    val periods = listOf(
        "THIS_MONTH" to "This Month",
        "LAST_6_MONTHS" to "Last 6 Months",
        "THIS_YEAR" to "This Year",
        "LAST_YEAR" to "Last Year"
    )
    
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(periods) { (periodKey, periodLabel) ->
            val isSelected = selectedPeriod == periodKey
            Card(
                modifier = Modifier
                    .clickable { onPeriodChange(periodKey) }
                    .then(if (isSelected) Modifier else Modifier),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) primary else cardBg
                ),
                border = if (isSelected) null else BorderStroke(1.dp, Color.Gray.copy(alpha = 0.2f))
            ) {
                Text(
                    periodLabel,
                    color = if (isSelected) Color.White else textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

fun getPeriodData(transactions: List<TransactionItemData>, period: String): Pair<String, Map<String, Any>> {
    val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    val cal = Calendar.getInstance()
    val now = Calendar.getInstance()
    
    val (startDate, endDate, label) = when (period) {
        "THIS_MONTH" -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            Triple(cal.time, now.time, "This Month")
        }
        "LAST_6_MONTHS" -> {
            cal.add(Calendar.MONTH, -6)
            Triple(cal.time, now.time, "Last 6 Months")
        }
        "THIS_YEAR" -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.MONTH, 0)
            Triple(cal.time, now.time, "This Year")
        }
        "LAST_YEAR" -> {
            cal.add(Calendar.YEAR, -1)
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.MONTH, 0)
            val endYearCal = Calendar.getInstance().apply { add(Calendar.YEAR, -1); set(Calendar.DAY_OF_MONTH, 31); set(Calendar.MONTH, 11) }
            Triple(cal.time, endYearCal.time, "Last Year")
        }
        else -> Triple(now.time, now.time, "Unknown")
    }
    
    val periodCal = Calendar.getInstance()
    val expenseData = transactions.filter { it.type.equals("Expense", true) }.filter { tx ->
        try {
            val d = sdf.parse(tx.date) ?: return@filter false
            periodCal.time = d
            !periodCal.before(startDate) && !periodCal.after(endDate)
        } catch (e: Exception) {
            false
        }
    }
    
    val totalExpense = expenseData.sumOf { it.amount.toDoubleOrNull() ?: 0.0 }
    val budgetAmount = maxOf(totalExpense * 1.5, 15000.0)
    
    val grouped = expenseData.groupBy { it.category }
        .mapValues { it.value.sumOf { tx -> tx.amount.toDoubleOrNull() ?: 0.0 } }
        .toList()
        .sortedByDescending { it.second }
    
    val topCategories = grouped.take(3).ifEmpty {
        listOf("Business" to 12432.0, "Electricity" to 432.0, "Travel" to 832.0)
    }
    
    val topExpenses = expenseData.sortedByDescending { it.amount.toDoubleOrNull() ?: 0.0 }.take(3)
    
    return label to mapOf(
        "totalExpense" to totalExpense,
        "budgetAmount" to budgetAmount,
        "topCategories" to topCategories,
        "topExpenses" to topExpenses,
        "allCategories" to grouped
    )
}

fun buildAnalyticsSummary(fileName: String, period: String, data: Map<String, Any>): String {
    val sb = StringBuilder()
    sb.append("=== Analytics Report ===\n")
    sb.append("Name: $fileName\n")
    sb.append("Period: $period\n")
    sb.append("Total Expense: ₹${data["totalExpense"]}\n")
    sb.append("Budget: ₹${data["budgetAmount"]}\n")
    @Suppress("UNCHECKED_CAST")
    val categories = data["allCategories"] as? List<Pair<String, Double>> ?: emptyList()
    sb.append("\nCategory Breakdown:\n")
    categories.forEach { (cat, amount) ->
        sb.append("  - $cat: ₹$amount\n")
    }
    return sb.toString()
}

@Composable
fun SaveAnalyticsDialog(
    period: String,
    periodLabel: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    isLightMode: Boolean
) {
    var fileName by remember { mutableStateOf("Analytics_$period") }
    val textColor = if (isLightMode) Color.Black else Color.White
    val bgColor = if (isLightMode) Color.White else Color(0xFF1E293B)
    
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = bgColor,
        title = { Text("Save Analytics Report", color = textColor) },
        text = {
            Column {
                Text("Period: $periodLabel", color = Color.Gray, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Report Name") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedLabelColor = Color(0xFF8B5CF6)
                    )
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(fileName) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))) {
                Text("Save", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.Gray)
            }
        }
    )
}

@Composable
fun RowScope.SummaryMetric(label: String, value: String, dotColor: Color, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    Card(
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = if (isLightMode) Color.White else Color(0xFF111827))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, color = Color.Gray, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(value, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(dotColor, CircleShape)
            )
        }
    }
}

@Composable
fun RowScope.CategorySummaryCard(title: String, amount: Double, percentChange: Double, isPositive: Boolean, background: Color, tint: Color, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    Card(
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = background),
        border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.08f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(tint.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.TrendingUp, contentDescription = null, tint = tint)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(title, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            Text("₹${String.format(Locale.getDefault(), "%,.0f", amount)}", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .background(if (isPositive) Color(0xFFDCFCE7) else Color(0xFFFEE2E2), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPositive) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        contentDescription = null,
                        tint = if (isPositive) Color(0xFF16A34A) else Color(0xFFDC2626),
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("${if (isPositive) "${String.format(Locale.getDefault(), "%.2f", percentChange)}%" else "${String.format(Locale.getDefault(), "%.0f", abs(percentChange))}%"}", color = if (isPositive) Color(0xFF16A34A) else Color(0xFFDC2626), fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun ExpenseRow(tx: TransactionItemData, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    val bg = if (isLightMode) Color.White else Color(0xFF111827)
    val amountText = "-₹${tx.amount}"
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.08f))
    ) {
        Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Color(0xFFF8FAFC), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFF6366F1))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(tx.desc, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(tx.category, color = Color.Gray, fontSize = 12.sp)
            }
            Text(amountText, color = Color(0xFFEF4444), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun AnalyticsTrendChart(data: List<Double>, labels: List<String>, lineColor: Color, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (isLightMode) Color.White else Color(0xFF141414)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Expense trend", color = textColor, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(12.dp))
            Canvas(modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
            ) {
                val maxValue = data.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
                val path = Path()
                if (data.size > 1) {
                    val stepX = size.width / (data.size - 1)
                    data.forEachIndexed { index, value ->
                        val x = stepX * index
                        val y = size.height - (value / maxValue * size.height).toFloat()
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = lineColor, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
                    data.forEachIndexed { index, value ->
                        val x = (size.width / (data.size - 1)) * index
                        val y = size.height - (value / maxValue * size.height).toFloat()
                        drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                labels.forEach { label ->
                    Text(label, color = Color.Gray, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun RowScope.AnalyticsOptionCard(title: String, value: String, subtitle: String, color: Color, iconTint: Color, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    Card(
        modifier = Modifier.weight(1f),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Text(title, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(iconTint.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(value, color = textColor, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(modifier = Modifier.height(6.dp))
            Text(subtitle, color = Color.Gray, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PortfolioSummaryCard(isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF151515)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Portfolio", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Asset distribution", color = Color.Gray, fontSize = 12.sp)
                }
                Icon(Icons.Default.PieChart, contentDescription = null, tint = Color(0xFF8B5CF6))
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PortfolioItem("Employment", "₹37k", Color(0xFFBEE3F8), textColor)
                PortfolioItem("SIPP", "₹25k", Color(0xFFFDCFE8), textColor)
                PortfolioItem("Other", "₹6k", Color(0xFFD8E8E2), textColor)
            }
        }
    }
}

@Composable
fun RowScope.PortfolioItem(label: String, amount: String, bgColor: Color, textColor: Color) {
    Column(
        modifier = Modifier
            .weight(1f)
            .background(bgColor, RoundedCornerShape(16.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(label, color = textColor.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.height(8.dp))
        Text(amount, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun CategoryPieChart(grouped: List<Pair<String, Double>>, colors: List<Color>, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF151515)
    val total = grouped.sumOf { it.second }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text("Category Breakdown", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Canvas(modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
            ) {
                val center = Offset(size.width / 2, size.height / 2)
                val radius = minOf(size.width, size.height) / 2 * 0.8f
                var startAngle = -90f

                grouped.forEachIndexed { index, pair ->
                    val sweepAngle = if (total > 0) (pair.second / total * 360f).toFloat() else 0f
                    if (sweepAngle > 0) {
                        drawArc(
                            color = colors[index % colors.size],
                            startAngle = startAngle,
                            sweepAngle = sweepAngle,
                            useCenter = true,
                            topLeft = Offset(center.x - radius, center.y - radius),
                            size = Size(radius * 2, radius * 2)
                        )
                        startAngle += sweepAngle
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Column {
                grouped.forEachIndexed { index, pair ->
                    val percentage = if (total > 0) (pair.second / total * 100) else 0.0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(12.dp).background(colors[index % colors.size], CircleShape))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(pair.first, color = textColor, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("${String.format(Locale.getDefault(), "%.1f", percentage)}%", color = Color.Gray, fontSize = 12.sp)
                    }
                    if (index < grouped.size - 1) Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
fun TransactionsTab(transactions: List<TransactionItemData>, isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        item {
            Text("All Transactions", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(16.dp))
        }
        items(transactions.size) { index ->
            val tx = transactions[transactions.size - 1 - index]
            val isIncome = tx.type.equals("Income", true) || tx.type.equals("Savings", true)
            val amountStr = if (isIncome) "+₹${tx.amount}" else "-₹${tx.amount}"
            val lavender = Color(0xFFB19CD9)
            val color = if (tx.type.equals("Expense", true)) Color.Red else lavender
            TransactionItem(tx.desc, amountStr, tx.category, tx.date, color, tx.bank, isLightMode)
        }
    }
}

@Composable
fun SettingsTab(
    isLightMode: Boolean,
    onThemeToggle: (Boolean) -> Unit,
    onChangePasswordClick: () -> Unit,
    onChangeServerClick: () -> Unit,
    onSyncSmsClick: () -> Unit,
    onWipeDataClick: () -> Unit
) {
    var expenseLimit by remember { mutableStateOf(SecureStorage.getExpenseLimit()) }
    var savingsGoal by remember { mutableStateOf(SecureStorage.getSavingsGoal()) }
    var myUpiId by remember { mutableStateOf(SecureStorage.getMyUpiId()) }
    val lavender = Color(0xFFB19CD9)
    val textColor = if (isLightMode) Color.Black else Color.White
    val localContext = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp).verticalScroll(rememberScrollState())) {
        val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF151515)
        Text("Financial Settings", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Light Theme", color = textColor)
            Switch(
                checked = isLightMode,
                onCheckedChange = onThemeToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = lavender,
                    checkedTrackColor = lavender.copy(alpha = 0.5f)
                )
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            OutlinedTextField(
                value = expenseLimit,
                onValueChange = { expenseLimit = it },
                label = { Text("Expense Limit (₹)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor,
                    focusedLabelColor = lavender,
                    unfocusedLabelColor = Color.Gray
                )
            )
            OutlinedTextField(
                value = savingsGoal,
                onValueChange = { savingsGoal = it },
                label = { Text("Savings Goal (₹)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor,
                    focusedLabelColor = lavender,
                    unfocusedLabelColor = Color.Gray
                )
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = myUpiId,
            onValueChange = { myUpiId = it },
            label = { Text("My UPI ID") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = textColor,
                unfocusedTextColor = textColor,
                focusedLabelColor = lavender,
                unfocusedLabelColor = Color.Gray
            )
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                SecureStorage.setExpenseLimit(expenseLimit)
                SecureStorage.setSavingsGoal(savingsGoal)
                SecureStorage.setMyUpiId(myUpiId)
                Toast.makeText(localContext, "Saved!", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = lavender),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Save Settings", color = Color.Black)
        }
        Spacer(modifier = Modifier.height(32.dp))
        Text("Security & Tools", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onChangePasswordClick, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = cardBg), shape = RoundedCornerShape(12.dp)) {
            Text("Change Password Time", color = textColor)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = onChangeServerClick, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = cardBg), shape = RoundedCornerShape(12.dp)) {
            val currentIp = SecureStorage.getServerUrl().removePrefix("http://").removeSuffix(":8000")
            Text("Edit Server IP ($currentIp)", color = textColor)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = {
            onSyncSmsClick() // Now triggers Cloud Sync
            Toast.makeText(localContext, "Syncing real data from server...", Toast.LENGTH_SHORT).show()
        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = cardBg), shape = RoundedCornerShape(12.dp)) {
            Text("Sync with Cloud Server", color = lavender)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onWipeDataClick,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444).copy(alpha = 0.2f), contentColor = Color(0xFFEF4444)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("WIPE ALL DATA", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun TransactionItem(
    desc: String,
    amount: String,
    category: String,
    date: String,
    amountColor: Color,
    bank: String = "Unknown",
    isLightMode: Boolean = false
) {
    val lavender = Color(0xFFB19CD9)
    val textColor = if (isLightMode) Color.Black else Color.White
    val categoryColors = listOf(lavender, Color(0xFFF59E0B), Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFEC4899))
    val bg = categoryColors[kotlin.math.abs(category.hashCode()) % categoryColors.size]
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(bg.copy(alpha = 0.12f), CircleShape)
                    .border(0.5.dp, bg.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(category.take(1).uppercase(), color = bg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(desc, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val metaInfo = "$date • $category" + (if (bank != "Unknown" && bank.isNotBlank()) " • $bank" else "")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(metaInfo, color = Color.Gray, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (bank != "Unknown" && bank.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .background(lavender.copy(alpha = 0.08f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text("AUTO", color = lavender, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Text(amount, color = if (amount.startsWith("+")) lavender else amountColor, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp), maxLines = 1)
    }
}

@Composable
fun ServerSettingsDialog(onDismiss: () -> Unit, currentUrl: String, onSave: (String) -> Unit) {
    var url by remember { mutableStateOf(currentUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = Color.White,
        title = { Text("Server Settings") },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter backend URL (e.g. http://192.168.1.5:8000)", color = Color.Gray, fontSize = 12.sp)
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    placeholder = { Text("http://192.168.x.x:8000") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFFB19CD9), unfocusedBorderColor = Color.Gray)
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(url) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB19CD9))) {
                Text("Save", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.Gray)
            }
        }
    )
}

@Composable
fun ChatTab(
    chatHistory: JSONArray,
    isLoading: Boolean,
    isLightMode: Boolean,
    onSendMessage: (String) -> Unit
) {
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF151515)
    val lavender = Color(0xFFB19CD9)
    var userMessage by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(chatHistory.length()) {
        if (chatHistory.length() > 0) {
            listState.animateScrollToItem(chatHistory.length() - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(if (isLightMode) Color.White else Color.Black)) {
        Box(
            modifier = Modifier.fillMaxWidth().height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            NimbusCharacter(score = 85) // Demo score
            Column(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nimbus", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("AI Financial Assistant", color = Color.Gray, fontSize = 12.sp)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            if (chatHistory.length() == 0) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        Text("Ask Nimbus anything about your spending!", color = Color.Gray, textAlign = TextAlign.Center)
                    }
                }
            }

            items(chatHistory.length()) { index ->
                val msg = chatHistory.getJSONObject(index)
                val isUser = msg.getString("role") == "user"
                ChatBubble(
                    content = msg.getString("content"),
                    isUser = isUser,
                    isLightMode = isLightMode,
                    lavender = lavender,
                    textColor = textColor
                )
            }

            if (isLoading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = lavender)
                        Spacer(Modifier.width(8.dp))
                        Text("Nimbus is thinking...", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }

        // Input Area
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = cardBg,
            tonalElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(16.dp).navigationBarsPadding().imePadding(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = userMessage,
                    onValueChange = { userMessage = it },
                    placeholder = { Text("Ask about your budget...") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedBorderColor = lavender,
                        unfocusedBorderColor = Color.Gray,
                        focusedLabelColor = lavender
                    )
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (userMessage.isNotBlank()) {
                            onSendMessage(userMessage)
                            userMessage = ""
                        }
                    },
                    modifier = Modifier.background(lavender, CircleShape).size(48.dp)
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Send", tint = Color.Black)
                }
            }
        }
    }
}

@Composable
fun ChatBubble(content: String, isUser: Boolean, isLightMode: Boolean, lavender: Color, textColor: Color) {
    val bubbleBg = if (isUser) lavender else (if (isLightMode) Color(0xFFE5E5EA) else Color(0xFF2C2C2E))
    val align = if (isUser) Alignment.End else Alignment.Start
    val shape = if (isUser) RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
        Surface(
            color = bubbleBg,
            shape = shape,
            tonalElevation = 2.dp
        ) {
            Text(
                text = content,
                color = if (isUser) Color.Black else textColor,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                fontSize = 15.sp
            )
        }
    }
}

@Composable
fun ThreeDBarChart(
    data: List<Double>,
    maxVal: Double,
    barColor: Color,
    isLightMode: Boolean,
    labels: List<String>
) {
    val labelsToUse = labels.take(4)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .padding(top = 20.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        data.forEachIndexed { index, value ->
            val animatedHeight = animateFloatAsState(
                targetValue = if (maxVal > 0) (value / maxVal).toFloat().coerceIn(0.05f, 1f) else 0.05f,
                animationSpec = tween(1000),
                label = "barHeight"
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.width(56.dp).height(160.dp), contentAlignment = Alignment.BottomCenter) {
                    IsometricBar(
                        heightPercent = 1f,
                        color = if (isLightMode) Color.LightGray.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
                        width = 44.dp
                    )
                    IsometricBar(
                        heightPercent = animatedHeight.value,
                        color = barColor,
                        width = 44.dp
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(labelsToUse.getOrElse(index) { "W${index+1}" }, color = Color.Gray, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun IsometricBar(heightPercent: Float, color: Color, width: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.width(width).fillMaxHeight(heightPercent)) {
        val w = size.width
        val h = size.height
        val skew = w * 0.4f
        drawRect(color = color, topLeft = Offset(0f, skew), size = Size(w - skew, h - skew))
        val topPath = Path().apply {
            moveTo(0f, skew)
            lineTo(skew, 0f)
            lineTo(w, 0f)
            lineTo(w - skew, skew)
            close()
        }
        drawPath(topPath, color.copy(alpha = 0.9f))
        val sidePath = Path().apply {
            moveTo(w - skew, skew)
            lineTo(w, 0f)
            lineTo(w, h - skew)
            lineTo(w - skew, h)
            close()
        }
        drawPath(sidePath, color.copy(alpha = 0.7f))
    }
}

@Composable
fun SubTabSwitcher(selected: String, onSelect: (String) -> Unit, isLightMode: Boolean) {
    val bgColor = if (isLightMode) Color(0xFFE0E0E0).copy(alpha = 0.5f) else Color(0xFF1A1A1A)
    val textColor = if (isLightMode) Color.Black else Color.White
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .background(bgColor, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        val tabs = listOf("Income", "Expenses", "Savings")
        tabs.forEach { tab ->
            val isSelected = selected == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(
                        if (isSelected) (if (isLightMode) Color.White else Color(0xFF2D2D2D)) else Color.Transparent,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelect(tab) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tab,
                    color = if (isSelected) textColor else Color.Gray,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun FixedChargesSection(isLightMode: Boolean) {
    val textColor = if (isLightMode) Color.Black else Color.White
    val cardBg = if (isLightMode) Color(0xFFF0F0F5) else Color(0xFF1A1A1A)
    val fixedCharges = listOf(
        FixedChargeItem("Netflix", "https://upload.wikimedia.org/wikipedia/commons/f/ff/Netflix-new-icon.png", Color(0xFFE50914), null),
        FixedChargeItem("Amazon", "https://upload.wikimedia.org/wikipedia/commons/d/de/Amazon_icon.png", Color(0xFF00A8E1), null),
        FixedChargeItem("Gemini", "https://uxwing.com/wp-content/themes/uxwing/download/brands-and-social-media/google-gemini-icon.png", Color(0xFF4285F4), null),
        FixedChargeItem("Figma", "https://logospng.org/download/figma/logo-figma-icon-256.png", Color(0xFFF24E1E), null),
        FixedChargeItem("Spotify", "", Color(0xFF1DB954), R.drawable.ic_spotify)
    )
    
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Fixed Monthly Charges", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            fixedCharges.forEach { (name, logoUrl, brandColor, drawableRes) ->
                Card(
                    modifier = Modifier.width(130.dp).clickable { },
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, brandColor.copy(alpha = 0.2f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(brandColor.copy(alpha = 0.1f), CircleShape)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (drawableRes != null) {
                                Image(
                                    painter = painterResource(id = drawableRes),
                                    contentDescription = name,
                                    modifier = Modifier.size(40.dp),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                AsyncImage(model = logoUrl, contentDescription = name, modifier = Modifier.size(40.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(name, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("Active", color = brandColor, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}