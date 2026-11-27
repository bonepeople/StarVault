package com.bonepeople.android.starvault.module.record.name.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.storage.VaultChangeCommitter
import com.bonepeople.android.starvault.global.storage.VaultSaveState
import com.bonepeople.android.starvault.global.storage.VaultStorageException
import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage
import com.bonepeople.android.starvault.global.util.VaultSaveErrorUtil
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class RecordNameEditPageModel : ViewModel() {
    val uiState: MutableStateFlow<RecordNameEditState> = MutableStateFlow(RecordNameEditState.Default)
    private val mutableSaveDialogState = MutableStateFlow<VaultSaveDialogState>(VaultSaveDialogState.Hidden)
    val saveDialogState = mutableSaveDialogState.asStateFlow()
    private val _effect = Channel<RecordNameEditEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private var initialized = false
    private var finishing = false
    private var recordId: String = ""
    private var initialTitle: String = ""
    private var pendingTitle: String? = null

    init {
        viewModelScope.launchOnDefault {
            VaultChangeCommitter.saveState.collect { saveState -> onSaveStateChanged(saveState) }
        }
    }

    fun init(recordId: String, title: String) {
        if (initialized) return
        if (recordId.isEmpty()) return
        initialized = true
        this.recordId = recordId
        initialTitle = title
        uiState.update { it.copy(title = title) }
    }

    fun dispatch(action: RecordNameEditUserAction) {
        when (action) {
            is RecordNameEditUserAction.UpdateTitle -> onTitleUpdated(action.title)
            RecordNameEditUserAction.ClickConfirm -> onConfirmClicked()
            RecordNameEditUserAction.ClickRetry -> onRetryClicked()
        }
    }

    private fun onTitleUpdated(title: String) {
        if (!canEdit()) return
        uiState.update { it.copy(title = title, titleError = "") }
    }

    private fun onConfirmClicked() {
        if (!canEdit()) return
        val title = uiState.value.title.trim()
        if (title.isEmpty()) {
            uiState.update { it.copy(titleError = "请输入名称") }
            return
        }
        if (title == initialTitle) {
            finishing = true
            finishSaved(title)
            return
        }
        pendingTitle = title
        uiState.update { it.copy(title = title) }
        beginSave()
        persistTitle(retry = false)
    }

    private fun onRetryClicked() {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Failed || pendingTitle == null) return
        beginSave()
        persistTitle(retry = true)
    }

    private fun canEdit(): Boolean {
        return !finishing && mutableSaveDialogState.value is VaultSaveDialogState.Hidden
    }

    private fun beginSave() {
        uiState.update { it.copy(titleError = "") }
        mutableSaveDialogState.value = VaultSaveDialogState.Saving(VaultStorageProgressStage.PREPARING_CANDIDATE)
    }

    private fun persistTitle(retry: Boolean) {
        viewModelScope.launchOnDefault {
            val title = pendingTitle ?: return@launchOnDefault
            try {
                val result = if (retry) {
                    VaultChangeCommitter.retry()
                } else {
                    VaultChangeCommitter.commit { vault -> VaultManager.withUpdatedRecordTitle(vault, recordId, title) }
                }
                if (result == null) {
                    finishFailedSave("当前没有可重试的未保存内容，请返回后重新进入密码库。")
                    return@launchOnDefault
                }
                if (VaultManager.findRecordById(recordId)?.title != title) {
                    finishFailedSave("待保存的记录已失效，请返回后重新进入密码库。")
                    return@launchOnDefault
                }
            } catch (exception: VaultStorageException) {
                finishFailedSave(VaultSaveErrorUtil.message(exception))
                return@launchOnDefault
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedSave("保存记录名称时发生未知故障，请重试。")
                return@launchOnDefault
            }
            finishing = true
            initialTitle = title
            pendingTitle = null
            mutableSaveDialogState.value = VaultSaveDialogState.Hidden
            _effect.send(RecordNameEditEffect.FinishSaved(title))
        }
    }

    private fun finishSaved(title: String) {
        viewModelScope.launchOnDefault {
            _effect.send(RecordNameEditEffect.FinishSaved(title))
        }
    }

    private fun finishFailedSave(message: String) {
        mutableSaveDialogState.value = VaultSaveDialogState.Failed("记录名称变更尚未保存。$message")
    }

    private fun onSaveStateChanged(saveState: VaultSaveState) {
        val stage = when (saveState) {
            VaultSaveState.Idle,
            is VaultSaveState.Saved,
            is VaultSaveState.SaveFailed -> return

            VaultSaveState.Pending -> VaultStorageProgressStage.PREPARING_CANDIDATE
            is VaultSaveState.Saving -> saveState.stage
        }
        mutableSaveDialogState.update { current -> if (current is VaultSaveDialogState.Saving) current.copy(stage = stage) else current }
    }
}