package com.jassas.softpro

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AdminScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var projects by remember { mutableStateOf(Projects.list(context)) }
    val keys = remember { KeyVault.list(context) }
    val bytes = remember { Projects.totalBytes(context) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("👑 لوحة الأدمن", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Gold)
        Text("هذه اللوحة مخفية عن المستخدمين — لا تظهر في القائمة السفلية.", color = Muted, fontSize = 12.sp)
        HorizontalDivider(color = Surface2)
        Text("📊 الإحصائيات", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("المشاريع على هذا الجهاز: ${projects.size}")
        Text("مفاتيح التوقيع: ${keys.size}")
        Text("التخزين المستهلك: ${bytes / (1024 * 1024)} MB")
        Text("المستخدمون المسجلون سحابياً: 0 (الخادم في المرحلة 3)", color = Muted, fontSize = 12.sp)
        HorizontalDivider(color = Surface2)
        Text("🛠️ أدوات خطرة", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
        Button(
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            onClick = {
                projects.forEach { Projects.delete(it) }
                projects = Projects.list(context)
            }
        ) {
            Text("⚠️ مسح كل المشاريع")
        }
        OutlinedButton(onClick = { Auth.logout(context); onBack() }) { Text("🚪 خروج وإقفال الجلسة") }
        OutlinedButton(onClick = onBack) { Text("رجوع") }
    }
}
