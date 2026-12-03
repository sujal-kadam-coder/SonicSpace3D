package com.sonicspace.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.content.pm.ServiceInfo
import android.util.Log
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer

/**
 * Best-effort output-mix effects service. Audio session 0 targets the global output mix
 * on devices whose vendor audio-effects implementation permits third-party control.
 * Android does not guarantee that this affects every other app on every device.
 */
class AudioEngineService : Service() {
    private lateinit var audioManager: AudioManager
    private var deviceCallback: AudioDeviceCallback? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var effectsAvailable = false

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification("Waiting for headphones"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification("Waiting for headphones"))
        }
        registerOutputCallback()
        refreshOutputState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_PROFILE -> applyProfile(intent.getStringExtra(EXTRA_PROFILE) ?: PROFILE_MUSIC)
            ACTION_LEVELS -> applyLevels(intent.getIntExtra(EXTRA_BASS, 55), intent.getIntExtra(EXTRA_SPACE, 65))
        }
        return START_STICKY
    }

    private fun registerOutputCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            deviceCallback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refreshOutputState()
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refreshOutputState()
            }
            audioManager.registerAudioDeviceCallback(deviceCallback, null)
        }
    }

    private fun refreshOutputState() {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val connected = outputs.any { isPersonalOutput(it.type) }
        if (connected) {
            enableEffects()
            updateNotification(if (effectsAvailable) "Headphones connected · effects enabled" else "Headphones connected · effects unavailable on this device")
        } else {
            disableEffects()
            updateNotification("Waiting for headphones")
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_CONNECTED, connected)
            .putBoolean(KEY_EFFECTS_AVAILABLE, effectsAvailable)
            .apply()
        sendBroadcast(Intent(ACTION_STATE).setPackage(packageName))
    }

    private fun isPersonalOutput(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> true
        else -> false
    }

    private fun enableEffects() {
        if (equalizer != null || bassBoost != null || virtualizer != null) return
        try {
            // Session 0 requests output-mix processing. OEM support and permissions vary.
            equalizer = Equalizer(0, 0).also { it.enabled = true }
            bassBoost = BassBoost(0, 0).also { it.enabled = true }
            virtualizer = Virtualizer(0, 0).also { it.enabled = true }
            effectsAvailable = true
            applyProfile(getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_PROFILE, PROFILE_MUSIC) ?: PROFILE_MUSIC)
        } catch (e: Exception) {
            Log.w(TAG, "Global audio effects are not available", e)
            releaseEffects()
            effectsAvailable = false
        }
    }

    private fun applyProfile(profile: String) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_PROFILE, profile).apply()
        try {
            val eq = equalizer ?: return
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val max = range[1].toInt()
            val min = range[0].toInt()
            for (i in 0 until bands) {
                val center = eq.getCenterFreq(i.toShort()) / 1000
                val target = when (profile) {
                    PROFILE_CINEMA -> if (center < 150) 650 else if (center in 150..4000) 150 else 500
                    PROFILE_GAMING -> if (center < 180) 450 else if (center in 180..2500) 350 else 700
                    else -> if (center < 120) 450 else if (center > 7000) 250 else 0
                }
                eq.setBandLevel(i.toShort(), target.coerceIn(min, max).toShort())
            }
            bassBoost?.setStrength(if (profile == PROFILE_MUSIC) 650.toShort() else 450.toShort())
            virtualizer?.setStrength(650.toShort())
        } catch (e: Exception) { Log.w(TAG, "Could not apply audio profile", e) }
    }

    private fun applyLevels(bass: Int, space: Int) {
        try {
            bassBoost?.setStrength((bass.coerceIn(0, 100) * 10).toShort())
            virtualizer?.setStrength((space.coerceIn(0, 100) * 10).toShort())
        } catch (e: Exception) { Log.w(TAG, "Could not update effect levels", e) }
    }

    private fun disableEffects() {
        try { equalizer?.enabled = false; bassBoost?.enabled = false; virtualizer?.enabled = false } catch (_: Exception) {}
        releaseEffects()
        effectsAvailable = false
    }

    private fun releaseEffects() {
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}
        equalizer = null; bassBoost = null; virtualizer = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "SonicSpace audio engine", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(status: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("SonicSpace 3D Audio")
            .setContentText(status)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun updateNotification(status: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(status))
    }

    override fun onDestroy() {
        deviceCallback?.let { try { audioManager.unregisterAudioDeviceCallback(it) } catch (_: Exception) {} }
        releaseEffects()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.sonicspace.audio.STOP"
        const val ACTION_PROFILE = "com.sonicspace.audio.PROFILE"
        const val ACTION_STATE = "com.sonicspace.audio.STATE"
        const val ACTION_LEVELS = "com.sonicspace.audio.LEVELS"
        const val EXTRA_BASS = "bass"
        const val EXTRA_SPACE = "space"
        const val EXTRA_PROFILE = "profile"
        const val PROFILE_MUSIC = "Music"
        const val PROFILE_CINEMA = "Cinema"
        const val PROFILE_GAMING = "Gaming"
        const val PREFS = "sonicspace_settings"
        const val KEY_CONNECTED = "connected"
        const val KEY_EFFECTS_AVAILABLE = "effects_available"
        const val KEY_PROFILE = "profile"
        private const val TAG = "SonicSpace"
        private const val CHANNEL_ID = "sonicspace_engine"
        private const val NOTIFICATION_ID = 3107
    }
}
