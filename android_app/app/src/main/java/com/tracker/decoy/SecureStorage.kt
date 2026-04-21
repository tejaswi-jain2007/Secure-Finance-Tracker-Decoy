package com.tracker.decoy

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object SecureStorage {
    private lateinit var sharedPreferences: SharedPreferences

    fun init(context: Context) {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
            
        sharedPreferences = EncryptedSharedPreferences.create(
            context,
            "secret_finance_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getServerUrl(): String {
        return sharedPreferences.getString("SERVER_URL", "http://192.168.1.14:8000") ?: "http://192.168.1.14:8000"
    }

    fun setServerUrl(url: String) {
        sharedPreferences.edit().putString("SERVER_URL", url).apply()
    }

    fun getPasswordTime(): String {
        return sharedPreferences.getString("PASSWORD_TIME", "03:33") ?: "03:33"
    }

    fun setPasswordTime(time: String) {
        sharedPreferences.edit().putString("PASSWORD_TIME", time).apply()
    }

    fun getAccessToken(): String? {
        return sharedPreferences.getString("ACCESS_TOKEN", null)
    }

    fun setAccessToken(token: String?) {
        sharedPreferences.edit().putString("ACCESS_TOKEN", token).apply()
    }

    fun getUserEmail(): String? {
        return sharedPreferences.getString("USER_EMAIL", null)
    }

    fun setUserEmail(email: String?) {
        sharedPreferences.edit().putString("USER_EMAIL", email).apply()
    }

    fun getUserId(): String? {
        return sharedPreferences.getString("USER_ID", null)
    }

    fun setUserId(id: String?) {
        sharedPreferences.edit().putString("USER_ID", id).apply()
    }

    fun hasSeenOnboarding(): Boolean {
        return sharedPreferences.getBoolean("HAS_SEEN_ONBOARDING", false)
    }

    fun setSeenOnboarding(seen: Boolean) {
        sharedPreferences.edit().putBoolean("HAS_SEEN_ONBOARDING", seen).apply()
    }

    fun getBiometricDelaySeconds(): Int {
        return sharedPreferences.getInt("BIOMETRIC_DELAY_SECONDS", 2)
    }

    fun setBiometricDelaySeconds(seconds: Int) {
        sharedPreferences.edit().putInt("BIOMETRIC_DELAY_SECONDS", seconds).apply()
    }

    fun getEncryptedData(): String {
        return sharedPreferences.getString("FINANCE_DATA", "[]") ?: "[]"
    }
    
    fun setEncryptedData(dataString: String) {
        sharedPreferences.edit().putString("FINANCE_DATA", dataString).apply()
    }

    fun getClockOffset(): Long {
        return sharedPreferences.getLong("CLOCK_OFFSET", 0L)
    }

    fun setClockOffset(offset: Long) {
        sharedPreferences.edit().putLong("CLOCK_OFFSET", offset).apply()
    }
    
    fun getExpenseLimit(): String {
        return sharedPreferences.getString("EXPENSE_LIMIT", "10000") ?: "10000"
    }

    fun setExpenseLimit(limit: String) {
        sharedPreferences.edit().putString("EXPENSE_LIMIT", limit).apply()
    }

    fun getSavingsGoal(): String {
        return sharedPreferences.getString("SAVINGS_GOAL", "5000") ?: "5000"
    }

    fun setSavingsGoal(goal: String) {
        sharedPreferences.edit().putString("SAVINGS_GOAL", goal).apply()
    }

    fun getMyUpiId(): String {
        return sharedPreferences.getString("MY_UPI_ID", "") ?: ""
    }

    fun setMyUpiId(id: String) {
        sharedPreferences.edit().putString("MY_UPI_ID", id).apply()
    }

    fun is24HourFormat(): Boolean {
        return sharedPreferences.getBoolean("IS_24_HOUR", false)
    }

    fun set24HourFormat(is24Hour: Boolean) {
        sharedPreferences.edit().putBoolean("IS_24_HOUR", is24Hour).apply()
    }

    fun isShowSeconds(): Boolean {
        return sharedPreferences.getBoolean("SHOW_SECONDS", true)
    }

    fun setShowSeconds(show: Boolean) {
        sharedPreferences.edit().putBoolean("SHOW_SECONDS", show).apply()
    }

    fun panicWipe() {
        setAccessToken(null)
        setUserEmail(null)
        setUserId(null)
        MemoryCache.flush()
    }

    fun setHasNewIntruders(has: Boolean) {
        sharedPreferences.edit().putBoolean("HAS_NEW_INTRUDERS", has).apply()
    }

    fun hasNewIntruders(): Boolean {
        return sharedPreferences.getBoolean("HAS_NEW_INTRUDERS", false)
    }

    fun isLightMode(): Boolean {
        return sharedPreferences.getBoolean("IS_LIGHT_MODE", false)
    }

    fun setLightMode(isLight: Boolean) {
        sharedPreferences.edit().putBoolean("IS_LIGHT_MODE", isLight).apply()
    }
}

object MemoryCache {
    var rawFinanceData: String? = null
    fun flush() {
        rawFinanceData = null
    }
}
