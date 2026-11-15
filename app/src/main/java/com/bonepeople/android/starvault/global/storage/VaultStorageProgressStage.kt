package com.bonepeople.android.starvault.global.storage

enum class VaultStorageProgressStage {
    PREPARING_CANDIDATE,
    WRITING_TARGET,
    VERIFYING_READ_BACK,
    COMMIT_COMPLETE,
}