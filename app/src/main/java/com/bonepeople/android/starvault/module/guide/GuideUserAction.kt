package com.bonepeople.android.starvault.module.guide

sealed interface GuideUserAction {
    // 完成首次使用说明并进入首页
    object ClickContinue : GuideUserAction
}