package com.bonepeople.android.starvault.module.record.name.edit

sealed interface RecordNameEditEffect {
    // 返回保存后的名称并关闭编辑页
    data class FinishSaved(val title: String) : RecordNameEditEffect
}