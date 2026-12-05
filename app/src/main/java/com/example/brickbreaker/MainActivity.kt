package com.example.brickbreaker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#121212")
        setContentView(BrickBreakerView(this))
    }
}

class BrickBreakerView(context: Context) : View(context) {

    private enum class GameState { READY, PLAYING, LEVEL_CLEAR, GAME_OVER, ALL_CLEAR }

    private data class Brick(val rect: RectF, val color: Int, var isAlive: Boolean = true)

    private var state = GameState.READY
    private var level = 1
    private val maxLevel = 10
    private var lives = 3
    private var score = 0

    // 패들 및 공 속성
    private val paddle = RectF()
    private var paddleWidth = 0f
    private var paddleHeight = 32f

    private var ballX = 0f
    private var ballY = 0f
    private var ballRadius = 22f
    private var ballVx = 0f
    private var ballVy = 0f
    private var currentSpeed = 0f

    private val bricks = mutableListOf<Brick>()
    private var lastFrameTime = 0L

    // 페인트 객체
    private val bgPaint = Paint().apply { color = Color.parseColor("#121212") }
    private val paddlePaint = Paint().apply { color = Color.parseColor("#00E5FF"); isAntiAlias = true }
    private val ballPaint = Paint().apply { color = Color.WHITE; isAntiAlias = true }
    private val brickPaint = Paint().apply { isAntiAlias = true }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 48f
        isAntiAlias = true
    }
    private val centerTextPaint = Paint().apply {
        color = Color.WHITE
        textSize = 72f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }
    private val subTextPaint = Paint().apply {
        color = Color.LTGRAY
        textSize = 42f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }

    private val rowColors = listOf(
        Color.parseColor("#FF5252"),
        Color.parseColor("#FF9800"),
        Color.parseColor("#FFEB3B"),
        Color.parseColor("#4CAF50"),
        Color.parseColor("#448AFF"),
        Color.parseColor("#AB47BC")
    )

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        paddleWidth = w * 0.24f
        ballRadius = w * 0.022f
        setupLevel(level)
    }

    private fun setupLevel(targetLevel: Int) {
        level = targetLevel
        // 레벨이 오를수록 공 속도 점진적 증가 (레벨 1: 1.0배 ~ 레벨 10: 2.08배)
        val baseSpeed = height * 0.45f
        currentSpeed = baseSpeed * (1f + (level - 1) * 0.12f)

        // 패들 초기 위치
        val paddleLeft = (width - paddleWidth) / 2f
        val paddleTop = height - 180f
        paddle.set(paddleLeft, paddleTop, paddleLeft + paddleWidth, paddleTop + paddleHeight)

        // 벽돌 생성 (레벨이 올라갈수록 행 수 소폭 증가: 4줄 ~ 6줄)
        bricks.clear()
        val cols = 6
        val rows = (4 + (level - 1) / 4).coerceAtMost(6)
        val padding = 12f
        val topOffset = 180f
        val brickWidth = (width - padding * (cols + 1)) / cols
        val brickHeight = 56f

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val left = padding + c * (brickWidth + padding)
                val top = topOffset + r * (brickHeight + padding)
                bricks.add(
                    Brick(
                        RectF(left, top, left + brickWidth, top + brickHeight),
                        rowColors[r % rowColors.size]
                    )
                )
            }
        }

        resetBallOnPaddle()
        state = GameState.READY
    }

    private fun resetBallOnPaddle() {
        ballX = paddle.centerX()
        ballY = paddle.top - ballRadius - 4f
        val launchAngle = Math.toRadians(30.0)
        ballVx = (currentSpeed * sin(launchAngle)).toFloat()
        ballVy = -(currentSpeed * cos(launchAngle)).toFloat()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val now = System.currentTimeMillis()
        val dt = if (lastFrameTime == 0L) 0f else ((now - lastFrameTime) / 1000f).coerceAtMost(0.05f)
        lastFrameTime = now

        if (state == GameState.PLAYING) {
            updatePhysics(dt)
        }

        // 배경
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 상단 상태바 (레벨, 점수, 목숨)
        canvas.drawText("LV.$level / $maxLevel", 40f, 100f, textPaint)
        canvas.drawText("SCORE: $score", width * 0.38f, 100f, textPaint)
        canvas.drawText("♥".repeat(lives), width - 220f, 100f, textPaint)

        // 벽돌 그리기
        for (brick in bricks) {
            if (brick.isAlive) {
                brickPaint.color = brick.color
                canvas.drawRoundRect(brick.rect, 10f, 10f, brickPaint)
            }
        }

        // 패들 & 공 그리기
        canvas.drawRoundRect(paddle, 16f, 16f, paddlePaint)
        canvas.drawCircle(ballX, ballY, ballRadius, ballPaint)

        // 상태별 안내 문구
        when (state) {
            GameState.READY -> drawOverlay(canvas, "LEVEL $level", "화면을 터치해 시작")
            GameState.LEVEL_CLEAR -> drawOverlay(canvas, "LEVEL $level CLEAR!", "터치해서 다음 레벨로")
            GameState.GAME_OVER -> drawOverlay(canvas, "GAME OVER", "터치해서 처음부터 다시 시작")
            GameState.ALL_CLEAR -> drawOverlay(canvas, "ALL CLEAR!", "10단계 모두 완료! 터치해 재시작")
            GameState.PLAYING -> {}
        }

        postInvalidateOnAnimation()
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String) {
        canvas.drawText(title, width / 2f, height / 2f, centerTextPaint)
        canvas.drawText(subtitle, width / 2f, height / 2f + 80f, subTextPaint)
    }

    private fun updatePhysics(dt: Float) {
        ballX += ballVx * dt
        ballY += ballVy * dt

        // 좌우 벽 충돌
        if (ballX - ballRadius < 0f) {
            ballX = ballRadius
            ballVx = abs(ballVx)
        } else if (ballX + ballRadius > width) {
            ballX = width - ballRadius
            ballVx = -abs(ballVx)
        }

        // 상단 벽 충돌
        if (ballY - ballRadius < 130f) {
            ballY = 130f + ballRadius
            ballVy = abs(ballVy)
        }

        // 패들 충돌 (맞은 위치에 따라 반사각 조절)
        if (ballVy > 0 &&
            ballY + ballRadius >= paddle.top &&
            ballY - ballRadius <= paddle.bottom &&
            ballX >= paddle.left - ballRadius &&
            ballX <= paddle.right + ballRadius
        ) {
            val hitPos = ((ballX - paddle.centerX()) / (paddle.width() / 2f)).coerceIn(-1f, 1f)
            val maxBounceAngle = Math.toRadians(60.0)
            val bounceAngle = hitPos * maxBounceAngle

            ballVx = (currentSpeed * sin(bounceAngle)).toFloat()
            ballVy = -(currentSpeed * cos(bounceAngle)).toFloat()
            ballY = paddle.top - ballRadius
        }

        // 벽돌 충돌
        for (brick in bricks) {
            if (!brick.isAlive) continue

            val closestX = ballX.coerceIn(brick.rect.left, brick.rect.right)
            val closestY = ballY.coerceIn(brick.rect.top, brick.rect.bottom)
            val dx = ballX - closestX
            val dy = ballY - closestY

            if (dx * dx + dy * dy <= ballRadius * ballRadius) {
                if (abs(dx) > abs(dy)) {
                    ballVx = -ballVx
                } else {
                    ballVy = -ballVy
                }
                brick.isAlive = false
                score += 10 * level
                break
            }
        }

        // 레벨 클리어 판정
        if (bricks.none { it.isAlive }) {
            state = if (level >= maxLevel) GameState.ALL_CLEAR else GameState.LEVEL_CLEAR
            return
        }

        // 바닥 추락 판정
        if (ballY - ballRadius > height) {
            lives--
            if (lives <= 0) {
                state = GameState.GAME_OVER
            } else {
                resetBallOnPaddle()
                state = GameState.READY
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                when (state) {
                    GameState.READY -> {
                        state = GameState.PLAYING
                        lastFrameTime = System.currentTimeMillis()
                    }
                    GameState.LEVEL_CLEAR -> setupLevel(level + 1)
                    GameState.GAME_OVER, GameState.ALL_CLEAR -> {
                        lives = 3
                        score = 0
                        setupLevel(1)
                    }
                    GameState.PLAYING -> movePaddle(event.x)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (state == GameState.PLAYING || state == GameState.READY) {
                    movePaddle(event.x)
                    if (state == GameState.READY) {
                        ballX = paddle.centerX()
                    }
                }
            }
        }
        return true
    }

    private fun movePaddle(touchX: Float) {
        val halfWidth = paddleWidth / 2f
        val newCenter = touchX.coerceIn(halfWidth, width - halfWidth)
        paddle.offsetTo(newCenter - halfWidth, paddle.top)
    }
}
