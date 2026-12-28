package com.fsck.k9.demo

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Read-only resolver for demo sender avatars (logos) that were stored locally by the
 * demo feature (Settings → Display → Import / demo account creation).
 * Both sides share the `demo_data` SharedPreferences file.
 */
object DemoAvatarResolver {

    private const val PREFS_NAME = "demo_data"
    private const val KEY_AVATAR_PREFIX = "avatar:"

    fun lookupAvatarUri(context: Context, email: String?): Uri? {
        if (email.isNullOrBlank()) return null
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val path = prefs.getString(KEY_AVATAR_PREFIX + email.lowercase(), null) ?: return null
            val file = File(path)
            if (file.exists()) Uri.fromFile(file) else null
        }.getOrNull()
    }
}
