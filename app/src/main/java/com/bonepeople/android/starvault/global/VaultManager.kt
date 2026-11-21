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
import java.util.UUID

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

    @Synchronized
    fun createTagDefinition(definition: VaultTagDefinitionInfo): VaultTagDefinitionInfo? {
        val name = definition.name.trim()
        if (definition.id.isEmpty() || TagDefinitionUtil.normalizeName(name).isEmpty()) return null
        if (findTagDefinitionById(definition.id) != null || findTagDefinitionByName(name) != null) return null
        val newDefinition = definition.copy(name = name)
        updateVault(currentVault.copy(tagDefinitionList = currentVault.tagDefinitionList + newDefinition))
        return newDefinition
    }

    fun createFieldDefinition(name: String, description: String): VaultFieldDefinitionInfo {
        val definition = VaultFieldDefinitionInfo(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            description = description.trim(),
        )
        updateVault(currentVault.copy(fieldDefinitionList = currentVault.fieldDefinitionList + definition))
        return definition
    }

    @Synchronized
    fun addRecord(record: VaultRecordInfo, tags: List<VaultTagDefinitionInfo>) {
        val (tagDefinitionList, resolvedTags) = resolveTagDefinitions(tags)
        val newRecord = record.copy(tagDefinitionIdList = resolvedTags.map { it.id })
        updateVault(
            currentVault.copy(
                tagDefinitionList = tagDefinitionList,
                recordList = currentVault.recordList + newRecord,
            ),
        )
    }

    @Synchronized
    fun updateRecordTags(recordId: String, tags: List<VaultTagDefinitionInfo>): List<VaultTagDefinitionInfo> {
        val (tagDefinitionList, resolvedTags) = resolveTagDefinitions(tags)
        updateVault(
            currentVault.copy(
                tagDefinitionList = tagDefinitionList,
                recordList = currentVault.recordList.map { record ->
                    if (record.id == recordId) record.copy(tagDefinitionIdList = resolvedTags.map { it.id }) else record
                },
            ),
        )
        return resolvedTags
    }

    fun updateRecordFields(recordId: String, fieldList: List<VaultFieldInfo>) {
        updateVault(
            currentVault.copy(
                recordList = currentVault.recordList.map { record ->
                    if (record.id == recordId) record.copy(fieldList = fieldList) else record
                },
            ),
        )
    }

    fun deleteRecord(recordId: String) {
        if (findRecordById(recordId) == null) return
        updateVault(currentVault.copy(recordList = currentVault.recordList.filterNot { it.id == recordId }))
    }

    fun deleteRecordField(recordId: String, fieldId: String) {
        val record = findRecordById(recordId) ?: return
        if (record.fieldList.none { it.id == fieldId }) return
        updateVault(
            currentVault.copy(
                recordList = currentVault.recordList.map { item ->
                    if (item.id == recordId) {
                        item.copy(fieldList = item.fieldList.filterNot { it.id == fieldId })
                    } else {
                        item
                    }
                },
            ),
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

    private fun resolveTagDefinitions(tags: List<VaultTagDefinitionInfo>): Pair<List<VaultTagDefinitionInfo>, List<VaultTagDefinitionInfo>> {
        val tagDefinitionList = currentVault.tagDefinitionList.toMutableList()
        val resolvedTags = tags.map { tag ->
            val normalizedName = TagDefinitionUtil.normalizeName(tag.name)
            tagDefinitionList.find { it.id == tag.id }
                ?: tagDefinitionList.find { TagDefinitionUtil.normalizeName(it.name) == normalizedName }
                ?: tag.copy(name = tag.name.trim()).also { tagDefinitionList.add(it) }
        }.distinctBy { it.id }
        return tagDefinitionList to resolvedTags
    }
}