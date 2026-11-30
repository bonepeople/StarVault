package com.bonepeople.android.starvault.module.record.list

import android.os.Bundle
import android.os.SystemClock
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bonepeople.android.starvault.global.base.VaultSessionFragment
import com.bonepeople.android.starvault.global.util.ClickExtension
import com.bonepeople.android.starvault.global.util.ClickExtension.singleClick
import com.bonepeople.android.starvault.ui.component.RecordTag
import com.bonepeople.android.widget.util.AppToast

class RecordListFragment : VaultSessionFragment() {
    private val viewModel: RecordListPageModel by viewModels()
    private var lastBackPressedAtMillis = 0L

    @Composable
    override fun Content() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle(viewLifecycleOwner.lifecycle)
        ComposeContent(uiState = uiState, action = viewModel::dispatch)
    }

    override fun initData(savedInstanceState: Bundle?) {
        viewModel.init()
    }

    override fun handleBackPress() {
        val currentTimeMillis = SystemClock.elapsedRealtime()
        if (lastBackPressedAtMillis != 0L && currentTimeMillis - lastBackPressedAtMillis <= BACK_PRESS_CONFIRMATION_INTERVAL_MILLIS) {
            requireActivity().finishAndRemoveTask()
            return
        }
        lastBackPressedAtMillis = currentTimeMillis
        AppToast.show("再按一次返回键关闭应用")
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(uiState: RecordListState = RecordListState.Preview.Normal, action: (RecordListUserAction) -> Unit = {}) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = { action(RecordListUserAction.UpdateQuery(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    label = { Text(text = "搜索记录") },
                    placeholder = { Text(text = "名称、信息类型或当前值") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                        )
                    },
                    singleLine = true,
                )
                if (uiState.availableTags.isNotEmpty()) {
                    Text(
                        text = "标签筛选（全部满足）",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        uiState.availableTags.forEach { tag ->
                            FilterChip(
                                selected = tag.id in uiState.selectedTagDefinitionIdList,
                                onClick = ClickExtension.rememberSingleClick { action(RecordListUserAction.ToggleTagFilter(tag.id)) },
                                label = {
                                    Text(
                                        text = tag.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.widthIn(max = 200.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                when {
                    uiState.loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.items.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (uiState.recordCount == 0) "暂无记录" else "没有匹配的记录",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 80.dp),
                        ) {
                            items(
                                items = uiState.items,
                                key = { it.id },
                                contentType = { "CONTENT_TYPE_RECORD_ITEM" },
                            ) { item ->
                                ItemRow(
                                    item = item,
                                    onClick = { action(RecordListUserAction.ClickItem(item.id)) },
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                        }
                    }
                }
            }
            if (!uiState.loading) {
                Button(
                    onClick = ClickExtension.rememberSingleClick { action(RecordListUserAction.ClickCreate) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                ) {
                    Text(text = "新建")
                }
            }
        }
    }

    @Composable
    private fun ItemRow(
        item: RecordListState.Item,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .singleClick(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = item.title.ifEmpty { "未命名" },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            RecordTag.TagSection(tags = item.tags, editable = false)
        }
    }

    companion object {
        private const val BACK_PRESS_CONFIRMATION_INTERVAL_MILLIS = 2_000L
    }
}