package com.ff.hack.overlay

import android.content.Context
import android.graphics.*
import android.view.View
import android.view.WindowManager
import com.ff.hack.vision.EnemyDetector

/**
 * Overlay transparente que desenha bounding boxes (ESP) sobre os inimigos detectados.
 * Usa TYPE_APPLICATION_OVERLAY — requer permissão SYSTEM_ALERT_WINDOW.
 */
class EspOverlay(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayView: OverlayView = OverlayView(context)
    private var added = false

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    )

    fun show() {
        if (!added) {
            wm.addView(overlayView, params)
            added = true
        }
    }

    fun hide() {
        if (added) {
            wm.removeView(overlayView)
            added = false
        }
    }

    fun update(enemies: List<EnemyDetector.Enemy>) {
        overlayView.enemies = enemies
        overlayView.postInvalidate()
    }

    // ─────────────── View de desenho ───────────────

    inner class OverlayView(context: Context) : View(context) {

        var enemies: List<EnemyDetector.Enemy> = emptyList()

        private val paintBox = Paint().apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 3f
            isAntiAlias = true
        }
        private val paintHead = Paint().apply {
            color = Color.YELLOW
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        private val paintText = Paint().apply {
            color = Color.WHITE
            textSize = 28f
            isFakeBoldText = true
            isAntiAlias = true
        }
        private val paintShadow = Paint().apply {
            color = Color.BLACK
            textSize = 28f
            isFakeBoldText = true
            isAntiAlias = true
            maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            enemies.forEachIndexed { i, enemy ->
                val box = enemy.box

                // caixa ESP
                canvas.drawRect(box, paintBox)

                // ponto na cabeça (topo do box)
                val headX = (box.left + box.right) / 2f
                val headY = box.top.toFloat() + box.height() * 0.1f
                canvas.drawCircle(headX, headY, 6f, paintHead)

                // label distância estimada (proporcional ao tamanho do box)
                val dist = (10000f / (box.width() * box.height()).coerceAtLeast(1)).toInt()
                val label = "~${dist}m"
                canvas.drawText(label, box.left.toFloat(), box.top - 8f, paintShadow)
                canvas.drawText(label, box.left.toFloat(), box.top - 8f, paintText)
            }
        }
    }
}
