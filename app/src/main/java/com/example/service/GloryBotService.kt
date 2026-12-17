package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.bot.BotRuntimeStatus
import com.example.bot.EngineSnapshot
import com.example.bot.GloryBotEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class GloryBotService : Service() {

    companion object {
        const val CHANNEL_ID = "glory_bot_channel"
        const val NOTIF_ID = 4041
        const val ACTION_START = "com.example.service.ACTION_START"
        const val ACTION_STOP = "com.example.service.ACTION_STOP"
        const val ACTION_SHOW_FLOATING = "com.example.service.ACTION_SHOW_FLOATING"
        const val ACTION_HIDE_FLOATING = "com.example.service.ACTION_HIDE_FLOATING"

        fun start(context: Context) {
            val intent = Intent(context, GloryBotService::class.java).apply {
                action = ACTION_START
            }
            launchService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, GloryBotService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun showFloating(context: Context) {
            val intent = Intent(context, GloryBotService::class.java).apply {
                action = ACTION_SHOW_FLOATING
            }
            launchService(context, intent)
        }

        fun hideFloating(context: Context) {
            val intent = Intent(context, GloryBotService::class.java).apply {
                action = ACTION_HIDE_FLOATING
            }
            context.startService(intent)
        }

        private fun launchService(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var floatingOverlay: FloatingOverlayController? = null

    override fun onCreate() {
        super.onCreate()
        GloryBotEngine.initialize(applicationContext)
        ensureNotificationChannel()
        floatingOverlay = FloatingOverlayController(
            context = this,
            onStartEngine = {
                if (!GloryBotEngine.state.value.isRunning) {
                    acquireWakeLock()
                    GloryBotEngine.startEngine()
                }
            },
            onStopEngine = {
                if (GloryBotEngine.state.value.isRunning) {
                    GloryBotEngine.stopEngine()
                }
            },
            onToggleMusic = {
                val cur = GloryBotEngine.state.value.config.musicEnabled
                GloryBotEngine.setMusicEnabled(!cur)
            },
            onMinimize = { GloryBotEngine.setFloatingMinimized(true) },
            onExpand = { GloryBotEngine.setFloatingMinimized(false) },
            onClose = {
                GloryBotEngine.setFloatingEnabled(false)
                floatingOverlay?.dismiss()
                if (!GloryBotEngine.state.value.isRunning) {
                    stopSelfCleanly()
                }
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                GloryBotEngine.stopEngine()
                if (!GloryBotEngine.state.value.config.floatingEnabled) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }
                promoteToForeground(GloryBotEngine.state.value)
                ensureObserver()
                return START_STICKY
            }
            ACTION_HIDE_FLOATING -> {
                GloryBotEngine.setFloatingEnabled(false)
                floatingOverlay?.dismiss()
                if (!GloryBotEngine.state.value.isRunning) {
                    stopSelfCleanly()
                    return START_NOT_STICKY
                }
                promoteToForeground(GloryBotEngine.state.value)
                ensureObserver()
                return START_STICKY
            }
            ACTION_SHOW_FLOATING -> {
                GloryBotEngine.setFloatingEnabled(true)
                GloryBotEngine.refreshOverlayPermission(this)
                promoteToForeground(GloryBotEngine.state.value)
                ensureObserver()
                syncFloatingNow(GloryBotEngine.state.value)
                return START_STICKY
            }
            else -> {
                promoteToForeground(GloryBotEngine.state.value)
                acquireWakeLock()
                if (!GloryBotEngine.state.value.isRunning) {
                    GloryBotEngine.startEngine()
                }
                ensureObserver()
                return START_STICKY
            }
        }
    }

    private fun ensureObserver() {
        if (stateObserverJob?.isActive == true) return
        stateObserverJob = serviceScope.launch {
            var wasRunning = GloryBotEngine.state.value.isRunning
            GloryBotEngine.state.collectLatest { snap ->
                updateNotification(snap)
                syncFloatingNow(snap)

                if (!snap.isRunning && !snap.isStopping) {
                    releaseWakeLock()
                    if (wasRunning && !snap.config.floatingEnabled) {
                        stopSelfCleanly()
                    }
                }
                wasRunning = snap.isRunning
            }
        }
    }

    private fun syncFloatingNow(snap: EngineSnapshot) {
        if (snap.config.floatingEnabled && Settings.canDrawOverlays(this)) {
            floatingOverlay?.showOrUpdate(snap)
        } else {
            floatingOverlay?.dismiss()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateObserverJob?.cancel()
        floatingOverlay?.dismiss()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopSelfCleanly() {
        floatingOverlay?.dismiss()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.notif_channel_desc)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun promoteToForeground(snapshot: EngineSnapshot) {
        try {
            val notification = buildNotification(snapshot)
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIF_ID, notification, type)
        } catch (_: Throwable) {
        }
    }

    private fun updateNotification(snapshot: EngineSnapshot) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(snapshot))
    }

    private fun buildNotification(snapshot: EngineSnapshot): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, GloryBotService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val guildTag = snapshot.clanInfo?.clanName?.takeIf { it.isNotBlank() }
            ?: snapshot.config.clanUid.takeIf { it.isNotBlank() }?.let { "Guild $it" }
            ?: "Free Fire Squads"

        val onlineCount = snapshot.bots.count {
            it.status in setOf(
                BotRuntimeStatus.ONLINE,
                BotRuntimeStatus.IN_TEAM,
                BotRuntimeStatus.SEARCHING,
                BotRuntimeStatus.IN_MATCH,
                BotRuntimeStatus.AUTHENTICATED,
            )
        }
        val targetCount = snapshot.config.botCount

        val contentText = when {
            snapshot.genProgress.active ->
                "Creating bots ${snapshot.genProgress.done}/${snapshot.genProgress.total} • ${snapshot.config.region}"
            snapshot.isStopping ->
                "Stopping squad workers..."
            !snapshot.isRunning ->
                "Floating Control active • Tap START in overlay"
            else ->
                "$guildTag • $onlineCount/$targetCount Bots • ${snapshot.liveMatches} Live | +${snapshot.sessionGlory}/${snapshot.config.targetGlory} Glory"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_glory)
            .setContentTitle("${getString(R.string.app_name)} • ${snapshot.config.region} (${snapshot.config.gamePackage.shortName})")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)

        if (snapshot.isRunning) {
            builder.addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.notif_action_stop),
                stopPending,
            )
        }
        return builder.build()
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GloryBot::EngineWakeLock").apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L) // 6h max safety lease
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        } finally {
            wakeLock = null
        }
    }
}
