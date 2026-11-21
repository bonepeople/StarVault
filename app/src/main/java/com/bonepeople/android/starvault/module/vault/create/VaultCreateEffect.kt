package com.bonepeople.android.starvault.module.vault.create

sealed interface VaultCreateEffect {
    data class RequestCreateDocument(val suggestedFileName: String) : VaultCreateEffect

    object CompleteSuccessfully : VaultCreateEffect
}