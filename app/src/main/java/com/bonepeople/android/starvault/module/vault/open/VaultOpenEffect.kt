package com.bonepeople.android.starvault.module.vault.open

sealed interface VaultOpenEffect {
    // 密码库打开成功并关闭页面
    object CompleteSuccessfully : VaultOpenEffect
}