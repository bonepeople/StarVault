package com.bonepeople.android.starvault.module.record.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultFieldInfo
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
import com.bonepeople.android.starvault.global.storage.VaultChangeCommitter
import com.bonepeople.android.starvault.global.storage.VaultSaveState
import com.bonepeople.android.starvault.global.storage.VaultStorageException
import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage
import com.bonepeople.android.starvault.global.util.VaultSaveErrorUtil
import com.bonepeople.android.starvault.ui.component.VaultSaveDialogState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class RecordDetailPageModel : ViewModel() {
    val uiState: MutableStateFlow<RecordDetailState> = MutableStateFlow(RecordDetailState.Default)
    private val mutableSaveDialogState = MutableStateFlow<VaultSaveDialogState>(VaultSaveDialogState.Hidden)
    val saveDialogState = mutableSaveDialogState.asStateFlow()
    private val _effect = Channel<RecordDetailEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private var initialized = false
    private var finishing = false
    var recordId: String = ""
        private set
    private var recordFields: List<VaultFieldInfo> = emptyList()

    init {
        viewModelScope.launchOnDefault {
            VaultChangeCommitter.saveState.collect { saveState -> onSaveStateChanged(saveState) }
        }
    }

    fun init(recordId: String) {
        if (initialized) return
        initialized = true
        this.recordId = recordId
        loadRecord()
    }

    fun dispatch(action: RecordDetailUserAction) {
        when (action) {
            RecordDetailUserAction.ClickTitle -> onTitleClicked()
            is RecordDetailUserAction.TitleUpdated -> onTitleUpdated(action.title)
            RecordDetailUserAction.ClickTags -> onTagsClicked()
            RecordDetailUserAction.ClickAddField -> onAddFieldClicked()
            RecordDetailUserAction.ClickSortFields -> onSortFieldsClicked()
            RecordDetailUserAction.FieldsSortClosed -> onFieldsSortClosed()
            is RecordDetailUserAction.FieldDefinitionSelected -> onFieldDefinitionSelected(action.definitionId)
            is RecordDetailUserAction.ClickField -> onFieldClicked(action.fieldId)
            is RecordDetailUserAction.ClickCopyField -> onCopyFieldClicked(action.fieldId)
            is RecordDetailUserAction.FieldSaved -> onFieldSaved(action.field)
            is RecordDetailUserAction.FieldDeleted -> onFieldDeleted(action.fieldId)
            is RecordDetailUserAction.TagsUpdated -> onTagsUpdated(action.tags)
            RecordDetailUserAction.ClickDelete -> onDeleteClicked()
            RecordDetailUserAction.ClickRetry -> onRetryClicked()
        }
    }

    private fun onTitleClicked() {
        if (!canEdit()) return
        viewModelScope.launchOnDefault {
            _effect.send(RecordDetailEffect.OpenNameEdit(recordId, uiState.value.title))
        }
    }

    private fun onTitleUpdated(title: String) {
        if (!canEdit() || title.isEmpty()) return
        uiState.update { it.copy(title = title) }
    }

    private fun onTagsClicked() {
        if (!canEdit()) return
        viewModelScope.launchOnDefault {
            _effect.send(RecordDetailEffect.OpenTagsEdit(uiState.value.tags))
        }
    }

    private fun onAddFieldClicked() {
        if (!canEdit()) return
        viewModelScope.launchOnDefault {
            _effect.send(RecordDetailEffect.OpenFieldsSelect(recordFields.map { it.definitionId }))
        }
    }

    private fun onSortFieldsClicked() {
        if (!canEdit() || recordFields.size < 2) return
        viewModelScope.launchOnDefault {
            _effect.send(RecordDetailEffect.OpenFieldsSort(recordId))
        }
    }

    private fun onFieldsSortClosed() {
        if (!canEdit()) return
        loadRecord()
    }

    private fun onFieldDefinitionSelected(definitionId: String) {
        if (!canEdit()) return
        if (definitionId.isEmpty()) return
        if (recordFields.any { it.definitionId == definitionId }) return
        if (VaultManager.findFieldDefinitionById(definitionId) == null) return
        viewModelScope.launchOnDefault {
            // TODO: StandardActivity.call会使用正在关闭的页面打开编辑页，添加延迟等待页面完全关闭后再调用，AndroidWidget1.7.7版本会解决
            delay(600)
            _effect.send(RecordDetailEffect.OpenFieldsEdit(VaultFieldInfo(definitionId = definitionId)))
        }
    }

    private fun onFieldClicked(fieldId: String) {
        if (!canEdit()) return
        val field = recordFields.firstOrNull { it.id == fieldId } ?: return
        viewModelScope.launchOnDefault {
            _effect.send(RecordDetailEffect.OpenFieldsEdit(field))
        }
    }

    private fun onCopyFieldClicked(fieldId: String) {
        val value = recordFields.firstOrNull { it.id == fieldId }?.snapshotList?.firstOrNull()?.value.orEmpty()
        if (value.isEmpty()) return
        viewModelScope.launchOnDefault {
            _effect.send(RecordDetailEffect.CopyValue(value))
        }
    }

    private fun onTagsUpdated(tags: List<VaultTagDefinitionInfo>) {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Hidden) return
        uiState.update { it.copy(tags = tags) }
    }

    private fun onFieldSaved(field: VaultFieldInfo) {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Hidden) return
        if (field.id.isEmpty() || field.snapshotList.isEmpty()) return
        if (VaultManager.findFieldDefinitionById(field.definitionId) == null) return
        val fieldExists = recordFields.any { it.id == field.id }
        recordFields = if (fieldExists) {
            recordFields.map { if (it.id == field.id) field else it }
        } else {
            recordFields + field
        }
        uiState.update { it.copy(fields = recordFields.map { item -> item.toStateField() }) }
    }

    private fun onDeleteClicked() {
        if (!canEdit()) return
        if (VaultManager.findRecordById(recordId) == null) return
        beginSave()
        viewModelScope.launchOnDefault {
            persistDelete(retry = false)
        }
    }

    private fun onFieldDeleted(fieldId: String) {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Hidden) return
        if (recordFields.none { it.id == fieldId }) return
        recordFields = recordFields.filterNot { it.id == fieldId }
        uiState.update { it.copy(fields = recordFields.map { item -> item.toStateField() }) }
    }

    private fun onRetryClicked() {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Failed) return
        beginSave()
        viewModelScope.launchOnDefault {
            persistDelete(retry = true)
        }
    }

    private fun canEdit(): Boolean {
        return !finishing && mutableSaveDialogState.value is VaultSaveDialogState.Hidden
    }

    private fun beginSave() {
        mutableSaveDialogState.value = VaultSaveDialogState.Saving(VaultStorageProgressStage.PREPARING_CANDIDATE)
    }

    private suspend fun persistDelete(retry: Boolean) {
        try {
            val result = if (retry) {
                VaultChangeCommitter.retry()
            } else {
                VaultChangeCommitter.commit { vault -> VaultManager.withoutRecord(vault, recordId) }
            }
            if (result == null) {
                finishFailedDelete("当前没有可重试的未保存内容，请返回后重新进入密码库。")
                return
            }
            if (VaultManager.findRecordById(recordId) != null) {
                finishFailedDelete("待删除的记录已失效，请返回后重新进入密码库。")
                return
            }
        } catch (exception: VaultStorageException) {
            finishFailedDelete(VaultSaveErrorUtil.message(exception))
            return
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: RuntimeException) {
            finishFailedDelete("删除记录时发生未知故障，请重试。")
            return
        }
        finishing = true
        mutableSaveDialogState.value = VaultSaveDialogState.Hidden
        _effect.send(RecordDetailEffect.FinishDeleted)
    }

    private fun finishFailedDelete(message: String) {
        mutableSaveDialogState.value = VaultSaveDialogState.Failed("记录尚未删除。$message")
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

    private fun loadRecord() {
        viewModelScope.launchOnDefault {
            uiState.update { it.copy(loading = true) }
            val record = VaultManager.findRecordById(recordId)
            if (record == null) {
                recordFields = emptyList()
                uiState.update { it.copy(loading = false, notFound = true) }
                return@launchOnDefault
            }
            recordFields = record.fieldList
            uiState.update {
                it.copy(
                    loading = false,
                    title = record.title,
                    tags = VaultManager.findTagDefinitionsByIds(record.tagDefinitionIdList),
                    fields = recordFields.map { field -> field.toStateField() },
                )
            }
        }
    }

    private fun VaultFieldInfo.toStateField(): RecordDetailState.Field {
        val current = snapshotList.firstOrNull()
        val definitionName = VaultManager.findFieldDefinitionById(definitionId)?.name.orEmpty()
        return RecordDetailState.Field(
            id = id,
            name = definitionName.ifEmpty { "未命名" },
            currentValue = current?.value.orEmpty(),
        )
    }
}