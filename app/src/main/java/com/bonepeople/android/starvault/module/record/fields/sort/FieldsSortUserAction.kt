package com.bonepeople.android.starvault.module.record.fields.sort

sealed interface FieldsSortUserAction {
    // 用户移动字段位置
    data class MoveField(val from: Int, val to: Int) : FieldsSortUserAction
    // 用户点击确认
    object ClickConfirm : FieldsSortUserAction
    // 用户点击重试保存
    object ClickRetry : FieldsSortUserAction
}