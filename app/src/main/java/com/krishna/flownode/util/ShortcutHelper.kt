package com.krishna.flownode.util

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.krishna.flownode.MainActivity
import com.krishna.flownode.R
import com.krishna.flownode.model.Workflow

object ShortcutHelper {

    const val EXTRA_RUN_WORKFLOW_ID = "flownode_run_workflow_id"

    fun pinWorkflowShortcut(context: Context, workflow: Workflow): Boolean {
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!sm.isRequestPinShortcutSupported) return false

        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_RUN_WORKFLOW_ID, workflow.id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val info = ShortcutInfo.Builder(context, "wf_pin_${workflow.id}")
            .setShortLabel(workflow.name.take(18))
            .setLongLabel("Run ${workflow.name}")
            .setIcon(Icon.createWithResource(context, R.drawable.ic_launcher_foreground))
            .setIntent(intent)
            .build()

        return runCatching { sm.requestPinShortcut(info, null) }.getOrDefault(false)
    }
}
