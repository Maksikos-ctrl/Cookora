package com.cookora.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.cookora.domain.model.StepAction
import com.cookora.ui.theme.LocalDarkTheme
import com.cookora.ui.theme.LocalMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A small animated illustration of what happens in a step, using the step's own ingredients. */
@Composable
fun StepScene(action: StepAction, emojis: List<String>, modifier: Modifier = Modifier) {
    val reduced = LocalMotion.current.reduced
    val time by produceState(0.35f, reduced) {
        if (reduced) return@produceState
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1e9f }
    }
    val measurer = rememberTextMeasurer()
    val pieces = remember(emojis) { emojis.ifEmpty { listOf("🥄") }.map { measurer.measure(it, TextStyle(fontSize = 34.sp)) } }
    val dark = LocalDarkTheme.current
    val background = when (action) {
        StepAction.FRY, StepAction.BAKE -> if (dark) listOf(Color(0xFF3A2413), Color(0xFF1C1610)) else listOf(Color(0xFFFFE9CF), Color(0xFFFBD2A3))
        else -> if (dark) listOf(Color(0xFF1F3A2D), Color(0xFF14201A)) else listOf(Color(0xFFEAF3E8), Color(0xFFCFE3D2))
    }
    Box(modifier.background(Brush.verticalGradient(background))) {
        Canvas(Modifier.fillMaxSize()) {
            val scene = Scene(this, time, pieces)
            when (action) {
                StepAction.CHOP -> scene.chop()
                StepAction.MIX -> scene.mix()
                StepAction.BOIL -> scene.pot(bubbles = 14)
                StepAction.SIMMER -> scene.pot(bubbles = 6)
                StepAction.FRY -> scene.fry()
                StepAction.BAKE -> scene.bake()
                StepAction.REST -> scene.rest()
                StepAction.SERVE -> scene.serve()
            }
        }
    }
}

private class Scene(private val d: DrawScope, private val t: Float, private val pieces: List<TextLayoutResult>) {
    private val cx = d.size.width / 2
    private val cy = d.size.height / 2
    private val u = minOf(d.size.width / 2.2f, d.size.height) / 10

    private val steel = Color(0xFF6F7B75)
    private val steelDark = Color(0xFF38423D)
    private val wood = Color(0xFFC08A55)
    private val woodDark = Color(0xFF9A693B)

    private fun piece(index: Int, x: Float, y: Float, angle: Float = 0f) {
        val glyph = pieces[index % pieces.size]
        d.rotate(angle, Offset(x, y)) { drawText(glyph, topLeft = Offset(x - glyph.size.width / 2f, y - glyph.size.height / 2f)) }
    }

    private fun shadow(y: Float, width: Float) =
        d.drawOval(Color.Black.copy(alpha = 0.13f), Offset(cx - width / 2, y - u * 0.4f), Size(width, u * 0.9f))

    private fun steam(y: Float, count: Int = 3) = repeat(count) { i ->
        val phase = (t * 0.45f + i / count.toFloat()) % 1f
        val x = cx + (i - (count - 1) / 2f) * u * 2.4f
        val top = y - phase * u * 3
        val path = Path().apply {
            moveTo(x, top)
            cubicTo(x - u * 0.7f, top - u * 0.7f, x + u * 0.7f, top - u * 1.3f, x, top - u * 2)
        }
        d.drawPath(path, Color.White.copy(alpha = 0.6f * sin(phase * PI.toFloat())), style = Stroke(u * 0.35f, cap = StrokeCap.Round))
    }

    fun chop() {
        val board = cy + u * 2.2f
        shadow(board + u * 1.4f, u * 15)
        d.drawRoundRect(woodDark, Offset(cx - u * 7, board), Size(u * 14, u * 1.5f), CornerRadius(u * 0.6f))
        d.drawRoundRect(wood, Offset(cx - u * 7, board), Size(u * 14, u * 1.1f), CornerRadius(u * 0.6f))
        pieces.indices.forEach { piece(it, cx - u * 4.6f + it * u * 2.6f, board - u * 0.9f) }
        val beat = abs(sin(t * 5))
        val x = cx + u * 2.8f + sin(t * 0.8f) * u * 1.6f
        val y = board - u * 0.2f - beat * u * 2.6f
        d.rotate(-9f * beat, Offset(x + u * 5, y)) {
            val blade = Path().apply {
                moveTo(x - u * 2.8f, y)
                quadraticTo(x - u * 2.4f, y - u * 2, x - u * 0.4f, y - u * 2.1f)
                lineTo(x + u * 2.4f, y - u * 2.1f)
                lineTo(x + u * 2.4f, y)
                close()
            }
            drawPath(blade, Brush.verticalGradient(listOf(Color(0xFFDCE3DF), Color(0xFFA9B4AE)), y - u * 2, y))
            drawRoundRect(steelDark, Offset(x + u * 2.3f, y - u * 2.2f), Size(u * 3.6f, u * 1.1f), CornerRadius(u * 0.5f))
        }
    }

    fun mix() {
        shadow(cy + u * 4.3f, u * 9)
        val rim = cy - u * 0.4f
        pieces.indices.forEach {
            val a = t * 2.2f + it * 2 * PI.toFloat() / pieces.size
            piece(it, cx + cos(a) * u * 2.7f, rim - u * 0.7f + sin(a) * u * 0.7f, a * 40)
        }
        val spoon = Offset(cx + cos(t * 2.2f) * u * 1.9f, rim + u * 0.4f)
        d.drawLine(woodDark, spoon, Offset(cx + u * 3.6f + cos(t * 2.2f) * u, rim - u * 5.2f), u * 0.6f, StrokeCap.Round)
        val bowl = Path().apply {
            moveTo(cx - u * 5, rim)
            cubicTo(cx - u * 4.8f, cy + u * 5.6f, cx + u * 4.8f, cy + u * 5.6f, cx + u * 5, rim)
            close()
        }
        d.drawPath(bowl, Brush.verticalGradient(listOf(Color(0xFFFFFDF6), Color(0xFFDED6C2)), rim, cy + u * 4.5f))
        d.drawRoundRect(Color(0xFF2D6A4F), Offset(cx - u * 5.2f, rim - u * 0.3f), Size(u * 10.4f, u * 0.7f), CornerRadius(u * 0.35f))
    }

    fun pot(bubbles: Int) {
        val top = cy - u * 1.3f
        shadow(cy + u * 4.6f, u * 12)
        flames(cy + u * 4.5f)
        steam(top - u * 1.6f)
        pieces.indices.forEach {
            piece(it, cx + (it - (pieces.size - 1) / 2f) * u * 2.4f, top - u * 0.4f + sin(t * 3 + it) * u * 0.45f, sin(t * 2 + it) * 12)
        }
        repeat(bubbles) { i ->
            val phase = (t * (0.7f + i % 3 * 0.25f) + i * 0.37f) % 1f
            val x = cx + sin(i * 12.9f) * u * 4
            d.drawCircle(Color.White.copy(alpha = 0.75f * (1 - phase)), u * (0.2f + 0.4f * phase), Offset(x, top - u * 0.1f - phase * u * 0.9f))
        }
        listOf(-1, 1).forEach {
            d.drawRoundRect(steelDark, Offset(cx + it * u * 5.9f - u * 0.9f, top + u * 0.9f), Size(u * 1.8f, u * 0.9f), CornerRadius(u * 0.4f))
        }
        d.drawRoundRect(
            Brush.horizontalGradient(listOf(steelDark, steel, steelDark), cx - u * 5.2f, cx + u * 5.2f),
            Offset(cx - u * 5.2f, top), Size(u * 10.4f, u * 5.2f), CornerRadius(u * 1.2f),
        )
        d.drawRoundRect(Color(0xFF9AA7A0), Offset(cx - u * 5.5f, top - u * 0.2f), Size(u * 11, u * 0.7f), CornerRadius(u * 0.35f))
    }

    fun fry() {
        val rim = cy + u * 1.6f
        shadow(cy + u * 4.4f, u * 11)
        flames(cy + u * 4.4f)
        steam(rim - u * 3.2f)
        pieces.indices.forEach {
            val hop = abs(sin(t * 2.6f + it * 0.8f))
            piece(it, cx - u + (it - (pieces.size - 1) / 2f) * u * 2.3f, rim - u * 0.8f - hop * u * 2.4f, sin(t * 2.6f + it) * 50)
        }
        d.drawLine(steelDark, Offset(cx + u * 3.8f, rim + u * 0.5f), Offset(cx + u * 9.5f, rim - u * 0.7f), u * 0.95f, StrokeCap.Round)
        val pan = Path().apply {
            moveTo(cx - u * 6, rim)
            cubicTo(cx - u * 5.2f, rim + u * 2.6f, cx + u * 3.2f, rim + u * 2.6f, cx + u * 4, rim)
            close()
        }
        d.drawPath(pan, Brush.verticalGradient(listOf(steel, steelDark), rim, rim + u * 2))
        d.drawRoundRect(Color(0xFF85928B), Offset(cx - u * 6.2f, rim - u * 0.25f), Size(u * 10.4f, u * 0.55f), CornerRadius(u * 0.27f))
        repeat(7) { i ->
            val phase = (t * 1.6f + i * 0.29f) % 1f
            val x = cx - u + sin(i * 7.7f) * u * 4 * (0.6f + phase * 0.5f)
            d.drawCircle(Color(0xFFFFB259).copy(alpha = 1 - phase), u * 0.15f, Offset(x, rim - sin(phase * PI.toFloat()) * u * 2))
        }
    }

    private fun flames(y: Float) = repeat(5) { i ->
        val x = cx + (i - 2) * u * 1.6f
        val height = u * (1.1f + 0.35f * sin(t * 9 + i * 2))
        fun flame(scale: Float, color: Color) = d.drawPath(
            Path().apply {
                moveTo(x, y - height * scale)
                quadraticTo(x + u * 0.75f * scale, y, x, y + u * 0.15f)
                quadraticTo(x - u * 0.75f * scale, y, x, y - height * scale)
            },
            color,
        )
        flame(1f, Color(0xFFFF9F43))
        flame(0.55f, Color(0xFFFFE08A))
    }

    fun bake() {
        shadow(cy + u * 4.8f, u * 13)
        d.drawRoundRect(steelDark, Offset(cx - u * 6, cy - u * 4.4f), Size(u * 12, u * 9.2f), CornerRadius(u))
        val glow = 0.78f + 0.22f * sin(t * 2.4f)
        val window = Rect(Offset(cx - u * 4.9f, cy - u * 2.3f), Size(u * 9.8f, u * 6))
        d.drawRoundRect(
            Brush.radialGradient(listOf(Color(0xFFFFB259).copy(alpha = glow), Color(0xFF7A3510)), window.center, u * 6),
            window.topLeft, window.size, CornerRadius(u * 0.8f),
        )
        d.drawLine(Color(0xFFB9C3BD), Offset(window.left + u * 0.4f, cy + u * 2), Offset(window.right - u * 0.4f, cy + u * 2), u * 0.25f, StrokeCap.Round)
        val rise = sin(t * 0.9f) * u * 0.12f
        pieces.indices.take(3).forEach { piece(it, cx + (it - (pieces.size.coerceAtMost(3) - 1) / 2f) * u * 2.8f, cy + u * 0.7f - rise) }
        repeat(4) { d.drawCircle(if (it == 0) Color(0xFFFF9F43) else steel, u * 0.4f, Offset(cx - u * 3 + it * u * 2, cy - u * 3.4f)) }
    }

    fun rest() {
        shadow(cy + u * 4.6f, u * 8)
        d.drawCircle(Color(0xFFFFFDF6), u * 4.2f, Offset(cx, cy))
        d.drawCircle(Color(0xFF2D6A4F), u * 4.2f, Offset(cx, cy), style = Stroke(u * 0.6f))
        repeat(12) {
            val a = it * PI.toFloat() / 6
            d.drawCircle(steelDark, if (it % 3 == 0) u * 0.24f else u * 0.13f, Offset(cx + cos(a) * u * 3.3f, cy + sin(a) * u * 3.3f))
        }
        d.rotate(t * 60, Offset(cx, cy)) { drawLine(Color(0xFFFF9F43), Offset(cx, cy), Offset(cx, cy - u * 2.9f), u * 0.3f, StrokeCap.Round) }
        d.rotate(t * 5 + 60, Offset(cx, cy)) { drawLine(steelDark, Offset(cx, cy), Offset(cx, cy - u * 1.9f), u * 0.45f, StrokeCap.Round) }
        d.drawCircle(steelDark, u * 0.4f, Offset(cx, cy))
    }

    fun serve() {
        val plate = cy + u * 2.6f
        shadow(plate + u * 1.1f, u * 14)
        d.drawOval(Color(0xFFE2DAC6), Offset(cx - u * 6.8f, plate - u * 0.9f), Size(u * 13.6f, u * 2.4f))
        d.drawOval(Color(0xFFFFFDF6), Offset(cx - u * 6.6f, plate - u * 1.1f), Size(u * 13.2f, u * 2))
        pieces.indices.forEach {
            // Ingredients drop onto the plate one after another, then rest.
            val fall = ((t - it * 0.35f) / 0.6f).coerceIn(0f, 1f)
            val y = plate - u * 1.4f - (1 - fall) * (1 - fall) * u * 7
            if (fall > 0) piece(it, cx + (it - (pieces.size - 1) / 2f) * u * 2.5f, y)
        }
        steam(plate - u * 3.4f)
    }
}
