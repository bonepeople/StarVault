package com.bonepeople.android.starvault.global

import com.bonepeople.android.starvault.global.data.VaultFieldDefinitionInfo
import com.bonepeople.android.starvault.global.data.VaultFieldInfo
import com.bonepeople.android.starvault.global.data.VaultInfo
import com.bonepeople.android.starvault.global.data.VaultRecordInfo
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
import com.bonepeople.android.starvault.global.storage.VaultChangeCommitter
import com.bonepeople.android.starvault.global.storage.VaultPayloadCodec
import com.bonepeople.android.starvault.global.storage.VaultPayloadInfo
import com.bonepeople.android.starvault.global.storage.VaultSessionInfo
import com.bonepeople.android.starvault.global.util.TagDefinitionUtil

object VaultManager {
    var currentVault = VaultInfo()
        private set
    var currentSession: VaultSessionInfo? = null
        private set
    var recommendedTagDefinitionList: List<VaultTagDefinitionInfo> = emptyList()
        private set
    private var currentSessionToken: Any? = null
    private var currentChangeToken: Any? = null
    private var persistedChangeToken: Any? = null

    @Synchronized
    internal fun establishSession(newSession: VaultSessionInfo) {
        val previousSession = currentSession
        val sessionToken = Any()
        val cleanChangeToken = Any()
        currentSession = newSession
        currentSessionToken = sessionToken
        currentChangeToken = cleanChangeToken
        persistedChangeToken = cleanChangeToken
        currentVault = newSession.vault
        refreshRecommendedTags()
        previousSession?.close()
        VaultChangeCommitter.reset(sessionToken)
    }

    @Synchronized
    fun closeSession() {
        val previousSession = currentSession
        currentSession = null
        currentSessionToken = null
        currentChangeToken = null
        persistedChangeToken = null
        currentVault = VaultInfo()
        refreshRecommendedTags()
        previousSession?.close()
        VaultChangeCommitter.reset(null)
    }

    @Synchronized
    fun closeSessionIfActive(): Boolean {
        if (currentSession == null) return false
        closeSession()
        return true
    }

    @Synchronized
    internal fun captureSessionToken(): Any? {
        return currentSessionToken
    }

    @Synchronized
    internal fun applyChange(sessionToken: Any, change: (VaultInfo) -> VaultInfo): Boolean {
        val session = currentSession ?: return false
        if (currentSessionToken !== sessionToken) return false
        val vault = change(currentVault)
        VaultPayloadCodec.validate(session.snapshotPayload().copy(vault = vault))
        updateVault(vault)
        return true
    }

    @Synchronized
    internal fun captureSaveSnapshot(sessionToken: Any): SaveSnapshot? {
        val session = currentSession ?: return null
        val changeToken = currentChangeToken ?: return null
        if (currentSessionToken !== sessionToken) return null
        return SaveSnapshot(
            sessionToken = sessionToken,
            session = session,
            payload = session.snapshotPayload(),
            changeToken = changeToken,
        )
    }

    @Synchronized
    internal fun commitSave(snapshot: SaveSnapshot, savedSession: VaultSessionInfo) {
        check(currentSessionToken === snapshot.sessionToken && currentSession === snapshot.session) { "Vault session changed during save" }
        check(savedSession.vaultId == snapshot.payload.vault.id) { "Saved vault does not match the active session" }
        if (currentChangeToken !== snapshot.changeToken) savedSession.updateVault(currentVault)
        currentSession = savedSession
        persistedChangeToken = snapshot.changeToken
        snapshot.session.close()
    }

    @Synchronized
    internal fun hasUnpersistedChanges(sessionToken: Any): Boolean {
        return currentSessionToken === sessionToken && currentChangeToken !== persistedChangeToken
    }

    @Synchronized
    internal fun runIfPersistenceState(sessionToken: Any, hasUnpersistedChanges: Boolean, action: () -> Unit): Boolean {
        if (currentSessionToken !== sessionToken || (currentChangeToken !== persistedChangeToken) != hasUnpersistedChanges) return false
        action()
        return true
    }

    fun findRecordById(recordId: String): VaultRecordInfo? {
        return currentVault.recordList.find { it.id == recordId }
    }

    fun findFieldDefinitionById(definitionId: String): VaultFieldDefinitionInfo? {
        return currentVault.fieldDefinitionList.find { it.id == definitionId }
    }

    fun findTagDefinitionById(definitionId: String): VaultTagDefinitionInfo? {
        if (definitionId.isEmpty()) return null
        return currentVault.tagDefinitionList.find { it.id == definitionId }
    }

    fun findTagDefinitionByName(name: String): VaultTagDefinitionInfo? {
        val normalizedName = TagDefinitionUtil.normalizeName(name)
        if (normalizedName.isEmpty()) return null
        return currentVault.tagDefinitionList.find { TagDefinitionUtil.normalizeName(it.name) == normalizedName }
    }

    fun findTagDefinitionsByIds(definitionIds: List<String>): List<VaultTagDefinitionInfo> {
        val definitionMap = currentVault.tagDefinitionList.associateBy { it.id }
        return definitionIds.map { definitionMap.getValue(it) }
    }

    internal fun withAddedRecord(vault: VaultInfo, record: VaultRecordInfo, tags: List<VaultTagDefinitionInfo>): VaultInfo {
        val (tagDefinitionList, resolvedTags) = resolveTagDefinitions(vault, tags)
        return vault.copy(
            tagDefinitionList = tagDefinitionList,
            recordList = vault.recordList + record.copy(tagDefinitionIdList = resolvedTags.map { it.id }),
        )
    }

    internal fun withUpdatedRecordTags(vault: VaultInfo, recordId: String, tags: List<VaultTagDefinitionInfo>): VaultInfo {
        if (vault.recordList.none { it.id == recordId }) return vault
        val (tagDefinitionList, resolvedTags) = resolveTagDefinitions(vault, tags)
        return vault.copy(
            tagDefinitionList = tagDefinitionList,
            recordList = vault.recordList.map { record ->
                if (record.id == recordId) record.copy(tagDefinitionIdList = resolvedTags.map { it.id }) else record
            },
        )
    }

    internal fun withUpdatedRecordTitle(vault: VaultInfo, recordId: String, title: String): VaultInfo {
        return withUpdatedRecord(vault, recordId) { record -> record.copy(title = title) }
    }

    internal fun withSavedRecordField(vault: VaultInfo, recordId: String, field: VaultFieldInfo): VaultInfo {
        return withUpdatedRecord(vault, recordId) { record ->
            val fieldExists = record.fieldList.any { it.id == field.id }
            record.copy(
                fieldList = if (fieldExists) {
                    record.fieldList.map { item -> if (item.id == field.id) field else item }
                } else {
                    record.fieldList + field
                },
            )
        }
    }

    internal fun withReorderedRecordFields(vault: VaultInfo, recordId: String, fieldIds: List<String>): VaultInfo {
        return withUpdatedRecord(vault, recordId) { record ->
            val fieldsById = record.fieldList.associateBy { it.id }
            if (fieldIds.size != record.fieldList.size || fieldIds.distinct().size != fieldIds.size || fieldIds.toSet() != fieldsById.keys) {
                record
            } else {
                record.copy(fieldList = fieldIds.map(fieldsById::getValue))
            }
        }
    }

    internal fun withoutRecordField(vault: VaultInfo, recordId: String, fieldId: String): VaultInfo {
        return withUpdatedRecord(vault, recordId) { record ->
            record.copy(fieldList = record.fieldList.filterNot { it.id == fieldId })
        }
    }

    internal fun withoutRecord(vault: VaultInfo, recordId: String): VaultInfo {
        if (vault.recordList.none { it.id == recordId }) return vault
        return vault.copy(recordList = vault.recordList.filterNot { it.id == recordId })
    }

    private fun withUpdatedRecord(vault: VaultInfo, recordId: String, update: (VaultRecordInfo) -> VaultRecordInfo): VaultInfo {
        if (vault.recordList.none { it.id == recordId }) return vault
        return vault.copy(
            recordList = vault.recordList.map { record ->
                if (record.id == recordId) update(record) else record
            },
        )
    }

    @Synchronized
    private fun updateVault(vault: VaultInfo) {
        currentSession?.updateVault(vault)
        currentVault = vault
        currentChangeToken = Any()
        refreshRecommendedTags()
        currentSessionToken?.let(VaultChangeCommitter::markPending)
    }

    internal class SaveSnapshot(
        val sessionToken: Any,
        val session: VaultSessionInfo,
        val payload: VaultPayloadInfo,
        val changeToken: Any,
    )

    private fun refreshRecommendedTags() {
        val usageCountByDefinitionId = currentVault.recordList
            .flatMap { it.tagDefinitionIdList.distinct() }
            .groupingBy { it }
            .eachCount()
        recommendedTagDefinitionList = currentVault.tagDefinitionList.sortedWith(
            compareByDescending<VaultTagDefinitionInfo> { usageCountByDefinitionId[it.id] ?: 0 }
                .thenBy { TagDefinitionUtil.normalizeName(it.name) }
                .thenBy { it.id },
        )
    }

    private fun resolveTagDefinitions(vault: VaultInfo, tags: List<VaultTagDefinitionInfo>): Pair<List<VaultTagDefinitionInfo>, List<VaultTagDefinitionInfo>> {
        val tagDefinitionList = vault.tagDefinitionList.toMutableList()
        val resolvedTags = tags.map { tag ->
            val normalizedName = TagDefinitionUtil.normalizeName(tag.name)
            tagDefinitionList.find { it.id == tag.id }
                ?: tagDefinitionList.find { TagDefinitionUtil.normalizeName(it.name) == normalizedName }
                ?: tag.copy(name = tag.name.trim()).also { tagDefinitionList.add(it) }
        }.distinctBy { it.id }
        return tagDefinitionList to resolvedTags
    }
}