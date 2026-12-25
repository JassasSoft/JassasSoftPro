package com.jassas.softpro

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AuthFlowScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(if (Auth.hasAccount(context)) "login" else "register") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var newRecovery by remember { mutableStateOf<String?>(null) }
    val vt = if (visible) VisualTransformation.None else PasswordVisualTransformation()

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("استديو جساس برو", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(when (mode) { "login" -> "🔐 تسجيل الدخول"; "register" -> "✨ إنشاء حساب محلي"; else -> "🔑 استعادة كلمة السر" },
            fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("حسابك يُخزن مشفراً على جهازك فقط — لا يوجد خادم.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        if (mode == "forgot") {
            OutlinedTextField(code, { code = it }, label = { Text("رمز الاستعادة (12 حرفاً)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        OutlinedTextField(pin, { pin = it }, label = { Text(if (mode == "forgot") "كلمة سر جديدة (4+)" else "كلمة السر (4+)") },
            visualTransformation = vt, singleLine = true, modifier = Modifier.fillMaxWidth(),
            trailingIcon = { IconButton(onClick = { visible = !visible }) { Text(if (visible) "🙈" else "👁") } })
        if (mode == "register") {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(pin2, { pin2 = it }, label = { Text("تأكيد كلمة السر") },
                visualTransformation = vt, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Spacer(Modifier.height(12.dp))
        Button(Modifier.fillMaxWidth(), onClick = {
            error = null
            val lock = Auth.lockedForMs(context)
            if (lock > 0) { error = "🔒 مقفل مؤقتاً ${lock / 1000} ثانية"; return@Button }
            when (mode) {
                "login" -> if (Auth.login(context, pin)) onDone() else error = "كلمة سر خاطئة"
                "register" -> {
                    if (pin != pin2) error = "الكلمتان غير متطابقين"
                    else { val r = Auth.createAccountWithRecovery(context, pin); if (r.first) newRecovery = r.second else error = "كلمة السر قصيرة (4+)" }
                }
                else -> if (Auth.resetWithRecovery(context, code.trim(), pin)) { mode = "login"; pin = ""; error = null } else error = "رمز الاستعادة غير صحيح"
            }
        }) { Text(when (mode) { "login" -> "دخول"; "register" -> "إنشاء الحساب ودخول"; else -> "إعادة التعيين" }) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (mode != "login") TextButton(onClick = { mode = "login"; error = null }) { Text("لديك حساب؟ دخول") }
            if (mode != "register" && !Auth.hasAccount(context)) TextButton(onClick = { mode = "register"; error = null }) { Text("حساب جديد") }
            if (mode != "forgot" && Auth.hasAccount(context)) TextButton(onClick = { mode = "forgot"; error = null }) { Text("نسيت كلمة السر؟") }
        }
        newRecovery?.let { rc ->
            AlertDialog(onDismissRequest = { newRecovery = null; onDone() },
                title = { Text("🔑 رمز الاستعادة") },
                text = { Column { Text("احفظه في مكان آمن — الطريقة الوحيدة لاستعادة حسابك:"); Text(rc, color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Black) } },
                confirmButton = { TextButton(onClick = { newRecovery = null; onDone() }) { Text("حفظته ✓") } })
        }
    }
}
