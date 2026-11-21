package com.bonepeople.android.starvault.module.vault.create

sealed interface VaultCreateUserAction {
    // 用户输入密码库名称
    data class UpdateName(val name: String) : VaultCreateUserAction
    // 用户输入主密码
    data class UpdatePassword(val password: String) : VaultCreateUserAction
    // 用户输入确认密码
    data class UpdateConfirmPassword(val password: String) : VaultCreateUserAction
    // 用户点击继续
    object ClickContinue : VaultCreateUserAction
}