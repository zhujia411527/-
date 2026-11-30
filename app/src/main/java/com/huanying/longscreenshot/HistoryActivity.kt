package com.huanying.longscreenshot

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class HistoryActivity : Activity() {
    private var latestUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 40, 32, 24)
            setBackgroundColor(0xFFF7F8FA.toInt())
        }
        val title = TextView(this).apply {
            text = "截图历史"
            textSize = 26f
            setTextColor(0xFF151922.toInt())
        }
        root.addView(title)
        val subtitle = TextView(this).apply {
            text = "最近保存的幻影长截图"
            textSize = 14f
            setTextColor(0xFF697386.toInt())
            setPadding(0, 8, 0, 24)
        }
        root.addView(subtitle)

        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("%Pictures/HuanYingLongScreenshot%")
        val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        val cursor = contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, selection, args, sort
        )
        var count = 0
        cursor?.use {
            val idCol = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = it.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            while (it.moveToNext()) {
                val uri = Uri.withAppendedPath(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    it.getLong(idCol).toString()
                )
                val name = it.getString(nameCol) ?: "长截图"
                if (latestUri == null) latestUri = uri
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, 12, 0, 18)
                }
                val label = TextView(this).apply {
                    text = name
                    textSize = 14f
                    setTextColor(0xFF303846.toInt())
                }
                row.addView(label)
                val image = ImageView(this).apply {
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    maxHeight = 650
                    setImageURI(uri)
                    setOnClickListener {
                        latestUri = uri
                        Toast.makeText(this@HistoryActivity, "已选中这张图片，可分享", Toast.LENGTH_SHORT).show()
                    }
                }
                row.addView(image)
                list.addView(row)
                count++
            }
        }
        if (count == 0) {
            list.addView(TextView(this).apply {
                text = "还没有长截图。完成一次截图后，图片会显示在这里。"
                textSize = 15f
                setTextColor(0xFF697386.toInt())
                setPadding(0, 30, 0, 30)
            })
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val share = Button(this).apply {
            text = "分享选中的长图"
            isAllCaps = false
            setOnClickListener { shareLatest() }
        }
        root.addView(share)
        setContentView(root)
    }

    private fun shareLatest() {
        val uri = latestUri
        if (uri == null) {
            Toast.makeText(this, "暂无可分享的图片", Toast.LENGTH_SHORT).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "分享长截图"))
    }
}
