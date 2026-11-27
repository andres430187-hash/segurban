package com.crediguard.dpc

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.os.UserManager
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class AdminReceiver : DeviceAdminReceiver() {

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        super.onProfileProvisioningComplete(context, intent)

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

        applyHardeningPolicies(context)
        scheduleSync(context)

        try {
            val launch = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(launch)
        } catch (_: Exception) {
        }
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        applyHardeningPolicies(context)
        scheduleSync(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            applyHardeningPolicies(context)
            scheduleSync(context)
            val prefs = context.getSharedPreferences("mdm_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("is_locked", false)) {
                try {
                    val launch = Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(launch)
                } catch (_: Exception) {
                }
            }
        }
    }

    companion object {
        fun applyHardeningPolicies(context: Context) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return
            val admin = ComponentName(context, AdminReceiver::class.java)

            if (dpm.isDeviceOwnerApp(context.packageName)) {
                try {
                    dpm.setUninstallBlocked(admin, context.packageName, true)
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET)
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_USER)
                    dpm.setLockTaskPackages(admin, arrayOf(context.packageName))
                } catch (_: SecurityException) {
                }
            }
        }

        fun scheduleSync(context: Context) {
            try {
                val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    "MdmStatusSync",
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } catch (_: Exception) {
            }
        }
    }
}
