package com.huanying.longscreenshot

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.net.Uri
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val requestCapture = 41
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (22 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
            setBackgroundColor(0xFFF7F8FA.toInt())
        }
        val title = TextView(this).apply {
            text = "幻影长截图"
            textSize = 30f
            setTextColor(0xFF151922.toInt())
        }
        val subtitle = TextView(this).apply {
            text = "滚动捕获 · 智能拼接 · 高清保存"
            textSize = 14f
            setTextColor(0xFF697386.toInt())
            setPadding(0, 10, 0, pad)
        }
        val status = TextView(this).apply {
            text = "准备就绪\n\n使用说明：先开启无障碍滚动权限，再点击开始。系统会请求屏幕录制授权。"
            textSize = 15f
            setTextColor(0xFF303846.toInt())
            setPadding(0, pad, 0, pad)
        }
        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }
        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(status)
        layout.addView(button("① 开启自动滚动权限") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "请找到并开启「幻影长截图」", Toast.LENGTH_LONG).show()
        })
        layout.addView(button("② 开启悬浮球") {
            if (!Settings.canDrawOverlays(this)) {
                val overlayIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(overlayIntent)
            } else {
                startService(Intent(this, FloatingControlService::class.java))
                Toast.makeText(this, "悬浮球已开启", Toast.LENGTH_SHORT).show()
            }
        })
        layout.addView(button("③ 开始长截图") {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
        })
        layout.addView(button("④ 查看截图历史 / 分享") {
            startActivity(Intent(this, HistoryActivity::class.java))
        })
        setContentView(layout)
    }

    @Deprecated("Deprecated in Android; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra("resultCode", resultCode)
                putExtra("projectionData", data)
            }
            startForegroundService(service)
            Toast.makeText(this, "已授权。请切换到要截取的页面；服务将开始捕获。", Toast.LENGTH_LONG).show()
        }
    }
}
