package com.bonepeople.android.starvault.module.home

sealed interface HomeUserAction {
    // 点击创建密码库
    object ClickCreate : HomeUserAction
    // 点击打开上一次密码库
    object ClickOpenRecent : HomeUserAction
    // 点击打开其他密码库文件
    object ClickOpenOther : HomeUserAction
}