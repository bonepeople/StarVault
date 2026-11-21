package com.bonepeople.android.starvault.global.storage

sealed interface VaultSaveState {
    object Idle : VaultSaveState

    object Pending : VaultSaveState

    data class Saving(val stage: VaultStorageProgressStage) : VaultSaveState

    data class Saved(val revision: Long) : VaultSaveState

    data class SaveFailed(val error: VaultStorageException) : VaultSaveState
}