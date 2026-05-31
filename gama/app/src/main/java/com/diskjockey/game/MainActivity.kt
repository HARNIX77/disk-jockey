package com.diskjockey.game

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Window
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("DiskJockeyPrefs", Context.MODE_PRIVATE)

        findViewById<TextView>(R.id.btn_play).setOnClickListener {
            val intent = Intent(this, GameActivity::class.java)
            startActivity(intent)
        }

        findViewById<TextView>(R.id.btn_difficulty).setOnClickListener {
            showDifficultyDialog()
        }

        findViewById<TextView>(R.id.btn_settings).setOnClickListener {
            showSettingsDialog()
        }
    }

    private fun showDifficultyDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_difficulty)
        
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val btnEasy = dialog.findViewById<TextView>(R.id.btn_diff_easy)
        val btnMedium = dialog.findViewById<TextView>(R.id.btn_diff_medium)
        val btnHard = dialog.findViewById<TextView>(R.id.btn_diff_hard)

        val currentDiff = prefs.getString("difficulty", "MEDIUM") ?: "MEDIUM"
        when (currentDiff) {
            "EASY" -> btnEasy.text = "★ EASY"
            "MEDIUM" -> btnMedium.text = "★ MEDIUM"
            "HARD" -> btnHard.text = "★ HARD"
        }

        btnEasy.setOnClickListener {
            prefs.edit().putString("difficulty", "EASY").apply()
            dialog.dismiss()
        }
        btnMedium.setOnClickListener {
            prefs.edit().putString("difficulty", "MEDIUM").apply()
            dialog.dismiss()
        }
        btnHard.setOnClickListener {
            prefs.edit().putString("difficulty", "HARD").apply()
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showSettingsDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_settings)
        
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val switchSound = dialog.findViewById<SwitchCompat>(R.id.switch_sound)
        val switchMusic = dialog.findViewById<SwitchCompat>(R.id.switch_music)
        val switchVibration = dialog.findViewById<SwitchCompat>(R.id.switch_vibration)
        val btnClose = dialog.findViewById<TextView>(R.id.btn_settings_close)

        switchSound.isChecked = prefs.getBoolean("sound_effects", true)
        switchMusic.isChecked = prefs.getBoolean("music", true)
        switchVibration.isChecked = prefs.getBoolean("vibration", true)

        switchSound.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("sound_effects", isChecked).apply()
        }
        switchMusic.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("music", isChecked).apply()
        }
        switchVibration.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("vibration", isChecked).apply()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }
}
