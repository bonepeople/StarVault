package com.bonepeople.android.starvault.module.home

sealed interface HomeEffect {
    object NavigateToCreate : HomeEffect

    object ShowOpenUnavailable : HomeEffect

    object NavigateToTest : HomeEffect
}