package com.bonepeople.android.starvault.module.record.tags.edit

import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo

sealed interface TagsEditUserAction {
    // 用户点击「添加标签」
    object ClickAdd : TagsEditUserAction
    // 添加页返回的标签模型
    data class TagAdded(val tag: VaultTagDefinitionInfo) : TagsEditUserAction
    // 用户点击标签删除按钮
    data class ClickDelete(val tag: VaultTagDefinitionInfo) : TagsEditUserAction
    // 用户拖动标签调整顺序，将 from 位置的标签移动到 to 位置
    data class MoveTag(val from: Int, val to: Int) : TagsEditUserAction
    // 用户点击 Snackbar「撤回」
    object UndoDelete : TagsEditUserAction
    // 用户按返回键
    object ClickBack : TagsEditUserAction
    // 用户点击推荐标签
    data class ClickRecommendTag(val tag: VaultTagDefinitionInfo) : TagsEditUserAction
    // 用户点击重试保存
    object ClickRetry : TagsEditUserAction
}