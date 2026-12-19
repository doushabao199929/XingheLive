package com.xinghe.livetv.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghe.livetv.ImportOutcome
import com.xinghe.livetv.LiveViewModel
import com.xinghe.livetv.R
import com.xinghe.livetv.data.Channel
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.LiveRed
import com.xinghe.livetv.ui.theme.Stroke
import com.xinghe.livetv.ui.theme.Surface1
import com.xinghe.livetv.ui.theme.Surface2
import com.xinghe.livetv.ui.theme.Surface3
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import com.xinghe.livetv.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private val PLAYLIST_PRESETS = listOf(
    "iptv-org 中国频道" to "https://iptv-org.github.io/iptv/countries/cn.m3u",
    "iptv-org 全球新闻" to "https://iptv-org.github.io/iptv/categories/news.m3u",
    "iptv-org 全部频道" to "https://iptv-org.github.io/iptv/index.m3u",
)

/** 添加直播源底部弹层：单个频道 / M3U 链接 / 本地文件。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSourceSheet(
    vm: LiveViewModel,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by rememberSaveable { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Surface1,
        contentColor = TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Surface3) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("添加直播源", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text("支持 M3U / M3U8 播放列表与单个直播地址", fontSize = 12.sp, color = TextSecondary)
                }
                IconBtn(R.drawable.ic_close, "关闭", onDismiss, tint = TextSecondary)
            }
            Spacer(Modifier.height(14.dp))
            SegmentedTabs(
                labels = listOf("单个频道", "M3U 链接", "本地文件"),
                selected = tab,
                onSelect = { tab = it },
            )
            Spacer(Modifier.height(16.dp))
            when (tab) {
                0 -> AddSingleTab(vm, onDone = { msg ->
                    onNotify(msg)
                    onDismiss()
                })
                1 -> ImportUrlTab(vm, onDone = { msg ->
                    onNotify(msg)
                    onDismiss()
                })
                else -> ImportFileTab(vm, onDone = { msg ->
                    onNotify(msg)
                    onDismiss()
                })
            }
        }
    }
}

@Composable
private fun SegmentedTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .padding(4.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) Surface3 else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (active) TextPrimary else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun AddSingleTab(vm: LiveViewModel, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column {
        SheetField(
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            label = "频道名称",
            placeholder = "例如：CCTV-1 综合",
        )
        Spacer(Modifier.height(10.dp))
        SheetField(
            value = group,
            onValueChange = { group = it },
            label = "分组（可选）",
            placeholder = "例如：央视、卫视、我的频道",
        )
        Spacer(Modifier.height(10.dp))
        SheetField(
            value = url,
            onValueChange = {
                url = it
                error = null
            },
            label = "播放地址",
            placeholder = "https://example.com/live.m3u8",
            keyboardType = KeyboardType.Uri,
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, color = LiveRed, fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = "添加到频道列表",
            enabled = name.isNotBlank() && url.isNotBlank(),
            onClick = {
                val err = vm.addCustomChannel(name, group, url)
                if (err != null) {
                    error = err
                } else {
                    onDone("已添加频道「${name.trim()}」")
                }
            },
        )
    }
}

@Composable
private fun ImportUrlTab(vm: LiveViewModel, onDone: (String) -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column {
        SheetField(
            value = url,
            onValueChange = {
                url = it
                error = null
            },
            label = "M3U 播放列表地址",
            placeholder = "https://example.com/playlist.m3u",
            keyboardType = KeyboardType.Uri,
        )
        Spacer(Modifier.height(12.dp))
        Text("常用公共列表（点击填入）", fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 4.dp),
        ) {
            items(PLAYLIST_PRESETS) { preset ->
                PresetChip(label = preset.first) {
                    url = preset.second
                    error = null
                }
            }
        }
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(error!!, color = LiveRed, fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(
            text = if (loading) "正在获取并解析…" else "获取并导入",
            enabled = url.isNotBlank(),
            loading = loading,
            onClick = {
                loading = true
                error = null
                scope.launch {
                    when (val result = vm.importFromUrl(url)) {
                        is ImportOutcome.Success -> {
                            loading = false
                            onDone(
                                if (result.added > 0) "已导入 ${result.added} 个频道"
                                else "未发现新频道（共解析 ${result.total} 个，均已存在）"
                            )
                        }
                        is ImportOutcome.Failure -> {
                            loading = false
                            error = result.message
                        }
                    }
                }
            },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "提示：列表中的分组信息会被保留，重复的地址会自动跳过，单次最多导入 3000 个频道。",
            fontSize = 11.sp,
            color = TextTertiary,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun ImportFileTab(vm: LiveViewModel, onDone: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            loading = true
            error = null
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching { readTextFromUri(context, uri) }.getOrNull()
                }
                if (text == null) {
                    loading = false
                    error = "无法读取所选文件，请换一个文件重试"
                    return@launch
                }
                when (val result = vm.importFromText(text)) {
                    is ImportOutcome.Success -> {
                        loading = false
                        onDone(
                            if (result.added > 0) "已导入 ${result.added} 个频道"
                            else "未发现新频道（共解析 ${result.total} 个，均已存在）"
                        )
                    }
                    is ImportOutcome.Failure -> {
                        loading = false
                        error = result.message
                    }
                }
            }
        }
    }

    Column {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Surface2.copy(alpha = 0.6f))
                .border(1.dp, Stroke, RoundedCornerShape(16.dp))
                .clickable(enabled = !loading) { launcher.launch(arrayOf("*/*")) }
                .padding(vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_folder),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = AccentCyan,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (loading) "正在导入…" else "选择 M3U / M3U8 文件",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text("从手机存储中选取播放列表文件", fontSize = 12.sp, color = TextSecondary)
        }
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(error!!, color = LiveRed, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "提示：若文件位于「下载」目录，请在系统文件选择器中找到并选中它。",
            fontSize = 11.sp,
            color = TextTertiary,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Surface2)
            .border(1.dp, Stroke, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_link),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = AccentCyan,
        )
        Spacer(Modifier.width(4.dp))
        Text(label, color = TextPrimary, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun SheetField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label, fontSize = 13.sp) },
        placeholder = { Text(placeholder, fontSize = 13.sp, color = TextTertiary) },
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = TextStyle(fontSize = 14.sp, color = TextPrimary),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AccentCyan,
            unfocusedBorderColor = Stroke,
            disabledBorderColor = Stroke,
            focusedLabelColor = AccentCyan,
            unfocusedLabelColor = TextSecondary,
            cursorColor = AccentCyan,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedContainerColor = Surface2.copy(alpha = 0.5f),
            unfocusedContainerColor = Surface2.copy(alpha = 0.5f),
            focusedPlaceholderColor = TextTertiary,
            unfocusedPlaceholderColor = TextTertiary,
        ),
    )
}

/** 删除自建频道的确认弹窗。 */
@Composable
fun DeleteChannelDialog(
    channel: Channel,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("删除频道", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = { Text("确定要从频道列表中移除「${channel.name}」吗？此操作只影响本机列表。") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = LiveRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        },
    )
}

private fun readTextFromUri(context: Context, uri: Uri, limit: Int = 8 * 1024 * 1024): String? {
    return context.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) return@use null
            out.write(buf, 0, n)
        }
        String(out.toByteArray(), Charsets.UTF_8)
    }
}