package com.bonepeople.android.starvault.module.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.util.DataUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class GuidePageModel : ViewModel() {
    val uiState: MutableStateFlow<GuideState> = MutableStateFlow(GuideState.Default)
    private val _effect = Channel<GuideEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()

    fun dispatch(action: GuideUserAction) {
        when (action) {
            GuideUserAction.ClickContinue -> completeGuide()
        }
    }

    private fun completeGuide() {
        if (uiState.value.completing) return
        uiState.update { it.copy(completing = true, error = "") }
        viewModelScope.launchOnDefault {
            try {
                DataUtil.appStart.putBoolean(DataUtil.Key.AppStart.HAS_VIEWED_GUIDE, true)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                uiState.update { it.copy(completing = false, error = "无法保存首次使用设置，请重试。") }
                return@launchOnDefault
            }
            _effect.send(GuideEffect.NavigateToHome)
        }
    }
}