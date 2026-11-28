package com.krishna.flownode.engine

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.model.Workflow
import java.util.concurrent.TimeUnit

class ScheduleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val workflowId = inputData.getString(KEY_WORKFLOW_ID) ?: return Result.failure()
        val repo = WorkflowRepository(applicationContext)
        val wf = repo.loadWorkflows().firstOrNull { it.id == workflowId } ?: return Result.success()
        if (!wf.isActive) return Result.success()

        val isRss = wf.nodes.any { it.typeId == "trigger_rss_feed" }
        val engine = WorkflowEngine(applicationContext, repo)
        if (isRss) {
            val rec = engine.execute(wf, triggerSource = "RSS Poll")
            val firstOut = rec.steps.firstOrNull()?.outputJson.orEmpty()
            repo.kvSet("_last_rss_${wf.id}", firstOut.take(120))
        } else {
            engine.execute(wf, triggerSource = "Schedule")
        }
        return Result.success()
    }

    companion object {
        private const val KEY_WORKFLOW_ID = "workflow_id"

        fun syncSchedule(context: Context, workflow: Workflow) {
            val wm = WorkManager.getInstance(context)
            val uniqueName = "flownode_sched_${workflow.id}"
            val schedNode = workflow.nodes.firstOrNull { it.typeId == "trigger_schedule" || it.typeId == "trigger_rss_feed" }

            if (!workflow.isActive || schedNode == null) {
                wm.cancelUniqueWork(uniqueName)
                return
            }

            val minutes = schedNode.params["intervalMinutes"]?.toLongOrNull()?.coerceAtLeast(15L) ?: 15L
            val req = PeriodicWorkRequestBuilder<ScheduleWorker>(minutes, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_WORKFLOW_ID to workflow.id))
                .build()

            wm.enqueueUniquePeriodicWork(uniqueName, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
