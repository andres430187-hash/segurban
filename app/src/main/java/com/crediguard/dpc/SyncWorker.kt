package com.crediguard.dpc

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.work.Worker
import androidx.work.WorkerParameters
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class SyncWorker(appContext: Context, workerParams: WorkerParameters) :
    Worker(appContext, workerParams) {

    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("mdm_prefs", Context.MODE_PRIVATE)
        val serverUrl = prefs.getString("server_url", "") ?: ""
        if (serverUrl.isBlank()) return Result.success()

        val androidId = Settings.Secure.getString(
            applicationContext.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: ""

        return try {
            val client = OkHttpClient()
            val url = "${serverUrl.trimEnd('/')}/api/device-status?deviceId=$androidId"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string() ?: return Result.success()
                    val json = JSONObject(body)
                    val locked = json.optBoolean("locked", false)
                    val message = json.optString("message", "")
                    prefs.edit()
                        .putBoolean("is_locked", locked)
                        .apply {
                            if (message.isNotBlank()) putString("lock_message", message)
                        }
                        .apply()

                    if (locked) {
                        val intent = Intent(applicationContext, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        applicationContext.startActivity(intent)
                    }
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
