package com.bonepeople.android.starvault.module.vault.open

import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bonepeople.android.starvault.global.base.BaseFragment

class VaultOpenFragment : BaseFragment() {
    private val viewModel: VaultOpenPageModel by viewModels()

    @Composable
    override fun Content() {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle(viewLifecycleOwner.lifecycle)
        ComposeContent(uiState = uiState)
    }

    override fun initData(savedInstanceState: Bundle?) {
        val recentUri = arguments?.getString(ARG_RECENT_URI)?.takeIf(String::isNotEmpty)?.let(Uri::parse)
        val recentDisplayName = arguments?.getString(ARG_RECENT_DISPLAY_NAME).orEmpty()
        viewModel.init(recentUri, recentDisplayName)
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(uiState: VaultOpenState = VaultOpenState.Preview.Normal) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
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
                        text = if (uiState.selectedFileName.isEmpty()) "尚未选择密码库文件" else "已选择密码库文件",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (uiState.selectedFileName.isNotEmpty()) {
                        Text(
                            text = uiState.selectedFileName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val ARG_RECENT_URI = "ARG_RECENT_URI"
        private const val ARG_RECENT_DISPLAY_NAME = "ARG_RECENT_DISPLAY_NAME"

        fun newInstance(recentUri: Uri? = null, recentDisplayName: String = ""): VaultOpenFragment {
            return VaultOpenFragment().apply {
                arguments = bundleOf(
                    ARG_RECENT_URI to recentUri?.toString(),
                    ARG_RECENT_DISPLAY_NAME to recentDisplayName,
                )
            }
        }
    }
}