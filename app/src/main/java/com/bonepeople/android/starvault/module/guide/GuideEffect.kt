package com.bonepeople.android.starvault.module.guide

sealed interface GuideEffect {
    // 进入密码库首页
    object NavigateToHome : GuideEffect
}