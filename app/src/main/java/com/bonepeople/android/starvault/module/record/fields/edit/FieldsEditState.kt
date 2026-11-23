package com.bonepeople.android.starvault.module.record.fields.edit

import com.google.gson.annotations.SerializedName

data class FieldsEditState(
    @SerializedName("id")
    val id: String = "",
    @SerializedName("name")
    val name: String = "",
    @SerializedName("description")
    val description: String = "",
    @SerializedName("value")
    val value: String = "",
    @SerializedName("valueError")
    val valueError: String = "",
    @SerializedName("history")
    val history: List<HistoryItem> = emptyList(),
    @SerializedName("saving")
    val saving: Boolean = false,
    @SerializedName("progress")
    val progress: Progress? = null,
    @SerializedName("saveError")
    val saveError: String = "",
) {
    data class HistoryItem(
        @SerializedName("value")
        val value: String = "",
        @SerializedName("createTimestamp")
        val createTimestamp: Long = 0L,
    )

    @Suppress("unused")
    object Preview {
        val Empty = FieldsEditState()

        val Normal = FieldsEditState(
            id = "field-id",
            name = "用户名",
            description = "用于登录的账号名称",
            value = "bonepeople",
            history = listOf(
                HistoryItem(value = "bonepeople_2025", createTimestamp = 1_758_355_200_000L),
                HistoryItem(value = "bonepeople_2024", createTimestamp = 1_717_228_800_000L),
            ),
        )

        val WithError = FieldsEditState(valueError = "请输入内容")

        val Saving = Normal.copy(saving = true, progress = Progress.WRITING)

        val SaveFailed = Normal.copy(saveError = "信息项变更尚未保存。无法写入密码库文件，请检查文件位置、授权、连接和剩余空间后重试。")
    }

    enum class Progress {
        PREPARING,
        WRITING,
        VERIFYING,
        FINALIZING,
    }

    companion object {
        val Default = FieldsEditState()
    }
}