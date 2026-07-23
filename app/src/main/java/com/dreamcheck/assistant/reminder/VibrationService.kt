package com.dreamcheck.assistant.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.dreamcheck.assistant.domain.VibrationIntensity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AndroidVibrationGateway(private val context: Context) : VibrationGateway {
    override fun start(reminderId: String, intensity: VibrationIntensity) {
        context.startForegroundService(
            serviceIntent(VibrationService.ACTION_START)
                .putExtra(VibrationService.EXTRA_REMINDER_ID, reminderId)
                .putExtra(VibrationService.EXTRA_INTENSITY, intensity.name),
        )
    }

    override fun preview(intensity: VibrationIntensity) {
        context.startService(
            serviceIntent(VibrationService.ACTION_PREVIEW)
                .putExtra(VibrationService.EXTRA_INTENSITY, intensity.name),
        )
    }

    override fun stop(reminderId: String) {
        context.startService(
            serviceIntent(VibrationService.ACTION_STOP)
                .putExtra(VibrationService.EXTRA_REMINDER_ID, reminderId),
        )
    }

    private fun serviceIntent(action: String) =
        Intent(context, VibrationService::class.java).setAction(action)
}

internal class VibrationArbiter {
    private var formalReminderId: String? = null

    @Synchronized
    fun beginFormal(reminderId: String) {
        formalReminderId = reminderId
    }

    @Synchronized
    fun canPreview(): Boolean = formalReminderId == null

    @Synchronized
    fun finishFormal(reminderId: String): Boolean {
        if (formalReminderId != reminderId) return false
        formalReminderId = null
        return true
    }
}

internal fun parseVibrationIntensity(raw: String?): VibrationIntensity =
    VibrationIntensity.entries.firstOrNull { it.name == raw } ?: VibrationIntensity.MEDIUM

class VibrationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val arbiter = VibrationArbiter()
    private var formalTimeoutJob: Job? = null
    private var previewStopJob: Job? = null
    private lateinit var vibrator: Vibrator

    override fun onCreate() {
        super.onCreate()
        vibrator = getSystemService(Vibrator::class.java)
        ensureServiceChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> intent.getStringExtra(EXTRA_REMINDER_ID)
                ?.takeIf(String::isNotBlank)
                ?.let { startFormal(it, parseVibrationIntensity(intent.getStringExtra(EXTRA_INTENSITY))) }
            ACTION_PREVIEW -> startPreview(parseVibrationIntensity(intent.getStringExtra(EXTRA_INTENSITY)))
            ACTION_STOP -> intent.getStringExtra(EXTRA_REMINDER_ID)
                ?.takeIf(String::isNotBlank)
                ?.let(::stopFormal)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        vibrator.cancel()
        formalTimeoutJob?.cancel()
        previewStopJob?.cancel()
        super.onDestroy()
    }

    private fun startFormal(reminderId: String, intensity: VibrationIntensity) {
        previewStopJob?.cancel()
        previewStopJob = null
        formalTimeoutJob?.cancel()
        vibrator.cancel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            foregroundNotification(),
            if (Build.VERSION.SDK_INT >= 34) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0,
        )
        arbiter.beginFormal(reminderId)
        play(VibrationPatterns.repeating(intensity))
        formalTimeoutJob = scope.launch {
            delay(ReminderCoordinator.TIMEOUT_MILLIS)
            stopFormal(reminderId)
        }
    }

    private fun startPreview(intensity: VibrationIntensity) {
        if (!arbiter.canPreview()) return

        previewStopJob?.cancel()
        vibrator.cancel()
        val waveform = VibrationPatterns.preview(intensity)
        play(waveform)
        previewStopJob = scope.launch {
            delay(waveform.durationMillis)
            stopPreview()
        }
    }

    private fun play(waveform: VibrationWaveform) {
        val effect = if (vibrator.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(waveform.timings, waveform.amplitudes, waveform.repeatIndex)
        } else {
            VibrationEffect.createWaveform(waveform.timings, waveform.repeatIndex)
        }
        vibrator.vibrate(effect)
    }

    private fun stopFormal(reminderId: String) {
        if (!arbiter.finishFormal(reminderId)) return

        vibrator.cancel()
        formalTimeoutJob?.cancel()
        formalTimeoutJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopPreview() {
        if (!arbiter.canPreview()) return

        vibrator.cancel()
        previewStopJob = null
        stopSelf()
    }

    private fun ensureServiceChannel() {
        val channel = NotificationChannel(
            SERVICE_CHANNEL_ID,
            "验梦震动服务",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun foregroundNotification(): Notification = NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("此刻真实吗正在震动")
        .setSilent(true)
        .setLocalOnly(true)
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .build()

    companion object {
        const val ACTION_START = "com.dreamcheck.assistant.action.START_VIBRATION"
        const val ACTION_PREVIEW = "com.dreamcheck.assistant.action.PREVIEW_VIBRATION"
        const val ACTION_STOP = "com.dreamcheck.assistant.action.STOP_VIBRATION"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_INTENSITY = "vibration_intensity"
        const val SERVICE_CHANNEL_ID = "dream_check_vibration_service"
        private const val NOTIFICATION_ID = 6_001
    }
}
