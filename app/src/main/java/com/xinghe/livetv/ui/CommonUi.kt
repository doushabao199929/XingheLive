package com.xinghe.livetv.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import com.xinghe.livetv.R
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.AccentGradient
import com.xinghe.livetv.ui.theme.Gold
import com.xinghe.livetv.ui.theme.LiveRed
import com.xinghe.livetv.ui.theme.OnAccent
import com.xinghe.livetv.ui.theme.Stroke
import com.xinghe.livetv.ui.theme.Surface1
import com.xinghe.livetv.ui.theme.Surface2
import com.xinghe.livetv.ui.theme.Surface3
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import com.xinghe.livetv.ui.theme.TextTertiary

/** 圆形图标按钮。 */
@Composable
fun IconBtn(
    @DrawableRes icon: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary,
    size: Dp = 38.dp,
    iconSize: Dp = 21.dp,
    background: Color = Color.Transparent,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
        )
    }
}

/** 品牌 Logo 小方块。 */
@Composable
fun LogoMark(size: Dp = 34.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(AccentGradient),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_play),
            contentDescription = null,
            modifier = Modifier.size(size * 0.52f),
            tint = OnAccent,
        )
    }
}

/** 顶部「添加源」渐变胶囊按钮。 */
@Composable
fun AddSourcePill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GradientPill(text = "添加源", icon = R.drawable.ic_add, onClick = onClick, modifier = modifier)
}

/** 主题渐变胶囊按钮（图标 + 文字），用于标题栏的主操作。 */
@Composable
fun GradientPill(
    text: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(AccentGradient)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = OnAccent,
        )
        Spacer(Modifier.width(3.dp))
        Text(text, color = OnAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** 小号胶囊按钮（错误浮层 / 二次确认等）。 */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtle: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (subtle) Color.White.copy(alpha = 0.2f) else AccentCyan)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (subtle) Color.White else OnAccent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** 主操作大按钮（渐变填充）。 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val brush = if (enabled) AccentGradient else Brush.linearGradient(listOf(Surface3, Surface3))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(brush)
            .clickable(enabled = enabled && !loading, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = OnAccent,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = if (enabled) OnAccent else TextTertiary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** 直播中红色角标。 */
@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(LiveRed.copy(alpha = 0.94f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(4.dp))
        Text("LIVE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
    }
}

/** 小标签。 */
@Composable
fun SmallTag(text: String, color: Color = AccentCyan) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 根据频道名生成的首字渐变头像。 */
@Composable
fun ChannelAvatar(name: String, size: Dp) {
    val palette = remember {
        listOf(
            listOf(Color(0xFF3B82F6), Color(0xFF22D3EE)),
            listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)),
            listOf(Color(0xFFF97316), Color(0xFFFACC15)),
            listOf(Color(0xFF10B981), Color(0xFF34D399)),
            listOf(Color(0xFFEF4444), Color(0xFFFB7185)),
            listOf(Color(0xFF6366F1), Color(0xFF38BDF8)),
        )
    }
    val colors = palette[(name.hashCode() and 0x7fffffff) % palette.size]
    val initial = name.trim().firstOrNull()?.let { if (it.isLetter()) it.uppercaseChar() else it } ?: 'T'
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial.toString(),
            color = Color.White,
            fontSize = (size.value * 0.42f).sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

/** 播放中的小音频柱动画；暂停时收缩为静止。 */
@Composable
fun EqualizerBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val a1 by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(380, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar1",
    )
    val a2 by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(540, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar2",
    )
    val a3 by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar3",
    )
    val amp = if (playing) 1f else 0.22f
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val barW = w * 0.2f
        val gap = (w - barW * 3f) / 2f
        val values = floatArrayOf(a1, a2, a3)
        for (i in 0..2) {
            val bh = h * (0.25f + 0.75f * values[i] * amp)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barW + gap), h - bh),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

/** 横向分类胶囊。 */
@Composable
fun CategoryPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    translucent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    val bgAlpha = if (translucent) 0.15f else 1f
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) AccentGradient else SolidColor(Surface2.copy(alpha = bgAlpha)))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = if (selected) OnAccent else TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 搜索输入行。 */
@Composable
fun SearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    translucent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Surface1.copy(alpha = if (translucent) 0.15f else 1f))
            .border(1.dp, Stroke, RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = TextSecondary,
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("搜索频道名称或分组", color = TextTertiary, fontSize = 14.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(AccentCyan),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        IconBtn(
            icon = R.drawable.ic_close,
            contentDescription = if (query.isEmpty()) "关闭搜索" else "清空",
            onClick = { if (query.isEmpty()) onClose() else onQueryChange("") },
            size = 36.dp,
            iconSize = 17.dp,
            tint = TextSecondary,
        )
    }
}
