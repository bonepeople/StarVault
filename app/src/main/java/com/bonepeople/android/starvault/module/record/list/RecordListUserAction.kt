package com.bonepeople.android.starvault.module.record.list

sealed interface RecordListUserAction {
    // 用户输入搜索内容
    data class UpdateQuery(val query: String) : RecordListUserAction
    // 用户切换标签筛选条件
    data class ToggleTagFilter(val tagDefinitionId: String) : RecordListUserAction
    // 用户点击创建按钮
    object ClickCreate : RecordListUserAction
    // 用户点击列表项
    data class ClickItem(val recordId: String) : RecordListUserAction
}