package com.bonepeople.android.starvault.module.record.detail

import android.app.Activity
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.bonepeople.android.starvault.global.base.VaultSessionFragment
import com.bonepeople.android.starvault.global.data.VaultFieldInfo
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
import com.bonepeople.android.starvault.global.util.ClickExtension
import com.bonepeople.android.starvault.global.util.ClickExtension.singleClick
import com.bonepeople.android.starvault.global.util.SensitiveClipboard
import com.bonepeople.android.starvault.module.record.fields.edit.FieldsEditFragment
import com.bonepeople.android.starvault.module.record.fields.select.FieldsSelectFragment
import com.bonepeople.android.starvault.module.record.fields.sort.FieldsSortFragment
import com.bonepeople.android.starvault.module.record.name.edit.RecordNameEditFragment
import com.bonepeople.android.starvault.module.record.tags.edit.TagsEditFragment
import com.bonepeople.android.starvault.ui.component.HoldToDeleteButton
import com.bonepeople.android.starvault.ui.component.RecordTag
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogFragment
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogHost
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogState
import com.bonepeople.android.widget.util.AppToast

class RecordDetailFragment : VaultSessionFragment(), VaultSaveDialogHost {
    private val viewModel: RecordDetailPageModel by viewModels()
    override val saveDialogState get() = viewModel.saveDialogState

    override fun retrySave() {
        viewModel.dispatch(RecordDetailUserAction.ClickRetry)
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
                is RecordDetailEffect.OpenNameEdit -> openNameEdit(effect.recordId, effect.title)
                is RecordDetailEffect.OpenTagsEdit -> openTagsEdit(effect.tags)
                is RecordDetailEffect.OpenFieldsSelect -> openFieldsSelect(effect.usedDefinitionIds)
                is RecordDetailEffect.OpenFieldsSort -> openFieldsSort(effect.recordId)
                is RecordDetailEffect.OpenFieldsEdit -> openFieldsEdit(effect.field)
                is RecordDetailEffect.CopyValue -> copyValue(effect.value)
                RecordDetailEffect.FinishDeleted -> finishDeleted()
            }
        }
        val recordId = requireArguments().getString(ARG_RECORD_ID).orEmpty()
        viewModel.init(recordId)
        saveDialogState.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { state ->
            if (state !is VaultSaveDialogState.Hidden) VaultSaveDialogFragment.show(childFragmentManager)
        }
    }

    private fun openNameEdit(recordId: String, title: String) {
        StandardActivity.call(RecordNameEditFragment.newInstance(recordId, title)).onSuccess { intent ->
            val updatedTitle = RecordNameEditFragment.parseResult(intent) ?: return@onSuccess
            viewModel.dispatch(RecordDetailUserAction.TitleUpdated(updatedTitle))
            requireActivity().setResult(Activity.RESULT_OK)
        }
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
        VaultSaveDialogFragment.dismiss(childFragmentManager)
        requireActivity().setResult(Activity.RESULT_OK)
        requireActivity().finishAfterTransition()
    }

    private fun copyValue(value: String) {
        SensitiveClipboard.copy(value)
        AppToast.show("已复制")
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

    private fun openFieldsSort(recordId: String) {
        StandardActivity.call(FieldsSortFragment.newInstance(recordId)).onResult {
            viewModel.dispatch(RecordDetailUserAction.FieldsSortClosed)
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
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        item(key = "HEADER") {
                            Header(
                                title = uiState.title,
                                tags = uiState.tags,
                                onEditTitle = { action(RecordDetailUserAction.ClickTitle) },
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
                                onClick = {
                                    action(RecordDetailUserAction.ClickField(field.id))
                                },
                                onCopy = {
                                    action(RecordDetailUserAction.ClickCopyField(field.id))
                                },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                        if (uiState.fields.size > 1) {
                            item(key = "SORT_FIELDS", contentType = "CONTENT_TYPE_SORT_FIELDS") {
                                SortFieldsRow(onClick = { action(RecordDetailUserAction.ClickSortFields) })
                            }
                        }
                        item(key = "ADD_FIELD", contentType = "CONTENT_TYPE_ADD_FIELD_ITEM") {
                            AddFieldRow(onClick = { action(RecordDetailUserAction.ClickAddField) })
                        }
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

    @Composable
    private fun SortFieldsRow(
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .singleClick(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "调整信息项顺序",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    @Composable
    private fun Header(
        title: String,
        tags: List<VaultTagDefinitionInfo>,
        onEditTitle: () -> Unit,
        onEditTags: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .singleClick(onClick = onEditTitle),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title.ifEmpty { "未命名" },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "编辑记录名称",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RecordTag.TagSection(tags = tags, editable = true, onEdit = onEditTags)
        }
    }

    @Composable
    private fun AddFieldRow(
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .singleClick(onClick = onClick)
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
        onClick: () -> Unit,
        onCopy: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .singleClick(onClick = onClick)
                    .padding(vertical = 8.dp),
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
            IconButton(
                onClick = ClickExtension.rememberSingleClick(onClick = onCopy),
                enabled = field.currentValue.isNotEmpty(),
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "复制${field.name}",
                )
            }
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