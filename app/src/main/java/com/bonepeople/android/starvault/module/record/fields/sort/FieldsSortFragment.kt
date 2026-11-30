package com.bonepeople.android.starvault.module.record.fields.sort

import android.app.Activity
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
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

class FieldsSortFragment : VaultSessionFragment(), VaultSaveDialogHost {
    private val viewModel: FieldsSortPageModel by viewModels()
    override val saveDialogState get() = viewModel.saveDialogState

    override fun retrySave() {
        viewModel.dispatch(FieldsSortUserAction.ClickRetry)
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
                is FieldsSortEffect.Finish -> finish(effect.saved)
            }
        }
        viewModel.init(requireArguments().getString(ARG_RECORD_ID).orEmpty())
        saveDialogState.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { state ->
            if (state !is VaultSaveDialogState.Hidden) VaultSaveDialogFragment.show(childFragmentManager)
        }
    }

    private fun finish(saved: Boolean) {
        VaultSaveDialogFragment.dismiss(childFragmentManager)
        if (saved) requireActivity().setResult(Activity.RESULT_OK)
        requireActivity().finishAfterTransition()
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(uiState: FieldsSortState = FieldsSortState.Preview.Normal, action: (FieldsSortUserAction) -> Unit = {}) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            when {
                uiState.loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                uiState.notFound -> Text(
                    text = "记录不存在",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                else -> SortContent(uiState = uiState, action = action)
            }
        }
    }

    @Composable
    private fun SortContent(
        uiState: FieldsSortState,
        action: (FieldsSortUserAction) -> Unit,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Text(
                text = "调整信息项顺序",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "使用上下按钮调整信息项在记录中的显示顺序",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(
                    items = uiState.items,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "CONTENT_TYPE_FIELD_ITEM" },
                ) { index, item ->
                    FieldRow(
                        item = item,
                        canMoveUp = index > 0,
                        canMoveDown = index < uiState.items.lastIndex,
                        onMoveUp = { action(FieldsSortUserAction.MoveField(index, index - 1)) },
                        onMoveDown = { action(FieldsSortUserAction.MoveField(index, index + 1)) },
                    )
                    if (index < uiState.items.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = ClickExtension.rememberSingleClick { action(FieldsSortUserAction.ClickConfirm) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "确认")
            }
        }
    }

    @Composable
    private fun FieldRow(
        item: FieldsSortState.Item,
        canMoveUp: Boolean,
        canMoveDown: Boolean,
        onMoveUp: () -> Unit,
        onMoveDown: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        val moveUp = ClickExtension.rememberSingleClick(onClick = onMoveUp)
        val moveDown = ClickExtension.rememberSingleClick(onClick = onMoveDown)
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(onClick = moveUp, enabled = canMoveUp) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "上移${item.name}",
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = moveDown, enabled = canMoveDown) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "下移${item.name}",
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }

    companion object {
        private const val ARG_RECORD_ID = "record_id"

        fun newInstance(recordId: String): FieldsSortFragment {
            return FieldsSortFragment().apply {
                arguments = bundleOf(ARG_RECORD_ID to recordId)
            }
        }
    }
}