package com.bonepeople.android.starvault.global.storage

import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object VaultChangeCommitter {
    private val mutableSaveState = MutableStateFlow<VaultSaveState>(VaultSaveState.Idle)
    val saveState: StateFlow<VaultSaveState> = mutableSaveState.asStateFlow()
    private val commitMutex = Mutex()
    private val stateLock = Any()
    private var stateSessionToken: Any? = null
    private val vaultStorage: VaultStorage by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { VaultStorage() }

    suspend fun commit(change: (VaultInfo) -> VaultInfo): VaultStorageResultInfo {
        val sessionToken = VaultManager.captureSessionToken() ?: throw unavailableSessionFailure()
        return withContext(Dispatchers.Default) {
            commitMutex.withLock {
                val changed = try {
                    VaultManager.applyChange(sessionToken, change)
                } catch (exception: VaultCodecException) {
                    throw changeValidationFailure(exception)
                }
                if (!changed) throw unavailableSessionFailure()
                publishState(sessionToken, VaultSaveState.Pending)
                saveUntilCurrent(sessionToken)
            }
        }
    }

    suspend fun retry(): VaultStorageResultInfo? {
        val sessionToken = VaultManager.captureSessionToken() ?: return null
        return withContext(Dispatchers.Default) {
            commitMutex.withLock {
                if (!VaultManager.hasUnpersistedChanges(sessionToken)) return@withLock null
                publishState(sessionToken, VaultSaveState.Pending)
                saveUntilCurrent(sessionToken)
            }
        }
    }

    internal fun reset(sessionToken: Any?) {
        synchronized(stateLock) {
            stateSessionToken = sessionToken
            mutableSaveState.value = VaultSaveState.Idle
        }
    }

    internal fun markPending(sessionToken: Any) {
        publishState(sessionToken, VaultSaveState.Pending)
    }

    private suspend fun saveUntilCurrent(sessionToken: Any): VaultStorageResultInfo {
        var result: VaultStorageResultInfo
        while (true) {
            result = try {
                saveWithPacedProgress(sessionToken)
            } catch (exception: VaultStorageException) {
                publishFailure(sessionToken, exception)
                throw exception
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: RuntimeException) {
                val failure = VaultStorageException.IoFailure(VaultOperationStage.SAVE, exception)
                publishFailure(sessionToken, failure)
                throw failure
            }
            if (VaultManager.runIfPersistenceState(sessionToken, false) { publishState(sessionToken, VaultSaveState.Saved(result.revision)) }) return result
            if (VaultManager.captureSessionToken() !== sessionToken) throw unavailableSessionFailure()
            publishState(sessionToken, VaultSaveState.Pending)
        }
    }

    private suspend fun saveWithPacedProgress(sessionToken: Any): VaultStorageResultInfo = coroutineScope {
        val progressChannel = Channel<VaultStorageProgressStage>(capacity = Channel.UNLIMITED)
        val progressJob = launch {
            for (stage in progressChannel) {
                publishState(sessionToken, VaultSaveState.Saving(stage))
                delay(MIN_PROGRESS_STAGE_DURATION_MILLIS)
            }
        }
        val result = runCatching {
            vaultStorage.save(sessionToken) { stage -> progressChannel.trySend(stage).getOrThrow() }
        }
        progressChannel.close()
        progressJob.join()
        result.getOrThrow()
    }

    private fun publishFailure(sessionToken: Any, failure: VaultStorageException) {
        VaultManager.runIfPersistenceState(sessionToken, true) { publishState(sessionToken, VaultSaveState.SaveFailed(failure)) }
    }

    private fun publishState(sessionToken: Any, state: VaultSaveState) {
        synchronized(stateLock) {
            if (stateSessionToken === sessionToken) mutableSaveState.value = state
        }
    }

    private fun changeValidationFailure(exception: VaultCodecException): VaultStorageException {
        return when (exception) {
            is VaultCodecException.InvalidFile -> VaultStorageException.InvalidFile(VaultOperationStage.SAVE, exception)
            is VaultCodecException.AuthenticationFailed -> VaultStorageException.AuthenticationFailed(VaultOperationStage.SAVE, exception)
            is VaultCodecException.Unsupported -> VaultStorageException.Unsupported(VaultOperationStage.SAVE, exception)
            is VaultCodecException.ResourceLimitExceeded -> VaultStorageException.ResourceLimitExceeded(VaultOperationStage.SAVE, exception.limit, exception)
        }
    }

    private fun unavailableSessionFailure(): VaultStorageException.IoFailure {
        return VaultStorageException.IoFailure(VaultOperationStage.SAVE, IllegalStateException("No matching active vault session"))
    }

    private const val MIN_PROGRESS_STAGE_DURATION_MILLIS = 500L
}