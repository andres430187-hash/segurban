package com.crediguard.dpc

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.util.Log

class AdminReceiver : DeviceAdminReceiver() {

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        super.onProfileProvisioningComplete(context, intent)
        try {
            val extras: PersistableBundle? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(
                    DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE,
                    PersistableBundle::class.java
                )
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE)
            }

            val prefs = context.getSharedPreferences("mdm_prefs", Context.MODE_PRIVATE)
            extras?.getString("server_url")?.let {
                prefs.edit().putString("server_url", it).apply()
            }
            extras?.getString("device_id")?.let {
                prefs.edit().putString("device_id", it).apply()
            }
        } catch (e: Exception) {
            Log.e("CrediGuardDPC", "Error en provisioning: ${e.message}", e)
        }
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.d("CrediGuardDPC", "Device Admin habilitado")
    }
}
