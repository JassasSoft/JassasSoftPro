package com.jassas.softpro
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
private val KW=Regex("\\b(fun|val|var|class|object|if|else|when|return|import|package|suspend|override|private|data|sealed|interface|companion|true|false|null|function|const|let|new|void|public|static|final|try|catch|finally|throw|for|while|break|continue|in|is|as|this|super)\\b")
private val STR=Regex("\"(?:[^\"\\\\\\n]|\\\\.)*\"|'(?:[^'\\\\\\n]|\\\\.)*'")
private val CMT=Regex("//[^\\n]*|/\\*[\\s\\S]*?\\*/|<!--[\\s\\S]*?-->")
private val NUM=Regex("\\b\\d+(\\.\\d+)?\\b")
private val TAG=Regex("</?[A-Za-z][A-Za-z0-9-]*")
private fun highlight(code:String):AnnotatedString{val b=AnnotatedString.Builder(code)
    fun paint(rx:Regex,color:Color)=rx.findAll(code).forEach{b.addStyle(SpanStyle(color=color),it.range.first,it.range.last+1)}
    paint(KW,Color(0xFF6EA8FF));paint(NUM,Color(0xFF00D49A));paint(TAG,Color(0xFFFF8A65));paint(STR,Color(0xFFFFC857));paint(CMT,Color(0xFF7A8CA8));return b.toAnnotatedString()}
private val CodeColors=VisualTransformation{text->TransformedText(highlight(text.text),OffsetMapping.Identity)}
@Composable
fun EditorScreen(project:ProjectInfo){
    val scope=rememberCoroutineScope()
    var files by remember{mutableStateOf<List<File>>(emptyList())};var current by remember{mutableStateOf<File?>(null)}
    var value by remember{mutableStateOf(TextFieldValue(""))};var savedText by remember{mutableStateOf("")}
    var status by remember{mutableStateOf<String?>(null)};var error by remember{mutableStateOf<String?>(null)}
    var showHistory by remember{mutableStateOf(false)};var showDiscard by remember{mutableStateOf(false)}
    val undoStack=remember{ArrayDeque<TextFieldValue>()};val dirty=value.text!=savedText
    LaunchedEffect(project){files=withContext(Dispatchers.IO){Projects.files(project)}}
    fun openFile(f:File){scope.launch{try{val text=withContext(Dispatchers.IO){Projects.read(project,f)}
        current=f;value=TextFieldValue(text);savedText=text;undoStack.clear();error=null;status=null}catch(e:Exception){error=e.message}}}
    fun save(){val f=current?:return;scope.launch{try{withContext(Dispatchers.IO){Projects.save(project,f,value.text)}
        savedText=value.text;status="تم الحفظ ✓"}catch(e:Exception){error=e.message}}}
    BackHandler(enabled=current!=null){if(dirty)showDiscard=true else current=null}
    val f=current
    if(f==null){LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        item{Text("📝 "+project.name,fontSize=20.sp,fontWeight=FontWeight.Bold);Text("اضغط ملفاً لتحريره",color=Muted,fontSize=13.sp)
            error?.let{Text(it,color=MaterialTheme.colorScheme.error)}}
        items(files,key={it.path}){file->Card(onClick={openFile(file)},modifier=Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Surface2)){
            Text(file.relativeTo(project.dir).path,Modifier.padding(14.dp),fontFamily=FontFamily.Monospace,fontSize=14.sp)}}}
    }else{Column(Modifier.fillMaxSize().padding(12.dp)){
        Text(f.relativeTo(project.dir).path,fontFamily=FontFamily.Monospace,color=Gold,fontSize=13.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            TextButton(enabled=dirty,onClick={save()}){Text("💾 حفظ")}
            TextButton(enabled=undoStack.isNotEmpty(),onClick={value=undoStack.removeLast()}){Text("↩ تراجع")}
            TextButton(onClick={showHistory=true}){Text("⏪ النسخ")}
            TextButton(onClick={if(dirty)showDiscard=true else current=null}){Text("إغلاق")}}
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr){
            OutlinedTextField(value=value,onValueChange={new->if(new.text!=value.text){undoStack.addLast(value);if(undoStack.size>50)undoStack.removeFirst()};value=new},
                modifier=Modifier.fillMaxWidth().weight(1f),textStyle=TextStyle(fontFamily=FontFamily.Monospace,fontSize=14.sp,color=Ink),visualTransformation=CodeColors)}
        status?.let{Text(it,color=Emerald,fontSize=12.sp)};error?.let{Text(it,color=MaterialTheme.colorScheme.error,fontSize=12.sp)}}}
    if(showDiscard)AlertDialog(onDismissRequest={showDiscard=false},title={Text("تغييرات غير محفوظة")},text={Text("حفظ التعديلات قبل الإغلاق؟")},
        confirmButton={TextButton(onClick={showDiscard=false;save();current=null}){Text("حفظ وإغلاق")}},
        dismissButton={Row{TextButton(onClick={showDiscard=false;value=TextFieldValue(savedText);current=null}){Text("تجاهل")};TextButton(onClick={showDiscard=false}){Text("متابعة")}}})
    if(showHistory&&f!=null){val snaps=remember(f){Projects.history(project,f)}
        AlertDialog(onDismissRequest={showHistory=false},title={Text("⏪ Time Machine")},
            text={if(snaps.isEmpty())Text("لا توجد لقطات بعد — تُنشأ مع كل حفظ.")
                else Column{snaps.take(10).forEach{s->TextButton(onClick={scope.launch{withContext(Dispatchers.IO){Projects.restore(project,f,s)}
                    val t=withContext(Dispatchers.IO){Projects.read(project,f)};value=TextFieldValue(t);savedText=t;showHistory=false;status="تم الاسترجاع ✓"}}){
                    Text(DateFormat.getDateTimeInstance().format(Date(s.nameWithoutExtension.toLong())))}}}},
            confirmButton={TextButton(onClick={showHistory=false}){Text("إغلاق")}})}
}
