package com.bonepeople.android.starvault.module.vault.create

sealed interface VaultCreateEffect {
    // 请求系统文件创建器创建密码库文件
    data class RequestCreateDocument(val suggestedFileName: String) : VaultCreateEffect
    // 密码库创建成功并关闭页面
    object CompleteSuccessfully : VaultCreateEffect
}