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
    private val rules = listOf<Pair<Regex, Diagnosis>>(
        Regex("Unresolved reference:\\s*(\\w+)") to Diagnosis(
            "مرجع غير معروف",
            "يا هندسة، الكود يستدعي اسماً غير معرّف. غالباً اسم ملف/كلاس مختلف أو استيراد ناقص.",
            "راجع الإملاء، وأضف import الصحيح، وتأكد أن الملف في نفس الحزمة."
        ),
        Regex("(?i)cannot find symbol") to Diagnosis(
            "رمز غير موجود (Java)",
            "المترجم لا يعرف المتغير أو الدالة المذكورة.",
            "تأكد من تعريفه قبل الاستخدام ومن صحة حالة الأحرف."
        ),
        Regex("(?i)INSTALL_PARSE_FAILED_NO_CERTIFICATES") to Diagnosis(
            "الحزمة غير موقّعة",
            "أندرويد رفض التثبيت لأن APK بلا توقيع صالح.",
            "أعد البناء من جساس ليوقّع الحزمة بمفتاحك، ولا تعدّل APK بعد التوقيع."
        ),
        Regex("(?i)INSTALL_FAILED_UPDATE_INCOMPATIBLE") to Diagnosis(
            "توقيع مختلف عن النسخة المثبتة",
            "التطبيق المثبت موقّع بمفتاح آخر.",
            "احذف النسخة القديمة ثم ثبّت الجديدة — أو استخدم نفس المفتاح الأصلي."
        ),
        Regex("(?i)Duplicate class") to Diagnosis(
            "كلاس مكرر بين المكتبات",
            "مكتبتان تحتويان نفس الكلاسات.",
            "احذف إحدى المكتبتين أو وحّد الإصدارات في build.gradle."
        ),
        Regex("(?i)Manifest merger failed") to Diagnosis(
            "تعارض دمج Manifest",
            "إعدادات مكتبة تتعارض مع Manifest تطبيقك.",
            "اقرأ سطر السبب في السجل، وأضف tools:replace للخاصية المتعارضة."
        ),
        Regex("(?i)(END header not found|not a zip|zip file)") to Diagnosis(
            "ملف ZIP تالف",
            "الأرشيف غير مكتمل أو ليس ZIP حقيقياً.",
            "أعد تصدير المشروع كـ ZIP من مصدره وجرب مجدداً."
        ),
        Regex("(?i)OutOfMemoryError") to Diagnosis(
            "نفاد الذاكرة",
            "المشروع أكبر من ذاكرة عملية البناء.",
            "قلّص الأصول الكبيرة، أو استخدم البناء السحابي لاحقاً."
        ),
        Regex("(?i)AAPT: error") to Diagnosis(
            "خطأ موارد",
            "ملف موارد XML غير صالح (وسم غير مغلق أو خاصية خاطئة).",
            "افتح الملف المذكور في السطر التالي للخطأ وصحح الوسم/الخاصية."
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
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "🩺 Jassas Error Doctor",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Gold
        )
        Text(
            "الصق خطأ البناء أو التثبيت وسأشرحه لك بالعربي. نسخة قواعد محلية تعمل بدون إنترنت.",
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
                Text("لم أتعرف على نمط معروف — جرّب نسخ السطر الأول الكامل من الخطأ.", color = Muted)
            }
            list.forEach { d ->
                Card(colors = CardDefaults.cardColors(containerColor = Surface2)) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("🔎 " + d.title, fontWeight = FontWeight.Bold)
                        Text(d.explanation)
                        Text("الحل المقترح: " + d.fix, color = Emerald)
                    }
                }
            }
        }
    }
}
