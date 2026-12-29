package net.thunderbird.feature.demo.ui.account

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextBodySmall
import net.thunderbird.components.ui.bolt.atom.text.TextTitleLarge
import net.thunderbird.components.ui.bolt.atom.textfield.TextFieldOutlined
import net.thunderbird.components.ui.bolt.template.Scaffold
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.feature.demo.R
import net.thunderbird.feature.demo.domain.DemoAccountInput
import net.thunderbird.feature.demo.domain.DemoManager
import net.thunderbird.feature.demo.navigation.DemoRoute
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DemoAccountScreen(
    onFinish: (DemoRoute) -> Unit,
    onBack: () -> Unit,
    viewModel: DemoAccountViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()

    var email by rememberSaveable { mutableStateOf("demo@demo.com") }
    var name by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableStateOf("") }
    var birthday by rememberSaveable { mutableStateOf("") }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }

    val picturePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> avatarUri = uri }

    LaunchedEffect(state.createdAccountId) {
        state.createdAccountId?.let { accountId ->
            onFinish(DemoRoute.Account(accountId))
        }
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
                .padding(top = BoltTheme.spacings.double, bottom = BoltTheme.spacings.quadruple),
        ) {
            TextTitleLarge(
                text = stringResource(R.string.feature_demo_account_title),
                color = BoltTheme.colors.primary,
            )
            TextBodySmall(text = stringResource(R.string.feature_demo_account_subtitle))

            if (avatarUri != null) {
                AvatarPreview(uri = avatarUri, contentResolver = context.contentResolver)
            }
            ButtonOutlined(
                text = stringResource(R.string.feature_demo_account_pick_picture),
                onClick = {
                    picturePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )

            TextFieldOutlined(
                value = email,
                onValueChange = { email = it },
                label = stringResource(R.string.feature_demo_account_email_label),
                isRequired = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextFieldOutlined(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.feature_demo_account_name_label),
                isRequired = true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextFieldOutlined(
                value = age,
                onValueChange = { age = it },
                label = stringResource(R.string.feature_demo_account_age_label),
                modifier = Modifier.fillMaxWidth(),
            )
            TextFieldOutlined(
                value = birthday,
                onValueChange = { birthday = it },
                label = stringResource(R.string.feature_demo_account_birthday_label),
                modifier = Modifier.fillMaxWidth(),
            )

            TextBodySmall(text = stringResource(R.string.feature_demo_account_hint))

            if (state.working) {
                TextBodyMedium(text = stringResource(R.string.feature_demo_account_creating))
            }
            state.error?.let { error ->
                TextBodySmall(
                    text = stringResource(R.string.feature_demo_account_error, error),
                    color = BoltTheme.colors.error,
                )
            }

            ButtonFilled(
                text = stringResource(R.string.feature_demo_account_create_button),
                onClick = {
                    viewModel.create(
                        email = email,
                        name = name,
                        age = age,
                        birthday = birthday,
                        avatarUri = avatarUri,
                        contentResolver = context.contentResolver,
                    )
                },
                enabled = !state.working && email.isNotBlank() && name.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(BoltTheme.spacings.double))
        }
    }
}

@Composable
private fun AvatarPreview(uri: Uri?, contentResolver: android.content.ContentResolver) {
    if (uri == null) return
    val bitmap = remember(uri) {
        runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    } ?: return
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .height(96.dp)
            .clip(CircleShape),
    )
}

class DemoAccountViewModel(
    private val demoManager: DemoManager,
) : ViewModel() {

    data class UiState(
        val working: Boolean = false,
        val error: String? = null,
        val createdAccountId: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun create(
        email: String,
        name: String,
        age: String,
        birthday: String,
        avatarUri: Uri?,
        contentResolver: android.content.ContentResolver,
    ) {
        if (_state.value.working || _state.value.createdAccountId != null) return
        _state.update { it.copy(working = true, error = null) }

        viewModelScope.launch {
            val avatarStream = avatarUri?.let { uri ->
                runCatching { contentResolver.openInputStream(uri) }.getOrNull()
            }
            val extension = avatarUri?.let { uri ->
                contentResolver.getType(uri)?.substringAfter('/', "png") ?: "png"
            } ?: "png"

            val result = withContext(Dispatchers.IO) {
                demoManager.createDemoAccount(
                    DemoAccountInput(
                        email = email.trim(),
                        name = name.trim(),
                        age = age.trim(),
                        birthday = birthday.trim(),
                        avatarStream = avatarStream,
                        avatarExtension = extension,
                    ),
                )
            }

            _state.update { current ->
                result.fold(
                    onSuccess = { accountId ->
                        current.copy(working = false, createdAccountId = accountId.toString())
                    },
                    onFailure = { throwable ->
                        current.copy(working = false, error = throwable.message ?: "unknown error")
                    },
                )
            }
        }
    }
}
