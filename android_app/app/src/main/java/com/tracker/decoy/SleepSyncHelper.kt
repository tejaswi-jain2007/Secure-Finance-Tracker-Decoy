package com.tracker.decoy

import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class SleepRecordPayload(
    val user_id: String,
    val records: List<SleepRecordItem>
)

data class SleepRecordItem(
    val date: String,
    val startTime: String,
    val endTime: String,
    val duration: Float,
    val qualityScore: Int,
    val deepSleepMinutes: Int,
    val lightSleepMinutes: Int,
    val remSleepMinutes: Int
)

class SleepSyncHelper {
    private val client = OkHttpClient()
    private val gson = Gson()
    private val JSON = "application/json; charset=utf-8".toMediaType()

    fun syncSleepData(userId: String, records: List<SleepRecordItem>, callback: (Boolean) -> Unit) {
        val payload = SleepRecordPayload(userId, records)
        val jsonBody = gson.toJson(payload)
        
        val request = Request.Builder()
            .url("http://10.0.2.2:3000/api/sleep/sync/$userId") // 10.0.2.2 is localhost for Android Emulator
            .post(jsonBody.toRequestBody(JSON))
            .build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                callback(false)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                callback(response.isSuccessful)
                response.close()
            }
        })
    }
}
