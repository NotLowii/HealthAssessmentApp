package com.example.healthassessment.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.widget.TextView
import com.example.healthassessment.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class AppUpdateInfo(
    val version_code: Int,
    val download_url: String,
    val version_name: String? = "1.0.0" // Optional: show version name
)

class UpdateManager(private val context: Context) {

    private val UPDATE_JSON_URL = "https://raw.githubusercontent.com/NotLowii/app_update_validation/refs/heads/main/update.json"

    fun checkForUpdates() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val client = OkHttpClient()
                val request = Request.Builder().url(UPDATE_JSON_URL).build()
                val response = client.newCall(request).execute()
                val jsonString = response.body?.string()

                if (jsonString != null) {
                    val updateInfo = Gson().fromJson(jsonString, AppUpdateInfo::class.java)

                    val currentVersionCode = context.packageManager
                        .getPackageInfo(context.packageName, 0).versionCode

                    if (updateInfo.version_code > currentVersionCode) {
                        withContext(Dispatchers.Main) {
                            showUpdateDialog(updateInfo.download_url, updateInfo.version_name ?: "New")
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun showUpdateDialog(downloadUrl: String, versionName: String) {
        // Prevent showing if the Activity is dying
        if (context is Activity && context.isFinishing) return

        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_update_app, null)
        val tvVersion = dialogView.findViewById<TextView>(R.id.tvUpdateVersion)
        tvVersion.text = "Version $versionName is now available."

        val dialog = MaterialAlertDialogBuilder(context, R.style.Material3_MaterialAlertDialog_Rounded)
            .setView(dialogView)
            .setCancelable(false) // 🔒 CRITICAL: User cannot click outside to dismiss
            .create()

        // Handle the Download Button click
        dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnUpdateNow).setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
            context.startActivity(intent)
        }

        // 🔒 CRITICAL: Prevent the Back button from closing the dialog
        dialog.setOnKeyListener { _, keyCode, _ ->
            keyCode == android.view.KeyEvent.KEYCODE_BACK
        }

        dialog.show()
    }
}