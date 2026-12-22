package vn.docfile

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.*
import java.io.File

class MainActivity : Activity() {
    private lateinit var search: EditText
    private lateinit var list: ListView
    private var files = listOf<File>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val open = Button(this).apply { text = "Chọn file để mở" }
        search = EditText(this).apply { hint = "Tìm theo tên file đã mở"; setSingleLine() }
        list = ListView(this)
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(open); addView(search); addView(list)
        })
        open.setOnClickListener {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1)
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = show()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        list.setOnItemClickListener { _, _, i, _ ->
            startActivity(Intent(this, ViewActivity::class.java).putExtra("name", files[i].name))
        }
    }

    override fun onResume() { super.onResume(); show() }

    private fun show() {
        files = recentDir(this).listFiles().orEmpty()
            .filter { it.name.contains(search.text.toString(), true) }
            .sortedByDescending { it.lastModified() }
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, files.map { it.name })
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (res == RESULT_OK) startActivity(Intent(this, ViewActivity::class.java).setData(uri))
    }
}
