package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import com.example.R
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.min

private val DigitalFont = FontFamily(Font(R.font.dseg7_classic_bold, FontWeight.Bold))

// ---- Geometry of the rosary: same loops and bead counts as the islambook.com counter ----

private class Ring(val beadCount: Int, val points: String, val radius: Float)

private const val LOOP_A = "-.52 64|-.6 58 -1 55 -1 38|-1 23 -.79 16.5 -.53 14|-.22 11 .12 5.8 .45 7.2|.79 8.7 1 19 1 36|1 55 .73 67.5 .36 69.5|.01 71.5 -.3 64 -.52 64"
private const val LOOP_B = "-.52 64|-.7 60 -.87 53 -.87 37|-.87 17.5 -.67 6.8 -.42 4.9|-.13 2.7 .22 3.6 .46 3.9|.8 4.35 .99 16.5 1 34|1.02 52 .8 62 .52 64.3|.23 67 -.12 65.4 -.49 61"
private const val LOOP_C = "-.49 61|-.72 58.5 -.99 56 -1 38.5|-1.02 23 -.81 12.5 -.58 11.2|-.28 8.8 .1 11.5 .35 10.4|.7 8.7 .83 24.6 .84 39.5|.85 57.8 .65 68 .38 71|.06 75 -.25 73 -.52 64"

/** Up to 33 repeats: one loop (25 or 33 beads). More than that: two loops of 50 small beads. */
private fun ringsFor(limit: Int): List<Ring> = when {
    limit < 1 -> emptyList()
    limit > 33 -> listOf(Ring(50, LOOP_B, 3.8f), Ring(50, LOOP_C, 3.8f))
    limit <= 25 -> listOf(Ring(25, LOOP_A, 6.2f))
    else -> listOf(Ring(33, LOOP_A, 5.4f))
}

private class Bead(val x: Float, val y: Float, val angle: Float, val rx: Float, val ry: Float)
private class RosaryShape(val cords: List<Path>, val beads: List<Bead>)

private fun buildPath(points: String): Path {
    val path = Path()
    points.split("|").forEachIndexed { i, segment ->
        val v = segment.trim().split(" ").map { it.toFloat() }
        // even positions are x (140 + e * 112), odd positions are y (4 + e * 1.55)
        fun px(k: Int) = 140f + v[k] * 112f
        fun py(k: Int) = 4f + v[k] * 1.55f
        if (i == 0) path.moveTo(px(0), py(1))
        else path.cubicTo(px(0), py(1), px(2), py(3), px(4), py(5))
    }
    return path
}

private fun buildShape(limit: Int): RosaryShape {
    val cords = mutableListOf<Path>()
    val beads = mutableListOf<Bead>()
    for (ring in ringsFor(limit)) {
        val path = buildPath(ring.points)
        cords += path
        val measure = PathMeasure().apply { setPath(path, false) }
        val step = (measure.length - 10f) / ring.beadCount
        for (a in 0 until ring.beadCount) {
            val d = 5f + step * (a + 0.5f)
            val p = measure.getPosition(d)
            val q = measure.getPosition(d + 1f)
            val angle = Math.toDegrees(atan2((q.y - p.y).toDouble(), (q.x - p.x).toDouble())).toFloat()
            beads += Bead(p.x, p.y, angle, ring.radius * 1.12f, ring.radius * 0.8f)
        }
    }
    return RosaryShape(cords, beads)
}

/** The bead that is current after [completed] repeats (1-based, wraps around the loop); -1 for none. */
private fun activeBeadIndex(completed: Int, beadCount: Int): Int =
    if (completed > 0 && beadCount > 0) (completed - 1) % beadCount else -1

private fun shortestAngle(from: Float, to: Float): Float {
    val d = ((to - from + 540f) % 360f) - 180f
    return from + d
}

// ---- Drawing ----

private fun DrawScope.drawBeadShape(
    bead: Bead,
    x: Float,
    y: Float,
    angle: Float,
    colors: Triple<Color, Color, Color>,
    alpha: Float = 1f,
    scale: Float = 1f,
    stroke: Color? = null
) {
    val rx = bead.rx * scale
    val ry = bead.ry * scale
    withTransform({
        translate(x, y)
        rotate(angle, Offset.Zero)
    }) {
        val brush = Brush.radialGradient(
            0f to colors.first,
            0.55f to colors.second,
            1f to colors.third,
            center = Offset(-0.34f * rx, -0.48f * ry),
            radius = 0.77f * 2f * rx
        )
        drawOval(brush = brush, topLeft = Offset(-rx, -ry), size = Size(2 * rx, 2 * ry), alpha = alpha)
        if (stroke != null) {
            drawOval(color = stroke, topLeft = Offset(-rx, -ry), size = Size(2 * rx, 2 * ry), style = Stroke(width = 0.65f))
        }
    }
}

@Composable
private fun RosaryStage(limit: Int, completed: Int, accent: Color, modifier: Modifier = Modifier) {
    val shape = remember(limit) { buildShape(limit) }
    val activeIdx = activeBeadIndex(completed, shape.beads.size)

    // The current bead slides along the string; a wrap-around or a reset jumps instead
    val previous = remember { intArrayOf(activeIdx) }
    val animated by animateFloatAsState(
        targetValue = activeIdx.coerceAtLeast(0).toFloat(),
        animationSpec = if (activeIdx >= previous[0]) tween(180) else snap(),
        label = "rosary_bead"
    )
    SideEffect { previous[0] = activeIdx }

    val tones = listOf(
        Triple(Color(0xFFA9BAD0), Color(0xFF768A9E), 0.29f) to 0,
        Triple(Color(0xFFEAD3AE), Color(0xFF9B7C5D), 0.82f) to 1,
        Triple(Color(0xFF7AC0B7), Color(0xFF396F70), 0.78f) to 2
    ).map { (spec, kind) ->
        val tone = if (kind == 0) lerp(spec.first, accent, 0.29f) else lerp(accent, spec.first, spec.third)
        Triple(lerp(Color.White, tone, 0.3f), tone, lerp(spec.second, tone, 0.3f))
    }
    val activeColors = Triple(Color(0xFFFFF9D4), Color(0xFFFFD66B), Color(0xFFB77B2A))
    val gold = Color(0xFFD4A63A)

    Canvas(modifier = modifier.fillMaxSize()) {
        val s = size.width / 280f
        withTransform({ scale(s, s, Offset.Zero) }) {
            shape.cords.forEach { drawPath(it, accent.copy(alpha = 0.55f), style = Stroke(width = 1f)) }

            shape.beads.forEachIndexed { i, b ->
                drawBeadShape(b, b.x, b.y, b.angle, tones[i % 3], alpha = if (i < activeIdx) 0.42f else 1f)
            }

            // Tassel where the string starts
            withTransform({
                translate(82f, 104f)
                rotate(38f, Offset.Zero)
            }) {
                val tassel = Path().apply {
                    moveTo(-2f, 4f)
                    cubicTo(-2f, 13f, -8f, 16f, -6f, 26f)
                    lineTo(-3f, 25f); lineTo(-1f, 27f); lineTo(1f, 26f); lineTo(3f, 27f); lineTo(6f, 25f)
                    cubicTo(7f, 20f, 3f, 13f, 2f, 4f)
                    close()
                }
                drawPath(tassel, accent)
                drawPath(tassel, accent, style = Stroke(width = 0.55f))
                val shine = Path().apply {
                    moveTo(0f, 8f); quadraticTo(0f, 17f, -3f, 24f)
                    moveTo(1f, 8f); quadraticTo(2f, 17f, 3f, 24f)
                }
                drawPath(shine, Color(0x75FFFFFF), style = Stroke(width = 0.6f))
                drawRoundRect(gold, topLeft = Offset(-4f, 0f), size = Size(8f, 7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.6f, 1.6f))
            }

            if (activeIdx >= 0) {
                val i0 = floor(animated).toInt().coerceIn(0, shape.beads.size - 1)
                val i1 = min(i0 + 1, shape.beads.size - 1)
                val a = shape.beads[i0]
                val b = shape.beads[i1]
                val f = animated - i0
                val far = abs(a.x - b.x) + abs(a.y - b.y) > 40f // jump to the next loop: no sliding
                val from = if (far && f < 0.5f) a else if (far) b else a
                val to = if (far) from else b
                val t = if (far) 0f else f
                val x = from.x + (to.x - from.x) * t
                val y = from.y + (to.y - from.y) * t
                val angle = shortestAngle(from.angle, to.angle).let { from.angle + (it - from.angle) * t }
                val active = Bead(x, y, angle, 8f, 5.7f)
                // soft rainbow glow around the current bead
                listOf(
                    Offset(-2f, -1f) to Color(0x88FF647D),
                    Offset(2f, -1.5f) to Color(0x88FFA844),
                    Offset(2f, 2f) to Color(0x8829D19B),
                    Offset(-1.8f, 1.8f) to Color(0x887982F5)
                ).forEach { (o, c) ->
                    drawBeadShape(active, x + o.x, y + o.y, angle, Triple(c, c, c), alpha = 0.55f, scale = 1.08f)
                }
                drawBeadShape(active, x, y, angle, activeColors, stroke = Color(0xFFEFC66C))
            }
        }
    }
}

/**
 * The repeat counter of a dhikr: a rosary ring whose current bead moves with every tap and a
 * digital display of what is left, like the counter on islambook.com.
 */
@Composable
fun RosaryCounterCard(
    limit: Int,
    remaining: Int,
    position: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val done = remaining <= 0
    val ink = MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(18.dp)
    val digits = if (remaining > 999) remaining.toString() else String.format(Locale.US, "%03d", remaining)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, accent.copy(alpha = 0.35f), shape)
            .drawBehind {
                // thicker line along the bottom edge, as on the site
                drawRect(accent.copy(alpha = 0.5f), topLeft = Offset(0f, size.height - 3.dp.toPx()), size = Size(size.width, 3.dp.toPx()))
            }
            .clickable(enabled = !done, onClick = onClick)
            .testTag("rosary_counter")
            .semantics { contentDescription = "المتبقي $remaining من $limit، اضغط للعد" }
    ) {
        // Header: position of the dhikr and the state
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.12f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier.size(26.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = position.toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
            }
            if (done) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text("تم بحمد الله", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
                }
            } else {
                Text("اضغط للعد", fontSize = 12.sp, color = ink.copy(alpha = 0.7f))
            }
        }

        // The stage is drawn left-to-right, like the site's
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .widthIn(max = 290.dp)
                    .fillMaxWidth()
                    .aspectRatio(280f / 139f)
            ) {
                RosaryStage(limit = limit, completed = limit - remaining, accent = accent)
                Text(
                    text = digits,
                    modifier = Modifier.align(BiasAlignment(0f, -0.06f)),
                    style = TextStyle(
                        fontFamily = DigitalFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = with(LocalDensity.current) { (if (digits.length > 3) 29.dp else 44.dp).toSp() },
                        color = if (done) ink.copy(alpha = 0.55f) else ink
                    )
                )
            }
        }
    }
}

