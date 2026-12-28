package com.carmobile.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

private const val MAX_DIAL_SPEED = 240
private const val DIAL_START = 135f
private const val DIAL_SWEEP = 270f
private val NeedleColor = Color(0xFFF5A052)

@Composable
internal fun JourneySpeedometer(speed: Int?, diameter: Dp) {
    val dialSpeed by animateFloatAsState(
        targetValue = (speed ?: 0).coerceIn(0, MAX_DIAL_SPEED).toFloat(),
        animationSpec = tween(320),
        label = "GPS speed needle",
    )
    val textMeasurer = rememberTextMeasurer()
    val tickLabel = TextStyle(
        color = Color(0xFFD5DDDD),
        fontSize = (diameter.value * .046f).coerceIn(10f, 18f).sp,
        fontWeight = FontWeight.Medium,
    )

    Box(Modifier.size(diameter)) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF727B7D), Color(0xFF20282B), Color(0xFF495457))), radius)
            drawCircle(Color(0xFF0C1012), radius * .974f)
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF232C30), Color(0xFF111719)), center, radius),
                radius * .931f,
            )
            drawCircle(Color(0xFF414A4C), radius * .931f, style = Stroke(1.dp.toPx()))

            val arcRadius = radius * .87f
            val arcSize = Size(arcRadius * 2, arcRadius * 2)
            val arcOrigin = center - Offset(arcRadius, arcRadius)
            val arcStroke = Stroke(radius * .017f, cap = StrokeCap.Round)
            drawArc(Color(0xFF3E4B4F), DIAL_START, DIAL_SWEEP, useCenter = false,
                topLeft = arcOrigin, size = arcSize, style = arcStroke)
            if (speed != null && dialSpeed > 0f) {
                drawArc(NeedleColor, DIAL_START, DIAL_SWEEP * dialSpeed / MAX_DIAL_SPEED, useCenter = false,
                    topLeft = arcOrigin, size = arcSize, style = arcStroke)
            }

            for (mark in 0..MAX_DIAL_SPEED step 10) {
                val angle = DIAL_START + DIAL_SWEEP * mark / MAX_DIAL_SPEED
                val major = mark % 40 == 0
                drawLine(
                    color = if (major) Color(0xFFDCE5E4) else Color(0xFF78898B),
                    start = center + dialOffset(angle, radius * if (major) .738f else .786f),
                    end = center + dialOffset(angle, radius * .837f),
                    strokeWidth = radius * if (major) .014f else .007f,
                    cap = StrokeCap.Round,
                )
                if (major) {
                    val label = textMeasurer.measure(mark.toString(), tickLabel)
                    val anchor = center + dialOffset(angle, radius * .622f)
                    drawText(label, topLeft = anchor - Offset(label.size.width / 2f, label.size.height / 2f))
                }
            }

            if (speed != null) {
                val angle = DIAL_START + DIAL_SWEEP * dialSpeed / MAX_DIAL_SPEED
                val tail = center + dialOffset(angle + 180f, radius * .16f)
                val tip = center + dialOffset(angle, radius * .715f)
                val base = dialOffset(angle + 90f, radius * .024f)
                drawPath(Path().apply {
                    moveTo(tail.x - base.x, tail.y - base.y)
                    lineTo(tip.x, tip.y)
                    lineTo(tail.x + base.x, tail.y + base.y)
                    close()
                }, NeedleColor)
            }
            drawCircle(Color(0xFF0D1417), radius * .070f)
            drawCircle(if (speed == null) Color(0xFF4E5C5E) else NeedleColor, radius * .035f)
        }

        // Keep the digital readout in the open lower section of the analog dial.
        Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.fillMaxHeight(.60f))
            val speedSize = (diameter.value * .18f).sp
            Text(
                speed?.toString() ?: "—",
                color = if (speed == null) Muted else Ivory,
                style = TextStyle(
                    fontSize = speedSize, lineHeight = speedSize,
                    fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Text("km/sa", color = Muted, fontSize = (diameter.value * .045f).coerceIn(11f, 16f).sp, maxLines = 1)
        }
    }
}

private fun dialOffset(angle: Float, radius: Float): Offset {
    val radians = Math.toRadians(angle.toDouble())
    return Offset(cos(radians).toFloat() * radius, sin(radians).toFloat() * radius)
}
