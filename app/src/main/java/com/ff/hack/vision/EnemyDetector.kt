package com.ff.hack.vision

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect

/**
 * Detecta inimigos no Free Fire por cor.
 *
 * Free Fire usa outline vermelho/laranja nos personagens quando
 * o marcador de inimigo está visível. Este detector varre o bitmap
 * procurando clusters de pixels nessa faixa de cor e retorna
 * bounding boxes de cada cluster encontrado.
 *
 * Parâmetros de cor calibrados para FF (podem precisar de ajuste
 * dependendo do tema/skin do jogo):
 *   H: 0–20 ou 340–360  (vermelho/laranja)
 *   S: > 0.5
 *   V: > 0.4
 *
 * Estratégia: downsample 4x pra velocidade, varrer linha por linha,
 * agrupar pixels contíguos em clusters, filtrar por tamanho mínimo.
 */
object EnemyDetector {

    data class Enemy(val box: Rect, val centerX: Int, val centerY: Int)

    // faixa HSV do outline vermelho do FF
    private const val HUE_LOW_A  = 0f
    private const val HUE_HIGH_A = 20f
    private const val HUE_LOW_B  = 340f
    private const val HUE_HIGH_B = 360f
    private const val SAT_MIN    = 0.45f
    private const val VAL_MIN    = 0.35f

    // tamanho mínimo de cluster (em pixels do bitmap reduzido)
    private const val MIN_CLUSTER_PX = 6
    private const val MAX_CLUSTER_PX = 800

    // fator de downscale para velocidade
    private const val SCALE = 4

    fun detect(bitmap: Bitmap, sensitivity: Int = 50): List<Enemy> {
        val w = bitmap.width / SCALE
        val h = bitmap.height / SCALE

        // downsample
        val small = Bitmap.createScaledBitmap(bitmap, w, h, false)

        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        small.recycle()

        val mask = BooleanArray(w * h)
        val hsv = FloatArray(3)

        // ajusta limiar de saturação por sensibilidade (0-100)
        val satThresh = SAT_MIN - (sensitivity - 50) * 0.004f

        // passo 1: marcar pixels na faixa de cor
        for (i in pixels.indices) {
            val c = pixels[i]
            Color.colorToHSV(c, hsv)
            val h2 = hsv[0]; val s = hsv[1]; val v = hsv[2]
            if (s >= satThresh && v >= VAL_MIN &&
                ((h2 in HUE_LOW_A..HUE_HIGH_A) || (h2 in HUE_LOW_B..HUE_HIGH_B))) {
                mask[i] = true
            }
        }

        // passo 2: flood-fill por vizinhança 4-conectada → clusters
        val visited = BooleanArray(w * h)
        val enemies = mutableListOf<Enemy>()

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                if (!mask[idx] || visited[idx]) continue

                // BFS
                val queue = ArrayDeque<Int>()
                queue.add(idx)
                visited[idx] = true
                var minX = x; var maxX = x; var minY = y; var maxY = y
                var count = 0

                while (queue.isNotEmpty()) {
                    val cur = queue.removeFirst()
                    count++
                    val cx = cur % w; val cy = cur / w
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    // 4 vizinhos
                    for ((dx, dy) in listOf(0 to -1, 0 to 1, -1 to 0, 1 to 0)) {
                        val nx = cx + dx; val ny = cy + dy
                        if (nx < 0 || nx >= w || ny < 0 || ny >= h) continue
                        val ni = ny * w + nx
                        if (!mask[ni] || visited[ni]) continue
                        visited[ni] = true
                        queue.add(ni)
                    }
                }

                if (count < MIN_CLUSTER_PX || count > MAX_CLUSTER_PX) continue

                // reconverte coords para escala original
                val box = Rect(
                    minX * SCALE, minY * SCALE,
                    (maxX + 1) * SCALE, (maxY + 1) * SCALE
                )
                enemies.add(Enemy(box, (box.left + box.right) / 2, (box.top + box.bottom) / 2))
            }
        }

        // ordena por tamanho decrescente (maior cluster = inimigo mais próximo)
        return enemies.sortedByDescending { (it.box.width() * it.box.height()) }
    }

    /**
     * Retorna o inimigo mais próximo do centro da tela (alvo do aimbot).
     * Se aimAtHead=true, mira no topo do bounding box em vez do centro.
     */
    fun closestToCenter(enemies: List<Enemy>, screenW: Int, screenH: Int, aimAtHead: Boolean = true): Enemy? {
        if (enemies.isEmpty()) return null
        val cx = screenW / 2f
        val cy = screenH / 2f
        return enemies.minByOrNull { e ->
            val tx = e.centerX.toFloat()
            val ty = if (aimAtHead) e.box.top.toFloat() + e.box.height() * 0.15f else e.centerY.toFloat()
            val dx = tx - cx; val dy = ty - cy
            dx * dx + dy * dy
        }
    }
}
