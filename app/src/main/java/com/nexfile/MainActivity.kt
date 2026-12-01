package com.nexfile
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.*
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class MainActivity : AppCompatActivity() {
 private lateinit var list: RecyclerView
 private lateinit var path: TextView
 private lateinit var info: TextView
 private lateinit var search: EditText
 private var folder: DocumentFile? = null
 private var all: List<DocumentFile> = emptyList()
 private val selected = linkedSetOf<Uri>()
 private var clipboard = emptyList<DocumentFile>()
 private var clipboardMove = false
 private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
 private val picker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
  if (uri != null) {
   contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
   folder = DocumentFile.fromTreeUri(this, uri); refresh()
  }
 }
 private val adapter = FileAdapter({ f -> if (selected.isNotEmpty()) toggle(f) else if (f.isDirectory) { folder=f; refresh() } else open(f) }, { f -> actions(f) }, { selected.contains(it.uri) })

 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState); setContentView(R.layout.activity_main)
  list=findViewById(R.id.files); path=findViewById(R.id.path); info=findViewById(R.id.storageInfo); search=findViewById(R.id.search)
  list.layoutManager=LinearLayoutManager(this); list.adapter=adapter
  findViewById<Button>(R.id.chooseStorage).setOnClickListener { picker.launch(null) }
  findViewById<Button>(R.id.cloudButton).setOnClickListener { picker.launch(null); toast("Choose Google Drive or another installed cloud provider") }
  findViewById<Button>(R.id.themeButton).setOnClickListener { toggleTheme() }
  findViewById<Button>(R.id.networkButton).setOnClickListener { networkMenu() }
  findViewById<Button>(R.id.selectAll).setOnClickListener { selected.clear(); selected.addAll(all.map { it.uri }); render() }
  findViewById<Button>(R.id.copyButton).setOnClickListener { setClipboard(false) }
  findViewById<Button>(R.id.moveButton).setOnClickListener { setClipboard(true) }
  findViewById<Button>(R.id.pasteButton).setOnClickListener { paste() }
  findViewById<Button>(R.id.zipButton).setOnClickListener { createZip() }
  findViewById<Button>(R.id.extractButton).setOnClickListener { extractZip() }
  search.addTextChangedListener(object: TextWatcher {
   override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
   override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render(all.filter { (it.name ?: "").contains(s.toString(), true) }) }
   override fun afterTextChanged(s: Editable?) {}
  })
  category(R.id.images,setOf("jpg","jpeg","png","webp","gif","bmp"))
  category(R.id.videos,setOf("mp4","mkv","mov","webm","3gp"))
  category(R.id.audio,setOf("mp3","wav","m4a","ogg","flac","aac"))
  category(R.id.documents,setOf("pdf","doc","docx","txt","xls","xlsx","ppt","pptx","json","xml"))
  category(R.id.apks,setOf("apk"))
  path.setOnClickListener { folder?.parentFile?.let { folder=it; refresh() } ?: picker.launch(null) }
  val dark=getSharedPreferences("settings",MODE_PRIVATE).getBoolean("dark",true)
  AppCompatDelegate.setDefaultNightMode(if(dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO)
 }
 private fun toggleTheme() {
  val prefs=getSharedPreferences("settings",MODE_PRIVATE); val dark=!prefs.getBoolean("dark",true)
  prefs.edit().putBoolean("dark",dark).apply()
  AppCompatDelegate.setDefaultNightMode(if(dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO)
 }
 private fun category(id:Int,ext:Set<String>) { findViewById<Button>(id).setOnClickListener { render(all.filter { (it.name ?: "").substringAfterLast('.', "").lowercase() in ext }) } }
 private fun refresh() {
  val f=folder ?: return; path.text=f.name ?: "Storage"
  scope.launch {
   val items=withContext(Dispatchers.IO) { runCatching { f.listFiles().sortedWith(compareByDescending<DocumentFile>{it.isDirectory}.thenBy{(it.name ?: "").lowercase()}) }.getOrDefault(emptyList()) }
   all=items; selected.clear(); search.setText(""); info.text="STORAGE OVERVIEW\n"+(f.name ?: "Selected storage")+"\n"+items.size+" items"; render()
  }
 }
 private fun render(items:List<DocumentFile> = all) { adapter.submit(items); findViewById<Button>(R.id.selectAll).text=if(selected.isEmpty()) "Select all" else "Selected "+selected.size }
 private fun toggle(f:DocumentFile) { if(!selected.add(f.uri)) selected.remove(f.uri); render() }
 private fun open(f:DocumentFile) { try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(f.uri,contentResolver.getType(f.uri) ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch(_:Exception){toast("No compatible viewer found")} }
 private fun actions(f:DocumentFile) {
  val opts=arrayOf("Open","Select","Share","Rename","Delete","Properties")
  AlertDialog.Builder(this).setTitle(f.name).setItems(opts){_,i->when(opts[i]){
   "Open"->if(f.isDirectory){folder=f;refresh()}else open(f)
   "Select"->toggle(f)
   "Share"->{val intent=Intent(Intent.ACTION_SEND).setType(contentResolver.getType(f.uri) ?: "*/*").putExtra(Intent.EXTRA_STREAM,f.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(intent,"Share file"))}
   "Rename"->{val input=EditText(this).apply{setText(f.name)};AlertDialog.Builder(this).setTitle("Rename").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save"){_,_->if(input.text.toString().isNotBlank()&&f.renameTo(input.text.toString().trim()))refresh()else toast("Rename failed")}.show()}
   "Delete"->AlertDialog.Builder(this).setMessage("Delete "+f.name+"?").setNegativeButton("Cancel",null).setPositiveButton("Delete"){_,_->if(f.delete())refresh()else toast("Delete failed")}.show()
   "Properties"->AlertDialog.Builder(this).setTitle("Properties").setMessage("Name: "+f.name+"\nType: "+(if(f.isDirectory)"Folder" else "File")+"\nSize: "+f.length()+" bytes").setPositiveButton("OK",null).show()
  }}.show()
 }
 private fun setClipboard(move:Boolean) {
  val files=all.filter{selected.contains(it.uri)}
  if(files.isEmpty()){toast("Select files first");return}
  clipboard=files;clipboardMove=move;selected.clear();render();toast(files.size.toString()+" item(s) ready. Open destination and tap Paste.")
 }
 private fun paste() {
  val dest=folder ?: run{toast("Choose destination");return};if(clipboard.isEmpty()){toast("Clipboard is empty");return}
  val items=clipboard;val moving=clipboardMove
  scope.launch {
   val count=withContext(Dispatchers.IO){var n=0;items.forEach{src->runCatching{if(src.isDirectory)copyDir(src,dest)else copyFile(src,dest);if(moving)src.delete();n++}};n}
   clipboard=emptyList();clipboardMove=false;refresh();toast(count.toString()+"/"+items.size+" transferred")
  }
 }
 private fun copyFile(src:DocumentFile,dst:DocumentFile) {
  val target=dst.createFile(contentResolver.getType(src.uri) ?: "application/octet-stream",src.name ?: "file") ?: error("Cannot create file")
  contentResolver.openInputStream(src.uri).use{input->contentResolver.openOutputStream(target.uri).use{output->requireNotNull(input).copyTo(requireNotNull(output))}}
 }
 private fun copyDir(src:DocumentFile,dst:DocumentFile) { val target=dst.createDirectory(src.name ?: "folder") ?: error("Cannot create folder");src.listFiles().forEach{if(it.isDirectory)copyDir(it,target)else copyFile(it,target)} }
 private fun createZip() {
  val files=all.filter{selected.contains(it.uri)};val parent=folder ?: return
  if(files.isEmpty()){toast("Select files/folders");return}
  val input=EditText(this).apply{setText("Archive.zip")}
  AlertDialog.Builder(this).setTitle("Create ZIP").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Create"){_,_->
   scope.launch { val ok=withContext(Dispatchers.IO){runCatching{val archive=parent.createFile("application/zip",input.text.toString().ifBlank{"Archive.zip"})?:error("Cannot create ZIP");ZipOutputStream(BufferedOutputStream(contentResolver.openOutputStream(archive.uri)!!)).use{zip->files.forEach{zipEntry(it,it.name ?: "item",zip)}}}.isSuccess};selected.clear();refresh();toast(if(ok)"ZIP created" else "ZIP creation failed") }
  }.show()
 }
 private fun zipEntry(file:DocumentFile,name:String,zip:ZipOutputStream) {
  if(file.isDirectory){zip.putNextEntry(ZipEntry(name+"/"));zip.closeEntry();file.listFiles().forEach{zipEntry(it,name+"/"+(it.name ?: "item"),zip)}}
  else{zip.putNextEntry(ZipEntry(name));BufferedInputStream(contentResolver.openInputStream(file.uri)!!).use{it.copyTo(zip)};zip.closeEntry()}
 }
 private fun extractZip() {
  val archive=all.firstOrNull{selected.contains(it.uri)&&(it.name ?: "").endsWith(".zip",true)}
  if(archive==null){toast("Select one ZIP file");return};val dest=folder ?: return
  scope.launch {
   val ok=withContext(Dispatchers.IO){runCatching{ZipInputStream(BufferedInputStream(contentResolver.openInputStream(archive.uri)!!)).use{zip->
    while(true){val e=zip.nextEntry?:break;val safe=e.name.replace('\\\\','/');require(!safe.startsWith("/")&&safe.split('/').none{it==".."}){"Unsafe ZIP path"}
     val parts=safe.split('/').filter{it.isNotBlank()}
     if(parts.isNotEmpty()){var p=dest;parts.dropLast(1).forEach{part->p=p.findFile(part)?:p.createDirectory(part)?:error("Cannot create directory")}
      if(e.isDirectory)p.createDirectory(parts.last()) else {val f=p.createFile("application/octet-stream",parts.last())?:error("Cannot create file");contentResolver.openOutputStream(f.uri).use{out->zip.copyTo(requireNotNull(out))}}
     };zip.closeEntry()
    }
   }}.isSuccess}
   selected.clear();refresh();toast(if(ok)"Extracted" else "Extraction failed")
  }
 }
 private fun networkMenu(){AlertDialog.Builder(this).setTitle("Network storage").setItems(arrayOf("FTP / FTPS listing","SMB share listing","WebDAV endpoint check")){_,i->when(i){0->ftpDialog();1->smbDialog();else->webDavDialog()}}.show()}
 private fun inputDialog(title:String,hints:List<String>,done:(List<String>)->Unit){
  val fields=hints.map{EditText(this).apply{hint=it;setSingleLine()}}
  val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,8,24,0);fields.forEach{addView(it)}}
  AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Cancel",null).setPositiveButton("Connect"){_,_->done(fields.map{it.text.toString()})}.show()
 }
 private fun ftpDialog(){inputDialog("FTP / FTPS",listOf("Host","Port (21)","Username","Password")){v->scope.launch{
  val result=withContext(Dispatchers.IO){runCatching{val ftp=org.apache.commons.net.ftp.FTPSClient("TLS",false);ftp.connect(v[0],v[1].ifBlank{"21"}.toInt());check(ftp.login(v[2],v[3])){"Login rejected"};ftp.enterLocalPassiveMode();val names=ftp.listFiles().take(40).joinToString("\n"){it.name};ftp.logout();ftp.disconnect();names}.getOrElse{"FTP error: "+it.message}}
  showResult("FTP listing",result)
 }}}
 private fun smbDialog(){inputDialog("SMB / Windows share",listOf("Server host/IP","Share name","Username","Password","Domain (optional)")){v->scope.launch{
  val result=withContext(Dispatchers.IO){runCatching{
   val client=com.hierynomus.smbj.SMBClient()
   client.use{c->c.connect(v[0]).use{conn->
    val auth=com.hierynomus.smbj.auth.AuthenticationContext(v[2],v[3].toCharArray(),v[4].ifBlank{null})
    conn.authenticate(auth).use{session->
     (session.connectShare(v[1]) as com.hierynomus.smbj.share.DiskShare).use{share->share.list("").take(40).joinToString("\n"){it.fileName}}
    }
   }}
  }.getOrElse{"SMB error: "+it.message}}
  showResult("SMB share listing",result)
 }}}
 private fun webDavDialog(){inputDialog("WebDAV endpoint",listOf("HTTPS WebDAV URL")){v->scope.launch{
  val result=withContext(Dispatchers.IO){runCatching{val c=java.net.URL(v[0]).openConnection() as java.net.HttpURLConnection;c.requestMethod="OPTIONS";c.connectTimeout=10000;c.readTimeout=10000;val code=c.responseCode;c.disconnect();"WebDAV response: HTTP "+code}.getOrElse{"WebDAV error: "+it.message}}
  showResult("WebDAV",result)
 }}}
 private fun showResult(title:String,result:String){AlertDialog.Builder(this).setTitle(title).setMessage(result.ifBlank{"No entries returned"}).setPositiveButton("OK",null).show()}
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
 override fun onDestroy(){scope.cancel();super.onDestroy()}

 private class FileAdapter(val click:(DocumentFile)->Unit,val more:(DocumentFile)->Unit,val isSelected:(DocumentFile)->Boolean):RecyclerView.Adapter<FileAdapter.Holder>(){
  private var data:List<DocumentFile> = emptyList()
  fun submit(items:List<DocumentFile>){data=items;notifyDataSetChanged()}
  class Holder(v:View):RecyclerView.ViewHolder(v){val icon:TextView=v.findViewById(R.id.icon);val name:TextView=v.findViewById(R.id.name);val meta:TextView=v.findViewById(R.id.meta);val selected:TextView=v.findViewById(R.id.selected);val more:TextView=v.findViewById(R.id.more)}
  override fun onCreateViewHolder(p:ViewGroup,t:Int)=Holder(LayoutInflater.from(p.context).inflate(R.layout.item_file,p,false))
  override fun getItemCount()=data.size
  override fun onBindViewHolder(h:Holder,pos:Int){val f=data[pos];h.name.text=f.name ?: "Unnamed";h.icon.text=if(f.isDirectory)"▰" else "▤";h.meta.text=if(f.isDirectory)"Folder" else f.length().toString()+" bytes";h.selected.text=if(isSelected(f))"✓" else "○";h.itemView.setOnClickListener{click(f)};h.itemView.setOnLongClickListener{more(f);true};h.more.setOnClickListener{more(f)}}
 }
}
