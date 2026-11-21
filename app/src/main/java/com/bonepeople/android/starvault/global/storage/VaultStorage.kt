package com.bonepeople.android.starvault.global.storage

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.bonepeople.android.starvault.global.VaultManager
import com.bonepeople.android.starvault.global.data.VaultInfo
import com.bonepeople.android.widget.ApplicationHolder
import java.io.File
import java.io.IOException
import java.util.UUID

class VaultStorage {
    private val contentResolver: ContentResolver = ApplicationHolder.app.contentResolver
    private val documentStorage = VaultDocumentStorage()
    private val recentMetadataStorage = VaultRecentMetadataStorage()
    private val validCopyStorage = VaultValidCopyStorage()

    fun create(
        uri: Uri,
        vaultName: String,
        password: CharArray,
        onProgress: (VaultStorageProgressStage) -> Unit = {},
    ): VaultStorageResultInfo {
        return synchronized(operationLock) {
            val progress = progressNotifier(onProgress)
            progress(VaultStorageProgressStage.PREPARING_CANDIDATE)
            val stablePassword = password.copyOf()
            var preparedDocument: PreparedDocument? = null
            try {
                val payload = VaultPayloadInfo(
                    revision = VaultFileProtocol.INITIAL_REVISION,
                    vault = VaultInfo(
                        id = UUID.randomUUID().toString(),
                        name = vaultName.trim(),
                    ),
                )
                val document = prepareCreatedDocument(uri, payload, stablePassword, progress)
                preparedDocument = document
                commitPreparedDocument(uri, document, VaultOperationStage.SAVE).also {
                    preparedDocument = null
                    progress(VaultStorageProgressStage.COMMIT_COMPLETE)
                }
            } catch (throwable: Throwable) {
                preparedDocument?.close()?.let(throwable::addSuppressed)
                throw throwable
            } finally {
                stablePassword.fill('\u0000')
            }
        }
    }

    fun open(
        uri: Uri,
        password: CharArray,
    ): VaultStorageResultInfo {
        return synchronized(operationLock) {
            val stablePassword = password.copyOf()
            var preparedDocument: PreparedDocument? = null
            try {
                val document = prepareOpenedDocument(uri, stablePassword)
                preparedDocument = document
                commitPreparedDocument(uri, document, VaultOperationStage.OPEN).also {
                    preparedDocument = null
                }
            } catch (throwable: Throwable) {
                preparedDocument?.close()?.let(throwable::addSuppressed)
                throw throwable
            } finally {
                stablePassword.fill('\u0000')
            }
        }
    }

    fun save(
        onProgress: (VaultStorageProgressStage) -> Unit = {},
    ): VaultStorageResultInfo {
        return synchronized(operationLock) {
            val sessionToken = VaultManager.captureSessionToken() ?: throw VaultStorageException.IoFailure(
                VaultOperationStage.SAVE,
                IllegalStateException("No active vault session"),
            )
            val snapshot = requireSaveSnapshot(sessionToken)
            save(snapshot, onProgress)
        }
    }

    internal fun save(
        sessionToken: Any,
        onProgress: (VaultStorageProgressStage) -> Unit = {},
    ): VaultStorageResultInfo {
        return synchronized(operationLock) {
            save(requireSaveSnapshot(sessionToken), onProgress)
        }
    }

    fun recover(
        recoveryInfo: VaultRecoveryInfo,
        password: CharArray,
    ): VaultStorageResultInfo {
        return synchronized(operationLock) {
            val currentSession = requireCurrentSession(VaultOperationStage.RECOVER)
            requireRecoveryTarget(currentSession, recoveryInfo)
            val stablePassword = password.copyOf()
            var preparedDocument: PreparedDocument? = null
            try {
                val document = validCopyStorage.useCopy(
                    vaultId = recoveryInfo.vaultId,
                    operationStage = VaultOperationStage.RECOVER,
                ) { validCopy ->
                    prepareRecoveredDocument(recoveryInfo, validCopy, stablePassword)
                }
                preparedDocument = document
                commitPreparedDocument(
                    recoveryInfo.uri,
                    document,
                    VaultOperationStage.RECOVER,
                ).also {
                    preparedDocument = null
                }
            } catch (throwable: Throwable) {
                preparedDocument?.close()?.let(throwable::addSuppressed)
                throw throwable
            } finally {
                stablePassword.fill('\u0000')
            }
        }
    }

    private fun prepareCreatedDocument(
        uri: Uri,
        payload: VaultPayloadInfo,
        password: CharArray,
        onProgress: (VaultStorageProgressStage) -> Unit,
    ): PreparedDocument {
        var capturedDocument: PreparedDocument? = null
        return try {
            documentStorage.writeVerified(
                uri = uri,
                payload = payload,
                password = password,
                onProgress = onProgress,
            ) { encryptedFile, document, fileKey ->
                prepareDocument(uri, encryptedFile, document, fileKey, VaultOperationStage.SAVE).also {
                    capturedDocument = it
                }
            }.also {
                capturedDocument = null
            }
        } catch (throwable: Throwable) {
            capturedDocument?.close()?.let(throwable::addSuppressed)
            throw throwable
        }
    }

    private fun save(
        snapshot: VaultManager.SaveSnapshot,
        onProgress: (VaultStorageProgressStage) -> Unit,
    ): VaultStorageResultInfo {
        val currentSession = snapshot.session
        val progress = progressNotifier(onProgress)
        progress(VaultStorageProgressStage.PREPARING_CANDIDATE)
        val recoveryInfo = VaultRecoveryInfo(
            uri = currentSession.uri,
            vaultId = currentSession.vaultId,
            revision = currentSession.revision,
        )
        var recoveryAvailable = false
        var preparedDocument: PreparedDocument? = null
        try {
            val payload = snapshot.payload.copy(revision = nextRevision(snapshot.payload.revision))
            val document = currentSession.useKeyMaterial { salt, fileKey ->
                validCopyStorage.useCopy(
                    vaultId = recoveryInfo.vaultId,
                    operationStage = VaultOperationStage.SAVE,
                ) { validCopy ->
                    documentStorage.verifyPrivateFileWithKey(
                        sourceFile = validCopy,
                        salt = salt,
                        fileKey = fileKey,
                        expectedVaultId = recoveryInfo.vaultId,
                        expectedRevision = recoveryInfo.revision,
                        stage = VaultOperationStage.SAVE,
                    )
                }
                recoveryAvailable = true
                prepareSavedDocument(currentSession.uri, payload, salt, fileKey, progress)
            }
            preparedDocument = document
            return commitPreparedDocument(
                uri = currentSession.uri,
                preparedDocument = document,
                operationStage = VaultOperationStage.SAVE,
                saveSnapshot = snapshot,
            ).also {
                preparedDocument = null
                progress(VaultStorageProgressStage.COMMIT_COMPLETE)
            }
        } catch (throwable: Throwable) {
            preparedDocument?.close()?.let(throwable::addSuppressed)
            if (recoveryAvailable && throwable is VaultStorageException.IoFailure && throwable.recoveryInfo == null) {
                throw VaultStorageException.IoFailure(stage = throwable.stage, cause = throwable, recoveryInfo = recoveryInfo)
            }
            throw throwable
        }
    }

    private fun prepareOpenedDocument(
        uri: Uri,
        password: CharArray,
    ): PreparedDocument {
        var capturedDocument: PreparedDocument? = null
        return try {
            documentStorage.readVerified(uri, password) { encryptedFile, document, fileKey ->
                prepareDocument(uri, encryptedFile, document, fileKey, VaultOperationStage.OPEN).also {
                    capturedDocument = it
                }
            }.also {
                capturedDocument = null
            }
        } catch (throwable: Throwable) {
            capturedDocument?.close()?.let(throwable::addSuppressed)
            throw throwable
        }
    }

    private fun prepareSavedDocument(
        uri: Uri,
        payload: VaultPayloadInfo,
        salt: ByteArray,
        fileKey: ByteArray,
        onProgress: (VaultStorageProgressStage) -> Unit,
    ): PreparedDocument {
        var capturedDocument: PreparedDocument? = null
        return try {
            documentStorage.writeVerifiedWithKey(
                uri = uri,
                payload = payload,
                salt = salt,
                fileKey = fileKey,
                onProgress = onProgress,
            ) { encryptedFile, document, verifiedFileKey ->
                prepareDocument(
                    uri,
                    encryptedFile,
                    document,
                    verifiedFileKey,
                    VaultOperationStage.SAVE,
                ).also {
                    capturedDocument = it
                }
            }.also {
                capturedDocument = null
            }
        } catch (throwable: Throwable) {
            capturedDocument?.close()?.let(throwable::addSuppressed)
            throw throwable
        }
    }

    private fun prepareRecoveredDocument(
        recoveryInfo: VaultRecoveryInfo,
        validCopy: File,
        password: CharArray,
    ): PreparedDocument {
        var capturedDocument: PreparedDocument? = null
        return try {
            documentStorage.recoverVerified(
                uri = recoveryInfo.uri,
                sourceFile = validCopy,
                password = password,
                expectedVaultId = recoveryInfo.vaultId,
                expectedRevision = recoveryInfo.revision,
            ) { encryptedFile, document, fileKey ->
                prepareDocument(
                    recoveryInfo.uri,
                    encryptedFile,
                    document,
                    fileKey,
                    VaultOperationStage.RECOVER,
                ).also {
                    capturedDocument = it
                }
            }.also {
                capturedDocument = null
            }
        } catch (throwable: Throwable) {
            capturedDocument?.close()?.let(throwable::addSuppressed)
            throw throwable
        }
    }

    private fun prepareDocument(
        uri: Uri,
        encryptedFile: File,
        document: VaultDecodedDocumentInfo,
        fileKey: ByteArray,
        operationStage: VaultOperationStage,
    ): PreparedDocument {
        val stagedCopy = validCopyStorage.stage(
            vaultId = document.payload.vault.id,
            sourceFile = encryptedFile,
            operationStage = operationStage,
        )
        return try {
            val session = VaultSessionInfo(
                uri = uri,
                payload = document.payload,
                keyMaterial = VaultSessionKeyMaterial(document.header.salt, fileKey),
            )
            PreparedDocument(session, stagedCopy)
        } catch (throwable: Throwable) {
            stagedCopy.discard()?.let(throwable::addSuppressed)
            throw throwable
        }
    }

    private fun commitPreparedDocument(
        uri: Uri,
        preparedDocument: PreparedDocument,
        operationStage: VaultOperationStage,
        saveSnapshot: VaultManager.SaveSnapshot? = null,
    ): VaultStorageResultInfo {
        val displayName = queryDisplayName(uri, operationStage)
        val permissionChange = persistUriPermission(uri, operationStage)
        val replacement = try {
            validCopyStorage.replace(preparedDocument.stagedCopy)
        } catch (throwable: Throwable) {
            permissionChange.rollback()?.let(throwable::addSuppressed)
            throw throwable
        }
        val session = preparedDocument.session
        val metadata = VaultRecentMetadataInfo(
            uri = uri,
            vaultId = session.vaultId,
            displayName = displayName,
            revision = session.revision,
        )
        try {
            recentMetadataStorage.save(metadata)
        } catch (exception: IOException) {
            val failure = VaultStorageException.IoFailure(operationStage, exception)
            replacement.rollback()?.let(failure::addSuppressed)
            permissionChange.rollback()?.let(failure::addSuppressed)
            throw failure
        } catch (exception: SecurityException) {
            val failure = VaultStorageException.IoFailure(operationStage, exception)
            replacement.rollback()?.let(failure::addSuppressed)
            permissionChange.rollback()?.let(failure::addSuppressed)
            throw failure
        } catch (exception: RuntimeException) {
            val failure = VaultStorageException.IoFailure(operationStage, exception)
            replacement.rollback()?.let(failure::addSuppressed)
            permissionChange.rollback()?.let(failure::addSuppressed)
            throw failure
        }
        if (saveSnapshot == null) VaultManager.establishSession(session) else VaultManager.commitSave(saveSnapshot, session)
        preparedDocument.releaseSession()
        replacement.complete()
        return VaultStorageResultInfo(
            session = session,
            displayName = displayName,
            vaultId = session.vaultId,
            revision = session.revision,
        )
    }

    private fun requireCurrentSession(operationStage: VaultOperationStage): VaultSessionInfo {
        return VaultManager.currentSession ?: throw VaultStorageException.IoFailure(
            operationStage,
            IllegalStateException("No active vault session"),
        )
    }

    private fun requireSaveSnapshot(sessionToken: Any): VaultManager.SaveSnapshot {
        return VaultManager.captureSaveSnapshot(sessionToken) ?: throw VaultStorageException.IoFailure(
            VaultOperationStage.SAVE,
            IllegalStateException("No matching active vault session"),
        )
    }

    private fun requireRecoveryTarget(
        currentSession: VaultSessionInfo,
        recoveryInfo: VaultRecoveryInfo,
    ) {
        if (
            currentSession.uri != recoveryInfo.uri ||
            currentSession.vaultId != recoveryInfo.vaultId ||
            currentSession.revision != recoveryInfo.revision
        ) {
            throw VaultStorageException.InvalidFile(
                VaultOperationStage.RECOVER,
                IllegalArgumentException("Recovery target does not match the active session"),
            )
        }
    }

    private fun nextRevision(currentRevision: Long): Long {
        if (currentRevision == Long.MAX_VALUE) {
            throw VaultStorageException.InvalidFile(
                VaultOperationStage.SAVE,
                ArithmeticException("Vault revision cannot be incremented"),
            )
        }
        return currentRevision + 1L
    }

    private fun progressNotifier(
        onProgress: (VaultStorageProgressStage) -> Unit,
    ): (VaultStorageProgressStage) -> Unit {
        return { stage ->
            try {
                onProgress(stage)
            } catch (_: RuntimeException) {
            }
        }
    }

    private fun queryDisplayName(uri: Uri, operationStage: VaultOperationStage): String {
        try {
            val cursor = contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            ) ?: throw IOException("Document provider returned no metadata cursor")
            cursor.use {
                if (!it.moveToFirst()) throw IOException("Document metadata is empty")
                val columnIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (columnIndex < 0) throw IOException("Document display name is unavailable")
                return it.getString(columnIndex)?.takeIf { value -> value.isNotEmpty() }
                    ?: throw IOException("Document display name is empty")
            }
        } catch (exception: IOException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        } catch (exception: SecurityException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        } catch (exception: IllegalArgumentException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        } catch (exception: UnsupportedOperationException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        } catch (exception: RuntimeException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        }
    }

    private fun persistUriPermission(
        uri: Uri,
        operationStage: VaultOperationStage,
    ): PersistedPermissionChange {
        val previousFlags = persistedPermissionFlags(uri, operationStage)
        try {
            takePersistableUriPermission(uri, READ_WRITE_URI_PERMISSION_FLAGS, operationStage)
        } catch (readWriteFailure: VaultStorageException.IoFailure) {
            if (operationStage != VaultOperationStage.OPEN) throw readWriteFailure
            try {
                takePersistableUriPermission(uri, READ_URI_PERMISSION_FLAG, operationStage)
            } catch (readFailure: VaultStorageException.IoFailure) {
                readFailure.addSuppressed(readWriteFailure)
                throw readFailure
            }
        }
        val currentFlags = persistedPermissionFlags(uri, operationStage)
        val newlyPersistedFlags = currentFlags and previousFlags.inv() and READ_WRITE_URI_PERMISSION_FLAGS
        val requiredFlags = if (operationStage == VaultOperationStage.OPEN) {
            READ_URI_PERMISSION_FLAG
        } else {
            READ_WRITE_URI_PERMISSION_FLAGS
        }
        if (currentFlags and requiredFlags != requiredFlags) {
            val failure = VaultStorageException.IoFailure(
                operationStage,
                IOException("Document permission was not persisted"),
            )
            PersistedPermissionChange(uri, newlyPersistedFlags, operationStage).rollback()
                ?.let(failure::addSuppressed)
            throw failure
        }
        return PersistedPermissionChange(uri, newlyPersistedFlags, operationStage)
    }

    private fun takePersistableUriPermission(
        uri: Uri,
        flags: Int,
        operationStage: VaultOperationStage,
    ) {
        try {
            contentResolver.takePersistableUriPermission(uri, flags)
        } catch (exception: SecurityException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        } catch (exception: IllegalArgumentException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        } catch (exception: UnsupportedOperationException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        } catch (exception: RuntimeException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        }
    }

    private fun persistedPermissionFlags(uri: Uri, operationStage: VaultOperationStage): Int {
        try {
            var flags = 0
            contentResolver.persistedUriPermissions
                .filter { it.uri == uri }
                .forEach { permission ->
                    if (permission.isReadPermission) {
                        flags = flags or Intent.FLAG_GRANT_READ_URI_PERMISSION
                    }
                    if (permission.isWritePermission) {
                        flags = flags or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    }
                }
            return flags
        } catch (exception: SecurityException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        } catch (exception: RuntimeException) {
            throw VaultStorageException.IoFailure(operationStage, exception)
        }
    }

    private inner class PersistedPermissionChange(
        private val uri: Uri,
        private val flags: Int,
        private val operationStage: VaultOperationStage,
    ) {
        fun rollback(): VaultStorageException.IoFailure? {
            if (flags == 0) return null
            return try {
                contentResolver.releasePersistableUriPermission(uri, flags)
                null
            } catch (exception: SecurityException) {
                VaultStorageException.IoFailure(operationStage, exception)
            } catch (exception: IllegalArgumentException) {
                VaultStorageException.IoFailure(operationStage, exception)
            } catch (exception: UnsupportedOperationException) {
                VaultStorageException.IoFailure(operationStage, exception)
            } catch (exception: RuntimeException) {
                VaultStorageException.IoFailure(operationStage, exception)
            }
        }
    }

    private class PreparedDocument(
        val session: VaultSessionInfo,
        val stagedCopy: VaultValidCopyStorage.StagedCopy,
    ) {
        private var ownsSession = true

        fun releaseSession() {
            ownsSession = false
        }

        fun close(): VaultStorageException.IoFailure? {
            if (ownsSession) session.close()
            return stagedCopy.discard()
        }
    }

    companion object {
        private val operationLock = Any()
        private const val READ_URI_PERMISSION_FLAG = Intent.FLAG_GRANT_READ_URI_PERMISSION
        private val READ_WRITE_URI_PERMISSION_FLAGS =
            READ_URI_PERMISSION_FLAG or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}