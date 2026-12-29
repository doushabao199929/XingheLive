package com.xinghe.livetv.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

/**
 * 主题背景装饰层：
 * - 樱花粉：猫爪与草莓小图案；
 * - 薰衣草紫（v1.5.0）：薰衣草花穗、蝴蝶与星光小图案；
 * - 星河蓝 / 薄荷糖 / 蜜桃橙（v1.8.0）：云朵星星 / 薄荷糖叶 / 桃子橙片，见 ThemePatternGarden.kt。
 * 它由 LiveApp / AuthScreen 的最底层背景承载（位于所有界面内容之下），因此图案会从页面留白、
 * 卡片间隙以及 15% 不透明度的右侧频道面板里透出来；不透明的内容卡片会自然遮住它，
 * 不会影响文字可读性。
 */
@Composable
fun ThemePatternLayer(modifier: Modifier = Modifier) {
    val palette = LocalXinghePalette.current
    when (palette.pattern) {
        ThemePattern.SAKURA -> Canvas(modifier) { drawSakuraPattern() }
        ThemePattern.LAVENDER -> Canvas(modifier) { drawLavenderPattern() }
        ThemePattern.STARRY -> Canvas(modifier) { drawStarryPattern() }
        ThemePattern.MINT -> Canvas(modifier) { drawMintPattern() }
        ThemePattern.PEACH -> Canvas(modifier) { drawPeachPattern() }
        else -> Unit
    }
}

/**
 * 供「半透明面板」使用的不透明主题底板：先画主题渐变与图案，再把 [veilAlpha] 的卡片色叠上去。
 *
 * 右侧频道面板要求 15% 透明度；如果面板只做半透明背景，播放器 SurfaceView（独立合成层）
 * 会在面板后面透出视频。这里在面板内部重画一份与页面一致的淡粉渐变 + 猫爪草莓底板，
 * 于是 15% 的面板透出的是主题底色和图案，而不是视频；文字与图标仍然不透明可读。
 */
fun Modifier.xinghePanelBackdrop(palette: XinghePalette, veilAlpha: Float): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(palette.inkTop, palette.ink, palette.ink)))
    when (palette.pattern) {
        ThemePattern.SAKURA -> drawSakuraPattern()
        ThemePattern.LAVENDER -> drawLavenderPattern()
        ThemePattern.STARRY -> drawStarryPattern()
        ThemePattern.MINT -> drawMintPattern()
        ThemePattern.PEACH -> drawPeachPattern()
        else -> Unit
    }
    if (veilAlpha > 0f) drawRect(palette.surface1.copy(alpha = veilAlpha))
}

// ───────────────────────── 薰衣草紫主题图案（v1.5.0）─────────────────────────

private fun DrawScope.drawLavenderPattern() {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val colStep = 196.dp.toPx()
    val rowStep = 186.dp.toPx()
    val cols = (w / colStep).toInt() + 2
    val rows = (h / rowStep).toInt() + 2
    for (row in 0..rows) {
        for (col in 0..cols) {
            if ((row * 11 + col * 5) % 8 == 0) continue
            val seed = (row * 61 + col * 43 + 7) and 0x7fffffff
            val jitterX = ((seed % 37) - 18) / 18f * 20.dp.toPx()
            val jitterY = (((seed / 13) % 31) - 15) / 15f * 16.dp.toPx()
            val x = col * colStep + jitterX + (if (row % 2 == 0) 0f else colStep * 0.44f)
            val y = row * rowStep + jitterY
            if (x < -80f || x > w + 80f || y < -80f || y > h + 80f) continue
            when (seed % 3) {
                0 -> drawLavenderSprig(x, y, 27.dp.toPx() + (seed % 6).dp.toPx(), ((seed % 23) - 11).toFloat() * 1.7f)
                1 -> drawLavenderButterfly(x, y, 13.dp.toPx() + (seed % 5).dp.toPx(), ((seed % 19) - 9).toFloat() * 2.4f)
                else -> drawLavenderTwinkle(x, y, 9.dp.toPx() + (seed % 4).dp.toPx())
            }
        }
    }
}

/** 一株薰衣草花穗：细茎 + 两片淡绿叶子 + 从下到上渐小的紫色小花。 */
private fun DrawScope.drawLavenderSprig(cx: Float, cy: Float, len: Float, angle: Float) {
    val stem = Color(0xFF9CC7A9).copy(alpha = 0.82f)
    val leaf = Color(0xFFA8D8B4).copy(alpha = 0.80f)
    val blooms = listOf(
        Color(0xFFA98AE0), Color(0xFFC3A6F0), Color(0xFF8E6DCF),
        Color(0xFFD8C2FA), Color(0xFFB79CEB), Color(0xFF9B7EDE),
    )
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        val top = Offset(cx, cy - len)
        drawLine(stem, Offset(cx, cy + len * 0.38f), top, strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
        // 叶子（左右各一片小椭圆，斜着长）
        drawOval(
            color = leaf,
            topLeft = Offset(cx - 11.dp.toPx(), cy + len * 0.04f),
            size = Size(9.dp.toPx(), 17.dp.toPx()),
        )
        drawOval(
            color = leaf.copy(alpha = 0.7f),
            topLeft = Offset(cx + 2.dp.toPx(), cy + len * 0.12f),
            size = Size(8.dp.toPx(), 15.dp.toPx()),
        )
        // 花穗：9 层小椭圆从底部向上逐渐变小、颜色交替
        val count = 9
        for (i in 0 until count) {
            val t = i / (count - 1f)
            val y = cy + len * 0.22f - t * len * 1.02f
            val spread = (1f - t) * 8.5.dp.toPx() + 1.dp.toPx()
            val r = (4.8f - t * 2.6f).dp.toPx()
            val side = if (i % 2 == 0) 1f else -1f
            drawOval(
                color = blooms[i % blooms.size].copy(alpha = 0.88f),
                topLeft = Offset(cx + side * spread - r, y - r * 1.3f),
                size = Size(r * 2f, r * 2.8f),
            )
            if (i % 3 == 0) {
                drawOval(
                    color = blooms[(i + 1) % blooms.size].copy(alpha = 0.82f),
                    topLeft = Offset(cx - side * spread * 0.8f - r, y - r * 1.3f),
                    size = Size(r * 2f, r * 2.8f),
                )
            }
        }
        drawCircle(color = Color(0xFF7E5BC2).copy(alpha = 0.82f), radius = 3.dp.toPx(), center = top)
    }
}

/** 一只小蝴蝶：四片淡紫 / 粉紫翅膀 + 身体 + 触角。 */
private fun DrawScope.drawLavenderButterfly(cx: Float, cy: Float, s: Float, angle: Float) {
    val wingA = Color(0xFFC9A7F5).copy(alpha = 0.85f)
    val wingB = Color(0xFFE7CDFA).copy(alpha = 0.85f)
    rotate(degrees = angle, pivot = Offset(cx, cy)) {
        drawOval(wingA, topLeft = Offset(cx - s * 1.15f, cy - s * 0.95f), size = Size(s * 1.05f, s * 1.2f))
        drawOval(wingA, topLeft = Offset(cx + s * 0.10f, cy - s * 0.95f), size = Size(s * 1.05f, s * 1.2f))
        drawOval(wingB, topLeft = Offset(cx - s * 0.85f, cy + s * 0.05f), size = Size(s * 0.78f, s * 0.82f))
        drawOval(wingB, topLeft = Offset(cx + s * 0.07f, cy + s * 0.05f), size = Size(s * 0.78f, s * 0.82f))
        drawLine(wingA, Offset(cx, cy - s * 0.45f), Offset(cx - s * 0.38f, cy - s * 0.95f), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
        drawLine(wingA, Offset(cx, cy - s * 0.45f), Offset(cx + s * 0.38f, cy - s * 0.95f), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color(0xFF7E5BC2).copy(alpha = 0.82f), Offset(cx, cy - s * 0.42f), Offset(cx, cy + s * 0.48f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** 一颗十字星光：淡紫十字 + 金色圆心。 */
private fun DrawScope.drawLavenderTwinkle(cx: Float, cy: Float, r: Float) {
    val c = Color(0xFFD2BCFA).copy(alpha = 0.88f)
    drawLine(c, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    drawLine(c, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(color = Color(0xFFFFE3A3).copy(alpha = 0.86f), radius = r * 0.24f, center = Offset(cx, cy))
}

private fun DrawScope.drawSakuraPattern() {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    // 错落排布：列距约 186dp、行距约 178dp，每个点再带一点确定性的抖动与旋转，避免死板。
    val colStep = 186.dp.toPx()
    val rowStep = 178.dp.toPx()
    val cols = (w / colStep).toInt() + 2
    val rows = (h / rowStep).toInt() + 2

    val pawColor = Color(0xFFFF8FBD)
    val pawPad = Color(0xFFFFB4D2)
    val berryColor = Color(0xFFFF6FA5)
    val leafColor = Color(0xFF6FC58F)
    val seedColor = Color(0xFFFFF3F8)

    for (row in 0..rows) {
        for (col in 0..cols) {
            // 留一些空隙，避免图案铺得过密
            if ((row * 13 + col * 7) % 9 == 0) continue
            val seed = (row * 73 + col * 37 + 11) and 0x7fffffff
            val jitterX = ((seed % 41) - 20) / 20f * 22.dp.toPx()
            val jitterY = (((seed / 11) % 37) - 18) / 18f * 18.dp.toPx()
            val x = col * colStep + jitterX + (if (row % 2 == 0) 0f else colStep * 0.42f)
            val y = row * rowStep + jitterY
            if (x < -60f || x > w + 60f || y < -60f || y > h + 60f) continue

            val paw = (row + col * 2) % 3 != 0
            val base = 21.dp.toPx() + (seed % 9).dp.toPx()
            val angle = ((seed % 27) - 13).toFloat() * 1.4f
            if (paw) {
                drawPaw(
                    center = Offset(x, y),
                    size = base * 0.98f,
                    toeColor = pawColor.copy(alpha = 0.58f),
                    padColor = pawPad.copy(alpha = 0.60f),
                    angle = angle,
                )
            } else {
                drawStrawberry(
                    center = Offset(x, y),
                    width = base * 0.82f,
                    berry = berryColor.copy(alpha = 0.60f),
                    leaf = leafColor.copy(alpha = 0.62f),
                    seed = seedColor.copy(alpha = 0.86f),
                    angle = angle,
                )
            }
        }
    }
}

/** 猫爪印：一枚圆润的掌垫 + 四个小脚趾。 */
private fun DrawScope.drawPaw(
    center: Offset,
    size: Float,
    toeColor: Color,
    padColor: Color,
    angle: Float,
) {
    rotate(angle, pivot = center) {
        drawOval(
            color = padColor,
            topLeft = Offset(center.x - size * 0.40f, center.y - size * 0.04f),
            size = Size(size * 0.80f, size * 0.64f),
        )
        val toeW = size * 0.30f
        val toeH = size * 0.38f
        val toes = listOf(
            Offset(-0.55f, -0.26f),
            Offset(-0.20f, -0.50f),
            Offset(0.20f, -0.50f),
            Offset(0.55f, -0.26f),
        )
        for (t in toes) {
            drawOval(
                color = toeColor,
                topLeft = Offset(center.x + t.x * size - toeW / 2f, center.y + t.y * size - toeH / 2f),
                size = Size(toeW, toeH),
            )
        }
    }
}

/** 小草莓：粉红果身 + 浅色小籽 + 绿色萼片与短柄。 */
private fun DrawScope.drawStrawberry(
    center: Offset,
    width: Float,
    berry: Color,
    leaf: Color,
    seed: Color,
    angle: Float,
) {
    rotate(angle, pivot = center) {
        val w = width
        val h = width * 1.25f
        val body = Path().apply {
            moveTo(center.x, center.y - h * 0.26f)
            cubicTo(
                center.x + w * 0.52f, center.y - h * 0.56f,
                center.x + w * 0.58f, center.y - h * 0.08f,
                center.x + w * 0.30f, center.y + h * 0.20f,
            )
            cubicTo(
                center.x + w * 0.15f, center.y + h * 0.37f,
                center.x + w * 0.04f, center.y + h * 0.47f,
                center.x, center.y + h * 0.52f,
            )
            cubicTo(
                center.x - w * 0.04f, center.y + h * 0.47f,
                center.x - w * 0.15f, center.y + h * 0.37f,
                center.x - w * 0.30f, center.y + h * 0.20f,
            )
            cubicTo(
                center.x - w * 0.58f, center.y - h * 0.08f,
                center.x - w * 0.52f, center.y - h * 0.56f,
                center.x, center.y - h * 0.26f,
            )
            close()
        }
        drawPath(body, berry)

        // 浅色小籽
        val seeds = listOf(
            Offset(0f, -0.08f),
            Offset(-0.18f, 0.02f), Offset(0.18f, 0.02f),
            Offset(-0.20f, 0.24f), Offset(0.20f, 0.24f),
            Offset(0f, 0.33f),
        )
        for (s in seeds) {
            drawOval(
                color = seed,
                topLeft = Offset(center.x + s.x * w - w * 0.042f, center.y + s.y * h - h * 0.05f),
                size = Size(w * 0.084f, h * 0.085f),
            )
        }

        // 顶部萼片（三片主要小叶 + 两片侧叶）
        val leafW = w * 0.36f
        val leafH = h * 0.165f
        val anchor = Offset(center.x, center.y - h * 0.30f)
        drawLeaf(anchor + Offset(0f, -h * 0.04f), leafW, leafH, 0f, leaf)
        drawLeaf(anchor + Offset(-w * 0.23f, h * 0.02f), leafW, leafH, 58f, leaf)
        drawLeaf(anchor + Offset(w * 0.23f, h * 0.02f), leafW, leafH, -58f, leaf)
        drawLeaf(anchor + Offset(-w * 0.17f, h * 0.10f), leafW * 0.8f, leafH * 0.85f, 118f, leaf)
        drawLeaf(anchor + Offset(w * 0.17f, h * 0.10f), leafW * 0.8f, leafH * 0.85f, -118f, leaf)

        // 小果柄
        drawLine(
            color = leaf,
            start = anchor + Offset(w * 0.02f, -h * 0.10f),
            end = anchor + Offset(w * 0.12f, -h * 0.30f),
            strokeWidth = w * 0.075f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawLeaf(
    center: Offset,
    width: Float,
    height: Float,
    angle: Float,
    color: Color,
) {
    rotate(angle, pivot = center) {
        drawOval(
            color = color,
            topLeft = Offset(center.x - width / 2f, center.y - height / 2f),
            size = Size(width, height),
        )
    }
}
