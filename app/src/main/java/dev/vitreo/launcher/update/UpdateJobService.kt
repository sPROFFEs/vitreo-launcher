package dev.vitreo.launcher.update

import android.app.job.JobService
import android.app.job.JobParameters
import kotlinx.coroutines.*

class UpdateJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        AppUpdates.initialize(this)
        job?.cancel()
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) { AppUpdates.backgroundCheck() }
            } finally {
                // A stopped check can finish its I/O after a replacement has started.
                if (job === coroutineContext[Job]) {
                    job = null
                    jobFinished(params, false)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        job = null
        return true
    }

    override fun onDestroy() {
        job = null
        scope.cancel()
        super.onDestroy()
    }
}
