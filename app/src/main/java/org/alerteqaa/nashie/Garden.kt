package org.alerteqaa.nashie

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/* The flat garden: a tree for every juz held, the one in progress growing with the portion held of it. */
@Composable fun FlatGarden(b: JsonObject, modifier: Modifier = Modifier) {
    val juz = b.i("juz") ?: 0
    val part = (b.d("part") ?: 0.0).toFloat().coerceIn(0f, 1f)
    val decor = b.strings("decor").toSet()
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 40f)) }
    // The wind passes a few times, then the garden rests.
    val still = rememberStill()
    val wind = remember { Animatable(0f) }
    LaunchedEffect(Unit) { if (!still) { repeat(5) { wind.animateTo(1f, tween(1900, easing = FastOutSlowInEasing)); wind.animateTo(-1f, tween(1900, easing = FastOutSlowInEasing)) }; wind.animateTo(0f, tween(900)) } }
    val sway = wind.value
    Canvas(modifier.background(Brush.verticalGradient(listOf(Brand.blueDeep, Brand.blue, Brand.blue300)))) {
        // The rolling ground, then the trees from the back row to the front.
        val hill = Path().apply { moveTo(0f, size.height * 0.46f); cubicTo(size.width * 0.3f, size.height * 0.3f, size.width * 0.7f, size.height * 0.56f, size.width, size.height * 0.38f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(hill, Brush.verticalGradient(listOf(Brand.greenLeaf, Brand.greenStrong)))
        val near = Path().apply { moveTo(0f, size.height * 0.78f); cubicTo(size.width * 0.35f, size.height * 0.62f, size.width * 0.65f, size.height * 0.88f, size.width, size.height * 0.7f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(near, Brush.verticalGradient(listOf(Brand.greenMid, Brand.greenDeep)))
        // A young garden has few places, and its trees stand near and tall; the places grow with it, up to the thirty.
        val places = when { juz < 6 -> 6; juz < 12 -> 12; juz < 20 -> 20; else -> 30 }
        val perRow = when (places) { 6 -> 3; 12 -> 4; 20 -> 5; else -> 6 }; val rows = places / perRow
        val tall = when (places) { 6 -> 2.3f; 12 -> 1.6f; 20 -> 1.25f; else -> 1f }
        for (index in 0 until places) {
            val row = index / perRow; val col = index % perRow
            val depth = (row + 1f) / rows
            val x = size.width - (col + 0.5f + if (row % 2 == 1) 0.25f else -0.1f) * size.width / perRow
            val y = size.height * (0.42f + 0.55f * depth)
            val scale = 0.55f + 0.5f * depth
            val full = index < juz
            val growing = index == juz
            if (full || growing) tree(Offset(x, y), scale * tall * 34.dp.toPx() * grow.value * (if (growing) 0.25f + 0.75f * part else 1f), sway * (1.5f + depth), if (full && index % 3 == 2) Brand.green else Brand.greenStrong, fruited = full && index % 2 == 0)
            else drawCircle(Brand.greenDeep.copy(alpha = 0.5f), 2.5f.dp.toPx() * scale, Offset(x, y))
        }
        if ("flowers" in decor) repeat(9) { i -> val x = size.width * (i + 0.5f) / 9; flower(Offset(x, size.height - 14.dp.toPx() - (i % 2) * 6.dp.toPx())) }
        if ("lantern" in decor) lantern(Offset(size.width * 0.14f, size.height * 0.62f))
        if ("bench" in decor) bench(Offset(size.width * 0.8f, size.height * 0.9f))
    }
}

private fun DrawScope.tree(base: Offset, height: Float, lean: Float, leaf: Color, fruited: Boolean) {
    if (height <= 0f) return
    val top = Offset(base.x + lean, base.y - height)
    drawLine(Brand.greenDeep, base, top, strokeWidth = height * 0.13f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    val r = height * 0.42f
    drawCircle(leaf, r, top)
    drawCircle(leaf, r * 0.78f, top + Offset(-r * 0.7f, r * 0.25f))
    drawCircle(leaf, r * 0.78f, top + Offset(r * 0.7f, r * 0.25f))
    drawCircle(Brand.green200.copy(alpha = 0.55f), r * 0.42f, top + Offset(-r * 0.28f, -r * 0.3f))
    if (fruited) for (i in 0..3) { val a = i * 1.6 + 0.4; drawCircle(Color.White, height * 0.05f, top + Offset(cos(a).toFloat() * r * 0.7f, sin(a).toFloat() * r * 0.6f)) }
}
private fun DrawScope.flower(at: Offset) { val s = 3.dp.toPx(); for (i in 0..4) { val a = i * 2 * PI / 5; drawCircle(Color.White, s, at + Offset(cos(a).toFloat() * s * 1.1f, sin(a).toFloat() * s * 1.1f)) }; drawCircle(Brand.blue, s * 0.8f, at) }
private fun DrawScope.lantern(at: Offset) { drawLine(Brand.navy, at, at + Offset(0f, 46.dp.toPx()), 2.5f.dp.toPx()); drawCircle(Color.White.copy(alpha = 0.3f), 15.dp.toPx(), at); drawCircle(Color.White, 6.dp.toPx(), at) }
private fun DrawScope.bench(at: Offset) { val w = 44.dp.toPx(); drawRect(Brand.navy, at + Offset(-w / 2, -14.dp.toPx()), Size(w, 4.dp.toPx())); drawRect(Brand.navy, at + Offset(-w / 2, -6.dp.toPx()), Size(w, 4.dp.toPx())); drawRect(Brand.navy, at + Offset(-w / 2 + 4.dp.toPx(), -6.dp.toPx()), Size(3.dp.toPx(), 12.dp.toPx())); drawRect(Brand.navy, at + Offset(w / 2 - 7.dp.toPx(), -6.dp.toPx()), Size(3.dp.toPx(), 12.dp.toPx())) }
