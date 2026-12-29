package net.thunderbird.feature.demo.domain

import com.fsck.k9.controller.MessagingController
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.settings.api.BackgroundAccountRemover

/**
 * Public facade of the demo feature: creates demo accounts, imports/exports the
 * demo email ZIP format, adds random demo emails and clears demo data.
 */
class DemoManager(
    private val accountCreator: DemoAccountCreator,
    private val accountManager: LegacyAccountManager,
    private val parser: DemoZipParser,
    private val inserter: DemoMessageInserter,
    private val generator: DemoEmailGenerator,
    private val store: DemoStore,
    private val backgroundAccountRemover: BackgroundAccountRemover,
    private val messagingController: MessagingController,
    private val logger: Logger,
) {

    suspend fun createDemoAccount(input: DemoAccountInput): Result<AccountId> {
        return runCatching { accountCreator.create(input) }
            .onFailure { logger.error(tag = TAG, throwable = it) { "Demo account creation failed" } }
    }

    fun findDemoAccount(): LegacyAccount? {
        return accountManager.findAll().firstOrNull { it.incomingServerSettings.type == DemoAccountCreator.DEMO_PROTOCOL }
    }

    /**
     * The account that receives demo emails: the demo account if one exists,
     * otherwise the first (real) account — so demo data can also be shown on a
     * real account (only stored locally; nothing is ever sent).
     */
    fun findTargetAccount(): LegacyAccount? {
        return findDemoAccount() ?: accountManager.findAll().firstOrNull()
    }

    fun getProfile(accountId: AccountId): DemoAccountProfile? = store.getProfile(accountId.toString())

    suspend fun importFromZip(stream: InputStream): Result<DemoImportResult> = runCatching {
        val targetAccount = findTargetAccount()
            ?: error("No account found. Add an account first.")

        val parsed = parser.parse(stream)
        var messageCount = 0
        var packCount = 0

        parsed.packs.forEach { pack ->
            if (pack.messages.isEmpty()) return@forEach
            packCount++

            // Store pack JSON + images so the pack can be exported again and re-imported.
            store.savePackJson(pack.name, pack.toJson().toString())
            parsed.images.forEach { (path, bytes) ->
                if (path.startsWith("image/")) {
                    store.saveImage(pack.name, path, bytes)
                }
            }

            // Save the sender's profile picture as a local avatar (shown in the message list).
            val profileImage = pack.senderProfileImage
            if (profileImage != null) {
                if (profileImage.startsWith("http")) {
                    store.setSenderAvatarPath(pack.senderEmail, profileImage)
                } else {
                    val normalized = DemoZipParser.normalize(profileImage)
                    parsed.images[normalized]?.let { bytes ->
                        store.saveSenderAvatar(pack.senderEmail, bytes)
                    }
                }
            }

            messageCount += inserter.insertPack(targetAccount.id, pack, parsed.images)
        }

        DemoImportResult(packCount = packCount, messageCount = messageCount)
    }

    fun exportToZip(outputStream: OutputStream): Result<Int> = runCatching {
        val packs = store.listPackJsons()
        val images = store.listImages()
        val avatarFiles = store.listPackJsons().keys.mapNotNull { packName ->
            null
        }

        var written = 0
        ZipOutputStream(outputStream.buffered()).use { zip ->
            packs.forEach { (name, json) ->
                zip.putNextEntry(ZipEntry("$ZIP_ROOT/Json/$name.json"))
                zip.write(json.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                written++
            }
            images.forEach { (relative, image) ->
                val (packName, bytes) = image
                val path = relative.removePrefix("$packName/")
                zip.putNextEntry(ZipEntry("$ZIP_ROOT/Image/$path"))
                zip.write(bytes)
                zip.closeEntry()
            }
            // Sender avatars live under Image/Profile
            val avatars = store.listSenderAvatars()
            avatars.forEach { (email, path) ->
                val file = java.io.File(path)
                if (file.exists()) {
                    zip.putNextEntry(ZipEntry("$ZIP_ROOT/Image/Profile/${file.name}"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        written
    }

    suspend fun addRandomEmails(count: Int): Result<Int> = runCatching {
        val targetAccount = findTargetAccount()
            ?: error("No account found. Add an account first.")
        val recipient = DemoPerson(email = targetAccount.email, name = targetAccount.name)
        val packs = generator.generate(count, recipient)
        var inserted = 0
        packs.forEach { pack ->
            store.savePackJson(pack.name, pack.toJson().toString())
            inserted += inserter.insertPack(targetAccount.id, pack, emptyMap())
        }
        inserted
    }

    fun clearAllDemoData(): Int {
        val demoAccounts = accountManager.findAll()
            .filter { it.incomingServerSettings.type == DemoAccountCreator.DEMO_PROTOCOL }
        demoAccounts.forEach { account ->
            store.removeProfile(account.id.toString())
            try {
                messagingController.deleteAccount(account.id)
            } catch (e: Exception) {
                logger.error(tag = TAG, throwable = e) { "deleteAccount notifications cleanup failed" }
            }
            backgroundAccountRemover.removeAccountAsync(account.id)
        }
        store.clearAll()
        return demoAccounts.size
    }

    companion object {
        private const val TAG = "DemoManager"

        private const val ZIP_ROOT = "Emails"
    }
}
