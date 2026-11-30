package com.bonepeople.android.starvault.module.home

import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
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
import com.bonepeople.android.starvault.global.util.ClickExtension
import com.bonepeople.android.starvault.module.record.list.RecordListFragment
import com.bonepeople.android.starvault.module.test.TestFragment
import com.bonepeople.android.starvault.module.vault.create.VaultCreateFragment
import com.bonepeople.android.starvault.module.vault.open.VaultOpenFragment
import com.bonepeople.android.widget.ApplicationHolder
import com.bonepeople.android.widget.activity.result.launch

class HomeFragment : BaseFragment() {
    private val viewModel: HomePageModel by viewModels()

    @Composable
    override fun Content() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle(viewLifecycleOwner.lifecycle)
        ComposeContent(uiState = uiState, action = viewModel::dispatch)
    }

    override fun initData(savedInstanceState: Bundle?) {
        viewModel.effect.observeWithLifecycle(viewLifecycleOwner, Lifecycle.State.RESUMED) { effect ->
            when (effect) {
                HomeEffect.NavigateToCreate -> StandardActivity.call(VaultCreateFragment()).onSuccess {
                    navigateToRecordList()
                }
                HomeEffect.RequestOpenDocument -> launchOpenDocument()
                is HomeEffect.NavigateToOpen -> StandardActivity.call(VaultOpenFragment.newInstance(effect.uri, effect.displayName)).onSuccess {
                    navigateToRecordList()
                }
                HomeEffect.NavigateToTest -> StandardActivity.open(TestFragment())
            }
        }
        viewModel.init(arguments?.getBoolean(ARG_OPEN_RECENT_VAULT) == true)
    }

    override fun handleBackPress() {
        requireActivity().finishAndRemoveTask()
    }

    private fun navigateToRecordList() {
        StandardActivity.open(RecordListFragment())
        requireActivity().finishAfterTransition()
    }

    private fun launchOpenDocument() {
        try {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/octet-stream"
            }.launch()
                .onSuccess { result -> viewModel.onOpenDocumentResult(result?.data) }
                .onFailure { viewModel.onOpenDocumentResult(null) }
        } catch (_: RuntimeException) {
            viewModel.onOpenDocumentLaunchFailed()
        }
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(uiState: HomeState = HomeState.Preview.Normal, action: (HomeUserAction) -> Unit = {}) {
        val actionsEnabled = !uiState.loading && !uiState.requestingFile

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "StarVault",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Button(
                    onClick = ClickExtension.rememberSingleClick { action(HomeUserAction.ClickCreate) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = actionsEnabled,
                ) {
                    Text(text = "创建密码库")
                }
                if (uiState.recentVaultDisplayName.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "最近密码库",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = uiState.recentVaultDisplayName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Button(
                                onClick = ClickExtension.rememberSingleClick { action(HomeUserAction.ClickOpenRecent) },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = actionsEnabled,
                            ) {
                                Text(text = "继续打开")
                            }
                        }
                    }
                }
                if (uiState.fileError.isNotEmpty()) {
                    Text(
                        text = uiState.fileError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Button(
                    onClick = ClickExtension.rememberSingleClick { action(HomeUserAction.ClickOpenOther) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = actionsEnabled,
                ) {
                    Text(text = if (uiState.requestingFile) "正在打开文件选择器…" else "选择其他密码库文件")
                }
                if (LocalInspectionMode.current || ApplicationHolder.debug) {
                    Button(
                        onClick = ClickExtension.rememberSingleClick { action(HomeUserAction.ClickTest) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = actionsEnabled,
                    ) {
                        Text(text = "测试")
                    }
                }
            }
            if (uiState.loading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                color = Color(0xE6222222),
                                shape = RoundedCornerShape(12.dp),
                            )
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }

    companion object {
        private const val ARG_OPEN_RECENT_VAULT = "ARG_OPEN_RECENT_VAULT"

        fun newInstance(openRecentVault: Boolean = false): HomeFragment {
            return HomeFragment().apply {
                arguments = bundleOf(ARG_OPEN_RECENT_VAULT to openRecentVault)
            }
        }
    }
}