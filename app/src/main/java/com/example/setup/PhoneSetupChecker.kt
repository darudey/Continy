package com.example.setup

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class PhoneReadinessStatus(
    val notificationsAllowed: Boolean,
    val needsRuntimeNotificationPermission: Boolean,
    val batteryUnrestricted: Boolean,
    val webViewMultiProfileReady: Boolean,
    val webViewVersion: String
) {
    val completedCoreChecks: Int
        get() = listOf(notificationsAllowed, batteryUnrestricted, webViewMultiProfileReady).count { it }

    val totalCoreChecks: Int
        get() = 3

    val hasPendingRecommendations: Boolean
        get() = !notificationsAllowed || !batteryUnrestricted || !webViewMultiProfileReady
}

enum class SetupStartSite(val label: String, val url: String?) {
    LAUNCHPAD("Launchpad", null),
    GEMINI("Gemini", "https://gemini.google.com/app"),
    CHATGPT("ChatGPT", "https://chatgpt.com/"),
    CLAUDE("Claude", "https://claude.ai/new"),
    DEEPSEEK("DeepSeek", "https://chat.deepseek.com/")
}

data class OemBatteryGuidance(
    val oemLabel: String,
    val primarySteps: String,
    val extraTip: String? = null
)

object PhoneSetupChecker {

    fun currentBatteryGuidance(): OemBatteryGuidance = resolveBatteryGuidance(
        manufacturer = Build.MANUFACTURER.orEmpty(),
        brand = Build.BRAND.orEmpty()
    )

    fun resolveBatteryGuidance(manufacturer: String, brand: String): OemBatteryGuidance {
        val signature = "${manufacturer.lowercase()} ${brand.lowercase()}".trim()
        return when {
            "samsung" in signature -> OemBatteryGuidance(
                oemLabel = "Samsung One UI",
                primarySteps = "In App Info, tap Battery → Unrestricted.",
                extraTip = "For long Auto-Relays, also add DualBridge to Settings → Battery and device care → Battery → Background usage limits → Never sleeping apps."
            )

            "xiaomi" in signature || "redmi" in signature || "poco" in signature -> OemBatteryGuidance(
                oemLabel = "Xiaomi / HyperOS / MIUI",
                primarySteps = "In App Info, tap Battery saver → No restrictions.",
                extraTip = "If shown in App Info, also enable Autostart so background tasks stay active when switching apps."
            )

            "oneplus" in signature || "oppo" in signature || "realme" in signature -> OemBatteryGuidance(
                oemLabel = "OxygenOS / ColorOS",
                primarySteps = "In App Info, open Battery usage and enable Allow background activity.",
                extraTip = "Enable Allow auto-launch if listed so long relays are not paused by battery optimization."
            )

            "vivo" in signature || "iqoo" in signature -> OemBatteryGuidance(
                oemLabel = "Vivo / iQOO",
                primarySteps = "In App Info, tap Battery → Unrestricted (or Allow high background power consumption)."
            )

            "honor" in signature || "huawei" in signature -> OemBatteryGuidance(
                oemLabel = "Honor / Huawei",
                primarySteps = "In App Info, open Battery → App launch, turn off Manage automatically, and keep Run in background enabled."
            )

            else -> OemBatteryGuidance(
                oemLabel = "Android",
                primarySteps = "In App Info, open App battery usage (or Battery) and select Unrestricted so Android keeps isolated tabs active mid-run."
            )
        }
    }

    fun inspect(
        context: Context,
        webViewMultiProfileReady: Boolean,
        webViewVersion: String
    ): PhoneReadinessStatus {
        val runtimePermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val notificationsEnabledInOs = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(runtimePermissionGranted)

        val notificationsAllowed = runtimePermissionGranted && notificationsEnabledInOs
        val needsRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !runtimePermissionGranted

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = runCatching {
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
        }.getOrDefault(false)

        return PhoneReadinessStatus(
            notificationsAllowed = notificationsAllowed,
            needsRuntimeNotificationPermission = needsRuntimePermission,
            batteryUnrestricted = batteryUnrestricted,
            webViewMultiProfileReady = webViewMultiProfileReady,
            webViewVersion = webViewVersion.ifBlank { "System WebView" }
        )
    }

    fun openAppNotificationSettings(context: Context): Boolean {
        val primary = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(context, primary) || openAppDetailsSettings(context)
    }

    /**
     * Opens DualBridge's Android App Info screen directly (zero restricted permissions,
     * Play Policy compliant) so the user can choose App battery usage -> Unrestricted.
     */
    fun openBatterySettings(context: Context): Boolean {
        return openAppDetailsSettings(context) || launchIntentSafe(
            context,
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    fun openWebViewStorePage(context: Context): Boolean {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=com.google.android.webview")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.webview")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return launchIntentSafe(context, marketIntent) || launchIntentSafe(context, webIntent)
    }

    private fun openAppDetailsSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(context, intent)
    }

    private fun launchIntentSafe(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
