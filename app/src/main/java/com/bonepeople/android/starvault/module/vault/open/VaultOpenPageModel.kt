package com.bonepeople.android.starvault.module.vault.open

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.storage.VaultStorage
import com.bonepeople.android.starvault.global.storage.VaultStorageException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class VaultOpenPageModel(application: Application) : AndroidViewModel(application) {
    val uiState: MutableStateFlow<VaultOpenState> = MutableStateFlow(VaultOpenState.Default)
    private val _effect = Channel<VaultOpenEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private val contentResolver = application.applicationContext.contentResolver
    private val vaultStorage = VaultStorage(application)
    private var initialized = false
    private var selectedUri: Uri? = null

    fun init(uri: Uri, displayName: String) {
        if (initialized) return
        initialized = true
        selectedUri = uri
        uiState.value = VaultOpenState(selectedFileName = displayName)
        if (displayName.isEmpty()) loadDisplayName(uri)
    }

    fun dispatch(action: VaultOpenUserAction) {
        when (action) {
            is VaultOpenUserAction.UpdatePassword -> updatePassword(action.password)
            VaultOpenUserAction.ClickOpen -> openVault()
        }
    }

    private fun updatePassword(password: String) {
        if (uiState.value.busy) return
        uiState.update { it.copy(password = password, passwordError = "", openError = "") }
    }

    private fun openVault() {
        val currentState = uiState.value
        if (currentState.busy) return
        if (currentState.password.isEmpty()) {
            uiState.update { it.copy(passwordError = "请输入主密码", openError = "") }
            return
        }
        val uri = selectedUri
        if (uri == null) {
            uiState.update { it.copy(password = "", passwordError = "", openError = "打开状态已失效，请返回首页重新选择文件。") }
            return
        }

        val password = currentState.password.toCharArray()
        uiState.update { it.copy(passwordError = "", opening = true, openError = "") }
        viewModelScope.launchOnDefault {
            try {
                vaultStorage.open(uri, password)
            } catch (exception: VaultStorageException) {
                finishFailedOpen(openFailureMessage(exception))
                return@launchOnDefault
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedOpen("打开密码库时发生未知故障，请重试。")
                return@launchOnDefault
            } finally {
                password.fill('\u0000')
            }
            uiState.update { it.copy(password = "", passwordError = "", opening = false, navigating = true, openError = "") }
            _effect.send(VaultOpenEffect.CompleteSuccessfully)
        }
    }

    private fun finishFailedOpen(failureMessage: String) {
        uiState.update { it.copy(password = "", passwordError = "", opening = false, navigating = false, openError = failureMessage) }
    }

    private fun openFailureMessage(exception: VaultStorageException): String {
        return when (exception) {
            is VaultStorageException.AuthenticationFailed ->
                "主密码错误或文件完整性验证失败，请重新输入主密码。"

            is VaultStorageException.InvalidFile ->
                "密码库文件无效，请返回首页选择其他文件。"

            is VaultStorageException.Unsupported ->
                "当前版本不支持此密码库的格式或加密方式。"

            is VaultStorageException.ResourceLimitExceeded ->
                "密码库文件或解密内容超出安全限制，无法打开。"

            is VaultStorageException.IoFailure ->
                "无法读取密码库文件，请确认文件服务连接正常且授权有效，或返回首页重新选择文件。"
        }
    }

    private fun loadDisplayName(uri: Uri) {
        viewModelScope.launchOnDefault {
            val displayName = queryDisplayName(uri)
            coroutineContext.ensureActive()
            if (selectedUri != uri) return@launchOnDefault
            uiState.update { it.copy(selectedFileName = displayName) }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        return try {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use ""
                val columnIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (columnIndex < 0) return@use ""
                cursor.getString(columnIndex).orEmpty()
            }.orEmpty()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            ""
        }
    }
}