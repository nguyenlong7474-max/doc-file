package vn.docfile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.*
import android.webkit.*
import android.widget.*
import java.io.File
import java.util.concurrent.Executors

class ViewActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var file: File? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(ProgressBar(this))
        worker.execute {
            try {
                val f = load()
                runOnUiThread { if (!isDestroyed) show(f) }
            } catch (e: Exception) { fail() }
        }
    }

    private fun fail() = runOnUiThread {
        Toast.makeText(this, "Không mở được file này", Toast.LENGTH_LONG).show(); finish()
    }

    // Chép file vào bộ nhớ app để lần sau mở lại được; giữ 20 file gần nhất
    private fun load(): File {
        val dir = recentDir(this)
        val uri = intent.data
        val f = if (uri == null) File(dir, intent.getStringExtra("name")!!) else {
            var name = "tai-lieu"
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) name = it.getString(0) ?: name
            }
            name = File(name).name
            if (!name.contains('.')) MimeTypeMap.getSingleton()
                .getExtensionFromMimeType(contentResolver.getType(uri))?.let { name += ".$it" }
            val tmp = File(cacheDir, "tmp")
            contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            File(dir, name).also { tmp.copyTo(it, true); tmp.delete() }
        }
        f.setLastModified(System.currentTimeMillis())
        dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(20).forEach { it.delete() }
        return f
    }

    private fun show(f: File) {
        file = f; title = f.name
        when (f.extension.lowercase()) {
            "pdf", "docx", "xlsx", "xls", "csv", "txt", "jpg", "jpeg", "png", "gif", "webp", "bmp" -> showWeb(f)
            else -> setContentView(Button(this).apply {
                text = "Mở bằng app khác"; setOnClickListener { openOther() }
            })
        }
    }

    private fun showWeb(f: File) {
        val web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true; builtInZoomControls = true; displayZoomControls = false
            useWideViewPort = true; loadWithOverviewMode = true; allowFileAccess = false
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = true
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                if (r.url.host != "app.local") return null
                val p = r.url.path!!.removePrefix("/")
                return try {
                    if (p == "file") WebResourceResponse(mimeOf(f.name), null, f.inputStream())
                    else WebResourceResponse(if (p.endsWith(".js")) "text/javascript" else "text/html",
                        "utf-8", assets.open(p))
                } catch (e: Exception) { null }
            }
        }
        setContentView(web)
        web.loadUrl("https://app.local/view.html?t=" + Uri.encode(f.extension.lowercase()))
    }

    private fun openOther() {
        val f = file ?: return
        val uri = Uri.Builder().scheme("content").authority("vn.docfile.files").appendPath(f.name).build()
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(f.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(view, "Mở bằng"))
    }

    override fun onCreateOptionsMenu(m: Menu): Boolean {
        m.add(0, 1, 0, "Mở bằng app khác")
        return true
    }

    override fun onOptionsItemSelected(i: MenuItem): Boolean {
        if (i.itemId == 1) openOther()
        return true
    }

    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
