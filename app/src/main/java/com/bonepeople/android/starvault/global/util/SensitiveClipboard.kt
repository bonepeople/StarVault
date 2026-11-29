package com.bonepeople.android.starvault.global.util

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import com.bonepeople.android.widget.ApplicationHolder

object SensitiveClipboard {
    fun copy(value: String) {
        val clipData = ClipData.newPlainText(CLIP_LABEL, value)
        clipData.description.extras = PersistableBundle().apply {
            putBoolean(EXTRA_IS_SENSITIVE, true)
        }
        ApplicationHolder.app.getSystemService(ClipboardManager::class.java).setPrimaryClip(clipData)
    }

    private const val CLIP_LABEL = "StarVault 字段值"
    private const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
}