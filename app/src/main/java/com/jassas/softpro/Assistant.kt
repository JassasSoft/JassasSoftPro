package com.jassas.softpro

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Diagnosis(
    val title: String,
    val explanation: String,
    val fix: String
)

object ErrorDoctor {
    private val rules: List<Pair<Regex, Diagnosis>> = listOf(
        Regex("Unresolved reference:\\s*(\\w+)") to Diagnosis(
            "مرجع غير معروف",
            "الكود يستدعي اسماً غير معرّف. غالباً استيراد ناقص أو إملاء خاطئ.",
            "راجع الإملاء وأضف import الصحيح."
        ),
        Regex("(?i)cannot find symbol") to Diagnosis(
            "رمز غير موجود (Java)",
            "المترجم لا يعرف المتغير أو الدالة المذكورة.",
            "تأكد من تعريفه قبل الاستخدام ومن صحة حالة الأحرف."
        ),
        Regex("(?i)INSTALL_PARSE_FAILED_NO_CERTIFICATES") to Diagnosis(
            "الحزمة غير موقّعة",
            "أندرويد رفض التثبيت لأن APK بلا توقيع صالح.",
            "أعد البناء من جساس ليوقّع الحزمة بمفتاحك."
        ),
        Regex("(?i)INSTALL_FAILED_UPDATE_INCOMPATIBLE") to Diagnosis(
            "توقيع مختلف عن النسخة المثبتة",
            "التطبيق المثبت موقّع بمفتاح آخر.",
            "احذف النسخة القديمة ثم ثبّت الجديدة."
        ),
        Regex("(?i)Duplicate class") to Diagnosis(
            "كلاس مكرر بين المكتبات",
            "مكتبتان تحتويان نفس الكلاسات.",
            "وحّد إصدارات المكتبات في build.gradle."
        ),
        Regex("(?i)Manifest merger failed") to Diagnosis(
            "تعارض دمج Manifest",
            "إعدادات مكتبة تتعارض مع Manifest تطبيقك.",
            "أضف tools:replace للخاصية المتعارضة."
        ),
        Regex("(?i)OutOfMemoryError") to Diagnosis(
            "نفاد الذاكرة",
            "المشروع أكبر من ذاكرة عملية البناء.",
            "قلّص الأصول الكبيرة أو استخدم البناء السحابي."
        ),
        Regex("(?i)AAPT: error") to Diagnosis(
            "خطأ موارد",
            "ملف موارد XML غير صالح.",
            "صحح الوسم/الخاصية المذكورة في السطر التالي."
        )
    )

    fun diagnose(text: String): List<Diagnosis> {
        return rules.filter { it.first.containsMatchIn(text) }.map { it.second }
    }
}

@Composable
fun AssistantScreen() {
    var input by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Diagnosis>?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "🩺 Jassas Error Doctor",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Gold
        )
        Text(
            "الصق خطأ البناء أو التثبيت وسأشرحه لك بالعربي. قواعد محلية بدون إنترنت.",
            color = Muted,
            fontSize = 13.sp
        )
        OutlinedTextField(
            input,
            { input = it },
            label = { Text("نص الخطأ") },
            modifier = Modifier.fillMaxWidth().height(140.dp)
        )
        Button(
            onClick = { results = ErrorDoctor.diagnose(input) },
            enabled = input.isNotBlank()
        ) {
            Text("افحص الخطأ")
        }
        results?.let { list ->
            if (list.isEmpty()) {
                Text("لم أتعرف على نمط معروف.", color = Muted)
            }
            list.forEach { d ->
                Card(colors = CardDefaults.cardColors(containerColor = Surface2)) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("🔎 ${d.title}", fontWeight = FontWeight.Bold)
                        Text(d.explanation)
                        Text("الحل: ${d.fix}", color = Emerald)
                    }
                }
            }
        }
    }
}
