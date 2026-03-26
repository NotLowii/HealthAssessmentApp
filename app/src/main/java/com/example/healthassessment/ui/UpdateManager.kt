package com.example.healthassessment.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.widget.TextView
import com.example.healthassessment.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class UpdateManager(private val context: Context) {

    private val UPDATE_JSON_URL = "https://raw.githubusercontent.com/NotLowii/app_update_validation/main/update.json"

    fun checkForUpdates() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val client = OkHttpClient()
                // ✨ ADDED CACHE BUSTER: Prevents GitHub from sending old cached data
                val request = Request.Builder()
                    .url("$UPDATE_JSON_URL?t=${System.currentTimeMillis()}")
                    .build()

                val response = client.newCall(request).execute()
                val jsonString = response.body?.string()

                if (!jsonString.isNullOrEmpty() && response.isSuccessful) {
                    val jsonObject = JSONObject(jsonString)
                    val serverVersionCode = jsonObject.optInt("version_code", 0)
                    val serverVersionName = jsonObject.optString("version_name", "1.0.0")
                    val downloadUrl = jsonObject.optString("download_url", "")

                    val currentVersionCode = context.packageManager
                        .getPackageInfo(context.packageName, 0).versionCode

                    // LOG FOR DEBUGGING (Check Logcat for "UpdateCheck")
                    android.util.Log.d("UpdateCheck", "Local: $currentVersionCode, Server: $serverVersionCode")

                    if (serverVersionCode > currentVersionCode && downloadUrl.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            showUpdateDialog(downloadUrl, serverVersionName)
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("UpdateCheck", "Failed to check for updates", e)
            }
        }
    }

    private fun showUpdateDialog(downloadUrl: String, versionName: String) {
        if (context is Activity && (context.isFinishing || context.isDestroyed)) return

        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_update_app, null)
        val tvVersion = dialogView.findViewById<TextView>(R.id.tvUpdateVersion)
        tvVersion.text = "Version $versionName is now available."

        val dialog = MaterialAlertDialogBuilder(context)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnUpdateNow).setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
            context.startActivity(intent)
        }

        dialog.setOnKeyListener { _, keyCode, _ ->
            keyCode == android.view.KeyEvent.KEYCODE_BACK
        }

        dialog.show()
    }
}