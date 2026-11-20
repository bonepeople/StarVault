package com.bonepeople.android.starvault.module.vault.open

sealed interface VaultOpenUserAction {
    // 更新内存中的主密码输入
    data class UpdatePassword(val password: String) : VaultOpenUserAction
    // 点击打开密码库
    object ClickOpen : VaultOpenUserAction
}