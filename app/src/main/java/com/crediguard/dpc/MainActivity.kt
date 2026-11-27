package com.crediguard.dpc

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var titleText: TextView
    private lateinit var messageText: TextView
    private lateinit var idText: TextView
    private lateinit var checkBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        if (dpm?.isDeviceOwnerApp(packageName) == true) {
            AdminReceiver.applyHardeningPolicies(this)
            AdminReceiver.scheduleSync(this)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(Color.parseColor("#0F172A"))
        }

        titleText = TextView(this).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        messageText = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 32)
        }

        val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "SIN-ID"
        idText = TextView(this).apply {
            text = "ID de Equipo: $androidId"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }

        checkBtn = Button(this).apply {
            text = "Verificar estado / pago ahora"
            setOnClickListener { checkServerStatus() }
        }

        root.addView(titleText)
        root.addView(messageText)
        root.addView(idText)
        root.addView(checkBtn)
        setContentView(root)

        renderState()
        checkServerStatus()
    }

    override fun onResume() {
        super.onResume()
        renderState()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val prefs = getSharedPreferences("mdm_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("is_locked", false)) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun renderState() {
        val prefs = getSharedPreferences("mdm_prefs", Context.MODE_PRIVATE)
        val isLocked = prefs.getBoolean("is_locked", false)
        val msg = prefs.getString(
            "lock_message",
            "Este equipo se encuentra temporalmente restringido por cuota vencida. Comunícate con la agencia para regularizar el pago."
        )

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

        if (isLocked) {
            titleText.text = "EQUIPO BLOQUEADO POR MORA"
            titleText.setTextColor(Color.parseColor("#F87171"))
            messageText.text = msg
            if (dpm?.isLockTaskPermitted(packageName) == true &&
                am?.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE
            ) {
                try {
                    startLockTask()
                } catch (_: Exception) {
                }
            }
        } else {
            titleText.text = "Equipo Activo y Al Día"
            titleText.setTextColor(Color.parseColor("#4ADE80"))
            messageText.text = "El servicio de protección de crédito está activo. Puedes cerrar esta ventana."
            if (am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
                try {
                    stopLockTask()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun checkServerStatus() {
        val prefs = getSharedPreferences("mdm_prefs", Context.MODE_PRIVATE)
        val serverUrl = prefs.getString("server_url", "") ?: ""
        val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: ""

        if (serverUrl.isBlank()) return

        Thread {
            try {
                val client = OkHttpClient()
                val url = "${serverUrl.trimEnd('/')}/api/device-status?deviceId=$androidId"
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string() ?: return@use
                        val json = JSONObject(body)
                        val locked = json.optBoolean("locked", false)
                        val message = json.optString("message", "")
                        prefs.edit()
                            .putBoolean("is_locked", locked)
                            .apply {
                                if (message.isNotBlank()) putString("lock_message", message)
                            }
                            .apply()
                        runOnUiThread { renderState() }
                    }
                }
            } catch (_: Exception) {
            }
        }.start()
    }
}
