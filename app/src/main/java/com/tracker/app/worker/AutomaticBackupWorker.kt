package com.tracker.app.worker

import android.content.Context
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tracker.app.TrackerApplication
import com.tracker.app.data.backup.BackupPasswordStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class AutomaticBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as TrackerApplication).container
        val preferences = container.preferencesRepository
        val settings = preferences.getSettingsOnce()
        if (!settings.automaticBackupEnabled) return Result.success()

        val folder = settings.backupFolderUri
        val protectedPassword = settings.backupPasswordCiphertext
        if (folder.isNullOrBlank() || protectedPassword.isNullOrBlank()) {
            preferences.reportBackupFailure("Choose a backup folder and password to enable automatic backups.")
            return Result.failure()
        }

        var createdDocument: android.net.Uri? = null
        val password = try {
            BackupPasswordStore().decrypt(protectedPassword)
        } catch (error: Exception) {
            preferences.reportBackupFailure("Could not unlock the backup password: ${error.message}")
            return Result.failure()
        }
        try {
            val treeUri = android.net.Uri.parse(folder)
            val parentDocumentUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val filename = "tracker-auto-${FILE_DATE.format(Instant.now())}.tracker"
            val documentUri = DocumentsContract.createDocument(
                applicationContext.contentResolver,
                parentDocumentUri,
                "application/octet-stream",
                filename
            ) ?: throw IllegalStateException("The selected folder could not create a backup file")
            createdDocument = documentUri

            val output = applicationContext.contentResolver.openOutputStream(documentUri)
                ?: throw IllegalStateException("The backup file could not be opened for writing")
            output.use { container.backupExportManager.exportEncryptedBackup(it, password) }
            retainLatestSeven(treeUri)
            preferences.reportBackupSuccess(System.currentTimeMillis())
            return Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            createdDocument?.let { uri ->
                runCatching { DocumentsContract.deleteDocument(applicationContext.contentResolver, uri) }
            }
            preferences.reportBackupFailure(error.message ?: "Automatic backup failed")
            return Result.retry()
        } finally {
            password.fill('\u0000')
        }
    }

    private fun retainLatestSeven(treeUri: android.net.Uri) {
        val resolver = applicationContext.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val documents = mutableListOf<Pair<String, android.net.Uri>>()
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameColumn) ?: continue
                if (!name.startsWith(BACKUP_PREFIX) || !name.endsWith(BACKUP_SUFFIX)) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idColumn))
                documents += name to uri
            }
        } ?: throw IllegalStateException("The selected folder could not be listed for retention")

        documents.sortedByDescending { it.first }.drop(MAX_BACKUPS).forEach { (_, uri) ->
            if (!DocumentsContract.deleteDocument(resolver, uri)) {
                throw IllegalStateException("Could not remove an expired automatic backup")
            }
        }
    }

    companion object {
        private const val WORK_NAME = "tracker_automatic_backup"
        private const val BACKUP_PREFIX = "tracker-auto-"
        private const val BACKUP_SUFFIX = ".tracker"
        private const val MAX_BACKUPS = 7
        private val FILE_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss")
            .withZone(ZoneId.of("UTC"))

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AutomaticBackupWorker>(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
