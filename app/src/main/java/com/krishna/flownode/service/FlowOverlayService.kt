package com.krishna.flownode.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.krishna.flownode.data.WorkflowRepository
import com.krishna.flownode.engine.WorkflowEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FlowOverlayService : Service() {

    private var wm: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var expanded = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        isRunning = true
        wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        buildOverlay()
    }

    private fun buildOverlay() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 18
            y = 320
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val pill = TextView(this).apply {
            text = "⚡ Flow"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(28, 18, 28, 18)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF6D5A"))
                cornerRadius = 48f
            }
        }

        val menuBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = android.view.View.GONE
            setPadding(16, 14, 16, 14)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6161922"))
                setStroke(2, Color.parseColor("#2C3245"))
                cornerRadius = 28f
            }
        }

        fun refreshMenu() {
            menuBox.removeAllViews()
            val repo = WorkflowRepository(applicationContext)
            val wfs = repo.loadWorkflows().take(6)
            wfs.forEach { wf ->
                val item = TextView(this).apply {
                    text = "▶ ${wf.name}"
                    setTextColor(Color.parseColor("#F3F4F6"))
                    textSize = 12f
                    setPadding(14, 14, 14, 14)
                    setOnClickListener {
                        expanded = false
                        menuBox.visibility = android.view.View.GONE
                        Toast.makeText(applicationContext, "Running ${wf.name}...", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            WorkflowEngine(applicationContext, repo).execute(wf, triggerSource = "Overlay")
                        }
                    }
                }
                menuBox.addView(item)
            }
        }

        var initY = 0
        var touchY = 0f
        var moved = false
        pill.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { initY = params.y; touchY = ev.rawY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (ev.rawY - touchY).toInt()
                    if (kotlin.math.abs(dy) > 8) moved = true
                    params.y = initY + dy
                    runCatching { wm?.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        expanded = !expanded
                        if (expanded) refreshMenu()
                        menuBox.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(pill)
        container.addView(menuBox)
        rootView = container
        runCatching { wm?.addView(container, params) }
    }

    override fun onDestroy() {
        isRunning = false
        rootView?.let { runCatching { wm?.removeView(it) } }
        rootView = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var isRunning: Boolean = false

        fun start(context: Context) {
            runCatching { context.startService(Intent(context, FlowOverlayService::class.java)) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, FlowOverlayService::class.java)) }
        }
    }
}
