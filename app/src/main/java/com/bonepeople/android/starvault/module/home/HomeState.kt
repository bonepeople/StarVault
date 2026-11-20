package com.bonepeople.android.starvault.module.home

import com.google.gson.annotations.SerializedName

data class HomeState(
    @SerializedName("loading")
    val loading: Boolean = false,
    @SerializedName("recentVaultDisplayName")
    val recentVaultDisplayName: String = "",
    @SerializedName("requestingFile")
    val requestingFile: Boolean = false,
    @SerializedName("fileError")
    val fileError: String = "",
) {
    @Suppress("unused")
    object Preview {
        val Normal = HomeState()

        val WithRecent = HomeState(recentVaultDisplayName = "个人密码库.starvault")

        val Loading = HomeState(loading = true)

        val RequestingFile = HomeState(requestingFile = true)

        val FileSelectionFailed = HomeState(fileError = "无法打开系统文件选择器，请稍后重试。")
    }

    companion object {
        val Default = HomeState(loading = true)
    }
}