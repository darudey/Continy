package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TaskerServiceCommand {
    PAUSE,
    STOP,
    TIMEOUT
}

object TaskerServiceBridge {
    private val _commands = MutableSharedFlow<TaskerServiceCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<TaskerServiceCommand> = _commands.asSharedFlow()

    fun emit(command: TaskerServiceCommand) {
        _commands.tryEmit(command)
    }
}

/**
 * Handles notification Pause / Stop taps via BroadcastReceiver instead of background startService(),
 * avoiding Android 12+ BackgroundServiceStartNotAllowedException across Samsung One UI, Xiaomi,
 * OnePlus, Pixel, and other OEM battery managers if the foreground service was stopped by the OS.
 */
class TaskerNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            TaskerForegroundService.ACTION_PAUSE_FROM_NOTIFICATION -> {
                TaskerServiceBridge.emit(TaskerServiceCommand.PAUSE)
                TaskerForegroundService.stop(context)
            }
            TaskerForegroundService.ACTION_STOP_FROM_NOTIFICATION -> {
                TaskerServiceBridge.emit(TaskerServiceCommand.STOP)
                TaskerForegroundService.stop(context)
            }
        }
    }
}

/**
 * Play-Store-compliant dataSync foreground service that surfaces live Auto-Continuation / Auto-Relay
 * progress, updates notifications in-place once running (avoiding Android 12+ repeated
 * startForegroundService restrictions), and handles Android 15+ onTimeout() cleanly.
 */
class TaskerForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_FROM_NOTIFICATION -> {
                TaskerServiceBridge.emit(TaskerServiceCommand.STOP)
                stopForegroundSafely()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_FROM_NOTIFICATION -> {
                TaskerServiceBridge.emit(TaskerServiceCommand.PAUSE)
                stopForegroundSafely()
                return START_NOT_STICKY
            }
            ACTION_DISMISS -> {
                stopForegroundSafely()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "DualBridge Tasker Running"
                val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Monitoring AI response..."
                ensureChannel(this)
                val notification = buildNotification(this, title, detail)
                val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
                try {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                    isForegroundActive = true
                } catch (e: Exception) {
                    Log.w(TAG, "Unable to promote TaskerForegroundService to foreground: ${e.message}")
                    isForegroundActive = false
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        TaskerServiceBridge.emit(TaskerServiceCommand.TIMEOUT)
        stopForegroundSafely()
    }

    override fun onDestroy() {
        isForegroundActive = false
        super.onDestroy()
    }

    private fun stopForegroundSafely() {
        isForegroundActive = false
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    companion object {
        private const val TAG = "TaskerFGS"
        private const val CHANNEL_ID = "dualbridge_tasker_channel"
        private const val NOTIFICATION_ID = 4102
        private const val ACTION_UPDATE = "com.example.action.TASKER_UPDATE"
        private const val ACTION_DISMISS = "com.example.action.TASKER_DISMISS"
        internal const val ACTION_PAUSE_FROM_NOTIFICATION = "com.example.action.TASKER_PAUSE"
        internal const val ACTION_STOP_FROM_NOTIFICATION = "com.example.action.TASKER_STOP"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_DETAIL = "extra_detail"

        @Volatile
        private var isForegroundActive: Boolean = false

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java)
                if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "DualBridge Tasker",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Shows live progress while DualBridge auto-continuation or auto-relay is active"
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        private fun buildNotification(context: Context, title: String, detail: String): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                100,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val pausePi = PendingIntent.getBroadcast(
                context,
                101,
                Intent(context, TaskerNotificationActionReceiver::class.java).setAction(ACTION_PAUSE_FROM_NOTIFICATION),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val stopPi = PendingIntent.getBroadcast(
                context,
                102,
                Intent(context, TaskerNotificationActionReceiver::class.java).setAction(ACTION_STOP_FROM_NOTIFICATION),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dualbridge)
                .setContentTitle(title)
                .setContentText(detail)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openPi)
                .addAction(0, "Pause", pausePi)
                .addAction(0, "Stop", stopPi)
                .build()
        }

        fun startOrUpdate(context: Context, title: String, detail: String) {
            val appCtx = context.applicationContext
            if (isForegroundActive) {
                // Already running in foreground: update notification directly without re-calling startForegroundService()
                runCatching {
                    ensureChannel(appCtx)
                    if (NotificationManagerCompat.from(appCtx).areNotificationsEnabled()) {
                        val nm = appCtx.getSystemService(NotificationManager::class.java)
                        nm?.notify(NOTIFICATION_ID, buildNotification(appCtx, title, detail))
                    }
                }.onFailure { err ->
                    Log.w(TAG, "In-place notification update skipped: ${err.message}")
                }
                return
            }

            try {
                val intent = Intent(appCtx, TaskerForegroundService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_DETAIL, detail)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            } catch (e: Exception) {
                // Gracefully degrade on Android 12+ background FGS restrictions instead of crashing
                Log.w(TAG, "Foreground service start restricted by OS: ${e.message}")
            }
        }

        fun stop(context: Context) {
            isForegroundActive = false
            val appCtx = context.applicationContext
            runCatching {
                NotificationManagerCompat.from(appCtx).cancel(NOTIFICATION_ID)
            }
            runCatching {
                appCtx.stopService(
                    Intent(appCtx, TaskerForegroundService::class.java)
                )
            }
        }
    }
}

/**
 * Lightweight ConnectivityManager observer so Auto-Continuation pauses safely when offline.
 */
class NetworkConnectivityMonitor(context: Context) {
    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentlyOnline()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            _isOnline.value = runCatching {
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }.getOrDefault(true)
        }
    }

    private var registered = false

    fun start() {
        if (registered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            registered = true
        }
    }

    fun stop() {
        if (!registered) return
        val cm = connectivityManager
        runCatching {
            cm?.unregisterNetworkCallback(callback)
        }
        registered = false
    }

    private fun checkCurrentlyOnline(): Boolean {
        val cm = connectivityManager ?: return true
        return runCatching {
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }
}
