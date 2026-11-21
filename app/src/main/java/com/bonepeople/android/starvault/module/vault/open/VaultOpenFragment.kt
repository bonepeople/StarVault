package com.bonepeople.android.starvault.module.vault.open

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bonepeople.android.base.util.FlowExtension.observeWithLifecycle
import com.bonepeople.android.starvault.global.base.BaseFragment
import com.bonepeople.android.starvault.global.util.ClickExtension

class VaultOpenFragment : BaseFragment() {
    private val viewModel: VaultOpenPageModel by viewModels()

    @Composable
    override fun Content() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle(viewLifecycleOwner.lifecycle)
        ComposeContent(uiState = uiState, action = viewModel::dispatch)
    }

    override fun initData(savedInstanceState: Bundle?) {
        val uri = arguments?.getString(ARG_URI)?.takeIf(String::isNotEmpty)?.let(Uri::parse)
        if (uri == null) {
            requireActivity().finishAfterTransition()
            return
        }
        viewModel.init(uri, arguments?.getString(ARG_DISPLAY_NAME).orEmpty())
        viewModel.effect.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { effect ->
            when (effect) {
                VaultOpenEffect.CompleteSuccessfully -> {
                    requireActivity().setResult(Activity.RESULT_OK)
                    requireActivity().finishAfterTransition()
                }
            }
        }
    }

    override fun handleBackPress() {
        if (!viewModel.uiState.value.busy) super.handleBackPress()
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(
        uiState: VaultOpenState = VaultOpenState.Preview.Normal,
        action: (VaultOpenUserAction) -> Unit = {},
    ) {
        val passwordFocusRequester = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val isPreview = LocalInspectionMode.current
        val submitOpen = ClickExtension.rememberSingleClick {
            focusManager.clearFocus()
            action(VaultOpenUserAction.ClickOpen)
        }
        if (!isPreview) {
            LaunchedEffect(Unit) {
                passwordFocusRequester.requestFocus()
                keyboardController?.show()
            }
            LaunchedEffect(uiState.passwordError, uiState.openError) {
                if (uiState.passwordError.isNotEmpty() || uiState.openError.isNotEmpty()) {
                    passwordFocusRequester.requestFocus()
                    keyboardController?.show()
                }
            }
        }

        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "打开密码库",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "已选择密码库文件",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = uiState.selectedFileName.ifEmpty { "文件名不可用" },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (uiState.openError.isNotEmpty()) {
                    Text(
                        text = uiState.openError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = uiState.password,
                    onValueChange = { action(VaultOpenUserAction.UpdatePassword(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(passwordFocusRequester),
                    enabled = !uiState.busy,
                    label = { Text(text = "主密码") },
                    isError = uiState.passwordError.isNotEmpty(),
                    supportingText = errorSupportingText(uiState.passwordError),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitOpen() }),
                )
                Button(
                    onClick = submitOpen,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !uiState.busy,
                ) {
                    Text(text = "打开密码库")
                }
            }
            if (uiState.busy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.48f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "正在验证并打开密码库",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun errorSupportingText(error: String): (@Composable () -> Unit)? {
        return if (error.isNotEmpty()) {
            { Text(text = error) }
        } else {
            null
        }
    }

    companion object {
        private const val ARG_URI = "ARG_URI"
        private const val ARG_DISPLAY_NAME = "ARG_DISPLAY_NAME"

        fun newInstance(uri: Uri, displayName: String): VaultOpenFragment {
            return VaultOpenFragment().apply {
                arguments = bundleOf(
                    ARG_URI to uri.toString(),
                    ARG_DISPLAY_NAME to displayName,
                )
            }
        }
    }
}