package ru.frezesov.rhythm

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class ReminderJob : JobService() {
    private val tasks = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        tasks[params.jobId] = CoroutineScope(Dispatchers.Main).launch {
            withContext(Dispatchers.IO) { Reminders.refresh(applicationContext, params.jobId) }
            tasks.remove(params.jobId)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        tasks.remove(params.jobId)?.cancel()
        return true
    }

    companion object {
        private const val FIRST = 81
        private const val SECOND = 82

        // На некоторых устройствах при заморозке приложения система снимает обычные будильники.
        // Планируем только ближайшее событие. Новая задача не должна отменять ещё работающую.
        fun schedule(context: Context, target: Long?, running: Int?) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val id = if (running == FIRST) SECOND else FIRST
            val other = if (id == FIRST) SECOND else FIRST
            if (other != running && scheduler.getPendingJob(other) != null) scheduler.cancel(other)
            val pending = scheduler.getPendingJob(id)
            if (target == null) {
                if (pending != null) scheduler.cancel(id)
                return
            }
            val delay = (target - System.currentTimeMillis()).coerceAtLeast(0)
            val elapsed = SystemClock.elapsedRealtime() + delay
            if (pending != null && abs(pending.extras.getLong("when") - elapsed) < 1000) return
            val job = JobInfo.Builder(id, ComponentName(context, ReminderJob::class.java))
                .setMinimumLatency(delay)
                .setOverrideDeadline(delay + 60_000)
                .setPersisted(true)
                .setExtras(PersistableBundle().apply { putLong("when", elapsed) })
                .build()
            if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
                Log.w("Rhythm", "JobScheduler rejected backup reminder")
            }
        }
    }
}
