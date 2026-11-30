package com.huanying.longscreenshot

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class FloatingControlService : Service() {
    private lateinit var wm: WindowManager
    private var panel: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请先允许显示在其他应用上层", Toast.LENGTH_LONG).show()
            stopSelf()
            return
        }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showPanel()
    }

    private fun showPanel() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(12, 12, 12, 12)
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 32, 45))
                cornerRadius = 42f
                setStroke(1, Color.rgb(80, 95, 120))
            }
        }
        fun item(label: String, onClick: () -> Unit) = TextView(this).apply {
            text = label
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(10, 12, 10, 12)
            setOnClickListener { onClick() }
        }
        root.addView(item("幻影") {
            val launch = packageManager.getLaunchIntentForPackage(packageName)
            launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (launch != null) startActivity(launch)
        })
        root.addView(item("暂停") {
            startService(Intent(this, CaptureService::class.java).setAction(CaptureService.ACTION_PAUSE))
            Toast.makeText(this, "已发送暂停指令", Toast.LENGTH_SHORT).show()
        })
        root.addView(item("继续") {
            startService(Intent(this, CaptureService::class.java).setAction(CaptureService.ACTION_RESUME))
            Toast.makeText(this, "已发送继续指令", Toast.LENGTH_SHORT).show()
        })
        root.addView(item("停止") {
            startService(Intent(this, CaptureService::class.java).setAction(CaptureService.ACTION_STOP))
            Toast.makeText(this, "已发送停止指令", Toast.LENGTH_SHORT).show()
        })
        root.addView(item("隐藏") { stopSelf() })

        val type = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = 12
            y = 0
        }
        var startX = 0f
        var startY = 0f
        var initialX = 0
        var initialY = 0
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX; startY = event.rawY
                    initialX = p.x; initialY = p.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = initialX + (startX - event.rawX).toInt()
                    p.y = initialY + (event.rawY - startY).toInt()
                    wm.updateViewLayout(root, p)
                    true
                }
                else -> false
            }
        }
        panel = root
        params = p
        wm.addView(root, p)
    }

    override fun onDestroy() {
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
