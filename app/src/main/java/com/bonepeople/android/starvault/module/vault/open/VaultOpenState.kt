package com.bonepeople.android.starvault.module.vault.open

data class VaultOpenState(
    val selectedFileName: String = "",
    val password: String = "",
    val passwordError: String = "",
    val opening: Boolean = false,
    val navigating: Boolean = false,
    val openError: String = "",
) {
    val busy: Boolean
        get() = opening || navigating

    @Suppress("unused")
    object Preview {
        val Normal = VaultOpenState(selectedFileName = "个人密码库.starvault")

        val SelectedWithoutName = VaultOpenState()

        val WithErrors = VaultOpenState(selectedFileName = "个人密码库.starvault", passwordError = "请输入主密码")

        val OpenFailed = VaultOpenState(selectedFileName = "个人密码库.starvault", openError = "主密码错误或文件完整性验证失败，请重新输入主密码。")

        val Opening = VaultOpenState(selectedFileName = "个人密码库.starvault", password = "preview-password", opening = true)
    }

    companion object {
        val Default = VaultOpenState()
    }
}