package com.bonepeople.android.starvault.module.vault.open

data class VaultOpenState(
    val selectedFileName: String = "",
) {
    @Suppress("unused")
    object Preview {
        val Normal = VaultOpenState()

        val RecentSelected = VaultOpenState(selectedFileName = "个人密码库.starvault")
    }

    companion object {
        val Default = VaultOpenState()
    }
}