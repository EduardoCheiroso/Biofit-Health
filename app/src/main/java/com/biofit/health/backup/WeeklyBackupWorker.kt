package com.biofit.health.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.biofit.health.R
import com.biofit.health.data.BiofitDatabase
import com.biofit.health.data.BiofitRepository
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * Worker semanal (WorkManager) para backup automático na pasta escolhida via SAF.
 * Mantém somente as 4 últimas cópias e notifica discretamente se falhar.
 */
class WeeklyBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = BiofitRepository(BiofitDatabase.getInstance(applicationContext))
        val folderUriStr = repository.getAutoBackupFolderUriOnce()
        if (folderUriStr.isNullOrBlank()) {
            return Result.success()
        }

        return runBackupIntoFolder(
            context = applicationContext,
            repository = repository,
            folderUri = Uri.parse(folderUriStr),
            notifyOnFailure = true,
        )
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "biofit_weekly_auto_backup"
        private const val CHANNEL_ID = "biofit_backup_alerts"
        private const val NOTIFICATION_ID = 4091
        private val FILE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")

        fun scheduleWeekly(context: Context) {
            val request = PeriodicWorkRequestBuilder<WeeklyBackupWorker>(7, TimeUnit.DAYS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancelWeekly(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }

        suspend fun runBackupIntoFolder(
            context: Context,
            repository: BiofitRepository,
            folderUri: Uri,
            notifyOnFailure: Boolean,
        ): Result {
            return try {
                val tree = DocumentFile.fromTreeUri(context, folderUri)
                if (tree == null || !tree.canWrite()) {
                    val msg = "Pasta de backup inacessível. Selecione a pasta novamente nas Configurações."
                    repository.recordAutoBackupFailure(msg)
                    if (notifyOnFailure) postFailureNotification(context, msg)
                    return Result.failure()
                }

                val backupJson = repository.exportFullBackupJson()
                val fileName = "${BackupRetentionPolicy.FILE_PREFIX}${LocalDateTime.now().format(FILE_STAMP)}${BackupRetentionPolicy.FILE_SUFFIX}"
                val newFile = tree.createFile("application/json", fileName)
                if (newFile == null) {
                    val msg = "Não foi possível criar o arquivo de backup na pasta escolhida."
                    repository.recordAutoBackupFailure(msg)
                    if (notifyOnFailure) postFailureNotification(context, msg)
                    return Result.failure()
                }

                context.contentResolver.openOutputStream(newFile.uri)?.use { out ->
                    out.write(backupJson.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Falha ao abrir fluxo de gravação do backup.")

                // Retenção: mantém apenas as 4 cópias mais recentes
                val existingFiles = tree.listFiles().filter { it.isFile && it.name != null }
                val candidates = existingFiles.map {
                    BackupFileCandidate(
                        name = it.name.orEmpty(),
                        lastModifiedMs = it.lastModified(),
                    )
                }
                val toDeleteNames = BackupRetentionPolicy.selectFilesToDelete(
                    candidates = candidates,
                    maxToKeep = BackupRetentionPolicy.DEFAULT_MAX_BACKUPS,
                ).map { it.name }.toSet()

                existingFiles.forEach { doc ->
                    if (doc.name in toDeleteNames) {
                        doc.delete()
                    }
                }

                repository.recordAutoBackupSuccess(System.currentTimeMillis())
                Result.success()
            } catch (e: Exception) {
                val msg = e.message ?: "Erro inesperado ao gerar backup automático."
                repository.recordAutoBackupFailure(msg)
                if (notifyOnFailure) postFailureNotification(context, msg)
                Result.failure()
            }
        }

        private fun postFailureNotification(context: Context, message: String) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Avisos de backup",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Avisa caso o backup automático semanal falhe"
            }
            nm.createNotificationChannel(channel)

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_calendar)
                .setContentTitle("Falha no backup automático do Biofit-Health")
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
        }
    }
}
