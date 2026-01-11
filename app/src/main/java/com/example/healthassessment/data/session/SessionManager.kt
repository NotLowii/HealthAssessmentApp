package com.example.healthassessment.data.session

import android.content.Context

class SessionManager(context: Context) {

    private val prefs = context.getSharedPreferences("health_prefs", Context.MODE_PRIVATE)

    fun saveAuth(token: String, userId: Long) {
        prefs.edit()
            .putString("token", token)
            .putLong("user_id", userId)
            .apply()
    }

    fun getToken(): String? = prefs.getString("token", null)

    fun clear() {
        prefs.edit().clear().apply()
    }
}