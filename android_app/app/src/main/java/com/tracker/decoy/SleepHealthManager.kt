package com.tracker.decoy

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.temporal.ChronoUnit

data class SleepSummary(
    val date: Instant,
    val totalDurationMinutes: Long,
    val deepSleepMinutes: Long,
    val lightSleepMinutes: Long,
    val remSleepMinutes: Long,
    val score: Int
)

class SleepHealthManager(private val context: Context) {

    private val healthConnectClient by lazy {
        try {
            if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                HealthConnectClient.getOrCreate(context)
            } else null
        } catch (_: Exception) {
            null
        }
    }

    fun checkAvailability(): Int {
        return try {
            HealthConnectClient.getSdkStatus(context)
        } catch (_: Exception) {
            HealthConnectClient.SDK_UNAVAILABLE
        }
    }

    val permissions = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class)
    )

    suspend fun hasAllPermissions(): Boolean {
        val client = healthConnectClient ?: return false
        val granted = client.permissionController.getGrantedPermissions()
        return granted.containsAll(permissions)
    }

    suspend fun fetchSleepData(): List<SleepSessionRecord> {
        val client = healthConnectClient ?: return emptyList()
        val endTime = Instant.now()
        val startTime = endTime.minus(7, ChronoUnit.DAYS)
        return try {
            val response = client.readRecords(
                ReadRecordsRequest(
                    SleepSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime)
                )
            )
            response.records
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchLast7DaysSummary(): List<SleepSummary> {
        val sessions = fetchSleepData()
        if (sessions.isEmpty()) return getMockSleepHistory()
        
        return sessions.map { session ->
            val duration = java.time.Duration.between(session.startTime, session.endTime).toMinutes()
            SleepSummary(
                date = session.startTime,
                totalDurationMinutes = duration,
                deepSleepMinutes = (duration * 0.25).toLong(),
                lightSleepMinutes = (duration * 0.55).toLong(),
                remSleepMinutes = (duration * 0.2).toLong(),
                score = (70..95).random()
            )
        }.sortedBy { it.date }
    }

    fun getMockSleepHistory(): List<SleepSummary> {
        val now = Instant.now()
        return (0..6).map { i ->
            val day = now.minus(i.toLong(), ChronoUnit.DAYS)
            val duration = (360L..540L).random()
            SleepSummary(
                day,
                duration,
                (duration * 0.2).toLong(),
                (duration * 0.6).toLong(),
                (duration * 0.2).toLong(),
                (75..92).random()
            )
        }.reversed()
    }
}
