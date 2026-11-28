package com.bonepeople.android.starvault.module.record.fields.sort

import com.google.gson.annotations.SerializedName

data class FieldsSortState(
    @SerializedName("loading")
    val loading: Boolean = false,
    @SerializedName("notFound")
    val notFound: Boolean = false,
    @SerializedName("items")
    val items: List<Item> = emptyList(),
) {
    data class Item(
        @SerializedName("id")
        val id: String = "",
        @SerializedName("name")
        val name: String = "",
    )

    @Suppress("unused")
    object Preview {
        val Normal = FieldsSortState(
            items = listOf(
                Item(id = "field-username", name = "用户名"),
                Item(id = "field-password", name = "密码"),
                Item(id = "field-note", name = "备注"),
            ),
        )
        val Loading = FieldsSortState(loading = true)
        val NotFound = FieldsSortState(notFound = true)
    }

    companion object {
        val Default = FieldsSortState()
    }
}