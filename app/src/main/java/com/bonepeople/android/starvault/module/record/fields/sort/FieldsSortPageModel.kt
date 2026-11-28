package com.bonepeople.android.starvault.module.record.fields.sort

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultFieldInfo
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

class FieldsSortPageModel : ViewModel() {
    val uiState: MutableStateFlow<FieldsSortState> = MutableStateFlow(FieldsSortState.Default)
    private val mutableSaveDialogState = MutableStateFlow<VaultSaveDialogState>(VaultSaveDialogState.Hidden)
    val saveDialogState = mutableSaveDialogState.asStateFlow()
    private val _effect = Channel<FieldsSortEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private var initialized = false
    private var finishing = false
    private var recordId: String = ""
    private var initialFieldIds: List<String> = emptyList()
    private var pendingFieldIds: List<String>? = null

    init {
        viewModelScope.launchOnDefault {
            VaultChangeCommitter.saveState.collect { saveState -> onSaveStateChanged(saveState) }
        }
    }

    fun init(recordId: String) {
        if (initialized) return
        initialized = true
        this.recordId = recordId
        loadFields()
    }

    fun dispatch(action: FieldsSortUserAction) {
        when (action) {
            is FieldsSortUserAction.MoveField -> onFieldMoved(action.from, action.to)
            FieldsSortUserAction.ClickConfirm -> onConfirmClicked()
            FieldsSortUserAction.ClickRetry -> onRetryClicked()
        }
    }

    private fun onFieldMoved(from: Int, to: Int) {
        if (!canEdit()) return
        uiState.update { state ->
            if (from !in state.items.indices || to !in state.items.indices || from == to) return@update state
            state.copy(items = state.items.toMutableList().apply { add(to, removeAt(from)) })
        }
    }

    private fun onConfirmClicked() {
        if (!canEdit()) return
        val fieldIds = uiState.value.items.map { it.id }
        if (fieldIds == initialFieldIds) {
            finishing = true
            finish(saved = false)
            return
        }
        pendingFieldIds = fieldIds
        beginSave()
        persistOrder(retry = false)
    }

    private fun onRetryClicked() {
        if (mutableSaveDialogState.value !is VaultSaveDialogState.Failed || pendingFieldIds == null) return
        beginSave()
        persistOrder(retry = true)
    }

    private fun canEdit(): Boolean {
        return !finishing && !uiState.value.loading && !uiState.value.notFound && mutableSaveDialogState.value is VaultSaveDialogState.Hidden
    }

    private fun beginSave() {
        mutableSaveDialogState.value = VaultSaveDialogState.Saving(VaultStorageProgressStage.PREPARING_CANDIDATE)
    }

    private fun persistOrder(retry: Boolean) {
        viewModelScope.launchOnDefault {
            val fieldIds = pendingFieldIds ?: return@launchOnDefault
            try {
                val result = if (retry) {
                    VaultChangeCommitter.retry()
                } else {
                    VaultChangeCommitter.commit { vault -> VaultManager.withReorderedRecordFields(vault, recordId, fieldIds) }
                }
                if (result == null) {
                    finishFailedSave("当前没有可重试的未保存内容，请返回后重新进入密码库。")
                    return@launchOnDefault
                }
                if (VaultManager.findRecordById(recordId)?.fieldList?.map { it.id } != fieldIds) {
                    finishFailedSave("待保存的记录或信息项已失效，请返回记录详情后重试。")
                    return@launchOnDefault
                }
            } catch (exception: VaultStorageException) {
                finishFailedSave(VaultSaveErrorUtil.message(exception))
                return@launchOnDefault
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedSave("保存信息项顺序时发生未知故障，请重试。")
                return@launchOnDefault
            }
            finishing = true
            initialFieldIds = fieldIds
            pendingFieldIds = null
            mutableSaveDialogState.value = VaultSaveDialogState.Hidden
            _effect.send(FieldsSortEffect.Finish(saved = true))
        }
    }

    private fun finish(saved: Boolean) {
        viewModelScope.launchOnDefault {
            _effect.send(FieldsSortEffect.Finish(saved))
        }
    }

    private fun finishFailedSave(message: String) {
        mutableSaveDialogState.value = VaultSaveDialogState.Failed("信息项顺序尚未保存。$message")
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

    private fun loadFields() {
        viewModelScope.launchOnDefault {
            uiState.update { it.copy(loading = true) }
            val record = VaultManager.findRecordById(recordId)
            if (record == null) {
                initialFieldIds = emptyList()
                uiState.update { it.copy(loading = false, notFound = true, items = emptyList()) }
                return@launchOnDefault
            }
            initialFieldIds = record.fieldList.map { it.id }
            uiState.update { it.copy(loading = false, notFound = false, items = record.fieldList.map { field -> field.toStateItem() }) }
        }
    }

    private fun VaultFieldInfo.toStateItem(): FieldsSortState.Item {
        val definitionName = VaultManager.findFieldDefinitionById(definitionId)?.name.orEmpty()
        return FieldsSortState.Item(id = id, name = definitionName.ifEmpty { "未命名" })
    }
}