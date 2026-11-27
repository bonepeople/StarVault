package com.bonepeople.android.starvault.module.record.name.edit

import com.google.gson.annotations.SerializedName

data class RecordNameEditState(
    @SerializedName("title")
    val title: String = "",
    @SerializedName("titleError")
    val titleError: String = "",
) {
    @Suppress("unused")
    object Preview {
        val Normal = RecordNameEditState(title = "GitHub")
        val TitleError = RecordNameEditState(title = "   ", titleError = "请输入名称")
    }

    companion object {
        val Default = RecordNameEditState()
    }
}