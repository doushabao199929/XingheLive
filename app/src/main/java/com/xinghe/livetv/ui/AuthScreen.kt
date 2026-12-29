package com.xinghe.livetv.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.xinghe.livetv.MainActivity
import com.xinghe.livetv.R
import com.xinghe.livetv.data.ChannelRepository
import com.xinghe.livetv.data.user.AuthSession
import com.xinghe.livetv.data.user.UserProfile
import com.xinghe.livetv.data.user.UserRepository
import com.xinghe.livetv.ui.theme.AccentGradient
import com.xinghe.livetv.ui.theme.LocalXinghePalette
import com.xinghe.livetv.ui.theme.ThemePatternLayer
import com.xinghe.livetv.ui.theme.XingheTheme
import com.xinghe.livetv.ui.theme.XingheThemes
import java.io.File

/** 16 个开源可爱头像（Twemoji 14，CC-BY 4.0，PNG 72×72，位于 assets/avatars/）。 */
object AvatarCatalog {
    val presets: List<Pair<String, String>> = listOf(
        "cat" to "avatar_1f431", "rabbit" to "avatar_1f430", "bear" to "avatar_1f43b", "panda" to "avatar_1f43c",
        "fox" to "avatar_1f98a", "dog" to "avatar_1f436", "penguin" to "avatar_1f427", "koala" to "avatar_1f428",
        "hamster" to "avatar_1f439", "unicorn" to "avatar_1f984", "sakura" to "avatar_1f338", "strawberry" to "avatar_1f353",
        "butterfly" to "avatar_1f98b", "chick" to "avatar_1f424", "octopus" to "avatar_1f419", "whale" to "avatar_1f433",
    )

    fun fileName(key: String): String? = presets.firstOrNull { "preset:${it.first}" == key }?.second
}

/** 加载头像：预设来自 assets；"custom" 读取 filesDir/avatar_custom.png。 */
@Composable
fun rememberAvatarBitmap(key: String): ImageBitmap? {
    val ctx = LocalContext.current
    return remember(key) {
        runCatching {
            if (key == "custom") {
                val f = File(ctx.filesDir, "avatar_custom.png")
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
            } else {
                val n = AvatarCatalog.fileName(key) ?: "avatar_1f431"
                ctx.assets.open("avatars/$n.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }
        }.getOrNull()
    }
}

@Composable
fun UserAvatar(
    key: String,
    size: Dp,
    modifier: Modifier = Modifier,
    border: Boolean = true,
) {
    val palette = LocalXinghePalette.current
    val bmp = rememberAvatarBitmap(key)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(palette.surface3)
            .then(
                if (border) Modifier.border(2.dp, palette.accentCyan.copy(alpha = 0.65f), CircleShape) else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_tv),
                contentDescription = null,
                tint = palette.accentCyan,
                modifier = Modifier.size(size * 0.5f),
            )
        }
    }
}

/** 头像选择对话框：16 个内置可爱头像网格 + 从相册上传自定义头像。主题色跟随当前主题。 */
@Composable
fun AvatarPickerDialog(
    currentKey: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalXinghePalette.current
    val context = LocalContext.current
    val repo = remember { UserRepository(context) }
    var uploadError by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val bmp = runCatching { context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
            if (bmp != null) {
                if (repo.saveCustomAvatar(bmp)) {
                    onPick("custom")
                    onDismiss()
                } else {
                    uploadError = "自定义头像保存失败"
                }
            } else {
                uploadError = "无法读取所选图片"
            }
        }
    }
    val shape = RoundedCornerShape(24.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surface1)
                .border(1.dp, palette.stroke.copy(alpha = 0.8f), shape)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
        ) {
            Text("选择头像", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(
                "可爱的内置头像（Twemoji 开源素材），也可以从相册上传自定义头像",
                color = palette.textTertiary,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface2)
                    .clickable { launcher.launch("image/*") }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.accentCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = palette.accentCyan, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("从相册选择自定义头像", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("自动居中裁成正方形并缩到 256×256，保存在本机应用私有目录", color = palette.textTertiary, fontSize = 10.5.sp, lineHeight = 14.sp)
                }
            }
            uploadError?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = palette.liveRed, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            for (chunk in AvatarCatalog.presets.chunked(4)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for ((id, _) in chunk) {
                        val key = "preset:$id"
                        val selected = key == currentKey
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(palette.surface3)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) palette.accentBlue else palette.stroke.copy(alpha = 0.6f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    onPick(key)
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            UserAvatar(key, 56.dp, border = false)
                        }
                    }
                    if (chunk.size < 4) repeat(4 - chunk.size) { Spacer(Modifier.size(64.dp)) }
                }
                Spacer(Modifier.height(9.dp))
            }
        }
    }
}

@Composable
private fun AuthField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isPassword: Boolean = false,
) {
    val palette = LocalXinghePalette.current
    Column(modifier.fillMaxWidth()) {
        Text(label, color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(5.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.textPrimary, fontSize = 15.sp),
            cursorBrush = SolidColor(palette.accentCyan),
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface2)
                        .border(1.dp, palette.stroke.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, color = palette.textTertiary, fontSize = 14.sp, maxLines = 1)
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun AuthPrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalXinghePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(AccentGradient)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = palette.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * 登录 / 创建本地账户界面（v1.5.0）：整页使用当前主题的渐变 + 皮肤图案，居中卡片。
 * - profile == null：创建账户（自行设置账户名、昵称、密码、头像）；
 * - profile != null：输入登录密码解锁（密码错误给出提示）。
 * 校验通过后回调 [onAuthed]；重置本地账户回调 [onResetAccount]。
 */
@Composable
fun AuthScreen(
    profile: UserProfile?,
    repo: UserRepository,
    onAuthed: (UserProfile) -> Unit,
    onResetAccount: () -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val create = profile == null
    val context = LocalContext.current
    val activity = context as? MainActivity
    val savedThemeId = remember {
        runCatching { ChannelRepository(context).loadThemeId() }.getOrNull() ?: XingheThemes.default.id
    }
    XingheTheme(themeId = savedThemeId) {
        val palette = LocalXinghePalette.current
        LaunchedEffect(palette.id) { activity?.syncSystemBarStyle(palette.id) }

        var username by rememberSaveable { mutableStateOf("") }
        var displayName by rememberSaveable { mutableStateOf("") }
        var password by rememberSaveable { mutableStateOf("") }
        var confirm by rememberSaveable { mutableStateOf("") }
        var avatarKey by rememberSaveable { mutableStateOf(profile?.avatarKey ?: UserRepository.DEFAULT_AVATAR) }
        var error by rememberSaveable { mutableStateOf<String?>(null) }
        var showAvatarPicker by remember { mutableStateOf(false) }
        var showResetConfirm by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(palette.inkDeep, palette.inkTop, palette.ink))),
        ) {
            ThemePatternLayer(Modifier.matchParentSize())
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoMark(42.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("星屿小电视", color = palette.textPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (create) "创建本地账户（可选），开启你的追剧时光" else "欢迎回来，${profile.displayName}",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(20.dp))

                val shape = RoundedCornerShape(26.dp)
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .clip(shape)
                        .background(palette.surface1.copy(alpha = 0.94f))
                        .border(1.dp, palette.stroke.copy(alpha = 0.8f), shape)
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (create) {
                        Box(Modifier.clickable { showAvatarPicker = true }) { UserAvatar(avatarKey, 84.dp) }
                        Spacer(Modifier.height(6.dp))
                        Text("点击头像可更换（内置可爱头像 / 自定义上传）", color = palette.textTertiary, fontSize = 11.sp)
                        Spacer(Modifier.height(14.dp))
                        AuthField("账户名", username, { username = it; error = null }, placeholder = "2–20 位中文、字母、数字或 _ . -")
                        Spacer(Modifier.height(10.dp))
                        AuthField("昵称（可选）", displayName, { displayName = it }, placeholder = "显示在个人设置与欢迎语中")
                        Spacer(Modifier.height(10.dp))
                        AuthField("密码", password, { password = it; error = null }, placeholder = "至少 4 位", isPassword = true)
                        Spacer(Modifier.height(10.dp))
                        AuthField("确认密码", confirm, { confirm = it; error = null }, placeholder = "再次输入密码", isPassword = true)
                    } else {
                        UserAvatar(profile!!.avatarKey, 92.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(profile.displayName, color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("@${profile.username}", color = palette.textTertiary, fontSize = 12.sp)
                        Spacer(Modifier.height(14.dp))
                        AuthField("登录密码", password, { password = it; error = null }, placeholder = "请输入账户密码", isPassword = true)
                    }
                    error?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, color = palette.liveRed, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    AuthPrimaryButton(if (create) "创建账户并进入" else "解锁星屿小电视") {
                        if (create) {
                            val u = username.trim()
                            val p = password
                            val d = displayName.trim()
                            val okName = Regex("^[\\p{L}\\p{N}_.-]{2,20}$").matches(u)
                            when {
                                !okName -> error = "账户名需为 2–20 位中文、字母、数字或 _ . -"
                                p.length < 4 -> error = "密码至少 4 位"
                                p != confirm -> error = "两次输入的密码不一致"
                                else -> {
                                    val prof = repo.createAccount(u, p, d, avatarKey)
                                    AuthSession.unlocked = true
                                    AuthSession.forceLogin = false
                                    onAuthed(prof)
                                }
                            }
                        } else {
                            when {
                                password.isEmpty() -> error = "请输入密码"
                                repo.verifyPassword(password) -> {
                                    AuthSession.unlocked = true
                                    AuthSession.forceLogin = false
                                    onAuthed(profile!!)
                                }
                                else -> error = "密码不正确，请再试一次"
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (create) {
                            "密码只以加盐哈希（PBKDF2-HMAC-SHA256，120,000 次迭代）保存在本机应用私有目录，不会上传网络。创建后可随时在「设置 → 进入应用的密码」关闭启动验证。"
                        } else {
                            "可在「设置 → 个人设置」中更换头像、昵称、账户名或修改密码。"
                        },
                        color = palette.textTertiary,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                    )
                    if (create && onCancel != null) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.surface2)
                                .clickable(onClick = onCancel)
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                        ) {
                            Text("暂不设置，直接进入（之后可在设置中创建）", color = palette.textSecondary, fontSize = 12.sp)
                        }
                    }
                    if (!create) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "忘记密码？重置本地账户",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { showResetConfirm = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (showAvatarPicker) {
                AvatarPickerDialog(
                    currentKey = avatarKey,
                    onPick = { avatarKey = it },
                    onDismiss = { showAvatarPicker = false },
                )
            }

            if (showResetConfirm) {
                val dShape = RoundedCornerShape(22.dp)
                Dialog(onDismissRequest = { showResetConfirm = false }) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                            .clip(dShape)
                            .background(palette.surface1)
                            .border(1.dp, palette.stroke.copy(alpha = 0.8f), dShape)
                            .padding(20.dp),
                    ) {
                        Text("重置本地账户", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "将删除本机保存的账户名、密码哈希与自定义头像，之后需要重新创建账户。确定继续吗？",
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "取消",
                                color = palette.textSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { showResetConfirm = false }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "确定重置",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(palette.liveRed)
                                    .clickable {
                                        showResetConfirm = false
                                        repo.deleteAccount()
                                        AuthSession.unlocked = false
                                        AuthSession.forceLogin = false
                                        onResetAccount()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 通用单输入框对话框（修改昵称 / 修改账户名）。onConfirm 返回错误文本，null 表示成功。 */
@Composable
fun EditTextDialog(
    title: String,
    label: String,
    initial: String,
    placeholder: String = "",
    confirmText: String = "保存",
    onConfirm: (String) -> String?,
    onDismiss: () -> Unit,
) {
    val palette = LocalXinghePalette.current
    var value by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surface1)
                .border(1.dp, palette.stroke.copy(alpha = 0.8f), shape)
                .padding(20.dp),
        ) {
            Text(title, color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            AuthField(label = label, value = value, onChange = { value = it; error = null }, placeholder = placeholder)
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = palette.liveRed, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "取消",
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    confirmText,
                    color = palette.onAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AccentGradient)
                        .clickable {
                            val err = onConfirm(value)
                            if (err != null) error = err else onDismiss()
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** 修改登录密码对话框：旧密码 + 新密码 + 确认。onConfirm 返回错误文本，null 表示成功。 */
@Composable
fun ChangePasswordDialog(
    onConfirm: (oldPassword: String, newPassword: String) -> String?,
    onDismiss: () -> Unit,
) {
    val palette = LocalXinghePalette.current
    var oldPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var confirmPwd by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surface1)
                .border(1.dp, palette.stroke.copy(alpha = 0.8f), shape)
                .padding(20.dp),
        ) {
            Text("修改登录密码", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("修改后下次登录 / 应用锁验证请使用新密码", color = palette.textTertiary, fontSize = 11.sp)
            Spacer(Modifier.height(12.dp))
            AuthField("当前密码", oldPwd, { oldPwd = it; error = null }, placeholder = "输入当前登录密码", isPassword = true)
            Spacer(Modifier.height(10.dp))
            AuthField("新密码", newPwd, { newPwd = it; error = null }, placeholder = "至少 4 位", isPassword = true)
            Spacer(Modifier.height(10.dp))
            AuthField("确认新密码", confirmPwd, { confirmPwd = it; error = null }, placeholder = "再次输入新密码", isPassword = true)
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = palette.liveRed, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "取消",
                    color = palette.textSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "确认修改",
                    color = palette.onAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AccentGradient)
                        .clickable {
                            val err = when {
                                oldPwd.isEmpty() -> "请输入当前密码"
                                newPwd.length < 4 -> "新密码至少 4 位"
                                newPwd != confirmPwd -> "两次输入的新密码不一致"
                                newPwd == oldPwd -> "新密码不能与当前密码相同"
                                else -> onConfirm(oldPwd, newPwd)
                            }
                            if (err != null) error = err else onDismiss()
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }
    }
}
