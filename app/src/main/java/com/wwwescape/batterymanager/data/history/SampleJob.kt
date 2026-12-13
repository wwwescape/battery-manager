package com.wwwescape.batterymanager.data.history

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.wwwescape.batterymanager.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The only thing this app does in the background: one battery reading about every 15 minutes,
 * a fraction of a second of work. Android batches it with other apps' jobs and holds it back while
 * the phone sleeps deeply, so it never wakes the phone by itself.
 */
class SampleJob : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            runCatching {
                Sampler.capture(applicationContext)
                DrainAlert.check(applicationContext)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 1
        private const val PERIOD = 15L * 60 * 1000

        /** Starts or stops the readings to match Settings. Safe to call on every app start. */
        suspend fun sync(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            val enabled = SettingsRepository.current(context).tracking.enabled
            if (!enabled) {
                scheduler.cancel(JOB_ID)
            } else if (scheduler.getPendingJob(JOB_ID) == null) {
                scheduler.schedule(
                    JobInfo.Builder(JOB_ID, ComponentName(context, SampleJob::class.java))
                        .setPeriodic(PERIOD)
                        .setPersisted(true)
                        .build(),
                )
            }
        }
    }
}
