package com.bonepeople.android.starvault.module.record.detail

import com.bonepeople.android.starvault.global.data.VaultFieldInfo
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo

sealed interface RecordDetailUserAction {
    // 用户点击记录名称
    object ClickTitle : RecordDetailUserAction
    // 名称编辑页返回后回写名称
    data class TitleUpdated(val title: String) : RecordDetailUserAction
    // 用户点击标签区域
    object ClickTags : RecordDetailUserAction
    // 用户点击添加字段
    object ClickAddField : RecordDetailUserAction
    // 用户点击调整字段顺序
    object ClickSortFields : RecordDetailUserAction
    // 字段排序页关闭后重新读取字段
    object FieldsSortClosed : RecordDetailUserAction
    // 字段定义选择页返回选中的定义 ID
    data class FieldDefinitionSelected(val definitionId: String) : RecordDetailUserAction
    // 用户点击已有字段
    data class ClickField(val fieldId: String) : RecordDetailUserAction
    // 用户点击复制字段当前值
    data class ClickCopyField(val fieldId: String) : RecordDetailUserAction
    // 字段编辑页返回后更新页面字段
    data class FieldSaved(val field: VaultFieldInfo) : RecordDetailUserAction
    // 字段编辑页返回删除的字段 ID
    data class FieldDeleted(val fieldId: String) : RecordDetailUserAction
    // 标签编辑页返回后回写标签
    data class TagsUpdated(val tags: List<VaultTagDefinitionInfo>) : RecordDetailUserAction
    // 用户长按完成删除记录
    object ClickDelete : RecordDetailUserAction
    // 用户点击重试删除
    object ClickRetry : RecordDetailUserAction
}