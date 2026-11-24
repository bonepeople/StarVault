package com.bonepeople.android.starvault.module.record.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultRecordInfo
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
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
import java.util.UUID

class RecordCreatePageModel : ViewModel() {
    val uiState: MutableStateFlow<RecordCreateState> = MutableStateFlow(RecordCreateState.Default)
    private val mutableSaveDialogState = MutableStateFlow<VaultSaveDialogState>(VaultSaveDialogState.Hidden)
    val saveDialogState = mutableSaveDialogState.asStateFlow()
    private val _effect = Channel<RecordCreateEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private var pendingRecord: VaultRecordInfo? = null

    init {
        viewModelScope.launchOnDefault {
            VaultChangeCommitter.saveState.collect { saveState -> onSaveStateChanged(saveState) }
        }
    }

    fun dispatch(action: RecordCreateUserAction) {
        when (action) {
            is RecordCreateUserAction.UpdateTitle -> onTitleUpdated(action.title)
            RecordCreateUserAction.ClickTags -> onTagsClicked()
            is RecordCreateUserAction.TagsUpdated -> onTagsUpdated(action.tags)
            RecordCreateUserAction.ClickNext -> onNextClicked()
            RecordCreateUserAction.ClickRetry -> onRetryClicked()
        }
    }

    private fun onTitleUpdated(title: String) {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Hidden) return
        uiState.update { it.copy(title = title, titleError = "") }
    }

    private fun onTagsClicked() {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Hidden) return
        viewModelScope.launchOnDefault {
            _effect.send(RecordCreateEffect.OpenTagsEdit(uiState.value.tags))
        }
    }

    private fun onTagsUpdated(tags: List<VaultTagDefinitionInfo>) {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Hidden) return
        uiState.update { it.copy(tags = tags) }
    }

    private fun onNextClicked() {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Hidden) return
        val title = uiState.value.title.trim()
        if (title.isEmpty()) {
            uiState.update { it.copy(titleError = "请输入名称") }
            return
        }
        val record = VaultRecordInfo(
            id = UUID.randomUUID().toString(),
            title = title,
            fieldList = emptyList(),
        )
        pendingRecord = record
        beginSave()
        saveRecord(record, uiState.value.tags, retry = false)
    }

    private fun onRetryClicked() {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Failed) return
        val record = pendingRecord ?: return
        beginSave()
        saveRecord(record, uiState.value.tags, retry = true)
    }

    private fun beginSave() {
        uiState.update { it.copy(titleError = "") }
        mutableSaveDialogState.value = VaultSaveDialogState.Saving(VaultStorageProgressStage.PREPARING_CANDIDATE)
    }

    private fun saveRecord(record: VaultRecordInfo, tags: List<VaultTagDefinitionInfo>, retry: Boolean) {
        viewModelScope.launchOnDefault {
            try {
                val result = if (retry) {
                    VaultChangeCommitter.retry()
                } else {
                    VaultChangeCommitter.commit { vault -> VaultManager.withAddedRecord(vault, record, tags) }
                }
                if (result == null) {
                    finishFailedSave("当前没有可重试的未保存内容，请返回后重新进入密码库。")
                    return@launchOnDefault
                }
                if (VaultManager.findRecordById(record.id) == null) {
                    finishFailedSave("待保存的记录已失效，请返回后重新创建。")
                    return@launchOnDefault
                }
            } catch (exception: VaultStorageException) {
                finishFailedSave(VaultSaveErrorUtil.message(exception))
                return@launchOnDefault
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedSave("保存记录时发生未知故障，请重试。")
                return@launchOnDefault
            }
            pendingRecord = null
            mutableSaveDialogState.value = VaultSaveDialogState.Hidden
            _effect.send(RecordCreateEffect.OpenDetail(record.id))
        }
    }

    private fun finishFailedSave(message: String) {
        mutableSaveDialogState.value = VaultSaveDialogState.Failed("记录尚未保存。$message")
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