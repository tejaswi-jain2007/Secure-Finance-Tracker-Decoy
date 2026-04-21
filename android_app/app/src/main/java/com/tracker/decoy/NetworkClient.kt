package com.tracker.decoy

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Scanner

object NetworkClient {
    private const val TAG = "NetworkClient"

    suspend fun getTransactions(): String = withContext(Dispatchers.IO) {
        val baseUrl = SecureStorage.getServerUrl()
        val token = SecureStorage.getAccessToken()
        
        try {
            val url = URL("$baseUrl/transactions?limit=200")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")

            if (conn.responseCode == 200) {
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                Log.d(TAG, "Raw transactions response: $response")
                val json = JSONObject(response)
                return@withContext json.getJSONArray("transactions").toString()
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }
                Log.e(TAG, "Error fetching transactions: ${conn.responseCode} - $err")
                return@withContext "[]"
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fetch failed", e)
            return@withContext "[]"
        }
    }

    suspend fun getAnalyticsSummary(): JSONObject? = withContext(Dispatchers.IO) {
        val baseUrl = SecureStorage.getServerUrl()
        val token = SecureStorage.getAccessToken()
        
        try {
            val url = URL("$baseUrl/analytics/summary")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("Authorization", "Bearer $token")
            
            if (conn.responseCode == 200) {
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                return@withContext JSONObject(response)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Analytics fetch failed", e)
        }
        return@withContext null
    }

    suspend fun sendChatMessage(message: String, history: JSONArray): String = withContext(Dispatchers.IO) {
        val baseUrl = SecureStorage.getServerUrl()
        val token = SecureStorage.getAccessToken()
        
        try {
            val url = URL("$baseUrl/chat")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true

            val payload = JSONObject().apply {
                put("message", message)
                put("history", history)
            }

            conn.outputStream.use { it.write(payload.toString().toByteArray()) }

            if (conn.responseCode == 200) {
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                return@withContext JSONObject(response).getString("reply")
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }
                Log.e(TAG, "Chat error: $err")
                return@withContext "Sorry, Nimbus is having trouble connecting to the cloud."
            }
        } catch (e: Exception) {
            Log.e(TAG, "Chat failed", e)
            return@withContext "Error: ${e.localizedMessage}"
        }
    }

    suspend fun uploadPdf(context: Context, fileUri: Uri): JSONObject? = withContext(Dispatchers.IO) {
        val baseUrl = SecureStorage.getServerUrl()
        val token = SecureStorage.getAccessToken()
        val boundary = "Boundary-${System.currentTimeMillis()}"

        try {
            val url = URL("$baseUrl/upload/pdf")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.doOutput = true
            conn.setChunkedStreamingMode(0) 

            val out = conn.outputStream
            val header = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"statement.pdf\"\r\nContent-Type: application/pdf\r\n\r\n"
            out.write(header.toByteArray())
            
            context.contentResolver.openInputStream(fileUri)?.use { input ->
                input.copyTo(out)
            }
            
            val footer = "\r\n--$boundary--\r\n"
            out.write(footer.toByteArray())
            out.flush()
            out.close()

            if (conn.responseCode == 201 || conn.responseCode == 200) {
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                return@withContext JSONObject(response)
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }
                Log.e(TAG, "Upload failed [${conn.responseCode}]: $err")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Upload Exception", e)
        }
        return@withContext null
    }
}
