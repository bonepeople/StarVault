package com.bonepeople.android.starvault.module.record.fields.definition.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultFieldDefinitionInfo
import com.bonepeople.android.starvault.global.storage.VaultChangeCommitter
import com.bonepeople.android.starvault.global.storage.VaultOperationStage
import com.bonepeople.android.starvault.global.storage.VaultSaveState
import com.bonepeople.android.starvault.global.storage.VaultStorageException
import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage
import com.bonepeople.android.starvault.global.util.FieldDefinitionUtil
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class FieldDefinitionEditPageModel : ViewModel() {
    val uiState: MutableStateFlow<FieldDefinitionEditState> = MutableStateFlow(FieldDefinitionEditState.Default)
    private val _effect = Channel<FieldDefinitionEditEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private var initialized = false
    private var pendingDefinition: VaultFieldDefinitionInfo? = null

    init {
        viewModelScope.launchOnDefault {
            VaultChangeCommitter.saveState.collect { saveState -> onSaveStateChanged(saveState) }
        }
    }

    fun init(definitionId: String) {
        if (initialized) return
        initialized = true
        if (definitionId.isEmpty()) return
        val definition = VaultManager.findFieldDefinitionById(definitionId) ?: return
        uiState.update {
            it.copy(
                name = definition.name,
                description = definition.description,
            )
        }
    }

    fun dispatch(action: FieldDefinitionEditUserAction) {
        when (action) {
            is FieldDefinitionEditUserAction.UpdateName -> onNameUpdated(action.name)
            is FieldDefinitionEditUserAction.UpdateDescription -> onDescriptionUpdated(action.description)
            FieldDefinitionEditUserAction.ClickConfirm -> onConfirmClicked()
            FieldDefinitionEditUserAction.ClickRetry -> onRetryClicked()
        }
    }

    private fun onNameUpdated(name: String) {
        if (uiState.value.saving || uiState.value.saveError.isNotEmpty()) return
        uiState.update { it.copy(name = name, nameError = "") }
    }

    private fun onDescriptionUpdated(description: String) {
        if (uiState.value.saving || uiState.value.saveError.isNotEmpty()) return
        uiState.update { it.copy(description = description) }
    }

    private fun onConfirmClicked() {
        if (uiState.value.saving || uiState.value.saveError.isNotEmpty()) return
        val name = uiState.value.name.trim()
        val description = uiState.value.description
        val normalizedName = FieldDefinitionUtil.normalizeName(name)
        val nameError = when {
            name.isEmpty() -> "请输入信息类型名称"
            VaultManager.currentVault.fieldDefinitionList.any { FieldDefinitionUtil.normalizeName(it.name) == normalizedName } -> {
                "信息类型名称已存在"
            }

            else -> ""
        }
        if (nameError.isNotEmpty()) {
            uiState.update { it.copy(nameError = nameError) }
            return
        }
        val definition = VaultFieldDefinitionInfo(id = UUID.randomUUID().toString(), name = name, description = description.trim())
        pendingDefinition = definition
        beginSave()
        saveDefinition(definition, retry = false)
    }

    private fun onRetryClicked() {
        if (uiState.value.saving || uiState.value.saveError.isEmpty()) return
        val definition = pendingDefinition ?: return
        beginSave()
        saveDefinition(definition, retry = true)
    }

    private fun beginSave() {
        uiState.update { it.copy(saving = true, progress = FieldDefinitionEditState.Progress.PREPARING, nameError = "", saveError = "") }
    }

    private fun saveDefinition(definition: VaultFieldDefinitionInfo, retry: Boolean) {
        viewModelScope.launchOnDefault {
            try {
                val result = if (retry) {
                    VaultChangeCommitter.retry()
                } else {
                    VaultChangeCommitter.commit { vault -> vault.copy(fieldDefinitionList = vault.fieldDefinitionList + definition) }
                }
                if (result == null) {
                    finishFailedSave("当前没有可重试的未保存内容，请返回后重新进入密码库。")
                    return@launchOnDefault
                }
                if (VaultManager.findFieldDefinitionById(definition.id) == null) {
                    finishFailedSave("待保存的信息类型已失效，请返回后重新创建。")
                    return@launchOnDefault
                }
            } catch (exception: VaultStorageException) {
                finishFailedSave(saveFailureMessage(exception))
                return@launchOnDefault
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedSave("保存信息类型时发生未知故障，请重试。")
                return@launchOnDefault
            }
            pendingDefinition = null
            uiState.update { it.copy(saving = false, progress = null, saveError = "") }
            _effect.send(FieldDefinitionEditEffect.FinishCreated(definition.id))
        }
    }

    private fun finishFailedSave(message: String) {
        uiState.update { it.copy(saving = false, progress = null, saveError = "信息类型尚未保存。$message") }
    }

    private fun onSaveStateChanged(saveState: VaultSaveState) {
        if (!uiState.value.saving) return
        val progress = when (saveState) {
            VaultSaveState.Idle,
            is VaultSaveState.Saved,
            is VaultSaveState.SaveFailed -> return

            VaultSaveState.Pending -> FieldDefinitionEditState.Progress.PREPARING
            is VaultSaveState.Saving -> when (saveState.stage) {
                VaultStorageProgressStage.PREPARING_CANDIDATE -> FieldDefinitionEditState.Progress.PREPARING
                VaultStorageProgressStage.WRITING_TARGET -> FieldDefinitionEditState.Progress.WRITING
                VaultStorageProgressStage.VERIFYING_READ_BACK -> FieldDefinitionEditState.Progress.VERIFYING
                VaultStorageProgressStage.COMMIT_COMPLETE -> FieldDefinitionEditState.Progress.FINALIZING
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