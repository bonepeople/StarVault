package com.bonepeople.android.starvault.module.record.name.edit

sealed interface RecordNameEditUserAction {
    // 用户输入名称
    data class UpdateTitle(val title: String) : RecordNameEditUserAction
    // 用户点击确认
    object ClickConfirm : RecordNameEditUserAction
    // 用户点击重试保存
    object ClickRetry : RecordNameEditUserAction
}