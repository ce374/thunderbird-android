package net.thunderbird.feature.demo.ui.display

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.thunderbird.components.ui.bolt.atom.button.ButtonFilled
import net.thunderbird.components.ui.bolt.atom.button.ButtonOutlined
import net.thunderbird.components.ui.bolt.atom.icon.Icons
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextBodySmall
import net.thunderbird.components.ui.bolt.atom.text.TextTitleLarge
import net.thunderbird.components.ui.bolt.organism.AlertDialog
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.demo.R
import net.thunderbird.feature.demo.domain.DemoManager
import org.koin.compose.viewmodel.koinViewModel

private enum class PendingAction {
    IMPORT, EXPORT, CLEAR, RANDOM,
}

@Composable
fun DisplayScreen(
    onBack: () -> Unit,
    viewModel: DisplayViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    var pendingAction by remember { mutableStateOf<PendingAction?>(null) }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.import(uri, context.contentResolver)
        }
    }

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            viewModel.export(uri, context.contentResolver)
        }
    }

    pendingAction?.let { action ->
        AlertDialog(
            title = stringResource(
                when (action) {
                    PendingAction.IMPORT -> R.string.feature_demo_display_import_confirm_title
                    PendingAction.EXPORT -> R.string.feature_demo_display_export_confirm_title
                    PendingAction.CLEAR -> R.string.feature_demo_display_clear_confirm_title
                    PendingAction.RANDOM -> R.string.feature_demo_display_random_confirm_title
                },
            ),
            text = stringResource(
                when (action) {
                    PendingAction.IMPORT -> R.string.feature_demo_display_import_confirm_text
                    PendingAction.EXPORT -> R.string.feature_demo_display_export_confirm_text
                    PendingAction.CLEAR -> R.string.feature_demo_display_clear_confirm_text
                    PendingAction.RANDOM -> R.string.feature_demo_display_random_confirm_text
                },
            ),
            confirmText = stringResource(
                when (action) {
                    PendingAction.IMPORT -> R.string.feature_demo_display_import
                    PendingAction.EXPORT -> R.string.feature_demo_display_export
                    PendingAction.CLEAR -> R.string.feature_demo_display_clear
                    PendingAction.RANDOM -> R.string.feature_demo_display_add_random
                },
            ),
            onConfirmClick = {
                when (action) {
                    PendingAction.IMPORT -> importPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    PendingAction.EXPORT -> exportPicker.launch("Emails.zip")
                    PendingAction.CLEAR -> viewModel.clear()
                    PendingAction.RANDOM -> viewModel.addRandom()
                }
                pendingAction = null
            },
            onDismissClick = { pendingAction = null },
            onDismissRequest = { pendingAction = null },
        )
    }

    Scaffold { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.double),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = BoltTheme.spacings.quadruple)
                .padding(top = BoltTheme.spacings.double),
        ) {
            TextTitleLarge(
                text = stringResource(R.string.feature_demo_display_title),
                color = BoltTheme.colors.primary,
            )
            TextBodySmall(text = stringResource(R.string.feature_demo_display_subtitle))

            state.demoAccountEmail?.let { demoAccountEmail ->
                TextBodyMedium(
                    text = stringResource(R.string.feature_demo_display_account_info, demoAccountEmail),
                )
            } ?: run {
                TextBodyMedium(
                    text = stringResource(R.string.feature_demo_display_no_account),
                    color = BoltTheme.colors.error,
                )
            }

            ButtonFilled(
                text = stringResource(R.string.feature_demo_display_import),
                onClick = { pendingAction = PendingAction.IMPORT },
                icon = Icons.Outlined.Download,
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth(),
            )
            ButtonFilled(
                text = stringResource(R.string.feature_demo_display_export),
                onClick = { pendingAction = PendingAction.EXPORT },
                icon = Icons.Outlined.Upload,
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth(),
            )
            ButtonOutlined(
                text = stringResource(R.string.feature_demo_display_add_random),
                onClick = { pendingAction = PendingAction.RANDOM },
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth(),
            )
            ButtonOutlined(
                text = stringResource(R.string.feature_demo_display_clear),
                onClick = { pendingAction = PendingAction.CLEAR },
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.working) {
                TextBodyMedium(text = stringResource(R.string.feature_demo_display_working))
            }
            state.message?.let { message ->
                TextBodyMedium(text = message)
            }
            state.error?.let { error ->
                TextBodySmall(
                    text = stringResource(R.string.feature_demo_display_error, error),
                    color = BoltTheme.colors.error,
                )
            }
        }
    }
}

class DisplayViewModel(
    private val demoManager: DemoManager,
) : ViewModel() {

    data class UiState(
        val working: Boolean = false,
        val demoAccountEmail: String? = null,
        val message: String? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState(demoAccountEmail = demoManager.findTargetAccount()?.email))
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun import(uri: Uri, contentResolver: android.content.ContentResolver) {
        run {
            contentResolver.openInputStream(uri)?.let { stream ->
                viewModelScope.launch {
                    _state.update { it.copy(working = true, error = null, message = null) }
                    val result = withContext(Dispatchers.IO) {
                        demoManager.importFromZip(stream)
                    }
                    result.fold(
                        onSuccess = { importResult ->
                            _state.update {
                                it.copy(
                                    working = false,
                                    message = "Imported ${importResult.messageCount} emails " +
                                        "from ${importResult.packCount} packs.",
                                    demoAccountEmail = demoManager.findTargetAccount()?.email,
                                )
                            }
                        },
                        onFailure = { throwable ->
                            _state.update { it.copy(working = false, error = throwable.message ?: "unknown") }
                        },
                    )
                }
            }
        }
    }

    fun export(uri: Uri, contentResolver: android.content.ContentResolver) {
        contentResolver.openOutputStream(uri)?.let { stream ->
            viewModelScope.launch {
                _state.update { it.copy(working = true, error = null, message = null) }
                val result = withContext(Dispatchers.IO) {
                    demoManager.exportToZip(stream)
                }
                result.fold(
                    onSuccess = { packs ->
                        _state.update { it.copy(working = false, message = "Exported $packs packs.") }
                    },
                    onFailure = { throwable ->
                        _state.update { it.copy(working = false, error = throwable.message ?: "unknown") }
                    },
                )
            }
        }
    }

    fun addRandom() {
        viewModelScope.launch {
            _state.update { it.copy(working = true, error = null, message = null) }
            val result = withContext(Dispatchers.IO) {
                demoManager.addRandomEmails(RANDOM_COUNT)
            }
            result.fold(
                onSuccess = { count ->
                    _state.update { it.copy(working = false, message = "Added $count random demo emails.") }
                },
                onFailure = { throwable ->
                    _state.update { it.copy(working = false, error = throwable.message ?: "unknown") }
                },
            )
        }
    }

    fun clear() {
        viewModelScope.launch {
            _state.update { it.copy(working = true, error = null, message = null) }
            val removed = withContext(Dispatchers.IO) {
                demoManager.clearAllDemoData()
            }
            _state.update {
                it.copy(
                    working = false,
                    demoAccountEmail = null,
                    message = "Cleared $removed demo account(s).",
                )
            }
        }
    }

    private companion object {
        const val RANDOM_COUNT = 5
    }
}
