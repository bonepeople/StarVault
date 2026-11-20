package com.bonepeople.android.starvault.module.home

sealed interface HomeUserAction {
    // 点击创建密码库
    object ClickCreate : HomeUserAction
    // 点击继续打开最近密码库
    object ClickOpenRecent : HomeUserAction
    // 点击选择其他密码库文件
    object ClickOpenOther : HomeUserAction
    // 点击开发测试入口
    object ClickTest : HomeUserAction
}