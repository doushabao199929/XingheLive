package com.xinghe.livetv.data.user

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** 本地账户资料（avatarKey 为 "preset:<id>" 或 "custom"）。 */
data class UserProfile(
    val username: String,
    val displayName: String,
    val avatarKey: String,
    val requirePasswordOnLaunch: Boolean,
)

/**
 * 加盐 PBKDF2-HMAC-SHA256 口令派生（v1.5.0）。
 * 只保存随机盐 + 派生结果（256-bit），不保存明文密码；验证使用常数时间比较。
 */
object PasswordHasher {
    const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(password: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun verify(password: String, salt: ByteArray, expected: ByteArray, iterations: Int = ITERATIONS): Boolean {
        val actual = hash(password, salt, iterations)
        return MessageDigest.isEqual(actual, expected)
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun unhex(s: String): ByteArray {
        require(s.length % 2 == 0)
        return ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
}

/** 进程内登录会话（屏幕旋转 / Activity 重建时保持已解锁；进程被杀后重新按设置判断）。 */
object AuthSession {
    @Volatile var unlocked: Boolean = false
    @Volatile var forceLogin: Boolean = false
}

/**
 * 本地账户仓库（v1.5.0）：账户名 / 昵称 / 头像 / “进入应用的密码”开关 / 加盐哈希后的登录密码。
 * 全部保存在应用私有的 SharedPreferences（xinghe_user_prefs）——客户端缓存目录，不联网上传。
 */
class UserRepository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("xinghe_user_prefs", Context.MODE_PRIVATE)

    fun loadProfile(): UserProfile? {
        val username = prefs.getString(K_USERNAME, null) ?: return null
        return UserProfile(
            username = username,
            displayName = prefs.getString(K_DISPLAY, null) ?: username,
            avatarKey = prefs.getString(K_AVATAR, null) ?: DEFAULT_AVATAR,
            requirePasswordOnLaunch = prefs.getBoolean(K_REQUIRE, true),
        )
    }

    fun hasAccount(): Boolean = prefs.contains(K_USERNAME)

    /** 创建本地账户（覆盖旧账户）。密码只保存 PBKDF2-HMAC-SHA256 派生值 + 随机盐。 */
    fun createAccount(username: String, password: String, displayName: String, avatarKey: String): UserProfile {
        val salt = PasswordHasher.newSalt()
        val hash = PasswordHasher.hash(password, salt)
        prefs.edit()
            .putString(K_USERNAME, username)
            .putString(K_DISPLAY, displayName.ifBlank { username })
            .putString(K_AVATAR, avatarKey)
            .putBoolean(K_REQUIRE, true)
            .putString(K_SALT, PasswordHasher.hex(salt))
            .putString(K_HASH, PasswordHasher.hex(hash))
            .putInt(K_ITER, PasswordHasher.ITERATIONS)
            .apply()
        return loadProfile()!!
    }

    fun verifyPassword(password: String): Boolean {
        val salt = prefs.getString(K_SALT, null)?.let { runCatching { PasswordHasher.unhex(it) }.getOrNull() } ?: return false
        val hash = prefs.getString(K_HASH, null)?.let { runCatching { PasswordHasher.unhex(it) }.getOrNull() } ?: return false
        val iter = prefs.getInt(K_ITER, PasswordHasher.ITERATIONS).coerceAtLeast(10_000)
        return runCatching { PasswordHasher.verify(password, salt, hash, iter) }.getOrDefault(false)
    }

    /** 修改登录密码：先校验旧密码，成功后换新盐重新派生。 */
    fun changePassword(oldPassword: String, newPassword: String): Boolean {
        if (!verifyPassword(oldPassword)) return false
        val salt = PasswordHasher.newSalt()
        val hash = PasswordHasher.hash(newPassword, salt)
        prefs.edit()
            .putString(K_SALT, PasswordHasher.hex(salt))
            .putString(K_HASH, PasswordHasher.hex(hash))
            .putInt(K_ITER, PasswordHasher.ITERATIONS)
            .apply()
        return true
    }

    fun updateUsername(username: String): UserProfile? {
        val p = loadProfile() ?: return null
        prefs.edit().putString(K_USERNAME, username).apply()
        return p.copy(username = username)
    }

    fun updateDisplayName(name: String): UserProfile? {
        val p = loadProfile() ?: return null
        val n = name.trim().ifBlank { p.username }
        prefs.edit().putString(K_DISPLAY, n).apply()
        return p.copy(displayName = n)
    }

    fun updateAvatar(avatarKey: String): UserProfile? {
        val p = loadProfile() ?: return null
        prefs.edit().putString(K_AVATAR, avatarKey).apply()
        return p.copy(avatarKey = avatarKey)
    }

    fun setRequirePasswordOnLaunch(enabled: Boolean): UserProfile? {
        val p = loadProfile() ?: return null
        prefs.edit().putBoolean(K_REQUIRE, enabled).apply()
        return p.copy(requirePasswordOnLaunch = enabled)
    }

    /** 删除本地账户（含自定义头像、哈希）。 */
    fun deleteAccount() {
        prefs.edit().clear().apply()
        runCatching { customAvatarFile().delete() }
    }

    /** 保存自定义头像：居中裁成正方形并缩到 256px，保存到应用私有 filesDir/avatar_custom.png。 */
    fun saveCustomAvatar(source: Bitmap): Boolean = runCatching {
        val side = minOf(source.width, source.height)
        if (side <= 0) return false
        val crop = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
        val scaled = if (side > 256) Bitmap.createScaledBitmap(crop, 256, 256, true) else crop
        FileOutputStream(customAvatarFile()).use { out -> scaled.compress(Bitmap.CompressFormat.PNG, 100, out) }
        if (scaled !== crop) scaled.recycle()
        if (crop !== source) crop.recycle()
        true
    }.getOrDefault(false)

    fun customAvatarFile(): File = File(app.filesDir, AVATAR_FILE)

    companion object {
        const val DEFAULT_AVATAR = "preset:cat"
        private const val AVATAR_FILE = "avatar_custom.png"
        private const val K_USERNAME = "username"
        private const val K_DISPLAY = "display_name"
        private const val K_AVATAR = "avatar_key"
        private const val K_REQUIRE = "require_password_on_launch"
        private const val K_SALT = "pwd_salt_hex"
        private const val K_HASH = "pwd_hash_hex"
        private const val K_ITER = "pwd_iterations"
    }
}
