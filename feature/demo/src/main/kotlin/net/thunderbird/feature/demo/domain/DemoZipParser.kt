package net.thunderbird.feature.demo.domain

import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import net.thunderbird.components.core.logging.Logger

/**
 * Parses a demo email ZIP archive.
 *
 * Expected structure (case-insensitive, both `Emails/...` and a zip root without the
 * `Emails/` prefix are supported):
 * ```
 * Emails/Json/<PackName>.json   – one JSON file per sender/thread pack
 * Emails/Image/Profile/...      – sender profile pictures (logo / avatar)
 * Emails/Image/Images/...       – inline images referenced by the HTML bodies
 * ```
 *
 * Image references inside `html` may be:
 *  * a zip-relative path: `src="Image/Images/banner.png"`
 *  * a bare filename:    `src="banner.png"` (looked up in `Image/Images`)
 *  * a complete CDN URL: `src="https://cdn.example.com/logo.png"` (left untouched)
 *
 * Local images are inlined as base64 data URIs so the message view can render them
 * fully offline.
 */
class DemoZipParser(
    private val logger: Logger,
) {

    data class ParseResult(
        val packs: List<DemoEmailPack>,
        val images: Map<String, ByteArray>,
    )

    fun parse(stream: InputStream): ParseResult {
        val jsonEntries = mutableMapOf<String, String>()
        val images = mutableMapOf<String, ByteArray>()

        ZipInputStream(stream.buffered()).use { zipStream ->
            var entry: ZipEntry? = zipStream.nextEntry
            while (entry != null) {
                val currentEntry: ZipEntry = entry
                val path = normalize(currentEntry.name)
                when {
                    currentEntry.isDirectory -> Unit

                    path.endsWith(".json", ignoreCase = true) && path.contains(JSON_DIR) -> {
                        val name = path.substringAfterLast('/')
                            .removeSuffix(".json")
                            .removeSuffix(".JSON")
                        jsonEntries[name] = String(zipStream.readBytes(), Charsets.UTF_8)
                    }

                    path.startsWith(IMAGE_DIR) -> {
                        images[path] = zipStream.readBytes()
                    }

                    else -> {
                        logger.debug(tag = TAG) { "Skipping unexpected zip entry: ${currentEntry.name}" }
                    }
                }
                zipStream.closeEntry()
                entry = zipStream.nextEntry
            }
        }

        return ParseResult(
            packs = jsonEntries.map { (name, json) ->
                DemoEmailPack.fromJson(name, parseJsonOrEmpty(json))
            },
            images = images,
        )
    }

    private fun parseJsonOrEmpty(json: String): org.json.JSONObject {
        return try {
            org.json.JSONObject(json)
        } catch (e: org.json.JSONException) {
            logger.error(tag = TAG, throwable = e) { "Could not parse demo JSON" }
            org.json.JSONObject()
        }
    }

    companion object {
        private const val TAG = "DemoZipParser"

        private const val JSON_DIR = "json"
        private const val IMAGE_DIR = "image"

        fun normalize(path: String): String {
            var result = path.replace('\\', '/').trim()
            if (result.startsWith("Emails/", ignoreCase = true)) {
                result = result.substring("Emails/".length)
            }
            while (result.startsWith("/")) result = result.substring(1)
            return result.lowercase(Locale.ROOT)
        }

        fun mimeTypeFor(bytes: ByteArray, name: String): String {
            if (bytes.size > 8) {
                when {
                    bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() &&
                        bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte() -> return "image/png"

                    bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> return "image/jpeg"

                    bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                        bytes[2] == 'F'.code.toByte() -> return "image/gif"

                    bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                        bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() -> return "image/webp"

                    bytes[0] == '<'.code.toByte() && bytes[1] == 's'.code.toByte() &&
                        bytes[2] == 'v'.code.toByte() && bytes[3] == 'g'.code.toByte() -> return "image/svg+xml"
                }
            }
            return when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "gif" -> "image/gif"
                "webp" -> "image/webp"
                "svg" -> "image/svg+xml"
                "bmp" -> "image/bmp"
                else -> "application/octet-stream"
            }
        }

        fun dataUri(bytes: ByteArray, name: String): String {
            val mime = mimeTypeFor(bytes, name)
            val base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            return "data:$mime;base64,$base64"
        }
    }
}
