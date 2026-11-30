package com.bonepeople.android.starvault.module.record.name.edit

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bonepeople.android.base.util.FlowExtension.observeWithLifecycle
import com.bonepeople.android.starvault.global.base.VaultSessionFragment
import com.bonepeople.android.starvault.global.util.ClickExtension
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogFragment
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogHost
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogState

class RecordNameEditFragment : VaultSessionFragment(), VaultSaveDialogHost {
    private val viewModel: RecordNameEditPageModel by viewModels()
    override val saveDialogState get() = viewModel.saveDialogState

    override fun retrySave() {
        viewModel.dispatch(RecordNameEditUserAction.ClickRetry)
    }

    override fun exitAfterSaveFailure() {
        super.handleBackPress()
    }

    @Composable
    override fun Content() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle(viewLifecycleOwner.lifecycle)
        ComposeContent(uiState = uiState, action = viewModel::dispatch)
    }

    override fun initData(savedInstanceState: Bundle?) {
        viewModel.effect.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { effect ->
            when (effect) {
                is RecordNameEditEffect.FinishSaved -> finishSaved(effect.title)
            }
        }
        val recordId = requireArguments().getString(ARG_RECORD_ID).orEmpty()
        val title = requireArguments().getString(ARG_TITLE).orEmpty()
        viewModel.init(recordId, title)
        saveDialogState.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { state ->
            if (state !is VaultSaveDialogState.Hidden) VaultSaveDialogFragment.show(childFragmentManager)
        }
    }

    private fun finishSaved(title: String) {
        VaultSaveDialogFragment.dismiss(childFragmentManager)
        requireActivity().setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_TITLE, title))
        requireActivity().finishAfterTransition()
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(uiState: RecordNameEditState = RecordNameEditState.Preview.Normal, action: (RecordNameEditUserAction) -> Unit = {}) {
        val focusRequester = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val isPreview = LocalInspectionMode.current
        var titleFieldValue by remember { mutableStateOf(TextFieldValue(text = uiState.title, selection = TextRange(uiState.title.length))) }
        val submit = ClickExtension.rememberSingleClick {
            keyboardController?.hide()
            focusManager.clearFocus()
            action(RecordNameEditUserAction.ClickConfirm)
        }
        LaunchedEffect(uiState.title) {
            if (titleFieldValue.text != uiState.title) titleFieldValue = TextFieldValue(text = uiState.title, selection = TextRange(uiState.title.length))
        }
        if (!isPreview) {
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Text(
                text = "编辑记录名称",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = titleFieldValue,
                onValueChange = {
                    titleFieldValue = it
                    action(RecordNameEditUserAction.UpdateTitle(it.text))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                label = { Text(text = "名称") },
                isError = uiState.titleError.isNotEmpty(),
                supportingText = if (uiState.titleError.isNotEmpty()) {
                    { Text(text = uiState.titleError) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = submit,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "确认")
            }
        }
    }

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val ARG_RECORD_ID = "record_id"
        private const val ARG_TITLE = "title"

        fun parseResult(intent: Intent?): String? {
            return intent?.getStringExtra(EXTRA_TITLE)
        }

        fun newInstance(recordId: String, title: String): RecordNameEditFragment {
            return RecordNameEditFragment().apply {
                arguments = bundleOf(
                    ARG_RECORD_ID to recordId,
                    ARG_TITLE to title,
                )
            }
        }
    }
}