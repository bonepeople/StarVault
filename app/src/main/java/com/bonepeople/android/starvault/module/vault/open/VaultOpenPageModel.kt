package com.bonepeople.android.starvault.module.vault.open

import android.net.Uri
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class VaultOpenPageModel : ViewModel() {
    val uiState: MutableStateFlow<VaultOpenState> = MutableStateFlow(VaultOpenState.Default)
    private var initialized = false
    private var selectedUri: Uri? = null

    fun init(recentUri: Uri?, recentDisplayName: String) {
        if (initialized) return
        initialized = true
        if (recentUri == null || recentDisplayName.isEmpty()) return
        selectedUri = recentUri
        uiState.value = VaultOpenState(selectedFileName = recentDisplayName)
    }
}