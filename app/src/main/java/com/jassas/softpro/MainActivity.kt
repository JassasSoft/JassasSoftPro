package com.jassas.softpro

import android.net.Uri
import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

val Navy = Color(0xFF0A1220)
val Blue = Color(0xFF4DE8FF)
val Gold = Color(0xFFE8B84B)
val Emerald = Color(0xFF4DFF88)
val Ink = Color(0xFFF5F7FF)
val Muted = Color(0xFFB7C9E8)
val Surface2 = Color(0xFF101C30)

private val JassasColors = darkColorScheme(
    primary = Blue, secondary = Gold, background = Navy, surface = Surface2,
    onBackground = Ink, onSurface = Ink, error = Color(0xFFFF5252)
)

sealed interface Screen {
    data object Home : Screen
    data object Projects : Screen
    data object Assistant : Screen
    data object Settings : Screen
    data object Admin : Screen
    data class Editor(val project: ProjectInfo) : Screen
    data class Build(val project: ProjectInfo) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen()
        setContent {
            MaterialTheme(colorScheme = JassasColors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize(), color = Navy) { JassasApp() }
                }
            }
        }
    }
}

@Composable
fun LoginScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val setup = !Auth.hasAccount(context)
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("استديو جساس برو", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            if (setup) "إنشاء حساب محلي (أول تشغيل)" else "🔐 تسجيل الدخول",
            fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
        Text(
            "حسابك يُخزن مشفراً على جهازك فقط — لا يوجد خادم في هذه المرحلة.",
            color = Muted, fontSize = 12.sp
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            pin, { pin = it }, label = { Text("رقم سري (4+)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        if (setup) {
            OutlinedTextField(
                pin2, { pin2 = it }, label = { Text("تأكيد الرقم السري") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(12.dp))
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (setup) {
                    when {
                        pin != pin2 -> error = "الرقمان غير متطابقين"
                        Auth.createAccount(context, pin) -> onDone()
                        else -> error = "الرقم السري قصير (4 أحرف على الأقل)"
                    }
                } else {
                    if (Auth.login(context, pin)) onDone() else error = "رقم سري خاطئ"
                }
            }
        ) {
            Text(if (setup) "إنشاء الحساب ودخول" else "دخول")
        }
    }
}

@Composable
fun JassasApp() {
    val context = LocalContext.current
    var authed by remember { mutableStateOf(Auth.isLoggedIn(context)) }
    if (!authed) {
        LoginScreen(onDone = { authed = true })
        return
    }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
    Scaffold(
        containerColor = Navy,
        bottomBar = {
            if (screen !is Screen.Editor && screen !is Screen.Build && screen != Screen.Admin) {
                NavigationBar(containerColor = Surface2) {
                    NavigationBarItem(screen == Screen.Home, { screen = Screen.Home }, icon = { Text("🏠") }, label = { Text("الرئيسية") })
                    NavigationBarItem(screen == Screen.Projects, { screen = Screen.Projects }, icon = { Text("📁") }, label = { Text("المشاريع") })
                    NavigationBarItem(screen == Screen.Assistant, { screen = Screen.Assistant }, icon = { Text("🩺") }, label = { Text("المساعد") })
                    NavigationBarItem(screen == Screen.Settings, { screen = Screen.Settings }, icon = { Text("⚙️") }, label = { Text("الإعدادات") })
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = screen) {
                Screen.Home -> HomeScreen(
                    openProject = { screen = Screen.Editor(it) },
                    buildProject = { screen = Screen.Build(it) },
                    goProjects = { screen = Screen.Projects }
                )
                Screen.Projects -> ProjectsScreen(
                    open = { screen = Screen.Editor(it) },
                    build = { screen = Screen.Build(it) }
                )
                Screen.Assistant -> AssistantScreen()
                Screen.Settings -> SettingsScreen(openAdmin = { screen = Screen.Admin })
                Screen.Admin -> AdminScreen(onBack = { screen = Screen.Home })
                is Screen.Editor -> EditorScreen(s.project)
                is Screen.Build -> BuildScreen(s.project)
            }
        }
    }
}

@Composable
fun HomeScreen(
    openProject: (ProjectInfo) -> Unit,
    buildProject: (ProjectInfo) -> Unit,
    goProjects: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var projects by remember { mutableStateOf<List<ProjectInfo>>(emptyList()) }
    var usedBytes by remember { mutableStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<Pair<Uri, ProjectReport>?>(null) }
    var doctorReport by remember { mutableStateOf<DoctorReport?>(null) }
    var doctorProject by remember { mutableStateOf<ProjectInfo?>(null) }

    suspend fun refresh() {
        projects = withContext(Dispatchers.IO) { Projects.list(context) }
        usedBytes = withContext(Dispatchers.IO) { Projects.totalBytes(context) }
    }
    fun runDoctor(p: ProjectInfo) {
        scope.launch {
            doctorProject = p
            doctorReport = withContext(Dispatchers.IO) { CodeDoctor.analyze(p) }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            busy = true; error = null
            try { pendingImport = uri to ProjectAnalyzer.inspect(context, uri) }
            catch (e: Exception) { error = e.message ?: "تعذر قراءة المشروع" }
            finally { busy = false }
        }
    }
    val filesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val target = projects.firstOrNull()
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (target == null) { error = "أنشئ مشروعاً أولاً ثم ارفع الملفات داخله"; return@rememberLauncherForActivityResult }
        scope.launch {
            busy = true; error = null
            try {
                withContext(Dispatchers.IO) {
                    uris.forEach { uri ->
                        val name = Uri.decode(uri.lastPathSegment ?: "file.bin").substringAfterLast('/')
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            File(target.dir, name).outputStream().use { input.copyTo(it) }
                        }
                    }
                }
                refresh()
                runDoctor(target)
            } catch (e: Exception) { error = e.message }
            finally { busy = false }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("استديو جساس برو", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("مرحباً بك يا مبدع 👋", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("ما عندك لابتوب؟ ما مشكلة! اكتبها. ابنِها. انشرها.", color = Muted)
        Button(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { showNew = true }) {
            Text("+ إنشاء مشروع ويب جديد", fontSize = 17.sp)
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
            zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        }) { Text("📦 استيراد مشروع ZIP", fontSize = 17.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(modifier = Modifier.weight(1f), enabled = !busy && projects.isNotEmpty(), onClick = { runDoctor(projects.first()) }) {
                Text("🩺 فحص ذكي")
            }
            OutlinedButton(modifier = Modifier.weight(1f), enabled = !busy && projects.isNotEmpty(), onClick = { filesPicker.launch(arrayOf("*/*")) }) {
                Text("📄 رفع ملفات")
            }
        }
        if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("جاري التحليل...") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text("المشاريع الأخيرة", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (projects.isEmpty()) Text("لا توجد مشاريع بعد — ابدأ بأول مشروع 🚀", color = Muted)
        projects.take(5).forEach { p ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Surface2)) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("📁 ${p.name}", fontWeight = FontWeight.Bold)
                        Text(p.type, color = Muted, fontSize = 13.sp)
                    }
                    TextButton(onClick = { openProject(p) }) { Text("فتح") }
                    TextButton(onClick = { buildProject(p) }) { Text("بناء", color = Emerald) }
                }
            }
        }
        if (projects.size > 5) TextButton(onClick = goProjects) { Text("كل المشاريع ←") }
        HorizontalDivider(color = Surface2)
        Text("مساحة التخزين", color = Muted, fontSize = 13.sp)
        LinearProgressIndicator(
            progress = { (usedBytes.toFloat() / Projects.QUOTA_BYTES).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth()
        )
        Text("${usedBytes / (1024 * 1024)} MB من ${Projects.QUOTA_BYTES / (1024 * 1024)} MB", color = Muted, fontSize = 12.sp)
        Text("صناعة سودانية 🇸🇩 — محمد حبيب عثمان", color = Emerald)
    }

    if (showNew) AlertDialog(
        onDismissRequest = { showNew = false },
        title = { Text("مشروع ويب جديد") },
        text = { OutlinedTextField(newName, { newName = it }, label = { Text("اسم التطبيق") }, singleLine = true) },
        confirmButton = {
            TextButton(enabled = newName.isNotBlank(), onClick = {
                showNew = false
                scope.launch {
                    val p = withContext(Dispatchers.IO) { Projects.createWeb(context, newName.trim()) }
                    newName = ""; refresh(); buildProject(p)
                }
            }) { Text("إنشاء والبناء") }
        },
        dismissButton = { TextButton(onClick = { showNew = false }) { Text("إلغاء") } }
    )

    pendingImport?.let { (uri, report) ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("نتيجة تحليل المشروع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("النوع: ${report.type}")
                    Text("الملفات: ${report.fileCount} | Kotlin: ${report.kotlinCount} | Java: ${report.javaCount} | XML: ${report.xmlCount}")
                    Text(if (report.hasManifest) "✅ Manifest موجود" else "⚠️ لا يوجد Manifest")
                    Text(report.recommendation, color = Gold)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val pair = pendingImport
                    pendingImport = null
                    scope.launch {
                        busy = true
                        try {
                            val p = withContext(Dispatchers.IO) { Projects.importZip(context, uri, report) }
                            refresh(); openProject(p)
                            pair?.let { runDoctor(p) }
                        } catch (e: Exception) { error = e.message }
                        finally { busy = false }
                    }
                }) { Text("استيراد وفتح") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("إلغاء") } }
        )
    }

    doctorReport?.let { r ->
        AlertDialog(
            onDismissRequest = { doctorReport = null },
            title = { Text("🩺 تقرير الطبيب: ${r.score}/100") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("الصفحات المكتشفة:", fontWeight = FontWeight.Bold)
                    r.pages.forEach { Text("• ${it.file} → ${it.kind}", fontSize = 12.sp) }
                    if (r.missing.isNotEmpty()) {
                        Text("صفحات ناقصة:", color = Gold, fontWeight = FontWeight.Bold)
                        r.missing.forEach { Text("⚠️ $it", fontSize = 12.sp) }
                    }
                    if (r.issues.isNotEmpty()) {
                        Text("مشاكل:", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        r.issues.forEach { Text("✗ $it", fontSize = 12.sp) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = doctorProject ?: return@TextButton
                    scope.launch {
                        withContext(Dispatchers.IO) { CodeDoctor.autoFix(p, r) }
                        refresh()
                        doctorReport = withContext(Dispatchers.IO) { CodeDoctor.analyze(p) }
                    }
                }) { Text("🛠️ إصلاح تلقائي") }
            },
            dismissButton = { TextButton(onClick = { doctorReport = null }) { Text("إغلاق") } }
        )
    }
}

@Composable
fun ProjectsScreen(open: (ProjectInfo) -> Unit, build: (ProjectInfo) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var projects by remember { mutableStateOf<List<ProjectInfo>>(emptyList()) }
    var toDelete by remember { mutableStateOf<ProjectInfo?>(null) }
    fun refresh() { scope.launch { projects = withContext(Dispatchers.IO) { Projects.list(context) } } }
    LaunchedEffect(Unit) { refresh() }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("📁 مشاريعي", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        items(projects, key = { it.id }) { p ->
            Card(colors = CardDefaults.cardColors(containerColor = Surface2)) {
                Column(Modifier.padding(14.dp)) {
                    Text(p.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("${p.type} • آخر تحديث: ${DateFormat.getDateTimeInstance().format(Date(p.updatedAt))}", color = Muted, fontSize = 12.sp)
                    Row {
                        TextButton(onClick = { open(p) }) { Text("فتح المحرر") }
                        TextButton(onClick = { build(p) }) { Text("بناء APK", color = Emerald) }
                        TextButton(onClick = { toDelete = p }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("حذف ${p.name}؟") },
            text = { Text("سيُحذف المشروع وكل نسخه الاحتياطية نهائياً.") },
            confirmButton = {
                TextButton(onClick = {
                    toDelete = null
                    scope.launch { withContext(Dispatchers.IO) { Projects.delete(p) }; refresh() }
                }) { Text("حذف نهائي", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("تراجع") } }
        )
    }
}

@Composable
fun SettingsScreen(openAdmin: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keys by remember { mutableStateOf<List<File>>(emptyList()) }
    var exportKey by remember { mutableStateOf<File?>(null) }
    var taps by remember { mutableStateOf(0) }
    var showAdminPin by remember { mutableStateOf(false) }
    var adminPin by remember { mutableStateOf("") }
    var adminError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { keys = withContext(Dispatchers.IO) { KeyVault.list(context) } }
    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-pkcs12")
    ) { uri ->
        val k = exportKey; exportKey = null
        if (uri != null && k != null) scope.launch(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { out -> k.inputStream().use { it.copyTo(out) } }
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("⚙️ الإعدادات", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("🔐 Jassas Key Vault", fontSize = 18.sp, color = Gold)
        Text("مفاتيح التوقيع ملكك. ملف PKCS12 نسخة احتياطية مشفرة بكلمة مرورك.", color = Muted, fontSize = 13.sp)
        if (keys.isEmpty()) Text("لا توجد مفاتيح — أنشئ مفتاحاً من شاشة البناء.", color = Muted)
        keys.forEach { k ->
            Card(colors = CardDefaults.cardColors(containerColor = Surface2)) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🔑 ${k.nameWithoutExtension}", Modifier.weight(1f))
                    TextButton(onClick = { exportKey = k; exporter.launch("${k.nameWithoutExtension}-backup.p12") }) { Text("تصدير مشفّر") }
                }
            }
        }
        HorizontalDivider(color = Surface2)
        TextButton(onClick = { Auth.logout(context) }) { Text("🚪 تسجيل الخروج") }
        Text(
            "استديو جساس برو v2.0.0",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable {
                taps++
                if (taps >= 5) { taps = 0; showAdminPin = true }
            }
        )
        Text("استديو البرمجة في جيبك\nصناعة سودانية 🇸🇩\nتطوير: محمد حبيب عثمان", color = Muted)
    }

    if (showAdminPin) AlertDialog(
        onDismissRequest = { showAdminPin = false },
        title = { Text(if (Auth.hasAdmin(context)) "👑 دخول الأدمن" else "👑 تعيين رقم الأدمن (6+)") },
        text = {
            Column {
                OutlinedTextField(
                    adminPin, { adminPin = it },
                    label = { Text("رقم سرى للأدمن") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                adminError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ok = if (Auth.hasAdmin(context)) Auth.unlockAdmin(context, adminPin)
                else Auth.setAdmin(context, adminPin)
                if (ok) { showAdminPin = false; adminPin = ""; openAdmin() }
                else adminError = if (Auth.hasAdmin(context)) "رقم خاطئ" else "الرقم قصير (6+)"
            }) { Text("دخول") }
        },
        dismissButton = { TextButton(onClick = { showAdminPin = false }) { Text("إلغاء") } }
    )
}
