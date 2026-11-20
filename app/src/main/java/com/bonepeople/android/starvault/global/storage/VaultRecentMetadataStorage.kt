package com.bonepeople.android.starvault.global.storage

import android.net.Uri
import com.bonepeople.android.starvault.global.util.DataUtil
import com.bonepeople.android.widget.util.AppGson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.runBlocking
import java.io.IOException

class VaultRecentMetadataStorage {

    @Synchronized
    fun load(): VaultRecentMetadataInfo? {
        return try {
            val json = DataUtil.main.getStringSync(DataUtil.Key.Main.VAULT_RECENT_METADATA).takeIf(String::isNotEmpty) ?: return null
            val record = AppGson.toObject<RecentMetadataRecord>(json)
            if (record.version != METADATA_VERSION) return null
            VaultRecentMetadataInfo(
                uri = Uri.parse(record.uri),
                vaultId = record.vaultId,
                displayName = record.displayName,
                revision = record.revision,
            )
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    @Throws(IOException::class)
    fun save(metadata: VaultRecentMetadataInfo) {
        val record = RecentMetadataRecord(
            version = METADATA_VERSION,
            uri = metadata.uri.toString(),
            vaultId = metadata.vaultId,
            displayName = metadata.displayName,
            revision = metadata.revision,
        )
        DataUtil.main.putStringSync(DataUtil.Key.Main.VAULT_RECENT_METADATA, AppGson.toJson(record))
    }

    @Synchronized
    @Throws(IOException::class)
    fun clear() {
        runBlocking { DataUtil.main.remove(DataUtil.Key.Main.VAULT_RECENT_METADATA) }
    }

    private data class RecentMetadataRecord(
        @SerializedName("version") val version: Int,
        @SerializedName("uri") val uri: String,
        @SerializedName("vaultId") val vaultId: String,
        @SerializedName("displayName") val displayName: String,
        @SerializedName("revision") val revision: Long,
    )

    private companion object {
        private const val METADATA_VERSION = 1
    }
}