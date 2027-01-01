package com.ngson.mppxer

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.mpxj.reader.UniversalProjectReader
import java.io.File
import java.io.FileInputStream
import java.io.IOException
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
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(intent, REQUEST_OPEN_FILE)
            }
        }
        status = TextView(this).apply {
            text = "Chưa mở dự án. Chọn tệp đã tải về máy hoặc trong bộ nhớ điện thoại."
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
            val uri = data?.data ?: return
            try {
                val granted = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                if (granted != 0) contentResolver.takePersistableUriPermission(uri, granted)
            } catch (_: SecurityException) {
                // Some document providers grant a temporary, non-persistable read permission.
            } catch (_: IllegalArgumentException) {
                // Continue with the temporary permission supplied by the picker.
            }
            importProject(uri)
        }
    }

    private fun displayName(uri: Uri): String {
        var name = "project"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index) ?: name
            }
        }
        return name
    }

    private fun copyDocument(uri: Uri, target: File): Long {
        var firstError: Exception? = null
        try {
            val input = contentResolver.openInputStream(uri)
                ?: throw IOException("Nhà cung cấp tệp không mở được luồng nội dung.")
            input.use { source -> target.outputStream().use { output -> source.copyTo(output) } }
            if (target.length() > 0L) return target.length()
            throw IOException("Nhà cung cấp tệp trả về nội dung rỗng.")
        } catch (e: Exception) {
            firstError = e
            target.delete()
        }

        try {
            val descriptor = contentResolver.openFileDescriptor(uri, "r")
                ?: throw IOException("Không lấy được file descriptor.")
            descriptor.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { source ->
                    target.outputStream().use { output -> source.copyTo(output) }
                }
            }
            if (target.length() > 0L) return target.length()
            throw IOException("File descriptor không trả về dữ liệu.")
        } catch (e: Exception) {
            target.delete()
            firstError?.addSuppressed(e)
            val detail = firstError?.message ?: e.message ?: "Không rõ nguyên nhân"
            throw IOException(
                "Android không lấy được nội dung tệp từ ứng dụng lưu trữ ($detail). " +
                    "Hãy tải tệp xuống bộ nhớ trong/Download của điện thoại rồi chọn lại từ mục Download.",
                firstError ?: e
            )
        }
    }

    private fun importProject(uri: Uri) {
        status.text = "Đang sao chép và đọc tệp dự án..."
        results.removeAllViews()
        worker.execute {
            var temp: File? = null
            try {
                val safeName = displayName(uri).substringAfterLast('/').substringAfterLast('\\')
                val extension = safeName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (extension !in setOf("mpp", "xer", "xml")) {
                    throw IOException("Định dạng .$extension chưa hỗ trợ. Hãy chọn file .MPP, .XER hoặc .XML.")
                }
                temp = File(cacheDir, "project_import_${System.currentTimeMillis()}.$extension")
                val copiedBytes = copyDocument(uri, temp!!)
                val project = UniversalProjectReader().read(temp!!)
                    ?: throw IOException("MPXJ không nhận diện được cấu trúc tệp.")
                val tasks = project.tasks.filter { it.name != null }
                runOnUiThread {
                    status.text = "Đã đọc: $safeName\nDung lượng: $copiedBytes byte • Số công việc: ${tasks.size}"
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
            } catch (e: Exception) {
                android.util.Log.e("MPP_XER", "Project import failed", e)
                val message = e.message ?: e.javaClass.simpleName
                runOnUiThread {
                    status.text = "Không đọc được tệp: $message"
                }
            } finally {
                temp?.delete()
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
