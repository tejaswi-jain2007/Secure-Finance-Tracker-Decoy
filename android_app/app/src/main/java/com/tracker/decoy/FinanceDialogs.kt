package com.tracker.decoy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionDialog(onDismiss: () -> Unit, onAdd: (String, String, String, String) -> Unit, preSelectedCategory: String? = null) {
    var type by remember { mutableStateOf("Expense") }
    var desc by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(preSelectedCategory ?: "General") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = Color.White,
        title = { Text("Add Transaction") },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = type, onValueChange = { type = it },
                    label = { Text("Type (Income/Expense/Savings)", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF10B981), unfocusedBorderColor = Color.Gray, focusedLabelColor = Color(0xFF10B981))
                )
                OutlinedTextField(
                    value = category, onValueChange = { category = it },
                    label = { Text("Category", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF10B981), unfocusedBorderColor = Color.Gray, focusedLabelColor = Color(0xFF10B981))
                )
                OutlinedTextField(
                    value = desc, onValueChange = { desc = it },
                    label = { Text("Description", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF10B981), unfocusedBorderColor = Color.Gray, focusedLabelColor = Color(0xFF10B981))
                )
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it },
                    label = { Text("Amount", color = Color.Gray) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF10B981), unfocusedBorderColor = Color.Gray, focusedLabelColor = Color(0xFF10B981))
                )
            }
        },
        confirmButton = {
            Button(onClick = { onAdd(type, category, desc, amount) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))) {
                Text("Add")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)) {
                Text("Cancel", color = Color.Gray)
            }
        }
    )
}

@Composable
fun PasswordSettingsDialog(onDismiss: () -> Unit, currentPass: String, onSave: (String) -> Unit) {
    var passwordTime by remember { mutableStateOf(currentPass) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = Color.White,
        title = { Text("Security Settings") },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Password Time", color = Color.Gray)
                Text("Set the clock to this time and tap 3 times to unlock", color = Color.Gray, fontSize = 12.sp)
                OutlinedTextField(
                    value = passwordTime, onValueChange = { passwordTime = it },
                    label = { Text("HH:MM", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF10B981), unfocusedBorderColor = Color.Gray, focusedLabelColor = Color(0xFF10B981))
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(passwordTime) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))) {
                Text("Save")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)) {
                Text("Cancel", color = Color.Gray)
            }
        }
    )
}

@Composable
fun LinkAccountDialog(onDismiss: () -> Unit, onLink: (String) -> Unit) {
    var accountName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = Color.White,
        title = { Text("Link Account") },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bank Name or UPI ID", color = Color.Gray)
                OutlinedTextField(
                    value = accountName, onValueChange = { accountName = it },
                    label = { Text("Name", color = Color.Gray) },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF10B981), unfocusedBorderColor = Color.Gray, focusedLabelColor = Color(0xFF10B981))
                )
            }
        },
        confirmButton = {
            Button(onClick = { onLink(accountName) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))) {
                Text("Link")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)) {
                Text("Cancel", color = Color.Gray)
            }
        }
    )
}
