package com.ngson.mppxer

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.mpxj.reader.UniversalProjectReader
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 32, 24, 24)
        }
        val title = TextView(this).apply {
            text = "MPP-XER PROJECT MANAGER"
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 20)
        }
        val subtitle = TextView(this).apply {
            text = "Quản lý tiến độ thi công • Microsoft Project • Primavera P6"
            textSize = 14f
            gravity = Gravity.CENTER
        }
        val open = Button(this).apply {
            text = "MỞ FILE MPP / XER / XML"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, REQUEST_OPEN_FILE)
            }
        }
        status = TextView(this).apply {
            text = "Chưa mở dự án. Chọn một tệp tiến độ để bắt đầu."
            textSize = 15f
            setPadding(0, 18, 0, 18)
        }
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(results) }
        root.addView(title)
        root.addView(subtitle)
        root.addView(open, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        root.addView(status)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OPEN_FILE && resultCode == RESULT_OK) {
            data?.data?.let { importProject(it) }
        }
    }

    private fun importProject(uri: Uri) {
        status.text = "Đang đọc tệp dự án..."
        results.removeAllViews()
        worker.execute {
            try {
                val input = contentResolver.openInputStream(uri) ?: error("Không thể mở tệp.")
                val temp = File(cacheDir, "project_import_${System.currentTimeMillis()}")
                input.use { source -> temp.outputStream().use { target -> source.copyTo(target) } }
                val project = UniversalProjectReader().read(temp)
                val tasks = project.tasks.filter { it.name != null }
                runOnUiThread {
                    status.text = "Đã đọc dự án • Số công việc: ${tasks.size}"
                    tasks.take(500).forEach { task ->
                        val start = task.start?.let { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(it) } ?: "—"
                        val finish = task.finish?.let { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(it) } ?: "—"
                        val row = TextView(this).apply {
                            text = "${task.id ?: ""}. ${task.name}\nBắt đầu: $start  |  Kết thúc: $finish"
                            textSize = 14f
                            setPadding(8, 12, 8, 12)
                        }
                        results.addView(row)
                    }
                    if (tasks.size > 500) status.append("\nĐang hiển thị 500 công việc đầu tiên.")
                }
                temp.delete()
            } catch (e: Exception) {
                android.util.Log.e("MPP_XER", "Project import failed", e)
                runOnUiThread { status.text = "Không đọc được tệp: ${e.message ?: "Lỗi không xác định"}" }
            }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_OPEN_FILE = 1001
    }
}
