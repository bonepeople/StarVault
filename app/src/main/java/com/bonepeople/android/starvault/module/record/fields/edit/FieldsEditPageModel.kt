package com.bonepeople.android.starvault.module.record.fields.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultFieldInfo
import com.bonepeople.android.starvault.global.data.VaultFieldSnapshotInfo
import com.bonepeople.android.starvault.global.data.VaultInfo
import com.bonepeople.android.starvault.global.storage.VaultChangeCommitter
import com.bonepeople.android.starvault.global.storage.VaultSaveState
import com.bonepeople.android.starvault.global.storage.VaultStorageException
import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage
import com.bonepeople.android.starvault.global.util.VaultSaveErrorUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

class FieldsEditPageModel : ViewModel() {
    val uiState: MutableStateFlow<FieldsEditState> = MutableStateFlow(FieldsEditState.Default)
    private val _effect = Channel<FieldsEditEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private var initialized = false
    private var finishing = false
    private var recordId: String = ""
    private var initialField: VaultFieldInfo = VaultFieldInfo()
    private var pendingChange: PendingChange? = null

    init {
        viewModelScope.launchOnDefault {
            VaultChangeCommitter.saveState.collect { saveState -> onSaveStateChanged(saveState) }
        }
    }

    fun init(recordId: String, field: VaultFieldInfo) {
        if (initialized) return
        if (recordId.isEmpty()) return
        val definition = VaultManager.findFieldDefinitionById(field.definitionId) ?: return
        initialized = true
        this.recordId = recordId
        initialField = field
        val current = field.snapshotList.firstOrNull()
        uiState.update {
            it.copy(
                id = field.id,
                name = definition.name,
                description = definition.description,
                value = current?.value.orEmpty(),
                history = field.snapshotList.drop(1).map { snapshot ->
                    FieldsEditState.HistoryItem(
                        value = snapshot.value,
                        createTimestamp = snapshot.createTimestamp,
                    )
                },
            )
        }
        viewModelScope.launchOnDefault {
            _effect.send(FieldsEditEffect.RequestFocus(FieldsEditEffect.FocusTarget.Value))
        }
    }

    fun dispatch(action: FieldsEditUserAction) {
        when (action) {
            is FieldsEditUserAction.UpdateValue -> onValueUpdated(action.value)
            FieldsEditUserAction.ClickConfirm -> onConfirmClicked()
            FieldsEditUserAction.ClickDelete -> onDeleteClicked()
            FieldsEditUserAction.ClickRetry -> onRetryClicked()
        }
    }

    private fun onValueUpdated(value: String) {
        if (!canEdit()) return
        uiState.update { it.copy(value = value, valueError = "") }
    }

    private fun onConfirmClicked() {
        if (!canEdit()) return
        val value = uiState.value.value.trim()
        val valueError = if (value.isEmpty()) "请输入内容" else ""
        if (valueError.isNotEmpty()) {
            uiState.update { it.copy(valueError = valueError) }
            return
        }
        val current = initialField.snapshotList.firstOrNull()
        val snapshotList = if (current != null && current.value == value) {
            initialField.snapshotList
        } else {
            val snapshot = VaultFieldSnapshotInfo(value = value, createTimestamp = System.currentTimeMillis())
            listOf(snapshot) + initialField.snapshotList
        }
        val field = VaultFieldInfo(
            id = uiState.value.id.ifEmpty { UUID.randomUUID().toString() },
            definitionId = initialField.definitionId,
            snapshotList = snapshotList,
        )
        if (field == initialField) {
            finishing = true
            finishSaved(field)
            return
        }
        uiState.update {
            it.copy(
                id = field.id,
                value = field.snapshotList.first().value,
                history = field.snapshotList.drop(1).map { snapshot ->
                    FieldsEditState.HistoryItem(value = snapshot.value, createTimestamp = snapshot.createTimestamp)
                },
            )
        }
        pendingChange = PendingChange.Save(field)
        beginSave()
        persistChange(retry = false) { vault -> VaultManager.withSavedRecordField(vault, recordId, field) }
    }

    private fun onDeleteClicked() {
        if (!canEdit()) return
        val fieldId = uiState.value.id
        if (fieldId.isEmpty()) return
        pendingChange = PendingChange.Delete(fieldId)
        beginSave()
        persistChange(retry = false) { vault -> VaultManager.withoutRecordField(vault, recordId, fieldId) }
    }

    private fun onRetryClicked() {
        if (uiState.value.saving || uiState.value.saveError.isEmpty() || pendingChange == null) return
        beginSave()
        persistChange(retry = true)
    }

    private fun canEdit(): Boolean {
        return !finishing && !uiState.value.saving && uiState.value.saveError.isEmpty()
    }

    private fun beginSave() {
        uiState.update { it.copy(saving = true, progress = FieldsEditState.Progress.PREPARING, valueError = "", saveError = "") }
    }

    private fun persistChange(retry: Boolean, change: ((VaultInfo) -> VaultInfo)? = null) {
        viewModelScope.launchOnDefault {
            val pending = pendingChange ?: return@launchOnDefault
            try {
                val result = if (retry) VaultChangeCommitter.retry() else VaultChangeCommitter.commit(checkNotNull(change))
                if (result == null) {
                    finishFailedSave("当前没有可重试的未保存内容，请返回后重新进入密码库。")
                    return@launchOnDefault
                }
                val savedRecord = VaultManager.findRecordById(recordId)
                val changeApplied = when (pending) {
                    is PendingChange.Save -> savedRecord?.fieldList?.any { it == pending.field } == true
                    is PendingChange.Delete -> savedRecord?.fieldList?.none { it.id == pending.fieldId } == true
                }
                if (!changeApplied) {
                    finishFailedSave("待保存的信息项已失效，请返回记录详情后重试。")
                    return@launchOnDefault
                }
            } catch (exception: VaultStorageException) {
                finishFailedSave(VaultSaveErrorUtil.message(exception))
                return@launchOnDefault
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedSave("保存信息项时发生未知故障，请重试。")
                return@launchOnDefault
            }
            finishing = true
            pendingChange = null
            uiState.update { it.copy(saving = false, progress = null, saveError = "") }
            when (pending) {
                is PendingChange.Save -> finishSaved(pending.field)
                is PendingChange.Delete -> _effect.send(FieldsEditEffect.FinishDeleted(pending.fieldId))
            }
        }
    }

    private fun finishSaved(field: VaultFieldInfo) {
        viewModelScope.launchOnDefault {
            _effect.send(FieldsEditEffect.FinishSaved(field))
        }
    }

    private fun finishFailedSave(message: String) {
        val prefix = when (pendingChange) {
            is PendingChange.Delete -> "信息项尚未删除。"
            is PendingChange.Save,
            null -> "信息项变更尚未保存。"
        }
        uiState.update { it.copy(saving = false, progress = null, saveError = "$prefix$message") }
    }

    private fun onSaveStateChanged(saveState: VaultSaveState) {
        if (!uiState.value.saving) return
        val progress = when (saveState) {
            VaultSaveState.Idle,
            is VaultSaveState.Saved,
            is VaultSaveState.SaveFailed -> return

            VaultSaveState.Pending -> FieldsEditState.Progress.PREPARING
            is VaultSaveState.Saving -> when (saveState.stage) {
                VaultStorageProgressStage.PREPARING_CANDIDATE -> FieldsEditState.Progress.PREPARING
                VaultStorageProgressStage.WRITING_TARGET -> FieldsEditState.Progress.WRITING
                VaultStorageProgressStage.VERIFYING_READ_BACK -> FieldsEditState.Progress.VERIFYING
                VaultStorageProgressStage.COMMIT_COMPLETE -> FieldsEditState.Progress.FINALIZING
            }
        }
        uiState.update { state -> if (state.saving) state.copy(progress = progress) else state }
    }

    private sealed interface PendingChange {
        data class Save(val field: VaultFieldInfo) : PendingChange
        data class Delete(val fieldId: String) : PendingChange
    }
}