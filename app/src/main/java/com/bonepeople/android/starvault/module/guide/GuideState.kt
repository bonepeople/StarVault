package com.bonepeople.android.starvault.module.guide

import com.google.gson.annotations.SerializedName

data class GuideState(
    @SerializedName("completing")
    val completing: Boolean = false,
    @SerializedName("error")
    val error: String = "",
) {
    @Suppress("unused")
    object Preview {
        val Normal = GuideState()

        val Completing = GuideState(completing = true)

        val Error = GuideState(error = "无法保存首次使用设置，请重试。")
    }

    companion object {
        val Default = GuideState()
    }
}