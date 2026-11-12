package com.bonepeople.android.starvault.module.home

sealed interface HomeEffect {
    object NavigateToCreate : HomeEffect

    object NavigateToRecordList : HomeEffect

    object NavigateToTest : HomeEffect
}