package com.lumanight.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumanight.tv.overlay.OverlayColorMath
import kotlin.math.sin
import kotlin.random.Random

/**
 * One picture, split in two: untouched on the left, with the filter on the right. Uses the same color as the real
 * filter. The picture has what matters: snow, sky, a dark forest and white subtitles.
 */
@Composable
fun CompareView(
    dimPercent: Int,
    warmthPercent: Int,
    draggable: Boolean,
    modifier: Modifier = Modifier,
    controls: @Composable BoxScope.() -> Unit,
) {
    var split by rememberSaveable { mutableFloatStateOf(0.5f) }
    val filter = Color(OverlayColorMath.computeOverlaySpec(dimPercent, warmthPercent).argb)
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .semantics { contentDescription = "The same picture without the filter on the left and with it on the right" }
            .then(
                if (draggable) {
                    Modifier
                        .pointerInput(Unit) { detectTapGestures { split = (it.x / size.width).coerceIn(0.05f, 0.95f) } }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ -> split = (change.position.x / size.width).coerceIn(0.05f, 0.95f) }
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        Box(Modifier.fillMaxSize().landscape())
        Text(
            "I thought we'd never make it here.",
            style = TextStyle(
                color = Color.White,
                fontSize = if (draggable) 18.sp else 26.sp,
                fontWeight = FontWeight.Medium,
                shadow = Shadow(Color.Black, Offset(0f, 2f), 6f),
            ),
            modifier = Modifier.align(Alignment.Center).offset(y = maxHeight * 0.17f),
        )
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val x = size.width * split
                onDrawBehind {
                    drawRect(filter, Offset(x, 0f), Size(size.width - x, size.height))
                    drawRect(Color.White.copy(alpha = 0.85f), Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
                    if (draggable) drawCircle(Color.White, 11.dp.toPx(), Offset(x, size.height * 0.5f))
                }
            },
        )
        Label("Without", Modifier.align(Alignment.TopStart))
        Label("With", Modifier.align(Alignment.TopEnd))
        controls()
    }
}

@Composable
private fun Label(text: String, modifier: Modifier) = Text(
    text,
    color = Color.White,
    fontSize = 15.sp,
    fontWeight = FontWeight.SemiBold,
    modifier = modifier
        .padding(20.dp)
        .clip(CircleShape)
        .background(Color.Black.copy(alpha = 0.55f))
        .padding(horizontal = 14.dp, vertical = 7.dp),
)

private fun Modifier.landscape() = drawWithCache {
    val w = size.width
    val h = size.height
    val horizon = h * 0.62f
    val sky = Brush.verticalGradient(
        0f to Color(0xFF2F6FB5), 0.55f to Color(0xFF8DBDE6), 1f to Color(0xFFF7E3CF), startY = 0f, endY = horizon,
    )
    val snow = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFB9CDE4)), h * 0.2f, horizon)
    val lake = Brush.verticalGradient(listOf(Color(0xFFBFD9EC), Color(0xFF2C5F86)), horizon, h)

    fun ridge(points: List<Pair<Float, Float>>) = Path().apply {
        moveTo(0f, horizon)
        points.forEach { (x, y) -> lineTo(x * w, y * h) }
        lineTo(w, horizon)
        close()
    }
    val far = ridge(listOf(0f to 0.45f, 0.14f to 0.36f, 0.27f to 0.46f, 0.42f to 0.33f, 0.6f to 0.47f, 0.78f to 0.34f, 1f to 0.44f))
    val peaks = ridge(
        listOf(0f to 0.56f, 0.1f to 0.44f, 0.2f to 0.52f, 0.36f to 0.22f, 0.47f to 0.42f, 0.56f to 0.34f, 0.72f to 0.5f, 0.88f to 0.3f, 1f to 0.5f),
    )
    // The sides of the mountains that face away from the sun
    val shade = Path().apply {
        listOf(
            Triple(0.36f to 0.22f, 0.41f to 0.44f, 0.47f to 0.42f),
            Triple(0.56f to 0.34f, 0.61f to 0.5f, 0.72f to 0.5f),
            Triple(0.88f to 0.3f, 0.92f to 0.5f, 1f to 0.5f),
            Triple(0.1f to 0.44f, 0.13f to 0.54f, 0.2f to 0.52f),
        ).forEach { (top, middle, right) ->
            moveTo(top.first * w, top.second * h)
            lineTo(middle.first * w, middle.second * h)
            lineTo(middle.first * w, horizon)
            lineTo(right.first * w, horizon)
            lineTo(right.first * w, right.second * h)
            close()
        }
    }
    val forest = Path().apply {
        val random = Random(4)
        val count = (w / h * 34).toInt().coerceAtLeast(16)
        moveTo(0f, h * 0.68f)
        for (i in 0 until count) {
            val left = i * w / count
            val right = (i + 1) * w / count
            val base = h * (0.635f + 0.012f * sin(i * 0.5f))
            lineTo(left, base)
            lineTo((left + right) / 2, base - h * (0.05f + random.nextFloat() * 0.07f))
            lineTo(right, base)
        }
        lineTo(w, h * 0.68f)
        close()
    }
    val shore = Brush.verticalGradient(listOf(Color(0xFF16231C), Color(0xFF0A100D)), h * 0.78f, h)
    val hill = Path().apply {
        moveTo(0f, h * 0.80f)
        cubicTo(w * 0.25f, h * 0.76f, w * 0.45f, h * 0.93f, w * 0.7f, h * 0.88f)
        cubicTo(w * 0.85f, h * 0.85f, w * 0.95f, h * 0.82f, w, h * 0.84f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    onDrawBehind {
        drawRect(sky, size = Size(w, horizon + 1f))
        drawCircle(Color(0xFFFFF6DD), h * 0.045f, Offset(w * 0.68f, h * 0.16f))
        drawPath(far, Color(0xFF9DB9D6))
        drawPath(peaks, snow)
        drawPath(shade, Color(0xFF6F8DB0).copy(alpha = 0.75f))
        drawRect(lake, Offset(0f, horizon), Size(w, h - horizon))
        drawPath(forest, Color(0xFF14241C))
        drawPath(hill, shore)
    }
}
