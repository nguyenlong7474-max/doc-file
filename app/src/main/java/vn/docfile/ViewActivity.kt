package vn.docfile

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.view.*
import android.webkit.*
import android.widget.*
import java.io.File
import java.util.concurrent.Executors

class ViewActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var pdf: PdfRenderer? = null
    private var file: File? = null
    private var zoom = 1f
    private var pages: ListView? = null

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
        file = f; title = f.name; invalidateOptionsMenu()
        when (f.extension.lowercase()) {
            "pdf" -> showPdf(f)
            "docx", "xlsx", "xls", "csv", "txt", "jpg", "jpeg", "png", "gif", "webp", "bmp" -> showWeb(f)
            else -> {
                setContentView(Button(this).apply {
                    text = "Mở bằng app khác"; setOnClickListener { openOther() }
                })
            }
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

    private fun showPdf(f: File) {
        try {
            pdf = PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY))
        } catch (e: Exception) { fail(); return }
        val count = pdf!!.pageCount
        val list = ListView(this)
        pages = list
        list.adapter = object : BaseAdapter() {
            override fun getCount() = count
            override fun getItem(i: Int) = i
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, old: View?, parent: ViewGroup): View {
                val img = old as? ImageView ?: ImageView(this@ViewActivity).apply {
                    adjustViewBounds = true; minimumHeight = 800; setPadding(0, 0, 0, 12)
                }
                img.tag = i; img.setImageDrawable(null)
                val width = minOf((resources.displayMetrics.widthPixels * zoom).toInt(), 2200)
                worker.execute {
                    val r = pdf ?: return@execute
                    if (img.tag != i) return@execute
                    val bmp = r.openPage(i).use { p ->
                        Bitmap.createBitmap(width, width * p.height / p.width, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE)
                            p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                    runOnUiThread { if (img.tag == i) img.setImageBitmap(bmp) }
                }
                return img
            }
        }
        setContentView(HorizontalScrollView(this).apply {
            isFillViewport = true
            // Lớp FrameLayout giúp ListView giữ đúng chiều rộng khi phóng to
            addView(FrameLayout(this@ViewActivity).apply {
                addView(list, FrameLayout.LayoutParams(resources.displayMetrics.widthPixels, -1))
            })
        })
    }

    private fun setZoom(z: Float) {
        val list = pages ?: return
        zoom = z.coerceIn(1f, 4f)
        list.layoutParams = list.layoutParams.apply { width = (resources.displayMetrics.widthPixels * zoom).toInt() }
        (list.adapter as BaseAdapter).notifyDataSetChanged()
    }

    // Phóng to, thu nhỏ PDF bằng hai ngón tay
    private var pinch = 1f
    private var multi = false
    private val detector by lazy {
        ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(d: ScaleGestureDetector): Boolean { pinch = 1f; return true }
            override fun onScale(d: ScaleGestureDetector): Boolean { pinch *= d.scaleFactor; return true }
            override fun onScaleEnd(d: ScaleGestureDetector) { setZoom(zoom * pinch) }
        })
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (pages == null) return super.dispatchTouchEvent(e)
        detector.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_DOWN) multi = false
        if (e.pointerCount > 1 && !multi) {
            multi = true
            val cancel = MotionEvent.obtain(e)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
        return if (multi) true else super.dispatchTouchEvent(e)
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
        if (file?.extension.equals("pdf", true)) {
            m.add(0, 2, 0, "Phóng to").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            m.add(0, 3, 0, "Thu nhỏ").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        }
        return true
    }

    override fun onOptionsItemSelected(i: MenuItem): Boolean {
        when (i.itemId) { 1 -> openOther(); 2 -> setZoom(zoom + 0.5f); 3 -> setZoom(zoom - 0.5f) }
        return true
    }

    override fun onDestroy() {
        worker.execute { pdf?.close(); pdf = null }
        worker.shutdown()
        super.onDestroy()
    }
}
