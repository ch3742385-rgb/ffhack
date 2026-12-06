package com.ff.hack.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.os.Handler
import android.os.Looper
import com.ff.hack.vision.EnemyDetector

/**
 * AccessibilityService — simula gestos de toque para o aimbot.
 *
 * Recebe coordenadas via singleton e executa swipe/tap no ponto alvo.
 * Dois modos:
 *   - TAP: toca diretamente no inimigo (funciona se o jogo usar toque simples de mira)
 *   - SWIPE: arrasta da posição atual da mira até o alvo (mais natural, menos detectável)
 */
class AimAccessibility : AccessibilityService() {

    companion object {
        var instance: AimAccessibility? = null
        var aimbotEnabled = true
        var sensitivity = 50  // 0-100, controla velocidade do swipe

        /**
         * Chama do HackService — executa o gesto de mira no inimigo mais próximo.
         * centerX/Y = centro atual da tela (ponto de origem do swipe)
         */
        fun aimAt(enemy: EnemyDetector.Enemy, screenW: Int, screenH: Int) {
            val svc = instance ?: return
            if (!aimbotEnabled) return

            val targetX = enemy.centerX.toFloat()
            // mira na cabeça: 15% abaixo do topo do box
            val targetY = enemy.box.top.toFloat() + enemy.box.height() * 0.15f

            val originX = screenW / 2f
            val originY = screenH / 2f

            // duração do swipe proporcional à sensibilidade (menos = mais rápido)
            val duration = (80L + (100 - sensitivity) * 2L).coerceIn(50L, 300L)

            svc.performSwipe(originX, originY, targetX, targetY, duration)
        }
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /**
     * Swipe suave de (x1,y1) até (x2,y2) em [duration]ms.
     * Usa quadratic bezier levemente aleatório para parecer humano.
     */
    private fun performSwipe(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long) {
        val path = Path()
        path.moveTo(x1, y1)

        // ponto de controle levemente desviado (simula mão humana)
        val midX = (x1 + x2) / 2f + (Math.random() * 20 - 10).toFloat()
        val midY = (y1 + y2) / 2f + (Math.random() * 20 - 10).toFloat()
        path.quadTo(midX, midY, x2, y2)

        val stroke = GestureDescription.StrokeDescription(path, 0L, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }
}
