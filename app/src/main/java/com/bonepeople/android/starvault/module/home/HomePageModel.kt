package com.bonepeople.android.starvault.module.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class HomePageModel : ViewModel() {
    val uiState: MutableStateFlow<HomeState> = MutableStateFlow(HomeState.Default)
    private val _effect = Channel<HomeEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private var initialized = false

    fun init() {
        if (initialized) return
        initialized = true
    }

    fun dispatch(action: HomeUserAction) {
        when (action) {
            HomeUserAction.ClickCreate -> createVault()
            HomeUserAction.ClickOpen -> openVault()
            HomeUserAction.ClickTest -> _effect.trySend(HomeEffect.NavigateToTest)
        }
    }

    fun createVault() {
        _effect.trySend(HomeEffect.NavigateToCreate)
    }

    fun openVault() {
        viewModelScope.launchOnDefault {
            uiState.update { it.copy(loading = true) }
            VaultManager.generateFakeVault()
            delay(500)
            uiState.update { it.copy(loading = false) }
            _effect.send(HomeEffect.NavigateToRecordList)
        }
    }
}