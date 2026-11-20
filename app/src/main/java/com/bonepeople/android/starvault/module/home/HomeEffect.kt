package com.bonepeople.android.starvault.module.home

import android.net.Uri

sealed interface HomeEffect {
    // 进入密码库创建页
    object NavigateToCreate : HomeEffect
    // 请求系统文件选择器打开一个现有密码库文件
    object RequestOpenDocument : HomeEffect
    // 进入已经具有文件选择的统一密码库打开页
    data class NavigateToOpen(val uri: Uri, val displayName: String) : HomeEffect
    // 进入开发测试页
    object NavigateToTest : HomeEffect
}