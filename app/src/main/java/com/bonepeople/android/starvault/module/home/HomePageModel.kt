package com.bonepeople.android.starvault.module.home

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

    fun init() {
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
        _effect.trySend(HomeEffect.NavigateToCreate)
    }

    private fun openRecentVault() {
        val metadata = recentMetadata ?: return
        _effect.trySend(HomeEffect.NavigateToOpen(metadata.uri, metadata.displayName))
    }

    private fun openOtherVault() {
        _effect.trySend(HomeEffect.NavigateToOpen(null, ""))
    }
}