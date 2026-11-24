package com.bonepeople.android.starvault.ui.component

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage
import com.bonepeople.android.starvault.global.util.ClickExtension

class VaultSaveDialogFragment : DialogFragment() {
    private val host: VaultSaveDialogHost
        get() = requireParentFragment() as? VaultSaveDialogHost ?: error("Parent fragment must implement VaultSaveDialogHost")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, 0)
        isCancelable = false
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val state by host.saveDialogState.collectAsStateWithLifecycle()
                LaunchedEffect(state) {
                    if (state is VaultSaveDialogState.Hidden) dismissAllowingStateLoss()
                }
                ComposeContent(state = state, onRetry = host::retrySave, onExit = host::exitAfterSaveFailure)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.setCanceledOnTouchOutside(false)
        dialog?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
    }

    @Preview(showSystemUi = true)
    @Composable
    private fun ComposeContent(
        state: VaultSaveDialogState = VaultSaveDialogState.Saving(VaultStorageProgressStage.VERIFYING_READ_BACK),
        onRetry: () -> Unit = {},
        onExit: () -> Unit = {},
    ) {
        if (state is VaultSaveDialogState.Hidden) return
        Surface(
            modifier = Modifier.widthIn(min = 280.dp, max = 560.dp),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = if (state is VaultSaveDialogState.Failed) "变更保存失败" else "正在保存变更",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                when (state) {
                    VaultSaveDialogState.Hidden -> Unit
                    is VaultSaveDialogState.Saving -> SavingContent(state.stage)
                    is VaultSaveDialogState.Failed -> FailedContent(state.message, onRetry, onExit)
                }
            }
        }
    }

    @Composable
    private fun SavingContent(stage: VaultStorageProgressStage) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.size(12.dp))
            Text(
                text = progressText(stage),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    @Composable
    private fun FailedContent(message: String, onRetry: () -> Unit, onExit: () -> Unit) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = ClickExtension.rememberSingleClick(onClick = onExit)) {
                Text(text = "返回")
            }
            Button(onClick = ClickExtension.rememberSingleClick(onClick = onRetry)) {
                Text(text = "重试")
            }
        }
    }

    private fun progressText(stage: VaultStorageProgressStage): String {
        return when (stage) {
            VaultStorageProgressStage.PREPARING_CANDIDATE -> "正在准备密码库数据"
            VaultStorageProgressStage.WRITING_TARGET -> "正在写入密码库文件"
            VaultStorageProgressStage.VERIFYING_READ_BACK -> "正在读取并验证密码库"
            VaultStorageProgressStage.COMMIT_COMPLETE -> "正在完成变更"
        }
    }

    companion object {
        private const val TAG = "VaultSaveDialogFragment"

        fun show(fragmentManager: FragmentManager) {
            if (fragmentManager.isStateSaved || fragmentManager.findFragmentByTag(TAG) != null) return
            VaultSaveDialogFragment().showNow(fragmentManager, TAG)
        }

        fun dismiss(fragmentManager: FragmentManager) {
            (fragmentManager.findFragmentByTag(TAG) as? VaultSaveDialogFragment)?.dismissAllowingStateLoss()
        }
    }
}