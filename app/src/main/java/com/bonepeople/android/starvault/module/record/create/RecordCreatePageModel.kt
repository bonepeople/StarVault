package com.bonepeople.android.starvault.module.record.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultRecordInfo
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
import com.bonepeople.android.starvault.global.storage.VaultChangeCommitter
import com.bonepeople.android.starvault.global.storage.VaultOperationStage
import com.bonepeople.android.starvault.global.storage.VaultSaveState
import com.bonepeople.android.starvault.global.storage.VaultStorageException
import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

class RecordCreatePageModel : ViewModel() {
    val uiState: MutableStateFlow<RecordCreateState> = MutableStateFlow(RecordCreateState.Default)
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
        if (uiState.value.saving || uiState.value.saveError.isNotEmpty()) return
        uiState.update { it.copy(title = title, titleError = "") }
    }

    private fun onTagsClicked() {
        if (uiState.value.saving || uiState.value.saveError.isNotEmpty()) return
        viewModelScope.launchOnDefault {
            _effect.send(RecordCreateEffect.OpenTagsEdit(uiState.value.tags))
        }
    }

    private fun onTagsUpdated(tags: List<VaultTagDefinitionInfo>) {
        if (uiState.value.saving || uiState.value.saveError.isNotEmpty()) return
        uiState.update { it.copy(tags = tags) }
    }

    private fun onNextClicked() {
        if (uiState.value.saving || uiState.value.saveError.isNotEmpty()) return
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
        if (uiState.value.saving || uiState.value.saveError.isEmpty()) return
        val record = pendingRecord ?: return
        beginSave()
        saveRecord(record, uiState.value.tags, retry = true)
    }

    private fun beginSave() {
        uiState.update { it.copy(saving = true, progress = RecordCreateState.Progress.PREPARING, titleError = "", saveError = "") }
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
                finishFailedSave(saveFailureMessage(exception))
                return@launchOnDefault
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedSave("保存记录时发生未知故障，请重试。")
                return@launchOnDefault
            }
            pendingRecord = null
            uiState.update { it.copy(saving = false, progress = null, saveError = "") }
            _effect.send(RecordCreateEffect.OpenDetail(record.id))
        }
    }

    private fun finishFailedSave(message: String) {
        uiState.update { it.copy(saving = false, progress = null, saveError = "记录尚未保存。$message") }
    }

    private fun onSaveStateChanged(saveState: VaultSaveState) {
        if (!uiState.value.saving) return
        val progress = when (saveState) {
            VaultSaveState.Idle,
            is VaultSaveState.Saved,
            is VaultSaveState.SaveFailed -> return

            VaultSaveState.Pending -> RecordCreateState.Progress.PREPARING
            is VaultSaveState.Saving -> when (saveState.stage) {
                VaultStorageProgressStage.PREPARING_CANDIDATE -> RecordCreateState.Progress.PREPARING
                VaultStorageProgressStage.WRITING_TARGET -> RecordCreateState.Progress.WRITING
                VaultStorageProgressStage.VERIFYING_READ_BACK -> RecordCreateState.Progress.VERIFYING
                VaultStorageProgressStage.COMMIT_COMPLETE -> RecordCreateState.Progress.FINALIZING
            }
        }
        uiState.update { state -> if (state.saving) state.copy(progress = progress) else state }
    }

    private fun saveFailureMessage(exception: VaultStorageException): String {
        return when (exception) {
            is VaultStorageException.IoFailure -> when (exception.stage) {
                VaultOperationStage.SAVE -> "无法写入密码库文件，请检查文件位置、授权、连接和剩余空间后重试。"
                VaultOperationStage.VERIFY -> "密码库写入后无法完整读回，请检查文件位置、授权或连接后重试。"
                VaultOperationStage.OPEN -> "无法读取密码库文件，请重新打开密码库后再试。"
                VaultOperationStage.RECOVER -> "无法恢复密码库文件，请重新打开密码库后再试。"
            }

            is VaultStorageException.InvalidFile,
            is VaultStorageException.AuthenticationFailed -> "保存后的密码库未通过完整性验证，请重试。"

            is VaultStorageException.Unsupported -> "当前文件服务无法完成密码库保存，请更换文件位置后重试。"
            is VaultStorageException.ResourceLimitExceeded -> "当前密码库数据超出安全限制，无法保存。"
        }
    }
}