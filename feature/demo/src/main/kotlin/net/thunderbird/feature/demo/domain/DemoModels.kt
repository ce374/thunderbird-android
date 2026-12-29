package net.thunderbird.feature.demo.domain

import org.json.JSONArray
import org.json.JSONObject

data class DemoPerson(
    val email: String,
    val name: String? = null,
)

data class DemoEmailMessage(
    val subject: String,
    val from: DemoPerson,
    val to: List<DemoPerson>,
    val cc: List<DemoPerson> = emptyList(),
    val sentDateMs: Long? = null,
    val folder: String = DEFAULT_FOLDER,
    val unread: Boolean = true,
    val starred: Boolean = false,
    val html: String,
    /**
     * 0-based index of the message inside the same pack this message replies to.
     * Used to link the message into a thread. `null` starts a new thread.
     */
    val inReplyToIndex: Int? = null,
) {
    companion object {
        const val DEFAULT_FOLDER = "Inbox"
    }
}

data class DemoEmailPack(
    val name: String,
    val senderName: String?,
    val senderEmail: String,
    val senderProfileImage: String?,
    val messages: List<DemoEmailMessage>,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put(VERSION_KEY, FORMAT_VERSION)
        put(SENDER_KEY, JSONObject().apply {
            put(NAME_KEY, senderName ?: senderEmail)
            put(EMAIL_KEY, senderEmail)
            senderProfileImage?.let { put(PROFILE_IMAGE_KEY, it) }
        })
        put(MESSAGES_KEY, JSONArray().apply {
            messages.forEach { message ->
                put(JSONObject().apply {
                    put(SUBJECT_KEY, message.subject)
                    put(FROM_KEY, JSONObject().apply {
                        put(EMAIL_KEY, message.from.email)
                        message.from.name?.let { put(NAME_KEY, it) }
                    })
                    put(TO_KEY, JSONArray().apply {
                        message.to.forEach { person ->
                            put(JSONObject().apply {
                                put(EMAIL_KEY, person.email)
                                person.name?.let { put(NAME_KEY, it) }
                            })
                        }
                    })
                    message.sentDateMs?.let { put(DATE_KEY, it) }
                    if (message.folder != DemoEmailMessage.DEFAULT_FOLDER) put(FOLDER_KEY, message.folder)
                    put(UNREAD_KEY, message.unread)
                    put(STARRED_KEY, message.starred)
                    put(HTML_KEY, message.html)
                    message.inReplyToIndex?.let { put(IN_REPLY_TO_KEY, it) }
                })
            }
        })
    }

    companion object {
        const val FORMAT_VERSION = 1

        const val VERSION_KEY = "version"
        const val SENDER_KEY = "sender"
        const val NAME_KEY = "name"
        const val EMAIL_KEY = "email"
        const val PROFILE_IMAGE_KEY = "profileImage"
        const val MESSAGES_KEY = "messages"
        const val SUBJECT_KEY = "subject"
        const val FROM_KEY = "from"
        const val TO_KEY = "to"
        const val CC_KEY = "cc"
        const val DATE_KEY = "sentDate"
        const val FOLDER_KEY = "folder"
        const val UNREAD_KEY = "unread"
        const val STARRED_KEY = "starred"
        const val HTML_KEY = "html"
        const val IN_REPLY_TO_KEY = "inReplyTo"

        fun fromJson(name: String, json: JSONObject): DemoEmailPack {
            val sender = json.optJSONObject(SENDER_KEY) ?: JSONObject()
            val senderEmail = sender.optString(EMAIL_KEY).ifBlank { "unknown@demo.invalid" }
            val messagesJson = json.optJSONArray(MESSAGES_KEY) ?: JSONArray()

            val messages = buildList {
                for (i in 0 until messagesJson.length()) {
                    val messageJson = messagesJson.optJSONObject(i) ?: continue
                    val fromJson = messageJson.optJSONObject(FROM_KEY)
                    val from = DemoPerson(
                        email = fromJson?.optString(EMAIL_KEY)?.ifBlank { senderEmail } ?: senderEmail,
                        name = fromJson?.optString(NAME_KEY)?.takeIf { it.isNotBlank() }
                            ?: sender.optString(NAME_KEY).takeIf { it.isNotBlank() },
                    )
                    val to = messageJson.optJSONArray(TO_KEY).toPersonList()
                        .ifEmpty { listOf(DemoPerson(email = DEFAULT_RECIPIENT)) }
                    add(
                        DemoEmailMessage(
                            subject = messageJson.optString(SUBJECT_KEY, "No subject"),
                            from = from,
                            to = to,
                            cc = messageJson.optJSONArray(CC_KEY).toPersonList(),
                            sentDateMs = parseDate(messageJson),
                            folder = messageJson.optString(FOLDER_KEY, DemoEmailMessage.DEFAULT_FOLDER)
                                .ifBlank { DemoEmailMessage.DEFAULT_FOLDER },
                            unread = messageJson.optBoolean(UNREAD_KEY, true),
                            starred = messageJson.optBoolean(STARRED_KEY, false),
                            html = messageJson.optString(HTML_KEY, ""),
                            inReplyToIndex = if (messageJson.has(IN_REPLY_TO_KEY)) {
                                messageJson.optInt(IN_REPLY_TO_KEY)
                            } else {
                                null
                            },
                        ),
                    )
                }
            }

            return DemoEmailPack(
                name = name,
                senderName = sender.optString(NAME_KEY).takeIf { it.isNotBlank() },
                senderEmail = senderEmail,
                senderProfileImage = sender.optString(PROFILE_IMAGE_KEY).takeIf { it.isNotBlank() },
                messages = messages,
            )
        }

        private fun JSONArray?.toPersonList(): List<DemoPerson> {
            if (this == null) return emptyList()
            return buildList {
                for (i in 0 until length()) {
                    val person = optJSONObject(i) ?: continue
                    val email = person.optString(EMAIL_KEY).ifBlank { continue }
                    add(DemoPerson(email = email, name = person.optString(NAME_KEY).takeIf { it.isNotBlank() }))
                }
            }
        }

        /**
         * Accepts the date as epoch milliseconds (number) or ISO-8601 string
         * (e.g. "2026-12-20T09:30:00Z" or "2026-12-20"). Returns null when absent
         * or unparseable so the message falls back to the current time.
         */
        private fun parseDate(messageJson: JSONObject): Long? {
            val value = messageJson.opt(DATE_KEY) ?: return null
            return when (value) {
                is Long -> value.takeIf { it > 0 }
                is Int -> value.toLong().takeIf { it > 0 }
                is String -> parseIsoDate(value) ?: value.toLongOrNull()?.takeIf { it > 0 }
                else -> null
            }
        }

        private fun parseIsoDate(value: String): Long? {
            val formats = listOf(
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd",
            )
            for (format in formats) {
                try {
                    val sdf = java.text.SimpleDateFormat(format, java.util.Locale.ROOT)
                    sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
                    return sdf.parse(value)?.time
                } catch (_: Exception) {
                    // Try the next format
                }
            }
            return null
        }

        private const val DEFAULT_RECIPIENT = "demo@demo.com"
    }
}

data class DemoAccountProfile(
    val accountId: String,
    val email: String,
    val name: String,
    val age: String,
    val birthday: String,
    val avatarPath: String?,
    val createdAtMs: Long,
)

data class DemoImportResult(
    val packCount: Int,
    val messageCount: Int,
)
