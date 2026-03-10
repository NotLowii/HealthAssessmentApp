package com.example.healthassessment.data.session

import android.content.Context

/**
 * Handles persistent storage of authentication tokens and user identifiers.
 */
class SessionManager(context: Context) {

    val prefs = context.getSharedPreferences("health_prefs", Context.MODE_PRIVATE)

    // ✅ NEW: Added this to fix the red error in VerifyOtpActivity
    fun saveAuthToken(token: String) {
        prefs.edit().putString("token", token).apply()
    }

    // ✅ NEW: Added this to fix the red error in VerifyOtpActivity
    // (Accepts Int, converts to Long to match your existing storage)
    fun saveUserId(userId: Long) {
        prefs.edit().putLong("user_id", userId).apply()
    }

    // Existing method (Kept for compatibility with other parts of your app)
    fun saveAuth(token: String, userId: Long) {
        prefs.edit()
            .putString("token", token)
            .putLong("user_id", userId)
            .apply()
    }

    fun saveUserDetails(name: String, email: String) {
        prefs.edit()
            .putString("user_name", name)
            .putString("user_email", email)
            .apply()
    }

    fun getToken(): String? = prefs.getString("token", null)

    /**
     * Return the current user's id or -1 if not logged in.
     */
    fun getUserId(): Long = prefs.getLong("user_id", -1L)

    fun clear() {
        prefs.edit().clear().apply()
    }

    fun isLoggedIn(): Boolean {
        return !getToken().isNullOrEmpty()
    }

    fun clearAuth() {
        prefs.edit().clear().apply()
    }

    // ✅ NEW: Added to support Account Deletion and clean logouts
    fun clearSession() {
        prefs.edit().clear().apply()
    }

    // Constants
    companion object {
        private const val SESSION_TIMEOUT_MS = 30 * 60 * 1000L // 30 Minutes
        private const val KEY_LAST_ACTIVE = "last_active_time"
    }

    // Call this whenever the user does something
    fun updateLastActiveTime() {
        prefs.edit().putLong(KEY_LAST_ACTIVE, System.currentTimeMillis()).apply()
    }

    // Check if the time difference exceeds the limit
    fun isSessionExpired(): Boolean {
        val lastActive = prefs.getLong(KEY_LAST_ACTIVE, 0)
        // If never active (0), session is not expired, just new
        if (lastActive == 0L) return false

        val currentTime = System.currentTimeMillis()
        return (currentTime - lastActive) > SESSION_TIMEOUT_MS
    }
}