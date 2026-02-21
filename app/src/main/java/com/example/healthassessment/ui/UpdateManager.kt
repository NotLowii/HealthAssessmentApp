package com.example.healthassessment.ui // Change to your package name

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request


data class AppUpdateInfo(
    val version_code: Int,
    val download_url: String
)

class UpdateManager(private val context: Context) {


    private val UPDATE_JSON_URL = "https://raw.githubusercontent.com/NotLowii/app_update_validation/refs/heads/main/update.json"

    fun checkForUpdates() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Fetch the JSON file
                val client = OkHttpClient()
                val request = Request.Builder().url(UPDATE_JSON_URL).build()
                val response = client.newCall(request).execute()
                val jsonString = response.body?.string()

                if (jsonString != null) {
                    // Parse the JSON
                    val updateInfo = Gson().fromJson(jsonString, AppUpdateInfo::class.java)

                    // Get current app version
                    val currentVersionCode = context.packageManager
                        .getPackageInfo(context.packageName, 0).versionCode

                    // Compare versions
                    if (updateInfo.version_code > currentVersionCode) {
                        withContext(Dispatchers.Main) {
                            showUpdateDialog(updateInfo.download_url)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                // Ignore errors (e.g., no internet), just let the user use the app
            }
        }
    }

    private fun showUpdateDialog(downloadUrl: String) {
        AlertDialog.Builder(context)
            .setTitle("New Version Available!")
            .setMessage("A newer version of this app is available. Please download it to continue.")
            .setCancelable(false) // Force them to update? Set to true if optional.
            .setPositiveButton("Download Now") { _, _ ->
                // Open MediaFire Link in Browser
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
                context.startActivity(intent)
            }
            .setNegativeButton("Later") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }
}