package com.bonepeople.android.starvault.module.record.fields.edit

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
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
import com.bonepeople.android.starvault.global.data.VaultFieldInfo
import com.bonepeople.android.starvault.global.util.ClickExtension
import com.bonepeople.android.starvault.global.util.SensitiveClipboard
import com.bonepeople.android.starvault.ui.component.HoldToDeleteButton
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogFragment
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogHost
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogState
import com.bonepeople.android.widget.util.AppGson
import com.bonepeople.android.widget.util.AppToast
import com.bonepeople.android.widget.util.AppTime

class FieldsEditFragment : VaultSessionFragment(), VaultSaveDialogHost {
    private val viewModel: FieldsEditPageModel by viewModels()
    private var focusTarget: FieldsEditEffect.FocusTarget? by mutableStateOf(null)
    override val saveDialogState get() = viewModel.saveDialogState

    override fun retrySave() {
        viewModel.dispatch(FieldsEditUserAction.ClickRetry)
    }

    override fun exitAfterSaveFailure() {
        super.handleBackPress()
    }

    @Composable
    override fun Content() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle(viewLifecycleOwner.lifecycle)
        ComposeContent(uiState = uiState, focusTarget = focusTarget, action = viewModel::dispatch)
    }

    override fun initData(savedInstanceState: Bundle?) {
        viewModel.effect.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { effect ->
            when (effect) {
                is FieldsEditEffect.RequestFocus -> focusTarget = effect.target
                is FieldsEditEffect.CopyValue -> copyValue(effect.value)
                is FieldsEditEffect.FinishSaved -> finishSaved(effect.field)
                is FieldsEditEffect.FinishDeleted -> finishDeleted(effect.fieldId)
            }
        }

        val field = runCatching {
            val fieldJson = requireArguments().getString(ARG_FIELD_JSON)
            AppGson.toObject<VaultFieldInfo>(fieldJson)
        }.getOrDefault(VaultFieldInfo())
        val recordId = requireArguments().getString(ARG_RECORD_ID).orEmpty()
        viewModel.init(recordId, field)
        saveDialogState.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { state ->
            if (state !is VaultSaveDialogState.Hidden) VaultSaveDialogFragment.show(childFragmentManager)
        }
    }

    private fun finishSaved(field: VaultFieldInfo) {
        finishWithResult(FieldsEditResult(type = FieldsEditResult.TYPE_SAVED, savedField = field))
    }

    private fun copyValue(value: String) {
        SensitiveClipboard.copy(value)
        AppToast.show("已复制")
    }

    private fun finishDeleted(fieldId: String) {
        finishWithResult(FieldsEditResult(type = FieldsEditResult.TYPE_DELETED, deletedFieldId = fieldId))
    }

    private fun finishWithResult(result: FieldsEditResult) {
        VaultSaveDialogFragment.dismiss(childFragmentManager)
        val intent = Intent().putExtra(EXTRA_RESULT_JSON, AppGson.toJson(result))
        requireActivity().setResult(Activity.RESULT_OK, intent)
        requireActivity().finishAfterTransition()
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(
        uiState: FieldsEditState = FieldsEditState.Preview.Normal,
        focusTarget: FieldsEditEffect.FocusTarget? = null,
        action: (FieldsEditUserAction) -> Unit = {},
    ) {
        val valueFocusRequester = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        var valueFieldValue by remember {
            mutableStateOf(
                TextFieldValue(
                    text = uiState.value,
                    selection = TextRange(uiState.value.length),
                ),
            )
        }
        LaunchedEffect(uiState.value) {
            if (valueFieldValue.text != uiState.value) {
                valueFieldValue = TextFieldValue(
                    text = uiState.value,
                    selection = TextRange(uiState.value.length),
                )
            }
        }
        LaunchedEffect(focusTarget) {
            when (focusTarget) {
                FieldsEditEffect.FocusTarget.Value -> valueFocusRequester.requestFocus()
                null -> return@LaunchedEffect
            }
            keyboardController?.show()
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Text(
                text = if (uiState.id.isEmpty()) "添加信息项" else "编辑信息项",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = uiState.name,
                onValueChange = {},
                modifier = Modifier.fillMaxWidth(),
                label = { Text(text = "信息类型") },
                readOnly = true,
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = valueFieldValue,
                onValueChange = {
                    valueFieldValue = it
                    action(FieldsEditUserAction.UpdateValue(it.text))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(valueFocusRequester),
                label = { Text(text = "内容") },
                isError = uiState.valueError.isNotEmpty(),
                supportingText = when {
                    uiState.valueError.isNotEmpty() -> {
                        { Text(text = uiState.valueError) }
                    }

                    uiState.description.isNotEmpty() -> {
                        { Text(text = uiState.description) }
                    }

                    else -> null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                ),
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = ClickExtension.rememberSingleClick {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    action(FieldsEditUserAction.ClickConfirm)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "确认")
            }
            if (uiState.id.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                HoldToDeleteButton.Content(
                    text = "删除信息项",
                    onHoldComplete = { action(FieldsEditUserAction.ClickDelete) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (uiState.history.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = "历史记录",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    uiState.history.forEachIndexed { index, item ->
                        HistoryItem(
                            item = item,
                            onCopy = { action(FieldsEditUserAction.ClickCopyHistoryValue(index)) },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun HistoryItem(
        item: FieldsEditState.HistoryItem,
        onCopy: () -> Unit,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.value.ifEmpty { "—" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = AppTime.formatTime(item.createTimestamp, "yyyy-MM-dd HH:mm"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
            IconButton(
                onClick = ClickExtension.rememberSingleClick(onClick = onCopy),
                enabled = item.value.isNotEmpty(),
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "复制历史值",
                )
            }
        }
    }

    companion object {
        private const val EXTRA_RESULT_JSON = "result_json"
        private const val ARG_FIELD_JSON = "field_json"
        private const val ARG_RECORD_ID = "record_id"

        fun parseResult(
            intent: Intent?,
            onSaved: (VaultFieldInfo) -> Unit,
            onDeleted: (String) -> Unit,
        ) {
            val json = intent?.getStringExtra(EXTRA_RESULT_JSON) ?: return
            val result = runCatching { AppGson.toObject<FieldsEditResult>(json) }.getOrNull() ?: return
            when (result.type) {
                FieldsEditResult.TYPE_SAVED -> {
                    onSaved(result.savedField)
                }

                FieldsEditResult.TYPE_DELETED -> {
                    onDeleted(result.deletedFieldId)
                }
            }
        }

        fun newInstance(recordId: String, field: VaultFieldInfo): FieldsEditFragment {
            return FieldsEditFragment().apply {
                arguments = bundleOf(
                    ARG_RECORD_ID to recordId,
                    ARG_FIELD_JSON to AppGson.toJson(field),
                )
            }
        }
    }
}