package com.jassas.softpro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.PrivateKey
import java.security.cert.X509Certificate

@Composable
fun BuildScreen(project: ProjectInfo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var appName by remember { mutableStateOf(project.name) }
    var iconPng by remember { mutableStateOf<ByteArray?>(null) }
    var keys by remember { mutableStateOf<List<File>>(emptyList()) }
    var selectedKey by remember { mutableStateOf<File?>(null) }
    var password by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf<Pair<PrivateKey, X509Certificate>?>(null) }
    var showCreateKey by remember { mutableStateOf(false) }
    var newAlias by remember { mutableStateOf("jassas-key") }
    var newPass by remember { mutableStateOf("") }
    var stages by remember { mutableStateOf(List(WebApkBuilder.STAGES.size) { StageState.PENDING }) }
    var logs by remember { mutableStateOf<List<String>>(emptyList()) }
    var resultApk by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var certInfo by remember { mutableStateOf<String?>(null) }
    val running = job?.isActive == true

    LaunchedEffect(Unit) {
        keys = withContext(Dispatchers.IO) { KeyVault.list(context) }
        selectedKey = keys.firstOrNull()
    }

    val iconPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching {
                val bmp = context.contentResolver.openInputStream(uri)
                    .use { BitmapFactory.decodeStream(it) }
                val scaled = Bitmap.createScaledBitmap(bmp, 512, 512, true)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                withContext(Dispatchers.Main) { iconPng = out.toByteArray() }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("⚡ JASSAS BUILD ENGINE", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("المشروع: ${project.name}", color = Muted)

        OutlinedTextField(
            appName, { appName = it },
            label = { Text("اسم التطبيق (حتى 19 حرفاً عربياً)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !running
        )
        OutlinedButton(
            onClick = { iconPicker.launch("image/*") },
            enabled = !running
        ) {
            Text(if (iconPng == null) "🎨 اختيار أيقونة" else "🎨 الأيقونة جاهزة ✓")
        }

        HorizontalDivider(color = Surface2)
        Text("🔐 مفتاح التوقيع", fontWeight = FontWeight.Bold)

        if (keys.isEmpty()) {
            Text(
                "لا يوجد مفتاح — أنشئ مفتاحك الخاص (يبقى على هاتفك ومشفراً).",
                color = Muted,
                fontSize = 13.sp
            )
            Button(
                onClick = { showCreateKey = true },
                enabled = !running
            ) {
                Text("إنشاء مفتاح توقيع")
            }
        } else {
            keys.forEach { k ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = selectedKey == k,
                        onClick = {
                            selectedKey = k
                            unlocked = null
                            certInfo = null
                        },
                        enabled = !running
                    )
                    Text(k.nameWithoutExtension)
                }
            }
            if (unlocked == null) {
                OutlinedTextField(
                    password, { password = it },
                    label = { Text("كلمة مرور المفتاح") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !running
                )
                OutlinedButton(
                    enabled = !running && selectedKey != null && password.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            try {
                                unlocked = withContext(Dispatchers.IO) {
                                    KeyVault.load(selectedKey!!, password.toCharArray())
                                }
                                certInfo = KeyVault.describe(unlocked!!.second)
                                error = null
                            } catch (e: Exception) {
                                error = "فشل فتح المفتاح: ${e.message}"
                            }
                        }
                    }
                ) {
                    Text("🔓 فتح المفتاح")
                }
            } else {
                Text("🔓 المفتاح مفتوح لهذه الجلسة", color = Emerald)
                certInfo?.let { Text(it, color = Muted, fontSize = 11.sp) }
            }
            TextButton(
                onClick = { showCreateKey = true },
                enabled = !running
            ) {
                Text("+ مفتاح آخر")
            }
        }

        HorizontalDivider(color = Surface2)
        val doneCount = stages.count { it == StageState.DONE }
        if (running || doneCount > 0) {
            Text(
                "${doneCount * 100 / stages.size}%",
                color = Gold,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            LinearProgressIndicator(
                progress = { doneCount.toFloat() / stages.size },
                modifier = Modifier.fillMaxWidth()
            )
        }
        WebApkBuilder.STAGES.forEachIndexed { i, name ->
            val icon = when (stages[i]) {
                StageState.DONE -> "✅"
                StageState.RUNNING -> "⏳"
                StageState.FAILED -> "❌"
                StageState.PENDING -> "⚪"
            }
            Text(
                "$icon $name",
                color = if (stages[i] == StageState.FAILED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !running && unlocked != null,
                onClick = {
                    error = null
                    resultApk = null
                    logs = emptyList()
                    stages = List(WebApkBuilder.STAGES.size) { StageState.PENDING }
                    val (key, cert) = unlocked!!
                    job = scope.launch {
                        WebApkBuilder.build(context, project, appName.trim(), iconPng, key, cert)
                            .collect { ev ->
                                when (ev) {
                                    is BuildEvent.Stage -> stages = stages.toMutableList().also { it[ev.index] = ev.state }
                                    is BuildEvent.Log -> logs = logs + ev.line
                                    is BuildEvent.Done -> resultApk = ev.apk
                                    is BuildEvent.Failed -> error = ev.message
                                }
                            }
                    }
                }
            ) {
                Text("🚀 ابدأ البناء")
            }
            if (running) {
                OutlinedButton(onClick = { job?.cancel() }) { Text("إلغاء") }
            }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (logs.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Surface2)) {
                Column(Modifier.padding(12.dp)) {
                    Text("📜 سجل البناء", fontWeight = FontWeight.Bold)
                    logs.forEach { Text(it, fontSize = 12.sp, color = Muted) }
                }
            }
        }

        resultApk?.let { apk ->
            Card(colors = CardDefaults.cardColors(containerColor = Surface2)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "🎉 تطبيقك جاهز: ${apk.name}",
                        color = Emerald,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${apk.length() / 1024} KB — موقّع بمفتاحك أنت",
                        color = Muted,
                        fontSize = 12.sp
                    )
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (WebApkBuilder.canInstall(context)) {
                                context.startActivity(WebApkBuilder.installIntent(context, apk))
                            } else {
                                context.startActivity(WebApkBuilder.unknownSourcesIntent(context))
                            }
                        }
                    ) {
                        Text(
                            if (WebApkBuilder.canInstall(context)) "📲 تثبيت تجريبي"
                            else "اسمح بالتثبيت ثم عُد"
                        )
                    }
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            context.startActivity(WebApkBuilder.shareIntent(context, apk))
                        }
                    ) {
                        Text("📤 مشاركة APK")
                    }
                }
            }
        }

        Text("صناعة سودانية 🇸🇩", color = Emerald, fontSize = 12.sp)
    }

    if (showCreateKey) {
        AlertDialog(
            onDismissRequest = { showCreateKey = false },
            title = { Text("🔑 مفتاح توقيع جديد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "احتفظ بكلمة المرور! بدونها لا يمكنك تحديث تطبيقك مستقبلاً.",
                        color = Gold,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        newAlias, { newAlias = it },
                        label = { Text("اسم المفتاح") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        newPass, { newPass = it },
                        label = { Text("كلمة مرور (8+)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newAlias.isNotBlank() && newPass.length >= 8,
                    onClick = {
                        showCreateKey = false
                        scope.launch {
                            try {
                                val f = withContext(Dispatchers.IO) {
                                    KeyVault.create(context, newAlias.trim(), newPass.toCharArray())
                                }
                                keys = withContext(Dispatchers.IO) { KeyVault.list(context) }
                                selectedKey = f
                                password = newPass
                                newPass = ""
                                unlocked = withContext(Dispatchers.IO) {
                                    KeyVault.load(f, password.toCharArray())
                                }
                                certInfo = KeyVault.describe(unlocked!!.second)
                            } catch (e: Exception) {
                                error = e.message
                            }
                        }
                    }
                ) {
                    Text("إنشاء")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateKey = false }) { Text("إلغاء") }
            }
        )
    }
}
