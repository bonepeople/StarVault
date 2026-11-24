package com.bonepeople.android.starvault.ui.component

import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage

sealed interface VaultSaveDialogState {
    object Hidden : VaultSaveDialogState

    data class Saving(val stage: VaultStorageProgressStage) : VaultSaveDialogState

    data class Failed(val message: String) : VaultSaveDialogState
}