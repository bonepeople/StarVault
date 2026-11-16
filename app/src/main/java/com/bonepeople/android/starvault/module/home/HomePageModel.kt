package com.bonepeople.android.starvault.module.home

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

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
        _effect.trySend(HomeEffect.ShowOpenUnavailable)
    }
}