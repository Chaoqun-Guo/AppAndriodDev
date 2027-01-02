package com.gogogo.appgo.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.gogogo.appgo.data.AppBackupManager
import com.gogogo.appgo.data.BackupExtrasCollector
import com.gogogo.appgo.data.BackupRetentionPolicy
import com.gogogo.appgo.data.WebDavBackupClient
import com.gogogo.appgo.data.WebDavBackupHelper
import com.gogogo.appgo.data.WebDavConfigStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Zero-dependency periodic cloud backup job backed by Android's built-in [JobScheduler].
 * Respects `AutoBackupPolicy.periodicDays` (0 = off, 1 = daily, 7 = weekly), `wifiOnly`,
 * and `maxRetainedCount` retention pruning. Never backs up encrypted passwords or API secrets.
 */
object PeriodicCloudBackupScheduler {
    private const val JOB_ID = 4310
    private const val ONE_DAY_MILLIS = 24L * 60L * 60L * 1000L

    fun sync(context: Context) {
        val appCtx = context.applicationContext
        val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val policy = WebDavConfigStore.loadAutoPolicy(appCtx)
        val cfg = WebDavConfigStore.load(appCtx)
        if (policy.periodicDays <= 0 || !cfg.isConfigured) {
            scheduler.cancel(JOB_ID)
            return
        }
        val intervalMs = policy.periodicDays.toLong() * ONE_DAY_MILLIS
        val netRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .apply {
                if (policy.wifiOnly) {
                    addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                }
            }
            .build()
        val existing = scheduler.getPendingJob(JOB_ID)
        val existingUnmetered = existing?.requiredNetwork
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        if (existing != null && existing.intervalMillis == intervalMs && existingUnmetered == policy.wifiOnly) {
            return
        }
        val component = ComponentName(appCtx, PeriodicCloudBackupJobService::class.java)
        val jobInfo = JobInfo.Builder(JOB_ID, component)
            .setPeriodic(intervalMs)
            .setRequiredNetwork(netRequest)
            .setRequiresBatteryNotLow(true)
            .build()
        runCatching { scheduler.schedule(jobInfo) }
    }
}

class PeriodicCloudBackupJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val appCtx = applicationContext
        val cfg = WebDavConfigStore.load(appCtx)
        val policy = WebDavConfigStore.loadAutoPolicy(appCtx)
        if (!cfg.isConfigured || policy.periodicDays <= 0) {
            return false
        }
        runningJob = scope.launch {
            val fileName = WebDavBackupHelper.buildBackupFileName()
            val tempZip = File(appCtx.cacheDir, "periodic_$fileName")
            var succeeded = false
            try {
                val extras = BackupExtrasCollector.collectFromPrefs(appCtx)
                tempZip.outputStream().use { out ->
                    AppBackupManager.exportToZip(appCtx.filesDir, out, extraConfigEntries = extras).getOrThrow()
                }
                WebDavBackupClient.uploadBackup(cfg, fileName, tempZip).getOrThrow()
                if (policy.maxRetainedCount > 0) {
                    val list = WebDavBackupClient.listBackups(cfg).getOrDefault(emptyList())
                    val expired = BackupRetentionPolicy.selectExpired(list, policy.maxRetainedCount)
                    expired.forEach { oldItem ->
                        WebDavBackupClient.deleteBackup(cfg, oldItem)
                    }
                }
                succeeded = true
            } catch (_: Throwable) {
                succeeded = false
            } finally {
                runCatching { if (tempZip.exists()) tempZip.delete() }
                jobFinished(params, !succeeded)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        runningJob?.cancel()
        return true
    }
}
