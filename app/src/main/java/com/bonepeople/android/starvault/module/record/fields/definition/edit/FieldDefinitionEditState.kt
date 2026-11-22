package com.bonepeople.android.starvault.module.record.fields.definition.edit

import com.google.gson.annotations.SerializedName

data class FieldDefinitionEditState(
    @SerializedName("name")
    val name: String = "",
    @SerializedName("description")
    val description: String = "",
    @SerializedName("nameError")
    val nameError: String = "",
    @SerializedName("saving")
    val saving: Boolean = false,
    @SerializedName("progress")
    val progress: Progress? = null,
    @SerializedName("saveError")
    val saveError: String = "",
) {
    @Suppress("unused")
    object Preview {
        val Empty = FieldDefinitionEditState()
        val Normal = FieldDefinitionEditState(
            name = "账号",
            description = "用于登录的账号名称",
        )
        val WithError = Normal.copy(nameError = "信息类型名称已存在")
        val Saving = Normal.copy(saving = true, progress = Progress.VERIFYING)
        val SaveFailed = Normal.copy(saveError = "信息类型尚未保存。无法写入密码库文件，请检查文件位置、授权、连接和剩余空间后重试。")
    }

    enum class Progress {
        PREPARING,
        WRITING,
        VERIFYING,
        FINALIZING,
    }

    companion object {
        val Default = FieldDefinitionEditState()
    }
}