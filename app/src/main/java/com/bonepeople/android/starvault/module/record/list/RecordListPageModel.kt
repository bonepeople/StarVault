package com.bonepeople.android.starvault.module.record.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.activity.StandardActivity
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultInfo
import com.bonepeople.android.starvault.global.data.VaultRecordInfo
import com.bonepeople.android.starvault.module.record.create.RecordCreateFragment
import com.bonepeople.android.starvault.module.record.detail.RecordDetailFragment
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

class RecordListPageModel : ViewModel() {
    val uiState: MutableStateFlow<RecordListState> = MutableStateFlow(RecordListState.Default)
    private var initialized = false
    private var loadRecordsJob: Job? = null
    private var filterRecordsJob: Job? = null
    @Volatile
    private var recordsGeneration = 0L

    fun init() {
        if (initialized) return
        initialized = true
        loadRecords()
    }

    fun dispatch(action: RecordListUserAction) {
        when (action) {
            is RecordListUserAction.UpdateQuery -> onQueryUpdated(action.query)
            is RecordListUserAction.ToggleTagFilter -> onTagFilterToggled(action.tagDefinitionId)
            RecordListUserAction.ClickCreate -> onCreateClicked()
            is RecordListUserAction.ClickItem -> onRecordClicked(action.recordId)
        }
    }

    private fun loadRecords() {
        loadRecordsJob?.cancel()
        filterRecordsJob?.cancel()
        val generation = ++recordsGeneration
        uiState.update { it.copy(loading = true) }
        loadRecordsJob = viewModelScope.launchOnDefault {
            val vault = VaultManager.currentVault
            val availableTagDefinitionIdSet = vault.tagDefinitionList.mapTo(mutableSetOf()) { it.id }
            coroutineContext.ensureActive()
            uiState.update { state ->
                if (recordsGeneration != generation) return@update state
                val selectedTagDefinitionIdList = state.selectedTagDefinitionIdList.filter { it in availableTagDefinitionIdSet }
                state.copy(
                    loading = false,
                    availableTags = vault.tagDefinitionList,
                    selectedTagDefinitionIdList = selectedTagDefinitionIdList,
                    recordCount = vault.recordList.size,
                    items = filterRecords(vault, state.query, selectedTagDefinitionIdList),
                )
            }
        }
    }

    private fun onQueryUpdated(query: String) {
        uiState.update { it.copy(query = query) }
        if (uiState.value.loading) return
        updateFilteredRecords(query, uiState.value.selectedTagDefinitionIdList)
    }

    private fun onTagFilterToggled(tagDefinitionId: String) {
        val state = uiState.value
        if (state.availableTags.none { it.id == tagDefinitionId }) return
        val selectedTagDefinitionIdList = if (tagDefinitionId in state.selectedTagDefinitionIdList) {
            state.selectedTagDefinitionIdList - tagDefinitionId
        } else {
            state.selectedTagDefinitionIdList + tagDefinitionId
        }
        uiState.update { it.copy(selectedTagDefinitionIdList = selectedTagDefinitionIdList) }
        if (state.loading) return
        updateFilteredRecords(state.query, selectedTagDefinitionIdList)
    }

    private fun updateFilteredRecords(query: String, selectedTagDefinitionIdList: List<String>) {
        filterRecordsJob?.cancel()
        val generation = recordsGeneration
        filterRecordsJob = viewModelScope.launchOnDefault {
            val items = filterRecords(VaultManager.currentVault, query, selectedTagDefinitionIdList)
            coroutineContext.ensureActive()
            uiState.update { state ->
                if (recordsGeneration == generation && state.query == query && state.selectedTagDefinitionIdList == selectedTagDefinitionIdList) state.copy(items = items) else state
            }
        }
    }

    private fun filterRecords(vault: VaultInfo, query: String, selectedTagDefinitionIdList: List<String>): List<RecordListState.Item> {
        val normalizedQuery = normalizeSearchText(query)
        val fieldDefinitionNameById = vault.fieldDefinitionList.associate { it.id to it.name }
        val tagDefinitionById = vault.tagDefinitionList.associateBy { it.id }
        return vault.recordList.asSequence()
            .filter { record -> selectedTagDefinitionIdList.all { it in record.tagDefinitionIdList } }
            .filter { record -> matchesQuery(record, fieldDefinitionNameById, normalizedQuery) }
            .map { record -> RecordListState.Item(id = record.id, title = record.title, tags = record.tagDefinitionIdList.mapNotNull(tagDefinitionById::get)) }
            .toList()
    }

    private fun matchesQuery(record: VaultRecordInfo, fieldDefinitionNameById: Map<String, String>, normalizedQuery: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        if (normalizedQuery in normalizeSearchText(record.title)) return true
        return record.fieldList.any { field ->
            normalizedQuery in normalizeSearchText(fieldDefinitionNameById[field.definitionId].orEmpty()) || normalizedQuery in normalizeSearchText(field.snapshotList.firstOrNull()?.value.orEmpty())
        }
    }

    private fun normalizeSearchText(text: String): String {
        return text.trim().lowercase(Locale.ROOT)
    }

    private fun onCreateClicked() {
        StandardActivity.call(RecordCreateFragment()).onSuccess {
            loadRecords()
        }
    }

    private fun onRecordClicked(recordId: String) {
        StandardActivity.call(RecordDetailFragment.newInstance(recordId)).onSuccess {
            loadRecords()
        }
    }
}