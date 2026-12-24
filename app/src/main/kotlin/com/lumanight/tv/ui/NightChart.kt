package com.lumanight.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.scheduler.ScheduleCalculator
import com.lumanight.tv.scheduler.formatTimeOfDay
import java.time.Duration
import java.time.ZonedDateTime

private const val STEPS = 72

/** The night as a line: how the filter comes, stays and goes, with a dot for now. */
@Composable
internal fun NightChart(settings: AppSettings, now: ZonedDateTime, showTimes: Boolean) {
    val (start, end) = ScheduleCalculator.shownNight(now, settings) ?: return
    val length = Duration.between(start, end)
    val margin = length.dividedBy(10)
    val from = start.minus(margin)
    val span = length.plus(margin).plus(margin)
    // Without tonight's manual on or off: this is the plan.
    val plan = settings.copy(overrideUntilEpochMillis = 0L)
    val strengths = remember(plan, start, end) {
        (0..STEPS).map { step ->
            val evaluation = ScheduleCalculator.evaluateSchedule(from.plus(span.multipliedBy(step.toLong()).dividedBy(STEPS.toLong())), plan)
            if (evaluation.effectiveEnabled) evaluation.strength else 0f
        }
    }
    val amber = MaterialTheme.colorScheme.primary
    val base = MaterialTheme.colorScheme.outlineVariant
    val dot = MaterialTheme.colorScheme.onSurface
    val context = LocalContext.current
    val startText = formatTimeOfDay(context, start.hour * 60 + start.minute)
    val endText = formatTimeOfDay(context, end.hour * 60 + end.minute)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = "The night runs from $startText to $endText" },
    ) {
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val line = 2.dp.toPx()
            val top = 6.dp.toPx()
            val bottom = size.height - line
            fun at(fraction: Float, strength: Float) = Offset(size.width * fraction, bottom - (bottom - top) * strength)
            val points = strengths.mapIndexed { i, strength -> at(i / STEPS.toFloat(), strength) }
            val curve = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val area = Path().apply {
                addPath(curve)
                lineTo(size.width, bottom)
                lineTo(0f, bottom)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(amber.copy(alpha = 0.30f), amber.copy(alpha = 0.02f)), top, bottom))
            drawLine(base, Offset(0f, bottom), Offset(size.width, bottom), line)
            drawPath(curve, amber, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val passed = Duration.between(from, now).toMillis() / span.toMillis().toFloat()
            if (passed in 0f..1f) {
                val step = (passed * STEPS).toInt().coerceIn(0, STEPS - 1)
                val strength = strengths[step] + (strengths[step + 1] - strengths[step]) * (passed * STEPS - step)
                drawCircle(dot, 5.dp.toPx(), at(passed, strength))
            }
        }
        if (showTimes) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Caption(startText)
                Caption(endText)
            }
        }
    }
}
