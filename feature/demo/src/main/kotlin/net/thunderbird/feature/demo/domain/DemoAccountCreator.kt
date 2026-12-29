package net.thunderbird.feature.demo.domain

import android.content.Context
import com.fsck.k9.Core
import com.fsck.k9.backend.BackendManager
import com.fsck.k9.mail.AuthType
import com.fsck.k9.mail.ConnectionSecurity
import com.fsck.k9.mail.ServerSettings
import com.fsck.k9.mailstore.SpecialLocalFoldersCreator
import com.fsck.k9.preferences.UnifiedInboxConfigurator
import java.io.InputStream
import net.thunderbird.components.core.logging.Logger
import net.thunderbird.core.android.account.AccountDefaultsProvider
import net.thunderbird.core.android.account.DeletePolicy
import net.thunderbird.core.android.account.Identity
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.account.avatar.AvatarMonogramCreator
import net.thunderbird.feature.account.storage.profile.AvatarDto
import net.thunderbird.feature.account.storage.profile.AvatarTypeDto
import net.thunderbird.feature.account.storage.profile.ProfileDto

data class DemoAccountInput(
    val email: String,
    val name: String,
    val age: String,
    val birthday: String,
    val avatarStream: InputStream?,
    val avatarExtension: String,
)

/**
 * Creates a fully local "demo account" without any sign-up or network access.
 * The account uses the built-in demo backend so folders, sync and even "sending"
 * all work locally - no real email can ever leave the device.
 */
class DemoAccountCreator(
    private val accountManager: LegacyAccountManager,
    private val accountDefaultsProvider: AccountDefaultsProvider,
    private val localFoldersCreator: SpecialLocalFoldersCreator,
    private val backendManager: BackendManager,
    private val unifiedInboxConfigurator: UnifiedInboxConfigurator,
    private val avatarMonogramCreator: AvatarMonogramCreator,
    private val demoStore: DemoStore,
    private val context: Context,
    private val logger: Logger,
) {

    suspend fun create(input: DemoAccountInput): AccountId {
        val accountId = AccountIdFactory.create()
        val avatarPath = input.avatarStream?.use { stream ->
            demoStore.copyAccountAvatar(accountId.toString(), stream, input.avatarExtension)
        }

        val serverSettings = ServerSettings(
            type = DEMO_PROTOCOL,
            host = DEMO_HOST,
            port = DEMO_PORT,
            connectionSecurity = ConnectionSecurity.SSL_TLS_REQUIRED,
            authenticationType = AuthType.PLAIN,
            username = input.email,
            password = DEMO_PASSWORD,
            clientCertificateAlias = null,
        )

        val profile = ProfileDto(
            id = accountId,
            name = input.email,
            color = DEFAULT_COLOR,
            avatar = AvatarDto(
                accountId = accountId,
                avatarType = if (avatarPath != null) AvatarTypeDto.IMAGE else AvatarTypeDto.MONOGRAM,
                avatarMonogram = avatarMonogramCreator.create(name = input.name, email = input.email),
                avatarImageUri = avatarPath?.let { "file://$it" },
                avatarIconName = null,
            ),
        )

        var account = accountDefaultsProvider.applyDefaults(
            LegacyAccount(
                id = accountId,
                name = input.email,
                email = input.email,
                profile = profile,
                incomingServerSettings = serverSettings,
                outgoingServerSettings = serverSettings.copy(port = DEMO_SMTP_PORT),
                identities = emptyList(),
            ),
        )

        account = account.copy(
            identities = listOf(
                (account.identities.firstOrNull() ?: Identity()).copy(
                    name = input.name,
                    email = input.email,
                ),
            ),
            senderName = input.name,
            deletePolicy = DeletePolicy.ON_DELETE,
            isNotifyNewMail = false,
            automaticCheckIntervalMinutes = -1,
        ).setIncomingServerSettings(serverSettings)

        accountManager.createSync(account)
        localFoldersCreator.createSpecialLocalFolders(accountId)

        accountManager.updateSync(accountId) { createdAccount ->
            createdAccount.copy(isFinishedSetup = true, automaticCheckIntervalMinutes = -1)
        } ?: error("Demo account not found after creation")

        unifiedInboxConfigurator.configureUnifiedInbox()
        Core.setServicesEnabled(context)

        // The demo backend works locally: this creates the (empty) demo folder
        // structure — Inbox, Drafts, Sent, Spam, Trash, Archive — without any
        // network access and without seeding any messages.
        try {
            backendManager.getBackend(accountId).refreshFolderList()
        } catch (e: Exception) {
            logger.error(tag = TAG, throwable = e) { "Demo folder refresh failed" }
        }

        demoStore.saveProfile(
            DemoAccountProfile(
                accountId = accountId.toString(),
                email = input.email,
                name = input.name,
                age = input.age,
                birthday = input.birthday,
                avatarPath = avatarPath,
                createdAtMs = System.currentTimeMillis(),
            ),
        )

        return accountId
    }

    private fun LegacyAccount.setIncomingServerSettings(serverSettings: ServerSettings): LegacyAccount {
        return copy(incomingServerSettings = serverSettings)
    }

    companion object {
        private const val TAG = "DemoAccountCreator"

        const val DEMO_PROTOCOL = "demo"
        const val DEMO_HOST = "demo.invalid"
        const val DEMO_PORT = 993
        const val DEMO_SMTP_PORT = 465
        const val DEMO_PASSWORD = "demo"

        private const val SEEDED_EMAIL_COUNT = 5
        private const val DEFAULT_COLOR = 0xFF0A84FF.toInt()
    }
}
