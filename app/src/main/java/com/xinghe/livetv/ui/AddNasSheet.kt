package com.xinghe.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghe.livetv.LiveViewModel
import com.xinghe.livetv.R
import com.xinghe.livetv.data.vod.NasForm
import com.xinghe.livetv.data.vod.NasFormResult
import com.xinghe.livetv.data.vod.NasProtocol
import com.xinghe.livetv.data.vod.VodRules
import com.xinghe.livetv.ui.theme.AccentCyan
import com.xinghe.livetv.ui.theme.LiveRed
import com.xinghe.livetv.ui.theme.Stroke
import com.xinghe.livetv.ui.theme.Surface1
import com.xinghe.livetv.ui.theme.Surface2
import com.xinghe.livetv.ui.theme.Surface3
import com.xinghe.livetv.ui.theme.TextPrimary
import com.xinghe.livetv.ui.theme.TextSecondary
import com.xinghe.livetv.ui.theme.TextTertiary
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 「添加 NAS 服务器」底部弹层。
 * 表单支持 SMB / WebDAV 切换；点击「测试并保存」会先真实连接并列出起始目录，成功后才会保存配置。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddNasSheet(
    vm: LiveViewModel,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var protocolName by rememberSaveable { mutableStateOf(NasProtocol.SMB.name) }
    val protocol = runCatching { NasProtocol.valueOf(protocolName) }.getOrDefault(NasProtocol.SMB)

    var name by rememberSaveable { mutableStateOf("") }
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("445") }
    var share by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var basePath by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var domain by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val canSubmit = !testing && when (protocol) {
        NasProtocol.SMB -> host.isNotBlank() && share.isNotBlank()
        NasProtocol.WEBDAV -> url.isNotBlank()
        NasProtocol.FTP -> host.isNotBlank()
    }

    ModalBottomSheet(
        onDismissRequest = { if (!testing) onDismiss() },
        sheetState = sheetState,
        containerColor = Surface1,
        contentColor = TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Surface3) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("添加 NAS 服务器", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text("支持 SMB、WebDAV 与 FTP，保存前会先测试连接", fontSize = 12.sp, color = TextSecondary)
                }
                IconBtn(R.drawable.ic_close, "关闭", { if (!testing) onDismiss() }, tint = TextSecondary)
            }
            Spacer(Modifier.height(14.dp))
            // v1.6.0：设置 → 内容与 NAS → FTP 连接 关闭时，不显示 FTP 协议选项
            val ftpAllowed = vm.state.value.ftpEnabled
            ProtocolTabs(
                selected = protocol,
                protocols = if (ftpAllowed) NasProtocol.entries.toList() else listOf(NasProtocol.SMB, NasProtocol.WEBDAV),
                onSelect = {
                    if (!testing && it != protocol) {
                        protocolName = it.name
                        error = null
                        // 切换协议时同步默认端口：SMB 445 ↔ FTP 21
                        if (it == NasProtocol.FTP && port == "445") port = "21"
                        else if (it != NasProtocol.FTP && port == "21") port = "445"
                    }
                },
            )
            Spacer(Modifier.height(14.dp))

            if (protocol == NasProtocol.SMB) {
                NasField(value = name, onValueChange = { name = it }, label = "显示名称（可选）", placeholder = "例如：家里的影音库")
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = host,
                    onValueChange = { host = it; error = null },
                    label = "服务器地址 *",
                    placeholder = "192.168.1.100 或 nas.local",
                    keyboardType = KeyboardType.Uri,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(96.dp)) {
                        NasField(
                            value = port,
                            onValueChange = { port = it.filter { ch -> ch.isDigit() }.take(5); error = null },
                            label = "端口",
                            placeholder = "445",
                            keyboardType = KeyboardType.Number,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        NasField(
                            value = share,
                            onValueChange = { share = it; error = null },
                            label = "共享名 *",
                            placeholder = "例如 video、homes",
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = basePath,
                    onValueChange = { basePath = it; error = null },
                    label = "起始目录（可选）",
                    placeholder = "/ 或子目录，例如 /电影",
                )
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = username,
                    onValueChange = { username = it },
                    label = "用户名",
                    placeholder = "留空表示匿名 / guest 访问",
                )
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = password,
                    onValueChange = { password = it },
                    label = "密码",
                    placeholder = "输入 SMB 账号的密码",
                    isPassword = true,
                )
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = "域名（可选）",
                    placeholder = "WORKGROUP（没有可留空）",
                )
            } else if (protocol == NasProtocol.FTP) {
                NasField(value = name, onValueChange = { name = it }, label = "显示名称（可选）", placeholder = "例如：飞牛 FTP")
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = host,
                    onValueChange = { host = it; error = null },
                    label = "服务器地址 *",
                    placeholder = "192.168.1.100 或 nas.local",
                    keyboardType = KeyboardType.Uri,
                )
                Spacer(Modifier.height(10.dp))
                Box(Modifier.width(96.dp)) {
                    NasField(
                        value = port,
                        onValueChange = { port = it.filter { ch -> ch.isDigit() }.take(5); error = null },
                        label = "端口",
                        placeholder = "21",
                        keyboardType = KeyboardType.Number,
                    )
                }
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = basePath,
                    onValueChange = { basePath = it; error = null },
                    label = "起始目录（可选）",
                    placeholder = "/ 或子目录，例如 /视频/电影",
                )
                Spacer(Modifier.height(10.dp))
                NasField(value = username, onValueChange = { username = it; error = null }, label = "用户名", placeholder = "FTP 账号（匿名登录可留空）")
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = password,
                    onValueChange = { password = it },
                    label = "密码",
                    placeholder = "输入 FTP 账号的密码",
                    isPassword = true,
                )
            } else {
                NasField(value = name, onValueChange = { name = it }, label = "显示名称（可选）", placeholder = "例如：家里的影音库")
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = url,
                    onValueChange = { url = it; error = null },
                    label = "WebDAV 地址 *",
                    placeholder = "http://192.168.1.100:5005 或 https://nas.example.com:5006",
                    keyboardType = KeyboardType.Uri,
                )
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = basePath,
                    onValueChange = { basePath = it; error = null },
                    label = "起始目录（可选）",
                    placeholder = "/ 或子目录，例如 video、dav/影视",
                )
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = username,
                    onValueChange = { username = it },
                    label = "用户名",
                    placeholder = "留空表示匿名访问",
                )
                Spacer(Modifier.height(10.dp))
                NasField(
                    value = password,
                    onValueChange = { password = it },
                    label = "密码",
                    placeholder = "输入 WebDAV 账号的密码",
                    isPassword = true,
                )
            }

            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(error!!, color = LiveRed, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = if (testing) "正在连接 NAS…" else "测试并保存",
                enabled = canSubmit,
                loading = testing,
                onClick = {
                    val form = NasForm(
                        protocol = protocol,
                        name = name,
                        host = host,
                        port = port,
                        share = share,
                        url = url,
                        basePath = basePath,
                        username = username,
                        password = password,
                        domain = domain,
                    )
                    when (val built = VodRules.buildServer(UUID.randomUUID().toString(), form)) {
                        is NasFormResult.Error -> error = built.message
                        is NasFormResult.Ok -> {
                            error = null
                            testing = true
                            scope.launch {
                                val err = vm.addNasServer(built.server)
                                testing = false
                                if (err != null) {
                                    error = err
                                } else {
                                    onDismiss()
                                }
                            }
                        }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "说明：SMB 默认端口 445；WebDAV 地址以 http:// 或 https:// 开头（群晖等常见端口为 5005 / 5006，以 NAS 实际配置为准）；FTP 默认端口 21（被动模式、UTF-8 文件名；明文传输，建议只在家庭局域网内使用）。" +
                    "账号和密码只保存在本机应用私有存储中，不会上传到任何服务器。",
                fontSize = 11.sp,
                color = TextTertiary,
                lineHeight = 16.sp,
            )
        }
    }
}

/** SMB / WebDAV 协议切换。 */
@Composable
private fun ProtocolTabs(
    selected: NasProtocol,
    onSelect: (NasProtocol) -> Unit,
    protocols: List<NasProtocol> = NasProtocol.entries,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Surface2)
            .padding(4.dp),
    ) {
        for (proto in protocols) {
            val active = proto == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) Surface3 else Color.Transparent)
                    .clickable { onSelect(proto) }
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(if (proto == NasProtocol.SMB) R.drawable.ic_server else R.drawable.ic_link),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (active) AccentCyan else TextSecondary,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = proto.label,
                    color = if (active) TextPrimary else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

/** 表单输入框（与「添加直播源」弹窗的输入框风格一致，支持密码遮罩）。 */
@Composable
private fun NasField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label, fontSize = 13.sp) },
        placeholder = { Text(placeholder, fontSize = 13.sp, color = TextTertiary) },
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (isPassword) KeyboardType.Password else keyboardType),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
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
