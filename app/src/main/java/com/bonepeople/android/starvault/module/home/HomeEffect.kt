package com.bonepeople.android.starvault.module.home

import android.net.Uri

sealed interface HomeEffect {
    // 进入密码库创建页
    object NavigateToCreate : HomeEffect
    // 进入统一密码库打开页；最近文件入口会携带已保存的 URI 和显示文件名
    data class NavigateToOpen(val recentUri: Uri?, val recentDisplayName: String) : HomeEffect
    // 进入开发测试页
    object NavigateToTest : HomeEffect
}