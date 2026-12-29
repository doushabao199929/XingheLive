package com.xinghe.livetv.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * v1.8.0：与樱花粉（猫爪/草莓）、薰衣草紫（花穗/蝴蝶/星光）同一风格的另外三套浅色可爱主题图案：
 * - 星河蓝 STARRY：小云朵、金色五角星、蓝色十字星芒（晴空浅蓝底）；
 * - 薄荷糖 MINT：薄荷糖纸糖果、薄荷叶、小气泡（薄荷奶绿底）；
 * - 蜜桃橙 PEACH：水蜜桃、橙子切片、桃花（蜜桃奶油底）。
 *
 * 均由 Canvas 代码直接绘制，无外部图片；半透明柔色、稀疏排布，只在背景/面板留白处透出，不挡文字。
 */

// ───────────────────────── 星河蓝：云朵、星星、星芒 ─────────────────────────

fun DrawScope.drawStarryPattern() {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val colStep = 198.dp.toPx()
    val rowStep = 188.dp.toPx()
    val cols = (w / colStep).toInt() + 2
    val rows = (h / rowStep).toInt() + 2
    for (row in 0..rows) {
        for (col in 0..cols) {
            if ((row * 7 + col * 5) % 9 == 0) continue
            val seed = (row * 59 + col * 47 + 11) and 0x7fffffff
            val jitterX = ((seed % 35) - 17) / 17f * 20.dp.toPx()
            val jitterY = (((seed / 11) % 29) - 14) / 14f * 16.dp.toPx()
            val x = col * colStep + jitterX + (if (row % 2 == 0) 0f else colStep * 0.42f)
            val y = row * rowStep + jitterY
            if (x < -90f || x > w + 90f || y < -90f || y > h + 90f) continue
            when (seed % 3) {
                0 -> drawStarryCloud(x, y, 26.dp.toPx() + (seed % 6).dp.toPx(), ((seed % 13) - 6).toFloat() * 1.2f)
                1 -> drawStarryStar(x, y, 13.dp.toPx() + (seed % 5).dp.toPx(), ((seed % 25) - 12).toFloat() * 3f)
                else -> drawStarryTwinkle(x, y, 9.dp.toPx() + (seed % 5).dp.toPx())
            }
        }
    }
}

/** 一团软绵绵的小云朵：底部椭圆 + 三个大小不一的圆。 */
private fun DrawScope.drawStarryCloud(cx: Float, cy: Float, s: Float, angle: Float) {
    val c1 = Color(0xFFB9D6FF).copy(alpha = 0.62f)
    val c2 = Color(0xFFD3E4FF).copy(alpha = 0.72f)
    val c3 = Color(0xFFE9F2FF).copy(alpha = 0.80f)
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        drawOval(color = c2, topLeft = Offset(cx - s * 1.25f, cy - s * 0.05f), size = Size(s * 2.5f, s * 0.80f))
        drawCircle(color = c1, radius = s * 0.60f, center = Offset(cx - s * 0.58f, cy - s * 0.26f))
        drawCircle(color = c2, radius = s * 0.80f, center = Offset(cx + s * 0.04f, cy - s * 0.50f))
        drawCircle(color = c3, radius = s * 0.56f, center = Offset(cx + s * 0.72f, cy - s * 0.16f))
        drawCircle(color = c2, radius = s * 0.44f, center = Offset(cx - s * 0.96f, cy + s * 0.04f))
        drawCircle(color = c1.copy(alpha = 0.45f), radius = s * 0.30f, center = Offset(cx + s * 1.05f, cy + s * 0.08f))
    }
}

/** 一颗柔金色五角星。 */
private fun DrawScope.drawStarryStar(cx: Float, cy: Float, r: Float, angle: Float) {
    val path = Path()
    val inner = r * 0.44f
    for (i in 0 until 10) {
        val rad = if (i % 2 == 0) r else inner
        val a = (-90.0 + i * 36.0) * PI / 180.0
        val px = cx + (cos(a) * rad).toFloat()
        val py = cy + (sin(a) * rad).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        drawPath(path = path, color = Color(0xFFF7C96B).copy(alpha = 0.70f))
        drawCircle(color = Color(0xFFFFF3D6).copy(alpha = 0.88f), radius = r * 0.20f, center = Offset(cx, cy))
    }
}

/** 十字小星芒：淡蓝十字 + 奶油色中心。 */
private fun DrawScope.drawStarryTwinkle(cx: Float, cy: Float, r: Float) {
    val c = Color(0xFF8FBCFF).copy(alpha = 0.82f)
    drawLine(color = c, start = Offset(cx - r, cy), end = Offset(cx + r, cy), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color = c, start = Offset(cx, cy - r), end = Offset(cx, cy + r), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(color = Color(0xFFFFF1C2).copy(alpha = 0.85f), radius = r * 0.26f, center = Offset(cx, cy))
}

// ───────────────────────── 薄荷糖：糖果、薄荷叶、气泡 ─────────────────────────

fun DrawScope.drawMintPattern() {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val colStep = 202.dp.toPx()
    val rowStep = 190.dp.toPx()
    val cols = (w / colStep).toInt() + 2
    val rows = (h / rowStep).toInt() + 2
    for (row in 0..rows) {
        for (col in 0..cols) {
            if ((row * 9 + col * 4) % 8 == 0) continue
            val seed = (row * 53 + col * 67 + 5) and 0x7fffffff
            val jitterX = ((seed % 33) - 16) / 16f * 20.dp.toPx()
            val jitterY = (((seed / 7) % 31) - 15) / 15f * 16.dp.toPx()
            val x = col * colStep + jitterX + (if (row % 2 == 0) 0f else colStep * 0.40f)
            val y = row * rowStep + jitterY
            if (x < -90f || x > w + 90f || y < -90f || y > h + 90f) continue
            when (seed % 3) {
                0 -> drawMintCandy(x, y, 15.dp.toPx() + (seed % 5).dp.toPx(), ((seed % 27) - 13).toFloat() * 2.6f)
                1 -> drawMintLeaf(x, y, 22.dp.toPx() + (seed % 6).dp.toPx(), ((seed % 31) - 15).toFloat() * 2.2f)
                else -> drawMintBubble(x, y, 8.dp.toPx() + (seed % 4).dp.toPx())
            }
        }
    }
}

/** 一颗带两侧包装纸的薄荷糖。 */
private fun DrawScope.drawMintCandy(cx: Float, cy: Float, s: Float, angle: Float) {
    val wrapper = Color(0xFF86DDC0).copy(alpha = 0.76f)
    val body = Color(0xFFB9F1DD).copy(alpha = 0.86f)
    val light = Color(0xFFE9FCF4).copy(alpha = 0.82f)
    val swirl = Color(0xFF7FD6BC).copy(alpha = 0.72f)
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        val lp = Path().apply {
            moveTo(cx - s * 0.55f, cy)
            lineTo(cx - s * 1.18f, cy - s * 0.56f)
            lineTo(cx - s * 1.00f, cy)
            lineTo(cx - s * 1.18f, cy + s * 0.56f)
            close()
        }
        val rp = Path().apply {
            moveTo(cx + s * 0.55f, cy)
            lineTo(cx + s * 1.18f, cy - s * 0.56f)
            lineTo(cx + s * 1.00f, cy)
            lineTo(cx + s * 1.18f, cy + s * 0.56f)
            close()
        }
        drawPath(path = lp, color = wrapper)
        drawPath(path = rp, color = wrapper)
        drawCircle(color = body, radius = s * 0.72f, center = Offset(cx, cy))
        drawCircle(color = light, radius = s * 0.30f, center = Offset(cx - s * 0.22f, cy - s * 0.24f))
        drawArc(
            color = swirl, startAngle = 200f, sweepAngle = 115f, useCenter = false,
            topLeft = Offset(cx - s * 0.46f, cy - s * 0.46f), size = Size(s * 0.92f, s * 0.92f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
        )
        drawArc(
            color = swirl, startAngle = 20f, sweepAngle = 115f, useCenter = false,
            topLeft = Offset(cx - s * 0.46f, cy - s * 0.46f), size = Size(s * 0.92f, s * 0.92f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/** 一小枝薄荷叶：细茎 + 两片淡绿椭圆叶。 */
private fun DrawScope.drawMintLeaf(cx: Float, cy: Float, len: Float, angle: Float) {
    val stem = Color(0xFF7CCFA9).copy(alpha = 0.82f)
    val a = Color(0xFF9FE1BB).copy(alpha = 0.82f)
    val b = Color(0xFFC2F0D4).copy(alpha = 0.82f)
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        drawLine(color = stem, start = Offset(cx, cy + len * 0.45f), end = Offset(cx, cy - len), strokeWidth = 2.0.dp.toPx(), cap = StrokeCap.Round)
        drawOval(color = a, topLeft = Offset(cx - len * 0.54f, cy - len * 0.42f), size = Size(len * 0.52f, len * 0.95f))
        drawOval(color = b, topLeft = Offset(cx + len * 0.02f, cy - len * 0.68f), size = Size(len * 0.50f, len * 0.88f))
    }
}

/** 几枚透明小气泡：空心圆 + 高光点 + 小伴泡。 */
private fun DrawScope.drawMintBubble(cx: Float, cy: Float, r: Float) {
    drawCircle(color = Color(0xFF9FDCCB).copy(alpha = 0.80f), radius = r, center = Offset(cx, cy), style = Stroke(width = 1.6.dp.toPx()))
    drawCircle(color = Color(0xFFFFFFFF).copy(alpha = 0.88f), radius = r * 0.22f, center = Offset(cx - r * 0.35f, cy - r * 0.35f))
    drawCircle(color = Color(0xFFA9E5D6).copy(alpha = 0.75f), radius = r * 0.75f, center = Offset(cx + r * 0.95f, cy - r * 1.25f), style = Stroke(width = 1.3.dp.toPx()))
}

// ───────────────────────── 蜜桃橙：水蜜桃、橙子片、桃花 ─────────────────────────

fun DrawScope.drawPeachPattern() {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val colStep = 194.dp.toPx()
    val rowStep = 184.dp.toPx()
    val cols = (w / colStep).toInt() + 2
    val rows = (h / rowStep).toInt() + 2
    for (row in 0..rows) {
        for (col in 0..cols) {
            if ((row * 5 + col * 7) % 8 == 0) continue
            val seed = (row * 41 + col * 71 + 13) and 0x7fffffff
            val jitterX = ((seed % 31) - 15) / 15f * 20.dp.toPx()
            val jitterY = (((seed / 9) % 27) - 13) / 13f * 16.dp.toPx()
            val x = col * colStep + jitterX + (if (row % 2 == 0) 0f else colStep * 0.43f)
            val y = row * rowStep + jitterY
            if (x < -90f || x > w + 90f || y < -90f || y > h + 90f) continue
            when (seed % 3) {
                0 -> drawPeachFruit(x, y, 16.dp.toPx() + (seed % 5).dp.toPx(), ((seed % 21) - 10).toFloat() * 2.2f)
                1 -> drawPeachOrangeSlice(x, y, 14.dp.toPx() + (seed % 4).dp.toPx(), ((seed % 25) - 12).toFloat() * 1.8f)
                else -> drawPeachBlossom(x, y, 12.dp.toPx() + (seed % 4).dp.toPx(), ((seed % 17) - 8).toFloat() * 2.0f)
            }
        }
    }
}

/** 一颗水蜜桃：两瓣粉桃 + 顶上两片绿叶 + 中缝。 */
private fun DrawScope.drawPeachFruit(cx: Float, cy: Float, s: Float, angle: Float) {
    val peach = Color(0xFFFFB7A8).copy(alpha = 0.86f)
    val peach2 = Color(0xFFFFD0BE).copy(alpha = 0.84f)
    val leaf = Color(0xFF9FD3A8).copy(alpha = 0.82f)
    val leaf2 = Color(0xFF7FC695).copy(alpha = 0.82f)
    val crease = Color(0xFFF2938E).copy(alpha = 0.80f)
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        drawOval(color = peach, topLeft = Offset(cx - s * 0.98f, cy - s * 0.52f), size = Size(s * 1.04f, s * 1.26f))
        drawOval(color = peach2, topLeft = Offset(cx - s * 0.06f, cy - s * 0.52f), size = Size(s * 1.04f, s * 1.26f))
        drawOval(color = leaf, topLeft = Offset(cx - s * 0.16f, cy - s * 1.16f), size = Size(s * 0.52f, s * 0.34f))
        drawOval(color = leaf2, topLeft = Offset(cx + s * 0.34f, cy - s * 1.06f), size = Size(s * 0.64f, s * 0.36f))
        drawLine(color = crease, start = Offset(cx, cy - s * 0.46f), end = Offset(cx, cy + s * 0.60f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** 一片橙子切片：橙皮圆 + 奶油内圈 + 放射果瓣。 */
private fun DrawScope.drawPeachOrangeSlice(cx: Float, cy: Float, s: Float, angle: Float) {
    val rind = Color(0xFFFFD9B3).copy(alpha = 0.88f)
    val cream = Color(0xFFFFF4E4).copy(alpha = 0.92f)
    val flesh = Color(0xFFFFC48F).copy(alpha = 0.88f)
    val seg = Color(0xFFFFF0DC).copy(alpha = 0.88f)
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        drawCircle(color = rind, radius = s, center = Offset(cx, cy))
        drawCircle(color = cream, radius = s * 0.86f, center = Offset(cx, cy))
        drawCircle(color = flesh, radius = s * 0.78f, center = Offset(cx, cy))
        for (i in 0 until 6) {
            val a = (i * 60.0 + 15.0) * PI / 180.0
            drawLine(
                color = seg, start = Offset(cx, cy),
                end = Offset(cx + (cos(a) * s * 0.74).toFloat(), cy + (sin(a) * s * 0.74).toFloat()),
                strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round,
            )
        }
        drawCircle(color = cream, radius = s * 0.14f, center = Offset(cx, cy))
    }
}

/** 一朵五瓣小桃花 + 金色花心。 */
private fun DrawScope.drawPeachBlossom(cx: Float, cy: Float, s: Float, angle: Float) {
    val petal = Color(0xFFFFC2B0).copy(alpha = 0.86f)
    val petal2 = Color(0xFFFFD9CC).copy(alpha = 0.84f)
    val core = Color(0xFFFFE08A).copy(alpha = 0.90f)
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        for (i in 0 until 5) {
            rotate(degrees = i * 72f, pivot = Offset(cx, cy)) {
                drawOval(color = if (i % 2 == 0) petal else petal2, topLeft = Offset(cx - s * 0.30f, cy - s * 1.04f), size = Size(s * 0.60f, s * 0.82f))
            }
        }
        drawCircle(color = core, radius = s * 0.26f, center = Offset(cx, cy))
    }
}
