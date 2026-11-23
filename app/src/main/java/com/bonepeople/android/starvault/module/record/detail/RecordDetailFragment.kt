package com.bonepeople.android.starvault.module.record.detail

import android.app.Activity
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bonepeople.android.base.activity.StandardActivity
import com.bonepeople.android.base.util.FlowExtension.observeWithLifecycle
import com.bonepeople.android.starvault.global.base.BaseFragment
import com.bonepeople.android.starvault.global.data.VaultFieldInfo
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
import com.bonepeople.android.starvault.global.util.ClickExtension
import com.bonepeople.android.starvault.global.util.ClickExtension.singleClick
import com.bonepeople.android.starvault.module.record.fields.edit.FieldsEditFragment
import com.bonepeople.android.starvault.module.record.fields.select.FieldsSelectFragment
import com.bonepeople.android.starvault.module.record.tags.edit.TagsEditFragment
import com.bonepeople.android.starvault.ui.component.HoldToDeleteButton
import com.bonepeople.android.starvault.ui.component.RecordTag

class RecordDetailFragment : BaseFragment() {
    private val viewModel: RecordDetailPageModel by viewModels()

    @Composable
    override fun Content() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle(viewLifecycleOwner.lifecycle)
        ComposeContent(uiState = uiState, action = viewModel::dispatch)
    }

    override fun initData(savedInstanceState: Bundle?) {
        viewModel.effect.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { effect ->
            when (effect) {
                is RecordDetailEffect.OpenTagsEdit -> openTagsEdit(effect.tags)
                is RecordDetailEffect.OpenFieldsSelect -> openFieldsSelect(effect.usedDefinitionIds)
                is RecordDetailEffect.OpenFieldsEdit -> openFieldsEdit(effect.field)
                RecordDetailEffect.FinishDeleted -> finishDeleted()
            }
        }
        val recordId = requireArguments().getString(ARG_RECORD_ID).orEmpty()
        viewModel.init(recordId)
    }

    override fun handleBackPress() {
        val state = viewModel.uiState.value
        if (!state.saving) super.handleBackPress()
    }

    private fun openTagsEdit(tags: List<VaultTagDefinitionInfo>) {
        StandardActivity.call(TagsEditFragment.newInstance(tags, viewModel.recordId)).onSuccess { intent ->
            val resultTags = TagsEditFragment.parseResult(intent) ?: return@onSuccess
            if (resultTags == tags) return@onSuccess
            viewModel.dispatch(RecordDetailUserAction.TagsUpdated(resultTags))
            requireActivity().setResult(Activity.RESULT_OK)
        }
    }

    private fun finishDeleted() {
        requireActivity().setResult(Activity.RESULT_OK)
        requireActivity().finishAfterTransition()
    }

    private fun openFieldsEdit(field: VaultFieldInfo) {
        StandardActivity.call(FieldsEditFragment.newInstance(viewModel.recordId, field)).onSuccess { intent ->
            FieldsEditFragment.parseResult(
                intent = intent,
                onSaved = {
                    viewModel.dispatch(RecordDetailUserAction.FieldSaved(it))
                    requireActivity().setResult(Activity.RESULT_OK)
                },
                onDeleted = {
                    viewModel.dispatch(RecordDetailUserAction.FieldDeleted(it))
                    requireActivity().setResult(Activity.RESULT_OK)
                },
            )
        }
    }

    private fun openFieldsSelect(usedDefinitionIds: List<String>) {
        StandardActivity.call(FieldsSelectFragment.newInstance(usedDefinitionIds)).onSuccess { intent ->
            val definitionId = FieldsSelectFragment.parseResult(intent) ?: return@onSuccess
            viewModel.dispatch(RecordDetailUserAction.FieldDefinitionSelected(definitionId))
        }
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(uiState: RecordDetailState = RecordDetailState.Preview.Normal, action: (RecordDetailUserAction) -> Unit = {}) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            when {
                uiState.loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                uiState.notFound -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "记录不存在",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> {
                    val editingEnabled = !uiState.saving && uiState.saveError.isEmpty()
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        item(key = "HEADER") {
                            Header(
                                title = uiState.title,
                                tags = uiState.tags,
                                editable = editingEnabled,
                                onEditTags = { action(RecordDetailUserAction.ClickTags) },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                        items(
                            items = uiState.fields,
                            key = { it.id },
                            contentType = { "CONTENT_TYPE_FIELD_ITEM" },
                        ) { field ->
                            FieldRow(
                                field = field,
                                enabled = editingEnabled,
                                onClick = {
                                    action(RecordDetailUserAction.ClickField(field.id))
                                },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                        item(key = "ADD_FIELD", contentType = "CONTENT_TYPE_ADD_FIELD_ITEM") {
                            AddFieldRow(
                                enabled = editingEnabled,
                                onClick = { action(RecordDetailUserAction.ClickAddField) },
                            )
                        }
                        if (uiState.saving || uiState.saveError.isNotEmpty()) {
                            item(key = "SAVE_STATUS", contentType = "CONTENT_TYPE_SAVE_STATUS") {
                                SaveStatus(
                                    uiState = uiState,
                                    onRetry = { action(RecordDetailUserAction.ClickRetry) },
                                )
                            }
                        } else {
                            item(key = "DELETE_RECORD", contentType = "CONTENT_TYPE_DELETE_RECORD") {
                                HoldToDeleteButton.Content(
                                    text = "删除记录",
                                    onHoldComplete = { action(RecordDetailUserAction.ClickDelete) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Header(
        title: String,
        tags: List<VaultTagDefinitionInfo>,
        editable: Boolean,
        onEditTags: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title.ifEmpty { "未命名" },
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            RecordTag.TagSection(tags = tags, editable = editable, onEdit = onEditTags)
        }
    }

    @Composable
    private fun AddFieldRow(
        enabled: Boolean,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .singleClick(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "添加信息项",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    @Composable
    private fun FieldRow(
        field: RecordDetailState.Field,
        enabled: Boolean,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .singleClick(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = field.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = field.currentValue.ifEmpty { "—" },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    @Composable
    private fun SaveStatus(uiState: RecordDetailState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            if (uiState.saving) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.size(12.dp))
                    Text(
                        text = progressText(uiState.progress ?: RecordDetailState.Progress.PREPARING),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (uiState.saveError.isNotEmpty()) {
                Text(
                    text = uiState.saveError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = ClickExtension.rememberSingleClick(onClick = onRetry),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "重试删除")
                }
            }
        }
    }

    private fun progressText(progress: RecordDetailState.Progress): String {
        return when (progress) {
            RecordDetailState.Progress.PREPARING -> "正在准备密码库数据"
            RecordDetailState.Progress.WRITING -> "正在写入密码库文件"
            RecordDetailState.Progress.VERIFYING -> "正在读取并验证密码库"
            RecordDetailState.Progress.FINALIZING -> "正在完成保存"
        }
    }

    companion object {
        private const val ARG_RECORD_ID = "record_id"

        fun newInstance(recordId: String): RecordDetailFragment {
            return RecordDetailFragment().apply {
                arguments = bundleOf(ARG_RECORD_ID to recordId)
            }
        }
    }
}