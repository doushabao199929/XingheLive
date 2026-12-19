package com.xinghe.livetv.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.xinghe.livetv.LiveViewModel
import com.xinghe.livetv.R
import com.xinghe.livetv.data.TranslateLanguage
import com.xinghe.livetv.translate.TranslateState
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.LiveRed
import com.xinghe.livetv.ui.theme.Surface2
import com.xinghe.livetv.ui.theme.Surface3
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import com.xinghe.livetv.ui.theme.TextTertiary

/**
 * 「实时翻译」设置弹窗：选择电视节目语言，开启 / 停止翻译，并说明工作原理。
 *
 * 开启前会申请麦克风权限（RECORD_AUDIO）；授权通过后调用 [LiveViewModel.startTranslate]。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslateDialog(
    vm: LiveViewModel,
    t: TranslateState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(t.language) }
    var pendingStart by remember { mutableStateOf<TranslateLanguage?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val lang = pendingStart
        pendingStart = null
        if (granted && lang != null) {
            permissionDenied = false
            vm.startTranslate(lang)
            onDismiss()
        } else if (!granted) {
            permissionDenied = true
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
                    painter = painterResource(R.drawable.ic_translate),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = AccentCyan,
                )
                Spacer(Modifier.width(8.dp))
                Text("实时翻译", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "开启后，应用会用麦克风收听电视声音 → 系统语音识别转成文字 → 必应翻译实时显示中文字幕。建议把电视音量调大，环境尽量安静。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "识别语言（电视节目使用的语言）",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TranslateLanguage.entries.forEach { lang ->
                        val isSelected = selected == lang
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSelected) AccentCyan.copy(alpha = 0.18f) else Surface3
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) AccentCyan else Color.Transparent,
                                    RoundedCornerShape(50),
                                )
                                .clickable {
                                    selected = lang
                                    permissionDenied = false
                                    // 翻译已开启时切换语言：立即用新语言重新开始识别
                                    if (t.enabled) vm.setTranslateLanguage(lang)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = lang.label,
                                fontSize = 12.sp,
                                color = if (isSelected) AccentCyan else TextSecondary,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "译文语言：简体中文 · 翻译引擎：必应翻译（Bing）",
                    fontSize = 11.sp,
                    color = TextTertiary,
                )
                if (t.enabled && t.status.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "当前状态：${t.status}",
                        fontSize = 11.sp,
                        color = if (t.isError) LiveRed else AccentCyan,
                    )
                }
                if (permissionDenied) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "未获得麦克风权限，无法开启实时翻译。请重新点击「开启实时翻译」并在系统弹窗中允许录音。",
                        fontSize = 11.sp,
                        color = LiveRed,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "提示：该功能调用系统语音识别与必应翻译网页公开接口（均无需账号），若系统识别服务不支持所选语言、接口调整或网络受限，可能暂时无法使用。",
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    color = TextTertiary,
                )
            }
        },
        confirmButton = {
            if (t.enabled) {
                TextButton(onClick = {
                    vm.stopTranslate()
                    onDismiss()
                }) {
                    Text("停止翻译", color = LiveRed, fontWeight = FontWeight.SemiBold)
                }
            } else {
                TextButton(onClick = {
                    val lang = selected
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        vm.startTranslate(lang)
                        onDismiss()
                    } else {
                        pendingStart = lang
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }) {
                    Text("开启实时翻译", color = AccentCyan, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = TextSecondary)
            }
        },
    )
}