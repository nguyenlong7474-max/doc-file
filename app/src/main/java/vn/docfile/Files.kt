package vn.docfile

import android.content.*
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File

fun recentDir(c: Context) = File(c.filesDir, "recent").apply { mkdirs() }
fun mimeOf(name: String) = MimeTypeMap.getSingleton()
    .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "*/*"

// Cho phép app khác đọc file khi bấm "Mở bằng app khác"
class Files : ContentProvider() {
    private fun file(u: Uri) = File(recentDir(context!!), File(u.lastPathSegment!!).name)
    override fun onCreate() = true
    override fun openFile(u: Uri, mode: String) =
        ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY)
    override fun getType(u: Uri) = mimeOf(file(u).name)
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor {
        val f = file(u)
        return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
            .apply { addRow(arrayOf<Any>(f.name, f.length())) }
    }
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
