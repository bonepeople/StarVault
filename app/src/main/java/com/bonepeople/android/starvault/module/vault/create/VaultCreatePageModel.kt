package com.bonepeople.android.starvault.module.vault.create

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.storage.VaultOperationStage
import com.bonepeople.android.starvault.global.storage.VaultStorage
import com.bonepeople.android.starvault.global.storage.VaultStorageException
import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class VaultCreatePageModel(application: Application) : AndroidViewModel(application) {
    val uiState: MutableStateFlow<VaultCreateState> = MutableStateFlow(VaultCreateState.Default)
    private val _effect = Channel<VaultCreateEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private val vaultStorage = VaultStorage(application)

    fun dispatch(action: VaultCreateUserAction) {
        when (action) {
            is VaultCreateUserAction.UpdateName -> updateName(action.name)
            is VaultCreateUserAction.UpdatePassword -> updatePassword(action.password)
            is VaultCreateUserAction.UpdateConfirmPassword -> updateConfirmPassword(action.password)
            VaultCreateUserAction.ClickContinue -> requestCreateDocument()
        }
    }

    private fun updateName(name: String) {
        if (uiState.value.busy) return
        uiState.update { it.copy(name = name, nameError = "", creationError = "") }
    }

    private fun updatePassword(password: String) {
        if (uiState.value.busy) return
        uiState.update {
            it.copy(
                password = password,
                passwordError = "",
                confirmPasswordError = "",
                creationError = "",
            )
        }
    }

    private fun updateConfirmPassword(password: String) {
        if (uiState.value.busy) return
        uiState.update {
            it.copy(
                confirmPassword = password,
                confirmPasswordError = "",
                creationError = "",
            )
        }
    }

    private fun requestCreateDocument() {
        val currentState = uiState.value
        if (currentState.busy) return

        val trimmedName = currentState.name.trim()
        val nameError = if (trimmedName.isEmpty()) "请输入密码库名称" else ""
        val passwordError = if (currentState.password.isEmpty()) "请输入主密码" else ""
        val confirmPasswordError = when {
            currentState.password.isEmpty() -> ""
            currentState.password != currentState.confirmPassword -> "两次输入的主密码不一致"
            else -> ""
        }
        if (nameError.isNotEmpty() || passwordError.isNotEmpty() || confirmPasswordError.isNotEmpty()) {
            uiState.update {
                it.copy(
                    nameError = nameError,
                    passwordError = passwordError,
                    confirmPasswordError = confirmPasswordError,
                )
            }
            return
        }

        uiState.update {
            it.copy(
                name = trimmedName,
                nameError = "",
                passwordError = "",
                confirmPasswordError = "",
                requestingFile = true,
                creationError = "",
            )
        }
        _effect.trySend(VaultCreateEffect.RequestCreateDocument(suggestedFileName(trimmedName)))
    }

    fun onCreateDocumentResult(uri: Uri?) {
        val currentState = uiState.value
        if (!currentState.requestingFile) return
        if (uri == null) {
            uiState.update { it.copy(requestingFile = false) }
            return
        }
        if (currentState.name.isEmpty() || currentState.password.isEmpty()) {
            finishFailedCreation("创建状态已失效，请重新输入后再试。")
            return
        }

        val vaultName = currentState.name
        val password = currentState.password.toCharArray()
        uiState.update {
            it.copy(
                requestingFile = false,
                progress = VaultCreateState.Progress.PREPARING,
                creationError = "",
            )
        }
        viewModelScope.launchOnDefault {
            try {
                vaultStorage.create(
                    uri = uri,
                    vaultName = vaultName,
                    password = password,
                    onProgress = ::updateProgress,
                )
            } catch (exception: VaultStorageException) {
                finishFailedCreation(creationFailureMessage(exception))
                return@launchOnDefault
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedCreation("创建密码库时发生未知故障，请重试。")
                return@launchOnDefault
            } finally {
                password.fill('\u0000')
            }
            uiState.update {
                it.copy(
                    password = "",
                    confirmPassword = "",
                    progress = null,
                    navigating = true,
                )
            }
            _effect.send(VaultCreateEffect.NavigateToRecordList)
        }
    }

    fun onCreateDocumentLaunchFailed() {
        if (!uiState.value.requestingFile) return
        uiState.update {
            it.copy(
                requestingFile = false,
                creationError = "无法打开系统文件创建器，请稍后重试。",
            )
        }
    }

    private fun finishFailedCreation(failureMessage: String) {
        uiState.update {
            it.copy(
                requestingFile = false,
                progress = null,
                creationError = "$failureMessage 原保存位置可能留有未完成文件，请手动删除后再试。",
            )
        }
    }

    private fun creationFailureMessage(exception: VaultStorageException): String {
        return when (exception) {
            is VaultStorageException.IoFailure -> when (exception.stage) {
                VaultOperationStage.SAVE,
                VaultOperationStage.RECOVER ->
                    "无法写入所选位置，请确认文件服务连接正常、授权有效且空间充足，或更换位置重试。"

                VaultOperationStage.VERIFY ->
                    "文件写入后无法完整读回，请检查文件服务连接和授权，或更换位置重试。"

                VaultOperationStage.OPEN ->
                    "无法读取创建后的文件，请重新授权或更换保存位置。"
            }

            is VaultStorageException.InvalidFile,
            is VaultStorageException.AuthenticationFailed ->
                "创建后的文件未通过完整性验证，请更换保存位置后重试。"

            is VaultStorageException.Unsupported ->
                "当前文件服务无法完成密码库验证，请更换保存位置。"

            is VaultStorageException.ResourceLimitExceeded ->
                "创建数据超出安全限制，请返回后重试。"
        }
    }

    private fun updateProgress(stage: VaultStorageProgressStage) {
        val progress = when (stage) {
            VaultStorageProgressStage.PREPARING_CANDIDATE -> VaultCreateState.Progress.PREPARING
            VaultStorageProgressStage.WRITING_TARGET -> VaultCreateState.Progress.WRITING
            VaultStorageProgressStage.VERIFYING_READ_BACK -> VaultCreateState.Progress.VERIFYING
            VaultStorageProgressStage.COMMIT_COMPLETE -> return
        }
        uiState.update { it.copy(progress = progress) }
    }

    private fun suggestedFileName(vaultName: String): String {
        val sanitizedName = vaultName
            .filterNot { character ->
                Character.isISOControl(character) || character in INVALID_FILE_NAME_CHARACTERS
            }
            .trim()
            .trimEnd('.')
            .ifEmpty { DEFAULT_FILE_NAME }
        return "$sanitizedName$FILE_EXTENSION"
    }

    companion object {
        private const val DEFAULT_FILE_NAME = "StarVault"
        private const val FILE_EXTENSION = ".starvault"
        private const val INVALID_FILE_NAME_CHARACTERS = "/\\:*?\"<>|"
    }
}