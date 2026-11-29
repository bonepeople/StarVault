package com.bonepeople.android.starvault.module.record.fields.edit

sealed interface FieldsEditUserAction {
    // 用户输入字段值
    data class UpdateValue(val value: String) : FieldsEditUserAction
    // 用户点击复制指定历史值
    data class ClickCopyHistoryValue(val index: Int) : FieldsEditUserAction
    // 用户点击确认
    object ClickConfirm : FieldsEditUserAction
    // 用户长按完成删除字段
    object ClickDelete : FieldsEditUserAction
    // 用户点击重试保存
    object ClickRetry : FieldsEditUserAction
}