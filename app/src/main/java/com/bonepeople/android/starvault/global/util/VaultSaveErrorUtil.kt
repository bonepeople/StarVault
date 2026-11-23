package com.bonepeople.android.starvault.global.util

import com.bonepeople.android.starvault.global.storage.VaultOperationStage
import com.bonepeople.android.starvault.global.storage.VaultStorageException

object VaultSaveErrorUtil {
    fun message(exception: VaultStorageException): String {
        return when (exception) {
            is VaultStorageException.IoFailure -> when (exception.stage) {
                VaultOperationStage.SAVE -> "无法写入密码库文件，请检查文件位置、授权、连接和剩余空间后重试。"
                VaultOperationStage.VERIFY -> "密码库写入后无法完整读回，请检查文件位置、授权或连接后重试。"
                VaultOperationStage.OPEN -> "无法读取密码库文件，请重新打开密码库后再试。"
                VaultOperationStage.RECOVER -> "无法恢复密码库文件，请重新打开密码库后再试。"
            }

            is VaultStorageException.InvalidFile,
            is VaultStorageException.AuthenticationFailed -> "保存后的密码库未通过完整性验证，请重试。"

            is VaultStorageException.Unsupported -> "当前文件服务无法完成密码库保存，请更换文件位置后重试。"
            is VaultStorageException.ResourceLimitExceeded -> "当前密码库数据超出安全限制，无法保存。"
        }
    }
}