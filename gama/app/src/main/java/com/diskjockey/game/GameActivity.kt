package com.diskjockey.game

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class GameActivity : AppCompatActivity() {

    private lateinit var gameView: GameView
    private lateinit var soundManager: SoundManager
    private lateinit var prefs: SharedPreferences
    private var vibrator: Vibrator? = null

    // Preferences
    private var isVibrationEnabled = true

    // Overlays
    private lateinit var readyOverlay: View
    private lateinit var pauseOverlay: View
    private lateinit var gameOverOverlay: View
    private lateinit var btnPause: ImageButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Full screen configurations
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )
        setContentView(R.layout.activity_game)

        prefs = getSharedPreferences("DiskJockeyPrefs", Context.MODE_PRIVATE)
        soundManager = SoundManager().apply {
            isSoundEnabled = prefs.getBoolean("sound_effects", true)
            isMusicEnabled = prefs.getBoolean("music", true)
        }

        isVibrationEnabled = prefs.getBoolean("vibration", true)
        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

        // Init views
        gameView = findViewById(R.id.game_view)
        readyOverlay = findViewById(R.id.ready_overlay)
        pauseOverlay = findViewById(R.id.pause_overlay)
        gameOverOverlay = findViewById(R.id.game_over_overlay)
        btnPause = findViewById(R.id.btn_pause)

        // Configure Difficulty
        val diffString = prefs.getString("difficulty", "MEDIUM") ?: "MEDIUM"
        gameView.difficulty = GameView.Difficulty.valueOf(diffString)

        // Setup Callbacks
        gameView.onCollision = { type ->
            when (type) {
                GameView.CollisionType.WALL -> {
                    soundManager.playWallHit()
                    triggerVibration(20)
                }
                GameView.CollisionType.PADDLE -> {
                    soundManager.playPaddleHit()
                    triggerVibration(40)
                }
                GameView.CollisionType.GOAL_PLAYER -> {
                    soundManager.playGoalScored()
                    triggerVibrationPattern(longArrayOf(0, 80, 50, 150))
                    readyOverlay.visibility = View.VISIBLE
                    btnPause.visibility = View.GONE
                }
                GameView.CollisionType.GOAL_AI -> {
                    soundManager.playWallHit() // sad hit sound
                    triggerVibrationPattern(longArrayOf(0, 120, 100, 120))
                    readyOverlay.visibility = View.VISIBLE
                    btnPause.visibility = View.GONE
                }
            }
        }

        gameView.onScoreChanged = { _, _ ->
            // Dynamic drawing handles score layout, no need to update textual UI overlays
        }

        gameView.onGameOver = { playerWon ->
            soundManager.stopMusic()
            btnPause.visibility = View.GONE

            val tvResult = findViewById<TextView>(R.id.tv_game_over_result)
            val tvScore = findViewById<TextView>(R.id.tv_game_over_score)

            if (playerWon) {
                tvResult.text = getString(R.string.end_you_win)
                tvResult.setTextColor(ColorHelper.neonCyan)
                tvResult.setShadowLayer(15f, 0f, 0f, ColorHelper.neonCyan)
                soundManager.playWin()
            } else {
                tvResult.text = getString(R.string.end_you_lose)
                tvResult.setTextColor(ColorHelper.neonMagenta)
                tvResult.setShadowLayer(15f, 0f, 0f, ColorHelper.neonMagenta)
                soundManager.playLose()
            }

            tvScore.text = getString(R.string.end_score_format, gameView.playerScore, gameView.aiScore)
            
            gameOverOverlay.visibility = View.VISIBLE
        }

        // Click handlers
        readyOverlay.setOnClickListener {
            readyOverlay.visibility = View.GONE
            btnPause.visibility = View.VISIBLE
            gameView.startGame()
        }

        btnPause.setOnClickListener {
            pauseGame()
        }

        findViewById<TextView>(R.id.btn_resume).setOnClickListener {
            resumeGame()
        }

        findViewById<TextView>(R.id.btn_pause_menu).setOnClickListener {
            finish()
        }

        findViewById<TextView>(R.id.btn_replay).setOnClickListener {
            gameOverOverlay.visibility = View.GONE
            readyOverlay.visibility = View.VISIBLE
            gameView.resetGame()
        }

        findViewById<TextView>(R.id.btn_end_menu).setOnClickListener {
            finish()
        }

        // Start ambient background bassline
        soundManager.startMusic()
    }

    private fun pauseGame() {
        if (gameView.gameState == GameView.GameState.RUNNING) {
            gameView.pauseGame()
            pauseOverlay.visibility = View.VISIBLE
            btnPause.visibility = View.GONE
        }
    }

    private fun resumeGame() {
        if (gameView.gameState == GameView.GameState.PAUSED) {
            gameView.resumeGame()
            pauseOverlay.visibility = View.GONE
            btnPause.visibility = View.VISIBLE
        }
    }

    private fun triggerVibration(durationMs: Long) {
        if (!isVibrationEnabled || vibrator == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(durationMs)
        }
    }

    private fun triggerVibrationPattern(pattern: LongArray) {
        if (!isVibrationEnabled || vibrator == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, -1)
        }
    }

    override fun onBackPressed() {
        if (gameView.gameState == GameView.GameState.RUNNING) {
            pauseGame()
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        if (gameView.gameState == GameView.GameState.PAUSED) {
            resumeGame()
        }
        soundManager.startMusic()
    }

    override fun onPause() {
        super.onPause()
        pauseGame()
        soundManager.stopMusic()
    }

    override fun onDestroy() {
        super.onDestroy()
        soundManager.release()
    }
}

// Simple color helper for setting neon text colors dynamically
object ColorHelper {
    val neonCyan = android.graphics.Color.parseColor("#00F0FF")
    val neonMagenta = android.graphics.Color.parseColor("#FF00E5")
}
