package com.jassas.softpro
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
data class Diagnosis(val title:String,val explanation:String,val fix:String)
object ErrorDoctor {
    private val rules:List<Pair<Regex,Diagnosis>>=listOf(
        Regex("Unresolved reference:\\s*(\\w+)") to Diagnosis("مرجع غير معروف","الكود يستدعي اسماً غير معرّف. غالباً اسم ملف/كلاس مختلف أو استيراد ناقص.","راجع الإملاء وأضف import الصحيح."),
        Regex("(?i)cannot find symbol") to Diagnosis("رمز غير موجود","المترجم لا يعرف المتغير أو الدالة.","تأكد من تعريفه قبل الاستخدام."),
        Regex("(?i)INSTALL_PARSE_FAILED_NO_CERTIFICATES") to Diagnosis("الحزمة غير موقّعة","أندرويد رفض التثبيت لأن APK بلا توقيع.","أعد البناء من جساس ليوقّع الحزمة."),
        Regex("(?i)INSTALL_FAILED_UPDATE_INCOMPATIBLE") to Diagnosis("توقيع مختلف","التطبيق المثبت موقّع بمفتاح آخر.","احذف النسخة القديمة ثم ثبّت الجديدة."),
        Regex("(?i)Duplicate class") to Diagnosis("كلاس مكرر","مكتبتان تحتويان نفس الكلاسات.","وحّد إصدارات المكتبات."),
        Regex("(?i)Manifest merger failed") to Diagnosis("تعارض Manifest","إعدادات مكتبة تتعارض مع Manifest.","أضف tools:replace للخاصية المتعارضة."),
        Regex("(?i)OutOfMemoryError") to Diagnosis("نفاد الذاكرة","المشروع أكبر من ذاكرة البناء.","قلّص الأصول الكبيرة."),
        Regex("(?i)AAPT: error") to Diagnosis("خطأ موارد","ملف موارد XML غير صالح.","صحح الوسم/الخاصية المذكورة."))
    fun diagnose(text:String):List<Diagnosis>=rules.filter{it.first.containsMatchIn(text)}.map{it.second}
}
@Composable
fun AssistantScreen() {
    var input by remember{mutableStateOf("")};var results by remember{mutableStateOf<List<Diagnosis>?>(null)}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("🩺 Jassas Error Doctor",fontSize=22.sp,fontWeight=FontWeight.Bold,color=Gold)
        Text("الصق خطأ البناء أو التثبيت وسأشرحه بالعربي. قواعد محلية بدون إنترنت.",color=Muted,fontSize=13.sp)
        OutlinedTextField(input,{input=it},label={Text("نص الخطأ")},modifier=Modifier.fillMaxWidth().height(140.dp))
        Button(onClick={results=ErrorDoctor.diagnose(input)},enabled=input.isNotBlank()){Text("افحص الخطأ")}
        results?.let{list->if(list.isEmpty())Text("لم أتعرف على نمط معروف.",color=Muted)
            list.forEach{d->Card(colors=CardDefaults.cardColors(containerColor=Surface2)){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text("🔎 "+d.title,fontWeight=FontWeight.Bold);Text(d.explanation);Text("الحل: "+d.fix,color=Emerald)}}}}
    }
}
