package com.bonepeople.android.starvault.module.record.tags.edit

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
import com.bonepeople.android.starvault.global.util.ClickExtension
import com.bonepeople.android.starvault.global.util.ClickExtension.singleClick
import com.bonepeople.android.starvault.module.record.tags.add.TagAddFragment
import com.bonepeople.android.widget.util.AppGson
import kotlinx.coroutines.launch

class TagsEditFragment : BaseFragment() {
    private val viewModel: TagsEditPageModel by viewModels()

    @Composable
    override fun Content() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle(viewLifecycleOwner.lifecycle)
        ComposeContent(uiState = uiState, action = viewModel::dispatch)
    }

    override fun initData(savedInstanceState: Bundle?) {
        viewModel.effect.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { effect ->
            when (effect) {
                is TagsEditEffect.OpenTagAdd -> openTagAdd(effect.existingTags)
                is TagsEditEffect.FinishWithResult -> finishWithResult(effect.tags)
            }
        }
        val initialTags = runCatching {
            AppGson.toObject<List<VaultTagDefinitionInfo>>(requireArguments().getString(ARG_TAGS_JSON))
        }.getOrDefault(emptyList())
        val recordId = requireArguments().getString(ARG_RECORD_ID).orEmpty()
        viewModel.init(initialTags, recordId)
    }

    override fun handleBackPress() {
        val state = viewModel.uiState.value
        if (state.saving) return
        if (state.saveError.isNotEmpty()) super.handleBackPress() else viewModel.dispatch(TagsEditUserAction.ClickBack)
    }

    private fun openTagAdd(existingTags: List<VaultTagDefinitionInfo>) {
        StandardActivity.call(TagAddFragment.newInstance(existingTags)).onSuccess { intent ->
            val tag = TagAddFragment.parseResult(intent) ?: return@onSuccess
            viewModel.dispatch(TagsEditUserAction.TagAdded(tag))
        }
    }

    private fun finishWithResult(tags: List<VaultTagDefinitionInfo>) {
        val intent = Intent().putExtra(EXTRA_TAGS_JSON, AppGson.toJson(tags))
        requireActivity().setResult(Activity.RESULT_OK, intent)
        requireActivity().finishAfterTransition()
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(uiState: TagsEditState = TagsEditState.Preview.Normal, action: (TagsEditUserAction) -> Unit = {}) {
        val snackbarHostState = remember { SnackbarHostState() }
        val editingEnabled = !uiState.saving && uiState.saveError.isEmpty()
        LaunchedEffect(uiState.pendingUndo) {
            val undo = uiState.pendingUndo ?: return@LaunchedEffect
            launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = "已删除「${undo.tag.name}」",
                    actionLabel = "撤回",
                )
                if (result == SnackbarResult.ActionPerformed) {
                    action(TagsEditUserAction.UndoDelete)
                }
            }
        }
        LaunchedEffect(uiState.saving) {
            if (uiState.saving) snackbarHostState.currentSnackbarData?.dismiss()
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Text(
                text = "编辑标签",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "长按并拖动标签可调整顺序",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            TagList(
                tags = uiState.tags,
                enabled = editingEnabled,
                onDelete = { action(TagsEditUserAction.ClickDelete(it)) },
                onMove = { from, to -> action(TagsEditUserAction.MoveTag(from, to)) },
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .singleClick(enabled = editingEnabled) { action(TagsEditUserAction.ClickAdd) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "添加标签",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (uiState.saving) {
                Spacer(Modifier.height(16.dp))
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
                        text = progressText(uiState.progress ?: TagsEditState.Progress.PREPARING),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (uiState.saveError.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = uiState.saveError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = ClickExtension.rememberSingleClick { action(TagsEditUserAction.ClickRetry) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "重试保存")
                }
            }
            Spacer(Modifier.weight(1f))
            if (uiState.recommendedTags.isNotEmpty()) {
                RecommendedTagSection(
                    tags = uiState.recommendedTags,
                    enabled = editingEnabled,
                    onSelect = { action(TagsEditUserAction.ClickRecommendTag(it)) },
                )
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    @Composable
    private fun TagList(
        tags: List<VaultTagDefinitionInfo>,
        enabled: Boolean,
        onDelete: (VaultTagDefinitionInfo) -> Unit,
        onMove: (from: Int, to: Int) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        if (tags.isEmpty()) {
            Text(
                text = "暂无标签",
                modifier = modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            )
        } else {
            ReorderableTagFlow.Content(
                tags = tags,
                onMove = onMove,
                modifier = modifier.fillMaxWidth(),
                enabled = enabled,
            ) { tag ->
                DeletableTagChip(
                    text = tag.name,
                    enabled = enabled,
                    onDelete = { onDelete(tag) },
                )
            }
        }
    }

    @Composable
    private fun DeletableTagChip(
        text: String,
        enabled: Boolean,
        onDelete: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Row(
            modifier = modifier
                .background(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(6.dp),
                )
                .padding(start = 8.dp, end = 2.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                modifier = Modifier.weight(weight = 1f, fill = false),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .singleClick(enabled = enabled, onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "删除",
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.65f),
                )
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun RecommendedTagSection(
        tags: List<VaultTagDefinitionInfo>,
        enabled: Boolean,
        onSelect: (VaultTagDefinitionInfo) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "推荐标签",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tags.forEach { tag ->
                    SelectableTagChip(
                        text = tag.name,
                        enabled = enabled,
                        onClick = { onSelect(tag) },
                    )
                }
            }
        }
    }

    @Composable
    private fun SelectableTagChip(
        text: String,
        enabled: Boolean,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Text(
            text = text,
            modifier = modifier
                .singleClick(enabled = enabled, onClick = onClick)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(6.dp),
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    private fun progressText(progress: TagsEditState.Progress): String {
        return when (progress) {
            TagsEditState.Progress.PREPARING -> "正在准备密码库数据"
            TagsEditState.Progress.WRITING -> "正在写入密码库文件"
            TagsEditState.Progress.VERIFYING -> "正在读取并验证密码库"
            TagsEditState.Progress.FINALIZING -> "正在完成保存"
        }
    }

    companion object {
        private const val EXTRA_TAGS_JSON = "tags_json"
        private const val ARG_TAGS_JSON = "tags_json"
        private const val ARG_RECORD_ID = "record_id"

        fun parseResult(intent: Intent?): List<VaultTagDefinitionInfo>? {
            val json = intent?.getStringExtra(EXTRA_TAGS_JSON) ?: return null
            return runCatching { AppGson.toObject<List<VaultTagDefinitionInfo>>(json) }.getOrNull()
        }

        fun newInstance(tags: List<VaultTagDefinitionInfo>, recordId: String = ""): TagsEditFragment {
            return TagsEditFragment().apply {
                arguments = bundleOf(
                    ARG_TAGS_JSON to AppGson.toJson(tags),
                    ARG_RECORD_ID to recordId,
                )
            }
        }
    }
}