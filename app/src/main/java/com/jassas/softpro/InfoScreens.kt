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

@Composable
fun InfoHubScreen() {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TabRow(selectedTabIndex = tab, containerColor = Surface2) {
            listOf("حول", "الخصوصية", "الشروط").forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (tab) {
                0 -> {
                    Text("🇸🇩 استديو جساس برو", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text("الإصدار 2.0.1 — استوديو تصميم وبرمجة على الهاتف: اكتبها، ابنِها، انشرها.", color = Ink)
                    Text("تطوير: محمد حبيب عثمان — صناعة سودانية.", color = Emerald)
                    Text("الميزات: محرر أكواد، طبيب ويب، بناء APK موقّع بمفتاحك، معاينة حية، قوالب، Git محلي.", color = Muted, fontSize = 13.sp)
                }
                1 -> {
                    Text("🔏 سياسة الخصوصية", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("• لا خوادم: كل مشاريعك ومفاتيحك وكلماتك تُخزن مشفرة داخل جهازك فقط.\n• لا إعلانات تتبع ولا تحليلات تجمع بياناتك.\n• الأذونات: INTERNET (للمعاينة عبر Wi-Fi والتحديثات الاختيارية)، REQUEST_INSTALL_PACKAGES (لتثبيت التطبيقات التي تبنيها أنت).\n• النسخ الاحتياطي والتصدير يتمان باختيارك أنت وإلى وجهة تحددها أنت.", color = Muted, fontSize = 13.sp)
                }
                2 -> {
                    Text("📜 الشروط والقوانين", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("• التطبيقات التي تبنيها بمفتاحك ملك لك بالكامل.\n• محرك البناء والقوالب ملك للمطور؛ يُمنع التفكيك أو إعادة البيع دون ترخيص.\n• الاستخدام على مسؤوليتك؛ لا ضمانات صريحة خارج ما يفرضه القانون.\n• عند النزاع: العلامة المائية المضمّنة في كل APK دليل ملكية المحرك.", color = Muted, fontSize = 13.sp)
                }
            }
        }
    }
}
