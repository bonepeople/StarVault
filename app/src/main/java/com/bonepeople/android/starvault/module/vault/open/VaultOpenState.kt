package com.bonepeople.android.starvault.module.vault.open

data class VaultOpenState(
    val selectedFileName: String = "",
    val password: String = "",
    val passwordError: String = "",
) {
    @Suppress("unused")
    object Preview {
        val Normal = VaultOpenState(selectedFileName = "个人密码库.starvault")

        val SelectedWithoutName = VaultOpenState()

        val WithErrors = VaultOpenState(selectedFileName = "个人密码库.starvault", passwordError = "请输入主密码")
    }

    companion object {
        val Default = VaultOpenState()
    }
}