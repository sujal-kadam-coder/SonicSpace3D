package com.sonicspace.audio

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var engineButton: Button
    private lateinit var bassValue: TextView
    private lateinit var spaceValue: TextView
    private var running = false
    private var bass = 55
    private var space = 65
    private var selectedProfile = AudioEngineService.PROFILE_MUSIC

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) { refreshStatus() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(AudioEngineService.PREFS, MODE_PRIVATE)
        running = prefs.getBoolean("engine_running", false)
        bass = prefs.getInt("bass_level", 55)
        space = prefs.getInt("space_level", 65)
        selectedProfile = prefs.getString(AudioEngineService.KEY_PROFILE, AudioEngineService.PROFILE_MUSIC) ?: AudioEngineService.PROFILE_MUSIC
        buildUi()
        if (running) startEngine()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 91)
        }
    }

    @Suppress("DEPRECATION")
    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(AudioEngineService.ACTION_STATE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(stateReceiver, filter)
        }
        refreshStatus()
    }

    override fun onPause() {
        try { unregisterReceiver(stateReceiver) } catch (_: Exception) {}
        super.onPause()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(20))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(10, 10, 25), Color.rgb(25, 15, 48), Color.rgb(9, 10, 22)))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)

        content.addView(label("SONICSPACE", 13, Color.rgb(177, 151, 255), true).apply { letterSpacing = 0.18f })
        content.addView(label("3D AUDIO", 34, Color.WHITE, true).apply { setPadding(0, dp(3), 0, 0) })
        content.addView(label("Your sound. Your space.", 14, Color.rgb(183, 180, 205), false).apply { setPadding(0, 0, 0, dp(22)) })

        val statusCard = card()
        status = label("ENGINE OFFLINE", 17, Color.WHITE, true)
        statusCard.addView(status)
        statusCard.addView(label("Connect wired or Bluetooth headphones to check audio-effect support.", 13, Color.rgb(188, 186, 208), false).apply { setPadding(0, dp(8), 0, 0) })
        content.addView(statusCard)

        engineButton = Button(this).apply {
            text = if (running) "STOP AUDIO ENGINE" else "START AUDIO ENGINE"
            isAllCaps = false
            textSize = 15f
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(124, 82, 255), 18)
            setOnClickListener { toggleEngine() }
        }
        content.addView(engineButton, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(16) })

        content.addView(sectionTitle("SOUND PROFILE"))
        val profileRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf(AudioEngineService.PROFILE_MUSIC, AudioEngineService.PROFILE_CINEMA, AudioEngineService.PROFILE_GAMING).forEach { profile ->
            val b = Button(this).apply {
                text = profile
                isAllCaps = false
                textSize = 12f
                setTextColor(Color.WHITE)
                background = rounded(if (profile == selectedProfile) Color.rgb(104, 70, 198) else Color.rgb(44, 39, 67), 14)
                setOnClickListener { selectedProfile = profile; sendProfile(profile); buildUi() }
            }
            profileRow.addView(b, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        }
        content.addView(profileRow)

        content.addView(sectionTitle("SPATIAL CONTROLS"))
        val controlCard = card()
        controlCard.addView(label("BASS BOOST", 13, Color.WHITE, true))
        bassValue = label("$bass%", 12, Color.rgb(191, 172, 255), true)
        controlCard.addView(bassValue)
        controlCard.addView(slider(bass) { value -> bass = value; bassValue.text = "$value%"; saveLevels(); sendLevels() })
        controlCard.addView(label("3D SPACE / VIRTUALIZER", 13, Color.WHITE, true).apply { setPadding(0, dp(18), 0, 0) })
        spaceValue = label("$space%", 12, Color.rgb(191, 172, 255), true)
        controlCard.addView(spaceValue)
        controlCard.addView(slider(space) { value -> space = value; spaceValue.text = "$value%"; saveLevels(); sendLevels() })
        content.addView(controlCard)

        content.addView(sectionTitle("ABOUT THE ENGINE"))
        val note = card()
        note.addView(label("Best-effort Android output effects", 14, Color.WHITE, true))
        note.addView(label("SonicSpace requests Android's global output-mix Equalizer, BassBoost and Virtualizer effects. Some phone makers block third-party global effects. If unavailable, the app will say so instead of claiming the sound changed.", 12, Color.rgb(190, 188, 210), false).apply { setPadding(0, dp(8), 0, 0) })
        content.addView(note)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(label("SONICSPACE  ·  VERSION 1.0.0", 10, Color.rgb(126, 121, 154), true).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) })
        setContentView(root)
    }

    private fun toggleEngine() {
        running = !running
        getSharedPreferences(AudioEngineService.PREFS, MODE_PRIVATE).edit().putBoolean("engine_running", running).apply()
        if (running) startEngine() else stopService(Intent(this, AudioEngineService::class.java))
        engineButton.text = if (running) "STOP AUDIO ENGINE" else "START AUDIO ENGINE"
        refreshStatus()
    }

    private fun startEngine() {
        val intent = Intent(this, AudioEngineService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    private fun sendProfile(profile: String) {
        if (running) startService(Intent(this, AudioEngineService::class.java).setAction(AudioEngineService.ACTION_PROFILE).putExtra(AudioEngineService.EXTRA_PROFILE, profile))
    }

    private fun sendLevels() {
        if (running) startService(Intent(this, AudioEngineService::class.java).setAction(AudioEngineService.ACTION_LEVELS).putExtra(AudioEngineService.EXTRA_BASS, bass).putExtra(AudioEngineService.EXTRA_SPACE, space))
    }

    private fun saveLevels() { getSharedPreferences(AudioEngineService.PREFS, MODE_PRIVATE).edit().putInt("bass_level", bass).putInt("space_level", space).apply() }

    private fun refreshStatus() {
        if (!::status.isInitialized) return
        val prefs = getSharedPreferences(AudioEngineService.PREFS, MODE_PRIVATE)
        val connected = prefs.getBoolean(AudioEngineService.KEY_CONNECTED, false)
        val available = prefs.getBoolean(AudioEngineService.KEY_EFFECTS_AVAILABLE, false)
        status.text = when {
            !running -> "ENGINE OFFLINE"
            !connected -> "WAITING FOR HEADPHONES"
            available -> "3D AUDIO ACTIVE"
            else -> "EFFECTS NOT SUPPORTED"
        }
        status.setTextColor(if (running && connected && available) Color.rgb(119, 240, 187) else Color.WHITE)
        engineButton.text = if (running) "STOP AUDIO ENGINE" else "START AUDIO ENGINE"
    }

    private fun slider(value: Int, changed: (Int) -> Unit): SeekBar = SeekBar(this).apply {
        max = 100; progress = value; progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(157, 121, 255)); thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { if (fromUser) changed(progress) }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun sectionTitle(text: String) = label(text, 12, Color.rgb(164, 148, 208), true).apply { setPadding(2, dp(22), 0, dp(10)); letterSpacing = 0.12f }
    private fun card() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(17), dp(17), dp(17), dp(14)); background = rounded(Color.argb(185, 36, 31, 58), 20); elevation = dp(2).toFloat() }.also { it.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) } }
    private fun label(text: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply { this.text = text; textSize = size.toFloat(); setTextColor(color); typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL) }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
