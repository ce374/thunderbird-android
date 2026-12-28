package net.thunderbird.feature.demo.domain

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import org.json.JSONObject

/**
 * Local-only storage for demo data: demo account profiles, sender avatars,
 * imported/generated packs and their images. Everything stays on the device.
 */
class DemoStore(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val rootDir: File get() = File(appContext.filesDir, "demo").apply { mkdirs() }
    private val avatarsDir: File get() = File(rootDir, "avatars").apply { mkdirs() }
    private val packsDir: File get() = File(rootDir, "packs").apply { mkdirs() }
    private val imagesDir: File get() = File(rootDir, "images").apply { mkdirs() }

    fun saveProfile(profile: DemoAccountProfile) {
        val json = JSONObject().apply {
            put("accountId", profile.accountId)
            put("email", profile.email)
            put("name", profile.name)
            put("age", profile.age)
            put("birthday", profile.birthday)
            put("avatarPath", profile.avatarPath ?: JSONObject.NULL)
            put("createdAtMs", profile.createdAtMs)
        }
        prefs.edit().putString(KEY_PROFILE_PREFIX + profile.accountId, json.toString()).apply()
    }

    fun getProfile(accountId: String): DemoAccountProfile? {
        val json = prefs.getString(KEY_PROFILE_PREFIX + accountId, null) ?: return null
        return runCatching {
            val obj = JSONObject(json)
            DemoAccountProfile(
                accountId = obj.getString("accountId"),
                email = obj.optString("email"),
                name = obj.optString("name"),
                age = obj.optString("age"),
                birthday = obj.optString("birthday"),
                avatarPath = obj.optString("avatarPath").takeIf { it.isNotBlank() && it != "null" },
                createdAtMs = obj.optLong("createdAtMs"),
            )
        }.getOrNull()
    }

    fun removeProfile(accountId: String) {
        prefs.edit().remove(KEY_PROFILE_PREFIX + accountId).apply()
    }

    fun savePackJson(name: String, json: String) {
        File(packsDir, sanitize(name) + ".json").writeText(json)
    }

    fun listPackJsons(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        packsDir.listFiles()?.filter { it.extension == "json" }?.forEach { file ->
            result[file.nameWithoutExtension] = file.readText()
        }
        return result
    }

    fun saveImage(packName: String, normalizedPath: String, bytes: ByteArray) {
        val file = File(File(imagesDir, sanitize(packName)), normalizedPath)
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
    }

    fun listImages(): Map<String, Pair<String, ByteArray>> {
        val result = mutableMapOf<String, Pair<String, ByteArray>>()
        imagesDir.listFiles()?.filter { it.isDirectory }?.forEach { packDir ->
            packDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val relative = file.toRelativeString(imagesDir)
                result[relative] = packDir.name to file.readBytes()
            }
        }
        return result
    }

    fun saveSenderAvatar(email: String, bytes: ByteArray): String? {
        return runCatching {
            val ext = if (DemoZipParser.mimeTypeFor(bytes, "").startsWith("image/svg")) "svg" else "png"
            val file = File(avatarsDir, sanitize(email) + "." + ext)
            file.writeBytes(bytes)
            prefs.edit().putString(KEY_AVATAR_PREFIX + email.lowercase(), file.absolutePath).apply()
            file.absolutePath
        }.getOrNull()
    }

    fun setSenderAvatarPath(email: String, path: String) {
        prefs.edit().putString(KEY_AVATAR_PREFIX + email.lowercase(), path).apply()
    }

    fun listSenderAvatars(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        prefs.all.forEach { (key, value) ->
            if (key.startsWith(KEY_AVATAR_PREFIX) && value is String) {
                result[key.removePrefix(KEY_AVATAR_PREFIX)] = value
            }
        }
        return result
    }

    fun getSenderAvatarPath(email: String): String? {
        val path = prefs.getString(KEY_AVATAR_PREFIX + email.lowercase(), null) ?: return null
        return if (File(path).exists()) path else null
    }

    fun copyAccountAvatar(accountId: String, source: java.io.InputStream, ext: String): String? {
        return runCatching {
            val file = File(rootDir, "profile-" + sanitize(accountId) + "." + ext)
            file.outputStream().use { source.copyTo(it) }
            file.absolutePath
        }.getOrNull()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
        rootDir.deleteRecursively()
    }

    companion object {
        private const val PREFS_NAME = "demo_data"
        private const val KEY_PROFILE_PREFIX = "profile:"
        private const val KEY_AVATAR_PREFIX = "avatar:"

        fun sanitize(name: String): String = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
    }
}
