package com.nexfile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {
    private lateinit var list: RecyclerView
    private lateinit var path: TextView
    private lateinit var info: TextView
    private lateinit var search: EditText
    private var folder: DocumentFile? = null
    private var all: List<DocumentFile> = emptyList()

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            folder = DocumentFile.fromTreeUri(this, uri)
            refresh()
        }
    }

    private val adapter = FileAdapter({ f ->
        if (f.isDirectory) { folder = f; refresh() } else open(f)
    }, { f -> actions(f) })

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        list = findViewById(R.id.files)
        path = findViewById(R.id.path)
        info = findViewById(R.id.storageInfo)
        search = findViewById(R.id.search)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        findViewById<Button>(R.id.chooseStorage).setOnClickListener { picker.launch(null) }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, before: Int, count: Int) {
                show(all.filter { it.name.orEmpty().contains(s.toString(), true) })
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        category(R.id.images, setOf("jpg","jpeg","png","webp","gif"))
        category(R.id.videos, setOf("mp4","mkv","mov","webm"))
        category(R.id.audio, setOf("mp3","wav","m4a","ogg","flac"))
        category(R.id.documents, setOf("pdf","doc","docx","txt","xls","xlsx"))
        category(R.id.apks, setOf("apk"))
        findViewById<TextView>(R.id.path).setOnClickListener {
            folder?.parentFile?.let { folder = it; refresh() } ?: picker.launch(null)
        }
    }

    private fun category(id: Int, ext: Set<String>) {
        findViewById<Button>(id).setOnClickListener {
            show(all.filter { it.name.orEmpty().substringAfterLast('.', "").lowercase() in ext })
        }
    }

    private fun refresh() {
        val f = folder ?: return
        path.text = f.name ?: "Storage"
        info.text = "STORAGE OVERVIEW\n" + (f.name ?: "Selected storage") + "\nBrowse folders and files"
        all = try { f.listFiles().sortedWith(compareByDescending<DocumentFile> { it.isDirectory }.thenBy { it.name.orEmpty().lowercase() }) } catch (_: Exception) { emptyList() }
        search.setText("")
        show(all)
    }

    private fun show(items: List<DocumentFile>) {
        adapter.submit(items)
    }

    private fun open(f: DocumentFile) {
        try {
            val i = Intent(Intent.ACTION_VIEW).setDataAndType(f.uri, contentResolver.getType(f.uri) ?: "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(i)
        } catch (_: Exception) { Toast.makeText(this, "No compatible viewer found", Toast.LENGTH_SHORT).show() }
    }

    private fun actions(f: DocumentFile) {
        val options = if (f.isFile) arrayOf("Open","Share","Rename","Delete","Properties") else arrayOf("Open","Rename","Delete","Properties")
        AlertDialog.Builder(this).setTitle(f.name).setItems(options) { _, n ->
            when (options[n]) {
                "Open" -> if (f.isDirectory) { folder = f; refresh() } else open(f)
                "Share" -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(contentResolver.getType(f.uri) ?: "*/*").putExtra(Intent.EXTRA_STREAM, f.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share"))
                "Rename" -> rename(f)
                "Delete" -> AlertDialog.Builder(this).setMessage("Delete this item?").setNegativeButton("Cancel", null).setPositiveButton("Delete") { _, _ -> if (f.delete()) refresh() else toast("Delete failed") }.show()
                "Properties" -> AlertDialog.Builder(this).setTitle("Properties").setMessage("Name: " + f.name + "\nType: " + if (f.isDirectory) "Folder" else "File" + "\nSize: " + f.length() + " bytes").setPositiveButton("OK", null).show()
            }
        }.show()
    }

    private fun rename(f: DocumentFile) {
        val input = EditText(this).apply { setText(f.name) }
        AlertDialog.Builder(this).setTitle("Rename").setView(input).setNegativeButton("Cancel", null).setPositiveButton("Save") { _, _ ->
            val value = input.text.toString().trim()
            if (value.isNotEmpty() && f.renameTo(value)) refresh() else toast("Rename failed")
        }.show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private class FileAdapter(val click: (DocumentFile) -> Unit, val more: (DocumentFile) -> Unit) : RecyclerView.Adapter<FileAdapter.Holder>() {
        private var data: List<DocumentFile> = emptyList()
        fun submit(items: List<DocumentFile>) { data = items; notifyDataSetChanged() }
        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val icon: TextView = v.findViewById(R.id.icon)
            val name: TextView = v.findViewById(R.id.name)
            val meta: TextView = v.findViewById(R.id.meta)
            val more: TextView = v.findViewById(R.id.more)
        }
        override fun onCreateViewHolder(p: ViewGroup, t: Int): Holder = Holder(LayoutInflater.from(p.context).inflate(R.layout.item_file, p, false))
        override fun getItemCount() = data.size
        override fun onBindViewHolder(h: Holder, position: Int) {
            val f = data[position]
            h.name.text = f.name ?: "Unnamed"
            h.icon.text = if (f.isDirectory) "▰" else "▤"
            h.meta.text = if (f.isDirectory) "Folder" else f.length().toString() + " bytes"
            h.itemView.setOnClickListener { click(f) }
            h.itemView.setOnLongClickListener { more(f); true }
            h.more.setOnClickListener { more(f) }
        }
    }
}
