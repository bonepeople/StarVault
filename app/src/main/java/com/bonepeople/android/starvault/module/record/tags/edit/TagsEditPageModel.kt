package com.bonepeople.android.starvault.module.record.tags.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonepeople.android.base.util.CoroutineExtension.launchOnDefault
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultTagDefinitionInfo
import com.bonepeople.android.starvault.global.storage.VaultChangeCommitter
import com.bonepeople.android.starvault.global.storage.VaultSaveState
import com.bonepeople.android.starvault.global.storage.VaultStorageException
import com.bonepeople.android.starvault.global.storage.VaultStorageProgressStage
import com.bonepeople.android.starvault.global.util.VaultSaveErrorUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

class TagsEditPageModel : ViewModel() {
    val uiState: MutableStateFlow<TagsEditState> = MutableStateFlow(TagsEditState.Default)
    private val _effect = Channel<TagsEditEffect>(capacity = Channel.UNLIMITED)
    val effect = _effect.receiveAsFlow()
    private var initialized = false
    private var finishing = false
    private var recordId: String = ""
    private var initialTags: List<VaultTagDefinitionInfo> = emptyList()
    private var pendingTags: List<VaultTagDefinitionInfo>? = null

    init {
        viewModelScope.launchOnDefault {
            VaultChangeCommitter.saveState.collect { saveState -> onSaveStateChanged(saveState) }
        }
    }

    fun init(tags: List<VaultTagDefinitionInfo>, recordId: String) {
        if (initialized) return
        initialized = true
        this.recordId = recordId
        initialTags = tags
        uiState.update { it.copy(tags = tags).withUpdatedRecommendations() }
    }

    fun dispatch(action: TagsEditUserAction) {
        when (action) {
            TagsEditUserAction.ClickAdd -> onAddClicked()
            is TagsEditUserAction.TagAdded -> onTagAdded(action.tag)
            is TagsEditUserAction.ClickDelete -> onDelete(action.tag)
            is TagsEditUserAction.MoveTag -> onMoveTag(action.from, action.to)
            TagsEditUserAction.UndoDelete -> onUndoDelete()
            TagsEditUserAction.ClickBack -> onBackPressed()
            is TagsEditUserAction.ClickRecommendTag -> onRecommendTag(action.tag)
            TagsEditUserAction.ClickRetry -> onRetryClicked()
        }
    }

    private fun onBackPressed() {
        if (!canEdit()) return
        val tags = uiState.value.tags
        if (recordId.isEmpty() || tags == initialTags) {
            finishing = true
            finishWithTags(tags)
            return
        }
        pendingTags = tags
        beginSave()
        persistTags(retry = false)
    }

    private fun onAddClicked() {
        if (!canEdit()) return
        viewModelScope.launchOnDefault {
            _effect.send(TagsEditEffect.OpenTagAdd(uiState.value.tags))
        }
    }

    private fun onTagAdded(tag: VaultTagDefinitionInfo) {
        if (!canEdit()) return
        addTag(VaultManager.findTagDefinitionByName(tag.name) ?: tag)
    }

    private fun finishWithTags(tags: List<VaultTagDefinitionInfo>) {
        viewModelScope.launchOnDefault {
            _effect.send(TagsEditEffect.FinishWithResult(tags))
        }
    }

    private fun onRecommendTag(tag: VaultTagDefinitionInfo) {
        if (!canEdit()) return
        addTag(tag)
    }

    private fun addTag(tag: VaultTagDefinitionInfo) {
        uiState.update { state ->
            if (state.tags.any { it.id == tag.id }) {
                return@update state
            }
            state.copy(tags = state.tags + tag).withUpdatedRecommendations()
        }
    }

    private fun onDelete(tag: VaultTagDefinitionInfo) {
        if (!canEdit()) return
        val index = uiState.value.tags.indexOfFirst { it.id == tag.id }
        if (index < 0) return
        uiState.update {
            it.copy(
                tags = it.tags.filterIndexed { i, _ -> i != index },
                pendingUndo = PendingUndoInfo(tag = tag, index = index),
            ).withUpdatedRecommendations()
        }
    }

    private fun onMoveTag(from: Int, to: Int) {
        if (!canEdit()) return
        uiState.update { state ->
            val tags = state.tags
            if (from !in tags.indices || to !in tags.indices || from == to) {
                return@update state
            }
            val newTags = tags.toMutableList().apply { add(to, removeAt(from)) }
            state.copy(tags = newTags)
        }
    }

    private fun onUndoDelete() {
        if (!canEdit()) return
        val undo = uiState.value.pendingUndo ?: return
        uiState.update { state ->
            val newTags = state.tags.filter { it.id != undo.tag.id }.toMutableList()
            val insertIndex = undo.index.coerceIn(0, newTags.size)
            newTags.add(insertIndex, undo.tag)
            state.copy(tags = newTags, pendingUndo = null).withUpdatedRecommendations()
        }
    }

    private fun onRetryClicked() {
        if (uiState.value.saving || uiState.value.saveError.isEmpty() || pendingTags == null) return
        beginSave()
        persistTags(retry = true)
    }

    private fun canEdit(): Boolean {
        return !finishing && !uiState.value.saving && uiState.value.saveError.isEmpty()
    }

    private fun beginSave() {
        uiState.update { it.copy(saving = true, progress = TagsEditState.Progress.PREPARING, saveError = "", pendingUndo = null) }
    }

    private fun persistTags(retry: Boolean) {
        viewModelScope.launchOnDefault {
            val tags = pendingTags ?: return@launchOnDefault
            try {
                val result = if (retry) {
                    VaultChangeCommitter.retry()
                } else {
                    VaultChangeCommitter.commit { vault -> VaultManager.withUpdatedRecordTags(vault, recordId, tags) }
                }
                if (result == null) {
                    finishFailedSave("当前没有可重试的未保存内容，请返回后重新进入密码库。")
                    return@launchOnDefault
                }
                val savedRecord = VaultManager.findRecordById(recordId)
                if (savedRecord == null) {
                    finishFailedSave("待保存的记录已失效，请返回后重新进入密码库。")
                    return@launchOnDefault
                }
                val resolvedTags = VaultManager.findTagDefinitionsByIds(savedRecord.tagDefinitionIdList)
                finishing = true
                pendingTags = null
                uiState.update { it.copy(saving = false, progress = null, saveError = "", tags = resolvedTags) }
                _effect.send(TagsEditEffect.FinishWithResult(resolvedTags))
            } catch (exception: VaultStorageException) {
                finishFailedSave(VaultSaveErrorUtil.message(exception))
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RuntimeException) {
                finishFailedSave("保存标签时发生未知故障，请重试。")
            }
        }
    }

    private fun finishFailedSave(message: String) {
        uiState.update { it.copy(saving = false, progress = null, saveError = "标签变更尚未保存。$message") }
    }

    private fun onSaveStateChanged(saveState: VaultSaveState) {
        if (!uiState.value.saving) return
        val progress = when (saveState) {
            VaultSaveState.Idle,
            is VaultSaveState.Saved,
            is VaultSaveState.SaveFailed -> return

            VaultSaveState.Pending -> TagsEditState.Progress.PREPARING
            is VaultSaveState.Saving -> when (saveState.stage) {
                VaultStorageProgressStage.PREPARING_CANDIDATE -> TagsEditState.Progress.PREPARING
                VaultStorageProgressStage.WRITING_TARGET -> TagsEditState.Progress.WRITING
                VaultStorageProgressStage.VERIFYING_READ_BACK -> TagsEditState.Progress.VERIFYING
                VaultStorageProgressStage.COMMIT_COMPLETE -> TagsEditState.Progress.FINALIZING
            }
        }
        uiState.update { state -> if (state.saving) state.copy(progress = progress) else state }
    }

    private fun TagsEditState.withUpdatedRecommendations(): TagsEditState {
        val selectedTagIds = tags.map { it.id }.toSet()
        return copy(recommendedTags = VaultManager.recommendedTagDefinitionList.filter { it.id !in selectedTagIds })
    }
}