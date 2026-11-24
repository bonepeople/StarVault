package com.bonepeople.android.starvault.ui.component

import kotlinx.coroutines.flow.StateFlow

interface VaultSaveDialogHost {
    val saveDialogState: StateFlow<VaultSaveDialogState>

    fun retrySave()

    fun exitAfterSaveFailure()
}