package com.bonepeople.android.starvault.module.vault.open

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class VaultOpenPageModel(application: Application) : AndroidViewModel(application) {
    val uiState: MutableStateFlow<VaultOpenState> = MutableStateFlow(VaultOpenState.Default)
    private val contentResolver = application.applicationContext.contentResolver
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
            VaultOpenUserAction.ClickOpen -> validateForm()
        }
    }

    private fun updatePassword(password: String) {
        uiState.update { it.copy(password = password, passwordError = "") }
    }

    private fun validateForm() {
        val currentState = uiState.value
        uiState.update {
            it.copy(passwordError = if (currentState.password.isEmpty()) "请输入主密码" else "")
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