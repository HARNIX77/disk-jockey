package com.diskjockey.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.sqrt

class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class GameState {
        READY, RUNNING, PAUSED, GAME_OVER
    }

    enum class Difficulty {
        EASY, MEDIUM, HARD
    }

    enum class CollisionType {
        WALL, PADDLE, GOAL_PLAYER, GOAL_AI
    }

    // Callbacks
    var onCollision: ((CollisionType) -> Unit)? = null
    var onScoreChanged: ((playerScore: Int, aiScore: Int) -> Unit)? = null
    var onGameOver: ((playerWon: Boolean) -> Unit)? = null

    // Game State
    var gameState = GameState.READY
        private set

    var difficulty = Difficulty.MEDIUM

    // Scores
    var playerScore = 0
        private set
    var aiScore = 0
        private set
    private val winningScore = 7

    // Physics constants
    private val puckFriction = 0.996f
    private val minPuckSpeed = 3f
    private var maxPuckSpeed = 35f
    private var maxAiSpeed = 12f

    // Dimensions & Coordinates
    private var viewWidth = 0f
    private var viewHeight = 0f
    private var borderThickness = 0f
    private var goalWidth = 0f
    private var goalLeft = 0f
    private var goalRight = 0f

    // Elements
    private var puckRadius = 0f
    private var puckX = 0f
    private var puckY = 0f
    private var puckVx = 0f
    private var puckVy = 0f
    private var puckSpinAngle = 0f

    private var malletRadius = 0f
    
    // Player
    private var playerX = 0f
    private var playerY = 0f
    private var playerVx = 0f
    private var playerVy = 0f
    private var isDraggingPlayer = false
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastTouchTime = 0L

    // AI
    private var aiX = 0f
    private var aiY = 0f
    private var aiVx = 0f
    private var aiVy = 0f

    // Paints
    private val paintWall = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val paintGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val paintFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val paintText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.parseColor("#12122A")
    }

    // Grid lines for cyberpunk theme
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#12122A")
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }

    // Neon Colors
    private val neonCyan = Color.parseColor("#00F0FF")
    private val neonMagenta = Color.parseColor("#FF00E5")
    private val neonPurple = Color.parseColor("#9D00FF")
    private val neonPink = Color.parseColor("#FF2D95")
    private val neonGreen = Color.parseColor("#39FF14")

    init {
        // Prevent hardware acceleration issues with custom glow draws, though our thick stroke approach works fine
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        viewWidth = w.toFloat()
        viewHeight = h.toFloat()

        borderThickness = resources.displayMetrics.density * 12 // ~12dp
        goalWidth = viewWidth * 0.42f
        goalLeft = (viewWidth - goalWidth) / 2
        goalRight = (viewWidth + goalWidth) / 2

        puckRadius = viewWidth * 0.055f
        malletRadius = viewWidth * 0.085f

        maxPuckSpeed = viewWidth * 0.05f
        
        resetPositions()
    }

    fun startGame() {
        if (gameState == GameState.READY || gameState == GameState.GAME_OVER) {
            if (gameState == GameState.GAME_OVER) {
                playerScore = 0
                aiScore = 0
                onScoreChanged?.invoke(playerScore, aiScore)
            }
            resetPositions()
            gameState = GameState.RUNNING
            lastTouchTime = System.currentTimeMillis()
            invalidate()
        }
    }

    fun pauseGame() {
        if (gameState == GameState.RUNNING) {
            gameState = GameState.PAUSED
        }
    }

    fun resumeGame() {
        if (gameState == GameState.PAUSED) {
            gameState = GameState.RUNNING
            lastTouchTime = System.currentTimeMillis()
            invalidate()
        }
    }

    fun resetGame() {
        playerScore = 0
        aiScore = 0
        resetPositions()
        gameState = GameState.READY
        onScoreChanged?.invoke(playerScore, aiScore)
        invalidate()
    }

    private fun resetPositions() {
        puckX = viewWidth / 2
        puckY = viewHeight / 2
        puckVx = 0f
        puckVy = 0f
        puckSpinAngle = 0f

        playerX = viewWidth / 2
        playerY = viewHeight * 0.8f
        playerVx = 0f
        playerVy = 0f
        isDraggingPlayer = false

        aiX = viewWidth / 2
        aiY = viewHeight * 0.2f
        aiVx = 0f
        aiVy = 0f
    }

    private fun configureDifficulty() {
        when (difficulty) {
            Difficulty.EASY -> {
                maxAiSpeed = viewWidth * 0.009f
            }
            Difficulty.MEDIUM -> {
                maxAiSpeed = viewWidth * 0.016f
            }
            Difficulty.HARD -> {
                maxAiSpeed = viewWidth * 0.026f
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (gameState != GameState.RUNNING) return false

        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val dx = x - playerX
                val dy = y - playerY
                val dist = sqrt(dx * dx + dy * dy)
                if (dist <= malletRadius * 1.5f) { // Lenient grab radius
                    isDraggingPlayer = true
                    lastTouchX = x
                    lastTouchY = y
                    lastTouchTime = System.currentTimeMillis()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDraggingPlayer) {
                    val now = System.currentTimeMillis()
                    var dt = (now - lastTouchTime) / 1000f
                    if (dt <= 0f) dt = 0.001f // Prevent division by zero

                    // Clamping player positions to their side of the court
                    val targetX = x.coerceIn(
                        borderThickness + malletRadius,
                        viewWidth - borderThickness - malletRadius
                    )
                    val targetY = y.coerceIn(
                        viewHeight / 2 + malletRadius / 2,
                        viewHeight - borderThickness - malletRadius
                    )

                    playerVx = (targetX - playerX) / dt
                    playerVy = (targetY - playerY) / dt

                    // Safety clamp velocity to prevent erratic hyper-flips
                    val playerSpeed = sqrt(playerVx * playerVx + playerVy * playerVy)
                    if (playerSpeed > maxPuckSpeed * 1.2f) {
                        val factor = (maxPuckSpeed * 1.2f) / playerSpeed
                        playerVx *= factor
                        playerVy *= factor
                    }

                    playerX = targetX
                    playerY = targetY

                    lastTouchX = x
                    lastTouchY = y
                    lastTouchTime = now
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDraggingPlayer = false
                playerVx = 0f
                playerVy = 0f
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (viewWidth == 0f || viewHeight == 0f) return

        // 1. Draw Background Grid Pattern
        drawBackgroundGrid(canvas)

        // 2. Draw Scoreboard visual (huge glowing digits behind game objects)
        drawScoreboardBackground(canvas)

        // 3. Draw Table lines and goals
        drawTableOutline(canvas)

        // 4. Update and Draw Game Elements
        if (gameState == GameState.RUNNING) {
            updatePhysics()
        }

        // Draw Puck
        drawPuck(canvas)

        // Draw AI Mallet
        drawMallet(canvas, aiX, aiY, neonMagenta, "AI")

        // Draw Player Mallet
        drawMallet(canvas, playerX, playerY, neonCyan, "YOU")

        // Continue the animation loop
        if (gameState == GameState.RUNNING) {
            postInvalidateOnAnimation()
        }
    }

    private fun updatePhysics() {
        val dt = 0.016f // Fixed delta time step approx ~60FPS for physics updates

        // --- AI MOVEMENT ---
        configureDifficulty()
        val targetAiX: Float
        val targetAiY: Float

        if (puckY < viewHeight / 2) {
            // Puck is in AI's territory: Attack!
            targetAiX = when (difficulty) {
                Difficulty.EASY -> puckX
                Difficulty.MEDIUM -> puckX
                Difficulty.HARD -> puckX + puckVx * 0.12f // simple prediction
            }
            // Move aggressively towards the puck
            targetAiY = if (puckY < viewHeight * 0.35f) {
                puckY
            } else {
                viewHeight * 0.18f // defensive position
            }
        } else {
            // Puck is in player's territory: Drift back to home base
            targetAiX = viewWidth / 2
            targetAiY = viewHeight * 0.12f
        }

        val aiDx = targetAiX - aiX
        val aiDy = targetAiY - aiY
        val aiDist = sqrt(aiDx * aiDx + aiDy * aiDy)

        if (aiDist > 0) {
            val moveStep = maxAiSpeed
            if (aiDist <= moveStep) {
                aiVx = aiDx / dt
                aiVy = aiDy / dt
                aiX = targetAiX
                aiY = targetAiY
            } else {
                aiVx = (aiDx / aiDist) * moveStep / dt
                aiVy = (aiDy / aiDist) * moveStep / dt
                aiX += (aiDx / aiDist) * moveStep
                aiY += (aiDy / aiDist) * moveStep
            }
        } else {
            aiVx = 0f
            aiVy = 0f
        }

        // Clamp AI to its bounds
        aiX = aiX.coerceIn(
            borderThickness + malletRadius,
            viewWidth - borderThickness - malletRadius
        )
        aiY = aiY.coerceIn(
            borderThickness + malletRadius,
            viewHeight / 2 - malletRadius / 2
        )

        // --- PUCK PHYSICS ---
        puckX += puckVx
        puckY += puckVy

        // Friction decay
        puckVx *= puckFriction
        puckVy *= puckFriction

        // Maintain spin rotation based on speed
        val puckSpeed = sqrt(puckVx * puckVx + puckVy * puckVy)
        puckSpinAngle += puckSpeed * 0.5f

        // Ensure minimum speed if running
        if (puckSpeed in 0.1f..minPuckSpeed) {
            val ratio = minPuckSpeed / puckSpeed
            puckVx *= ratio
            puckVy *= ratio
        }

        // --- WALL COLLISIONS & GOALS ---
        // Left/Right Walls
        if (puckX - puckRadius <= borderThickness) {
            puckX = borderThickness + puckRadius
            puckVx = -puckVx * 0.95f
            onCollision?.invoke(CollisionType.WALL)
        } else if (puckX + puckRadius >= viewWidth - borderThickness) {
            puckX = viewWidth - borderThickness - puckRadius
            puckVx = -puckVx * 0.95f
            onCollision?.invoke(CollisionType.WALL)
        }

        // Top Wall / Goal
        if (puckY - puckRadius <= borderThickness) {
            if (puckX >= goalLeft && puckX <= goalRight) {
                // Goal scored by player
                playerScore++
                onScoreChanged?.invoke(playerScore, aiScore)
                onCollision?.invoke(CollisionType.GOAL_PLAYER)
                if (playerScore >= winningScore) {
                    gameState = GameState.GAME_OVER
                    onGameOver?.invoke(true)
                } else {
                    resetPositions()
                    gameState = GameState.READY
                }
                return
            } else {
                // Bounce off top wall
                puckY = borderThickness + puckRadius
                puckVy = -puckVy * 0.95f
                onCollision?.invoke(CollisionType.WALL)
            }
        }

        // Bottom Wall / Goal
        if (puckY + puckRadius >= viewHeight - borderThickness) {
            if (puckX >= goalLeft && puckX <= goalRight) {
                // Goal scored by AI
                aiScore++
                onScoreChanged?.invoke(playerScore, aiScore)
                onCollision?.invoke(CollisionType.GOAL_AI)
                if (aiScore >= winningScore) {
                    gameState = GameState.GAME_OVER
                    onGameOver?.invoke(false)
                } else {
                    resetPositions()
                    gameState = GameState.READY
                }
                return
            } else {
                // Bounce off bottom wall
                puckY = viewHeight - borderThickness - puckRadius
                puckVy = -puckVy * 0.95f
                onCollision?.invoke(CollisionType.WALL)
            }
        }

        // --- PADDLE COLLISIONS ---
        // Player Mallet
        checkPaddleCollision(playerX, playerY, playerVx, playerVy)

        // AI Mallet
        checkPaddleCollision(aiX, aiY, aiVx, aiVy)
    }

    private fun checkPaddleCollision(mx: Float, my: Float, mvx: Float, mvy: Float) {
        val dx = puckX - mx
        val dy = puckY - my
        val dist = sqrt(dx * dx + dy * dy)
        val minDist = puckRadius + malletRadius

        if (dist < minDist) {
            val nx = dx / if (dist == 0f) 1f else dist
            val ny = dy / if (dist == 0f) 1f else dist

            // Move puck outside mallet
            puckX = mx + nx * minDist
            puckY = my + ny * minDist

            // Project velocities along normal
            val rvx = puckVx - mvx * 0.016f // scale down mallet movement impact slightly for balance
            val rvy = puckVy - mvy * 0.016f

            val velAlongNormal = rvx * nx + rvy * ny

            if (velAlongNormal < 0) {
                // Elastic bounce + extra kinetic energy transfer
                val restitution = 1.05f
                val impulse = -(1f + restitution) * velAlongNormal
                
                puckVx += impulse * nx + mvx * 0.18f
                puckVy += impulse * ny + mvy * 0.18f

                // Velocity Clamp to avoid puck tunneling
                val currentSpeed = sqrt(puckVx * puckVx + puckVy * puckVy)
                if (currentSpeed > maxPuckSpeed) {
                    puckVx = (puckVx / currentSpeed) * maxPuckSpeed
                    puckVy = (puckVy / currentSpeed) * maxPuckSpeed
                }

                onCollision?.invoke(CollisionType.PADDLE)
            }
        }
    }

    // --- RENDER UTILITIES ---

    private fun drawBackgroundGrid(canvas: Canvas) {
        val gridSpacing = viewWidth / 10
        var x = 0f
        while (x <= viewWidth) {
            canvas.drawLine(x, 0f, x, viewHeight, gridPaint)
            x += gridSpacing
        }
        var y = 0f
        while (y <= viewHeight) {
            canvas.drawLine(0f, y, viewWidth, y, gridPaint)
            y += gridSpacing
        }
    }

    private fun drawScoreboardBackground(canvas: Canvas) {
        paintText.textSize = viewHeight * 0.18f
        paintText.style = Paint.Style.STROKE
        paintText.strokeWidth = 3f

        // Player Score (Bottom Half)
        paintText.color = Color.parseColor("#150A2A") // Subdued purple-ish
        canvas.drawText(playerScore.toString(), viewWidth / 2, viewHeight * 0.72f, paintText)

        // AI Score (Top Half)
        paintText.color = Color.parseColor("#150A2A")
        canvas.drawText(aiScore.toString(), viewWidth / 2, viewHeight * 0.35f, paintText)
    }

    private fun drawTableOutline(canvas: Canvas) {
        // Draw Center dividing line
        drawNeonLine(canvas, 0f, viewHeight / 2, viewWidth, viewHeight / 2, neonPurple, 6f)

        // Center vinyl graphic
        paintWall.style = Paint.Style.STROKE
        paintWall.color = neonPurple
        paintWall.strokeWidth = 3f
        canvas.drawCircle(viewWidth / 2, viewHeight / 2, viewWidth * 0.18f, paintWall)
        
        // Draw Left & Right outer glowing walls
        drawNeonLine(canvas, borderThickness / 2, 0f, borderThickness / 2, viewHeight, neonBlue, 8f)
        drawNeonLine(canvas, viewWidth - borderThickness / 2, 0f, viewWidth - borderThickness / 2, viewHeight, neonBlue, 8f)

        // Draw Top walls (excluding goal)
        drawNeonLine(canvas, 0f, borderThickness / 2, goalLeft, borderThickness / 2, neonBlue, 8f)
        drawNeonLine(canvas, goalRight, borderThickness / 2, viewWidth, borderThickness / 2, neonBlue, 8f)

        // Draw Bottom walls (excluding goal)
        drawNeonLine(canvas, 0f, viewHeight - borderThickness / 2, goalLeft, viewHeight - borderThickness / 2, neonBlue, 8f)
        drawNeonLine(canvas, goalRight, viewHeight - borderThickness / 2, viewWidth, viewHeight - borderThickness / 2, neonBlue, 8f)

        // Draw Goal lines (pulsing glows)
        drawNeonLine(canvas, goalLeft, borderThickness / 2, goalRight, borderThickness / 2, neonMagenta, 12f)
        drawNeonLine(canvas, goalLeft, viewHeight - borderThickness / 2, goalRight, viewHeight - borderThickness / 2, neonCyan, 12f)
    }

    private fun drawPuck(canvas: Canvas) {
        // Glow outline
        paintGlow.style = Paint.Style.FILL
        paintGlow.color = neonGreen
        paintGlow.alpha = 50
        canvas.drawCircle(puckX, puckY, puckRadius + 8f, paintGlow)

        // Base green disk
        paintFill.style = Paint.Style.FILL
        paintFill.color = neonGreen
        paintFill.alpha = 255
        canvas.drawCircle(puckX, puckY, puckRadius, paintFill)

        // Vinyl label center (dark blue)
        paintFill.color = Color.parseColor("#050510")
        canvas.drawCircle(puckX, puckY, puckRadius * 0.4f, paintFill)

        // Vinyl label text/center dot
        paintFill.color = neonGreen
        canvas.drawCircle(puckX, puckY, puckRadius * 0.12f, paintFill)

        // Grooves on vinyl disk (drawn spinning)
        canvas.save()
        canvas.rotate(puckSpinAngle, puckX, puckY)
        paintWall.style = Paint.Style.STROKE
        paintWall.color = Color.parseColor("#0A2A1A")
        paintWall.strokeWidth = 2f
        canvas.drawCircle(puckX, puckY, puckRadius * 0.7f, paintWall)
        canvas.drawCircle(puckX, puckY, puckRadius * 0.85f, paintWall)
        
        // Spin indicator dot
        paintFill.color = Color.WHITE
        canvas.drawCircle(puckX + puckRadius * 0.6f, puckY, 3f, paintFill)
        canvas.restore()
    }

    private fun drawMallet(canvas: Canvas, mx: Float, my: Float, accentColor: Int, label: String) {
        // Glow shadow
        paintGlow.style = Paint.Style.FILL
        paintGlow.color = accentColor
        paintGlow.alpha = 45
        canvas.drawCircle(mx, my, malletRadius + 12f, paintGlow)

        // Outer neon ring
        paintWall.style = Paint.Style.STROKE
        paintWall.strokeWidth = 5f
        paintWall.color = accentColor
        canvas.drawCircle(mx, my, malletRadius, paintWall)

        // Body fill (Dark metal turntable vibe)
        paintFill.style = Paint.Style.FILL
        paintFill.color = Color.parseColor("#12122A")
        canvas.drawCircle(mx, my, malletRadius - 2f, paintFill)

        // Inner neon decoration (looks like turntable platters)
        paintWall.color = accentColor
        paintWall.strokeWidth = 2f
        canvas.drawCircle(mx, my, malletRadius * 0.65f, paintWall)

        // Center platter cap
        paintFill.color = accentColor
        canvas.drawCircle(mx, my, malletRadius * 0.25f, paintFill)

        // Subdued identifier label text
        paintText.textSize = malletRadius * 0.32f
        paintText.color = Color.WHITE
        paintText.alpha = 150
        paintText.style = Paint.Style.FILL
        canvas.drawText(label, mx, my + malletRadius * 0.9f, paintText)
        paintText.alpha = 255
    }

    private fun drawNeonLine(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, glowRadius: Float) {
        val backupStyle = paintWall.style
        val backupWidth = paintWall.strokeWidth
        val backupColor = paintWall.color
        val backupAlpha = paintWall.alpha

        paintWall.style = Paint.Style.STROKE

        // Glow Layer
        paintWall.color = color
        paintWall.alpha = 50
        paintWall.strokeWidth = glowRadius * 2.2f
        canvas.drawLine(x1, y1, x2, y2, paintWall)

        // Mid Layer
        paintWall.alpha = 180
        paintWall.strokeWidth = glowRadius * 1.0f
        canvas.drawLine(x1, y1, x2, y2, paintWall)

        // Bright Core
        paintWall.color = Color.WHITE
        paintWall.alpha = 255
        paintWall.strokeWidth = glowRadius * 0.3f
        canvas.drawLine(x1, y1, x2, y2, paintWall)

        paintWall.style = backupStyle
        paintWall.strokeWidth = backupWidth
        paintWall.color = backupColor
        paintWall.alpha = backupAlpha
    }
}
