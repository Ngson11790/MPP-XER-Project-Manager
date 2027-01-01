package com.ngson.mppxer

import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.mpxj.reader.UniversalProjectReader
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private val worker = Executors.newSingleThreadExecutor()

    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) importProject(uri)
    }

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
            setOnClickListener { openFile.launch(arrayOf("*/*")) }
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
                runOnUiThread { status.text = "Không đọc được tệp: ${e.message ?: "Lỗi không xác định"}" }
            }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}
