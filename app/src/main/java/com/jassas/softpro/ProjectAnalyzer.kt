package com.jassas.softpro
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.ZipInputStream
data class ProjectReport(val type:String,val fileCount:Int,val kotlinCount:Int,val javaCount:Int,val xmlCount:Int,val hasManifest:Boolean,val hasIndex:Boolean,val recommendation:String)
object ProjectAnalyzer {
    private const val MAX_FILES=10_000
    private const val MAX_BYTES=200L*1024L*1024L
    private const val MAX_ENTRY=50L*1024L*1024L
    suspend fun inspect(context:Context,uri:Uri):ProjectReport=withContext(Dispatchers.IO){
        var files=0;var entries=0;var kotlin=0;var java=0;var xml=0;var totalBytes=0L
        var manifest=false;var gradle=false;var html=false;var flutter=false;var native=false
        val input=context.contentResolver.openInputStream(uri)?:error("تعذر فتح الملف")
        ZipInputStream(input.buffered()).use{zip->
            val buffer=ByteArray(8192)
            while(true){
                val entry=zip.nextEntry?:break
                entries++
                require(entries<=MAX_FILES){"عدد عناصر الأرشيف يتجاوز الحد المسموح"}
                val name=entry.name.replace('\\','/').lowercase()
                require(!name.startsWith("/")&&name.split("/").none{it==".."}){"مسار ملف غير مقبول"}
                var entryBytes=0L
                while(true){val count=zip.read(buffer);if(count==-1)break;totalBytes+=count;entryBytes+=count
                    require(totalBytes<=MAX_BYTES){"حجم المشروع بعد فك الضغط كبير جداً"}
                    require(entryBytes<=MAX_ENTRY){"ملف واحد داخل الأرشيف كبير جداً"}}
                if(!entry.isDirectory){files++
                    when{name.endsWith(".kt")->kotlin++;name.endsWith(".java")->java++;name.endsWith(".xml")->xml++}
                    when(name.substringAfterLast('/')){"androidmanifest.xml"->manifest=true
                        "build.gradle","build.gradle.kts","settings.gradle","settings.gradle.kts"->gradle=true
                        "index.html"->html=true;"pubspec.yaml"->flutter=true;"cmakelists.txt","android.mk"->native=true}}
                zip.closeEntry()}}
        require(files>0){"الأرشيف فارغ أو ليس ملف ZIP صالحاً"}
        val type=when{flutter->"Dart / Flutter محتمل";native&&manifest->"Android NDK محتمل";gradle&&manifest->"Android Gradle";html->"Web Application";kotlin>0->"Kotlin Source";java>0->"Java Source";else->"غير معروف"}
        val recommendation=when{flutter||native->"يحتاج إلى بيئة بناء متخصصة";gradle&&manifest->"يوصى بالبناء السحابي لمشاريع Gradle";html->"جاهز للتحويل إلى APK عبر قالب WebView";kotlin>0||java>0->"يحتاج إلى مشروع Android متكامل";else->"راجع الملفات المطلوبة"}
        ProjectReport(type,files,kotlin,java,xml,manifest,html,recommendation)}
}
