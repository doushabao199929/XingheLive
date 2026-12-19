package com.xinghe.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghe.livetv.CastUiState
import com.xinghe.livetv.LiveViewModel
import com.xinghe.livetv.R
import com.xinghe.livetv.cast.CastDevice
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.LiveRed
import com.xinghe.livetv.ui.theme.Surface2
import com.xinghe.livetv.ui.theme.Surface3
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import com.xinghe.livetv.ui.theme.TextTertiary

/**
 * 「投屏到电视」弹窗：打开时自动扫描同一局域网内的 DLNA 渲染器，
 * 列出设备供选择；投屏中显示当前目标并可停止投屏。
 */
@Composable
fun CastDialog(
    vm: LiveViewModel,
    cast: CastUiState,
    currentChannelName: String?,
    onDismiss: () -> Unit,
) {
    // 打开弹窗即扫描；投屏过程中打开也能刷新设备列表用于切换设备
    LaunchedEffect(Unit) { vm.scanCastDevices() }

    // 记录用户刚刚点击要连接的设备，连接成功后自动关闭弹窗
    var requestDeviceId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cast.casting, cast.activeDevice?.id, cast.connectingDeviceId, cast.error) {
        val req = requestDeviceId ?: return@LaunchedEffect
        if (cast.casting && cast.activeDevice?.id == req && cast.connectingDeviceId == null) {
            onDismiss()
        } else if (cast.error != null) {
            requestDeviceId = null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_cast),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = AccentCyan,
                )
                Spacer(Modifier.width(8.dp))
                Text("投屏到电视", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = if (currentChannelName != null) "当前频道：$currentChannelName" else "还没有选择频道，请先关闭弹窗并在频道列表中选择一个频道。",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))

                // 当前投屏目标
                val active = cast.activeDevice
                if (cast.casting && active != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AccentCyan.copy(alpha = 0.12f))
                            .border(1.dp, AccentCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.ic_cast),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = AccentCyan,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "正在投屏到「${active.displayName}」",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (cast.connectingDeviceId != null) "正在投屏新频道…"
                                    else if (cast.castPlaying) "电视端正在播放" else "电视端已暂停",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                            TextButton(onClick = {
                                vm.stopCast()
                                onDismiss()
                            }) {
                                Text("停止投屏", color = LiveRed, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // 错误提示
                cast.error?.let { err ->
                    Text(
                        text = err,
                        color = LiveRed,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                // 扫描进度
                if (cast.scanning) {
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = AccentCyan,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (cast.devices.isEmpty()) "正在搜索局域网内的投屏设备…" else "正在搜索更多设备…",
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }

                // 设备列表
                if (cast.devices.isEmpty()) {
                    if (!cast.scanning) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tv),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = TextTertiary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "没有发现可用的投屏设备",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "请确认电视已开机、支持 DLNA 投屏，并且与本机连接在同一个 Wi-Fi / 局域网，然后点右下角「重新搜索」。",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        cast.devices.forEach { device ->
                            CastDeviceRow(
                                device = device,
                                connecting = cast.connectingDeviceId == device.id,
                                active = cast.casting && active?.id == device.id,
                                busy = cast.connectingDeviceId != null,
                                onClick = {
                                    requestDeviceId = device.id
                                    vm.startCast(device)
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "DLNA 投屏会把直播地址交给电视，由电视自己拉流播放：请确保电视与本机在同一局域网，且能访问该直播源。部分直播源或电视可能不兼容，此时停止投屏即可回到本机播放。",
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    color = TextTertiary,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.scanCastDevices() },
                enabled = !cast.scanning,
            ) {
                Text(
                    text = if (cast.devices.isEmpty()) "重新搜索" else "刷新设备",
                    color = if (cast.scanning) TextTertiary else AccentCyan,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun CastDeviceRow(
    device: CastDevice,
    connecting: Boolean,
    active: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (active) AccentCyan.copy(alpha = 0.10f) else Surface3.copy(alpha = 0.55f))
            .border(1.dp, if (active) AccentCyan.copy(alpha = 0.55f) else Color.Transparent, shape)
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(TextPrimary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tv),
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = if (active) AccentCyan else TextPrimary,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = device.displayName,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOf(device.manufacturer, device.modelName)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" · ")
                .ifBlank { "DLNA 投屏设备" }
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        when {
            connecting -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = AccentCyan,
                strokeWidth = 2.dp,
            )
            active -> Text("投屏中", color = AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            else -> Text("点击投屏", color = TextSecondary, fontSize = 11.sp)
        }
    }
}
