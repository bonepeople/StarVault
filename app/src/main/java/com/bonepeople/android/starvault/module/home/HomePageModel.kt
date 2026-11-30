package com.bonepeople.android.starvault.module.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.storage.VaultRecentMetadataInfo
import com.bonepeople.android.starvault.global.storage.VaultRecentMetadataStorage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class HomePageModel : ViewModel() {
    val uiState: MutableStateFlow<HomeState> = MutableStateFlow(HomeState.Default)
    private val _effect = Channel<HomeEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private val recentMetadataStorage = VaultRecentMetadataStorage()
    private var initialized = false
    private var recentMetadata: VaultRecentMetadataInfo? = null

    fun init(openRecentVault: Boolean = false) {
        if (initialized) return
        initialized = true
        viewModelScope.launchOnDefault {
            recentMetadata = recentMetadataStorage.load()?.takeIf { it.displayName.isNotEmpty() }
            uiState.update {
                it.copy(
                    loading = false,
                    recentVaultDisplayName = recentMetadata?.displayName.orEmpty(),
                )
            }
            if (openRecentVault) recentMetadata?.let { _effect.send(HomeEffect.NavigateToOpen(it.uri, it.displayName)) }
        }
    }

    fun dispatch(action: HomeUserAction) {
        when (action) {
            HomeUserAction.ClickCreate -> createVault()
            HomeUserAction.ClickOpenRecent -> openRecentVault()
            HomeUserAction.ClickOpenOther -> openOtherVault()
            HomeUserAction.ClickTest -> _effect.trySend(HomeEffect.NavigateToTest)
        }
    }

    private fun createVault() {
        if (uiState.value.requestingFile) return
        _effect.trySend(HomeEffect.NavigateToCreate)
    }

    private fun openRecentVault() {
        if (uiState.value.requestingFile) return
        val metadata = recentMetadata ?: return
        _effect.trySend(HomeEffect.NavigateToOpen(metadata.uri, metadata.displayName))
    }

    private fun openOtherVault() {
        if (uiState.value.requestingFile) return
        uiState.update { it.copy(requestingFile = true, fileError = "") }
        _effect.trySend(HomeEffect.RequestOpenDocument)
    }

    fun onOpenDocumentResult(uri: Uri?) {
        if (uri == null) {
            uiState.update { it.copy(requestingFile = false) }
            return
        }
        uiState.update { it.copy(requestingFile = false, fileError = "") }
        _effect.trySend(HomeEffect.NavigateToOpen(uri, ""))
    }

    fun onOpenDocumentLaunchFailed() {
        if (!uiState.value.requestingFile) return
        uiState.update {
            it.copy(
                requestingFile = false,
                fileError = "无法打开系统文件选择器，请稍后重试。",
            )
        }
    }
}