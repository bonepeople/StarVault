package com.bonepeople.android.starvault.module.home

import com.google.gson.annotations.SerializedName

data class HomeState(
    @SerializedName("loading")
    val loading: Boolean = false,
    @SerializedName("recentVaultDisplayName")
    val recentVaultDisplayName: String = "",
) {
    @Suppress("unused")
    object Preview {
        val Normal = HomeState()

        val WithRecent = HomeState(recentVaultDisplayName = "个人密码库.starvault")

        val Loading = HomeState(loading = true)
    }

    companion object {
        val Default = HomeState(loading = true)
    }
}