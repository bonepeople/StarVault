package com.bonepeople.android.starvault.module.record.detail

import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
import com.google.gson.annotations.SerializedName

data class RecordDetailState(
    @SerializedName("loading")
    val loading: Boolean = false,
    @SerializedName("notFound")
    val notFound: Boolean = false,
    @SerializedName("title")
    val title: String = "",
    @SerializedName("tags")
    val tags: List<VaultTagDefinitionInfo> = emptyList(),
    @SerializedName("fields")
    val fields: List<Field> = emptyList(),
    @SerializedName("saving")
    val saving: Boolean = false,
    @SerializedName("progress")
    val progress: Progress? = null,
    @SerializedName("saveError")
    val saveError: String = "",
) {
    data class Field(
        @SerializedName("id")
        val id: String = "",
        @SerializedName("name")
        val name: String = "",
        @SerializedName("currentValue")
        val currentValue: String = "",
    )

    @Suppress("unused")
    object Preview {
        val Normal = RecordDetailState(
            title = "GitHub",
            tags = listOf(
                VaultTagDefinitionInfo(id = "tag-dev", name = "开发"),
                VaultTagDefinitionInfo(id = "tag-work", name = "工作"),
            ),
            fields = listOf(
                Field(
                    id = "1",
                    name = "用户名",
                    currentValue = "bonepeople",
                ),
                Field(
                    id = "2",
                    name = "密码",
                    currentValue = "P@ssw0rd_2026!",
                ),
                Field(
                    id = "3",
                    name = "备注",
                    currentValue = "主账号，绑定 YubiKey",
                ),
            ),
        )

        val Loading = RecordDetailState(loading = true)

        val NotFound = RecordDetailState(notFound = true)

        val EmptyTags = RecordDetailState(title = "无标签记录")

        val LongName = RecordDetailState(
            title = "超长标签",
            tags = listOf(VaultTagDefinitionInfo(id = "tag-long", name = "这是一个很长很长很长很长很长很长很长很长的标签名称")),
        )

        val Deleting = Normal.copy(saving = true, progress = Progress.WRITING)

        val DeleteFailed = Normal.copy(saveError = "记录尚未删除。无法写入密码库文件，请检查文件位置、授权、连接和剩余空间后重试。")
    }

    enum class Progress {
        PREPARING,
        WRITING,
        VERIFYING,
        FINALIZING,
    }

    companion object {
        val Default = RecordDetailState()
    }
}