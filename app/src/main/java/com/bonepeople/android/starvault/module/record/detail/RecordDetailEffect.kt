package com.bonepeople.android.starvault.module.record.detail

import com.bonepeople.android.starvault.global.data.VaultFieldInfo
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo

sealed interface RecordDetailEffect {
    // 打开记录名称编辑页
    data class OpenNameEdit(val recordId: String, val title: String) : RecordDetailEffect
    // 打开标签编辑页
    data class OpenTagsEdit(val tags: List<VaultTagDefinitionInfo>) : RecordDetailEffect
    // 打开字段定义选择页
    data class OpenFieldsSelect(val usedDefinitionIds: List<String>) : RecordDetailEffect
    // 打开字段排序页
    data class OpenFieldsSort(val recordId: String) : RecordDetailEffect
    // 打开字段编辑页
    data class OpenFieldsEdit(val field: VaultFieldInfo) : RecordDetailEffect
    // 将字段值复制到敏感剪贴板
    data class CopyValue(val value: String) : RecordDetailEffect
    // 记录删除持久化成功后关闭详情页
    object FinishDeleted : RecordDetailEffect
}