package com.bonepeople.android.starvault.module.vault.open

sealed interface VaultOpenEffect {
    object CompleteSuccessfully : VaultOpenEffect
}