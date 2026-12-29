package net.thunderbird.feature.demo.domain

import app.k9mail.legacy.mailstore.CreateFolderInfo
import app.k9mail.legacy.mailstore.FolderSettings
import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.FolderType
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.MessageDownloadState
import com.fsck.k9.mail.BoundaryGenerator
import com.fsck.k9.mail.internet.AddressHeaderBuilder
import com.fsck.k9.mail.internet.MimeBodyPart
import com.fsck.k9.mail.internet.MimeMessage
import com.fsck.k9.mail.internet.MimeMessageHelper
import com.fsck.k9.mail.internet.MimeMultipart
import com.fsck.k9.mail.internet.TextBody
import java.util.Date
import java.util.Locale
import java.util.UUID
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.common.exception.MessagingException
import net.thunderbird.core.common.mail.Flag
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * Inserts [DemoEmailPack] messages into an account's local message store.
 * No network is involved; messages are stored fully ([MessageDownloadState.FULL]) so the
 * message view renders them without a download button. Threading is achieved by setting
 * `In-Reply-To`/`References` headers, mirroring how a real mailbox threads replies.
 */
class DemoMessageInserter(
    private val messageStoreManager: MessageStoreManager,
    private val saveMessageDataCreator: com.fsck.k9.mailstore.SaveMessageDataCreator,
    private val logger: Logger,
) {

    fun insertPack(accountId: AccountId, pack: DemoEmailPack, images: Map<String, ByteArray>): Int {
        val messageStore = messageStoreManager.getMessageStore(accountId)

        val folderIds = mutableMapOf<String, FolderId>()
        val messageIds = HashMap<Int, String>()
        val references = HashMap<Int, String>()
        var inserted = 0

        pack.messages.forEachIndexed { index, demoMessage ->
            try {
                val folderName = demoMessage.folder
                val folderId = folderIds.getOrPut(folderName) {
                    getOrCreateFolder(messageStore, folderName)
                }

                val messageWithImages = demoMessage.copy(
                    html = inlineImages(demoMessage.html, images),
                )
                val mimeMessage = buildMessage(messageWithImages, parentIndex = demoMessage.inReplyToIndex,
                    messageIds = messageIds, references = references, index = index)

                val saveMessageData = saveMessageDataCreator.createSaveMessageData(
                    mimeMessage,
                    MessageDownloadState.FULL,
                )
                messageStore.saveLocalMessage(folderId, saveMessageData)
                messageIds[index] = mimeMessage.messageId ?: "<unknown@demo.invalid>"
                inserted++
            } catch (e: Exception) {
                logger.error(tag = TAG, throwable = e) {
                    "Failed to insert demo message '${demoMessage.subject}'"
                }
            }
        }

        return inserted
    }

    private fun getOrCreateFolder(messageStore: app.k9mail.legacy.mailstore.MessageStore, name: String): FolderId {
        val existingFolders = messageStore.getFolders(excludeLocalOnly = false) { folder ->
            folder.id to folder.name
        }
        val match = existingFolders.firstOrNull { (_, folderName) ->
            folderName.equals(name, ignoreCase = true)
        }
        if (match != null) return match.first

        val created = messageStore.createFolders(
            listOf(
                CreateFolderInfo(
                    serverId = DEMO_FOLDER_PREFIX + name,
                    name = name,
                    type = FolderType.REGULAR,
                    settings = FolderSettings(
                        visibleLimit = 25,
                        isVisible = true,
                        isSyncEnabled = false,
                        isNotificationsEnabled = false,
                        isPushEnabled = false,
                        inTopGroup = true,
                    ),
                ),
            ),
        )
        return created.first()
    }

    @Throws(MessagingException::class)
    private fun buildMessage(
        demoMessage: DemoEmailMessage,
        parentIndex: Int?,
        messageIds: MutableMap<Int, String>,
        references: MutableMap<Int, String>,
        index: Int,
    ): Message {
        val message = MimeMessage.create()

        message.setFrom(Address(demoMessage.from.email, demoMessage.from.name))
        if (demoMessage.to.isNotEmpty()) {
            message.setHeader("To", AddressHeaderBuilder.createHeaderValue(demoMessage.to.toAddressArray()))
        }
        if (demoMessage.cc.isNotEmpty()) {
            message.setHeader("CC", AddressHeaderBuilder.createHeaderValue(demoMessage.cc.toAddressArray()))
        }
        message.setSubject(demoMessage.subject)
        val sentDateMs = demoMessage.sentDateMs?.takeIf { it > 0 } ?: System.currentTimeMillis()
        message.setSentDate(Date(sentDateMs), false)

        val messageId = "<demo-${UUID.randomUUID()}@demo.invalid>"
        message.setMessageId(messageId)

        parentIndex?.let { parent ->
            val parentMessageId = messageIds[parent]
            if (parentMessageId != null) {
                message.setInReplyTo(parentMessageId)
                val referenceChain = buildString {
                    references[parent]?.let { append(it).append(' ') }
                    append(parentMessageId)
                }
                message.setReferences(referenceChain)
                references[index] = referenceChain
            }
        }

        val multipart = MimeMultipart(
            "alternative",
            BoundaryGenerator.getInstance().generateBoundary(),
        )
        multipart.addBodyPart(MimeBodyPart.create(TextBody(demoMessage.html.toPlainText()), "text/plain; charset=utf-8"))
        multipart.addBodyPart(MimeBodyPart.create(TextBody(demoMessage.html), "text/html; charset=utf-8"))
        MimeMessageHelper.setBody(message, multipart)

        message.setFlag(Flag.SEEN, !demoMessage.unread)
        message.setFlag(Flag.FLAGGED, demoMessage.starred)

        return message
    }

    private fun List<DemoPerson>.toAddressArray(): Array<Address> = map { Address(it.email, it.name) }.toTypedArray()

    companion object {
        private const val TAG = "DemoMessageInserter"

        private const val DEMO_FOLDER_PREFIX = "demo-folder-"

        private val HTML_TAG = Regex("<[^>]+>")
        private val HTML_ENTITY = Regex("&[a-zA-Z#0-9]+;")
        private val SRC_ATTRIBUTE = Regex("""src\s*=\s*(["'])([^"']+)\1""")

        /**
         * Replaces local image references in the HTML with base64 data URIs so the
         * message view renders fully offline. Complete https:// URLs (CDN) are left
         * untouched; the user can load them with the "show images" button.
         */
        fun inlineImages(html: String, images: Map<String, ByteArray>): String {
            if (images.isEmpty()) return html
            return SRC_ATTRIBUTE.replace(html) { match ->
                val quote = match.groupValues[1]
                val reference = match.groupValues[2]
                val resolved = resolveImageReference(reference, images) ?: return@replace match.value
                "src=$quote$resolved$quote"
            }
        }

        private fun resolveImageReference(reference: String, images: Map<String, ByteArray>): String? {
            if (reference.startsWith("http://", ignoreCase = true) ||
                reference.startsWith("https://", ignoreCase = true) ||
                reference.startsWith("data:", ignoreCase = true) ||
                reference.startsWith("cid:", ignoreCase = true)
            ) {
                return null
            }

            val normalized = DemoZipParser.normalize(reference)
            images[normalized]?.let { return DemoZipParser.dataUri(it, normalized) }

            val fileName = normalized.substringAfterLast('/')
            val candidatePaths = listOf(
                "image/images/$fileName",
                "image/profile/$fileName",
            )
            for (path in candidatePaths) {
                images[path]?.let { return DemoZipParser.dataUri(it, path) }
            }

            images.entries.firstOrNull { it.key.endsWith("/$fileName", ignoreCase = true) }?.let {
                return DemoZipParser.dataUri(it.value, it.key)
            }

            return null
        }

        fun String.toPlainText(): String {
            return this
                .replace(HTML_TAG, " ")
                .replace(HTML_ENTITY, " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(MAX_PLAIN_TEXT_LENGTH)
        }

        private const val MAX_PLAIN_TEXT_LENGTH = 5_000
    }
}
