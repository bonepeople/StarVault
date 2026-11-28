package com.bonepeople.android.starvault.module.record.fields.sort

sealed interface FieldsSortEffect {
    // 关闭排序页并指示顺序是否已经保存
    data class Finish(val saved: Boolean) : FieldsSortEffect
}