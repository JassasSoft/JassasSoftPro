#!/data/data/com.termux/files/usr/bin/bash
set -e
M=app/src/main/java/com/jassas/softpro

# ========== 1) Auth.kt جديد: استعادة برمز + نفس الواجهة القديمة ==========
cat > $M/Auth.kt <<'EOF'
package com.jassas.softpro

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

object Auth {
    private const val PREFS = "jassas_auth"
    private const val KEY_USER_HASH = "user_hash"
    private const val KEY_SALT = "salt"
    private const val KEY_ADMIN_HASH = "admin_hash"
    private const val KEY_SESSION = "session"
    private const val KEY_RECOVERY_HASH = "recovery_hash"
    private const val KEY_FAILS = "fails"
    private const val KEY_LOCK = "lock_until"
    private const val MAX_FAILS = 5
    private const val LOCK_MS = 5L * 60_000

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun hash(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }
    }
    fun hasAccount(ctx: Context): Boolean = prefs(ctx).getString(KEY_USER_HASH, null) != null
    fun lockedForMs(ctx: Context): Long = (prefs(ctx).getLong(KEY_LOCK, 0) - System.currentTimeMillis()).coerceAtLeast(0)

    fun createAccount(ctx: Context, pin: String): Boolean = createAccountWithRecovery(ctx, pin).first
    fun createAccountWithRecovery(ctx: Context, pin: String): Pair<Boolean, String> {
        if (pin.length < 4) return false to ""
        val salt = System.currentTimeMillis().toString(36) + SecureRandom().nextLong().toString(36)
        val code = (1..12).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"[SecureRandom().nextInt(32)] }.joinToString("")
        prefs(ctx).edit()
            .putString(KEY_SALT, salt)
            .putString(KEY_USER_HASH, hash(pin, salt))
            .putString(KEY_RECOVERY_HASH, hash("recover:$code", salt))
            .putBoolean(KEY_SESSION, true).apply()
        return true to code
    }
    fun login(ctx: Context, pin: String): Boolean {
        val now = System.currentTimeMillis()
        if (now < prefs(ctx).getLong(KEY_LOCK, 0)) return false
        val salt = prefs(ctx).getString(KEY_SALT, "") ?: ""
        val stored = prefs(ctx).getString(KEY_USER_HASH, null) ?: return false
        val ok = hash(pin, salt) == stored
        if (ok) prefs(ctx).edit().putBoolean(KEY_SESSION, true).putInt(KEY_FAILS, 0).putLong(KEY_LOCK, 0).apply()
        else {
            val f = prefs(ctx).getInt(KEY_FAILS, 0) + 1
            prefs(ctx).edit().putInt(KEY_FAILS, f).apply()
            if (f >= MAX_FAILS) prefs(ctx).edit().putLong(KEY_LOCK, now + LOCK_MS).putInt(KEY_FAILS, 0).apply()
        }
        return ok
    }
    fun resetWithRecovery(ctx: Context, code: String, newPin: String): Boolean {
        if (newPin.length < 4) return false
        val salt = prefs(ctx).getString(KEY_SALT, "") ?: ""
        val stored = prefs(ctx).getString(KEY_RECOVERY_HASH, null) ?: return false
        if (hash("recover:$code", salt) != stored) return false
        prefs(ctx).edit().putString(KEY_USER_HASH, hash(newPin, salt)).apply()
        return true
    }
    fun isLoggedIn(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_SESSION, false)
    fun logout(ctx: Context) { prefs(ctx).edit().putBoolean(KEY_SESSION, false).apply() }
    fun hasAdmin(ctx: Context): Boolean = prefs(ctx).getString(KEY_ADMIN_HASH, null) != null
    fun setAdmin(ctx: Context, pin: String): Boolean {
        if (pin.length < 6) return false
        val salt = prefs(ctx).getString(KEY_SALT, "") ?: ""
        prefs(ctx).edit().putString(KEY_ADMIN_HASH, hash("admin:$pin", salt)).apply()
        return true
    }
    fun unlockAdmin(ctx: Context, pin: String): Boolean {
        val salt = prefs(ctx).getString(KEY_SALT, "") ?: ""
        val stored = prefs(ctx).getString(KEY_ADMIN_HASH, null) ?: return false
        return hash("admin:$pin", salt) == stored
    }
}
EOF

# ========== 2) AuthFlow.kt: دخول/تسجيل/استعادة + إظهار-إخفاء ==========
cat > $M/AuthFlow.kt <<'EOF'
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
EOF

# ========== 3) InfoScreens.kt: حول + خصوصية + شروط ==========
cat > $M/InfoScreens.kt <<'EOF'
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
EOF

# ========== 4) تعديلات MainActivity + Projects عبر python ==========
python3 - <<'PY'
import io,sys
def sub(path, old, new, tag):
    s=io.open(path,encoding="utf-8").read()
    if old not in s:
        print("⚠️ لم يجد:",tag); return False
    s=s.replace(old,new,1); io.open(path,"w",encoding="utf-8").write(s); print("✅",tag); return True

M="app/src/main/java/com/jassas/softpro/"
sub(M+"MainActivity.kt","LoginScreen(onDone = { authed = true })","AuthFlowScreen(onDone = { authed = true })","authflow")
sub(M+"MainActivity.kt","""                withContext(Dispatchers.IO) {
                    uris.forEach { uri ->
                        val name = Uri.decode(uri.lastPathSegment ?: "file.bin").substringAfterLast('/')
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            File(target.dir, name).outputStream().use { input.copyTo(it) }
                        }
                    }
                }""","""                withContext(Dispatchers.IO) { Projects.addFilesSmart(context, target, uris) }""","smart-upload")
sub(M+"MainActivity.kt",'r.issues.forEach { Text("✗ $it", fontSize = 12.sp) }',
    'r.issues.forEach { TextButton(onClick = { doctorReport = null; doctorProject?.let(openProject) }) { Text("✗ $it — افتح المحرر للإصلاح", fontSize = 12.sp) } }',"doctor-goto")
sub(M+"MainActivity.kt","    data object Admin : Screen","    data object Admin : Screen\n    data object Info : Screen","screen-info")
sub(M+"MainActivity.kt",'NavigationBarItem(screen == Screen.Settings, { screen = Screen.Settings }, icon = { Text("⚙️") }, label = { Text("الإعدادات") })',
    'NavigationBarItem(screen == Screen.Settings, { screen = Screen.Settings }, icon = { Text("⚙️") }, label = { Text("الإعدادات") })\n                    NavigationBarItem(screen == Screen.Info, { screen = Screen.Info }, icon = { Text("ℹ️") }, label = { Text("حول") })',"nav-info")
sub(M+"MainActivity.kt","                Screen.Admin -> AdminScreen(onBack = { screen = Screen.Home })",
    "                Screen.Info -> InfoHubScreen()\n                Screen.Admin -> AdminScreen(onBack = { screen = Screen.Home })","when-info")
sub(M+"MainActivity.kt",'newName = ""; refresh(); buildProject(p)','newName = ""; refresh(); openProject(p)',"create-opens-editor")
sub(M+"MainActivity.kt",'{ Text("إنشاء والبناء") }','{ Text("إنشاء وفتح المحرر") }',"create-label")

P=M+"Projects.kt"
s=io.open(P,encoding="utf-8").read()
add='''
    fun addFilesSmart(context: Context, project: ProjectInfo, uris: List<android.net.Uri>) {
        val moved = mutableMapOf<String, String>()
        uris.forEach { uri ->
            val raw = android.net.Uri.decode(uri.lastPathSegment ?: "file.bin").substringAfterLast('/')
            val rel = smartPath(raw)
            if (rel != raw) moved[raw] = rel
            val out = File(project.dir, rel)
            out.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
        }
        if (moved.isNotEmpty()) relink(project.dir, moved)
        writeMeta(project.dir, project.name, project.type)
    }
    private fun smartPath(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            name.equals("index.html", true) -> name
            ext in setOf("png","jpg","jpeg","gif","svg","webp","ico") -> "assets/img/$name"
            ext in setOf("mp3","mp4","wav","ogg") -> "assets/media/$name"
            ext in setOf("ttf","otf","woff","woff2") -> "assets/fonts/$name"
            else -> name
        }
    }
    private fun relink(dir: File, moved: Map<String, String>) {
        dir.walkTopDown().filter { it.isFile && it.extension.lowercase() in setOf("html","htm","css") }.forEach { f ->
            var t = f.readText()
            moved.forEach { (old, rel) ->
                t = t.replace("\\"$old\\"", "\\"$rel\\"").replace("'$old'", "'$rel'").replace("($old)", "($rel)")
            }
            f.writeText(t)
        }
    }
}'''
if "addFilesSmart" not in s:
    i=s.rstrip().rfind("}")
    s=s[:i]+add+"\n"
    io.open(P,"w",encoding="utf-8").write(s); print("✅ projects-smart")
else: print("⚠️ projects-smart موجود مسبقاً")
PY

# ========== 5) الشعار: vector + adaptive icon ==========
rm -f app/src/main/res/drawable/ic_jassas.png
cat > app/src/main/res/drawable/ic_jassas.xml <<'EOF'
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M54,54m-52,0a52,52 0 1,0 104,0a52,52 0 1,0 -104,0">
        <aapt:attr name="android:fillColor"><gradient android:type="radial" android:centerX="54" android:centerY="40" android:gradientRadius="70">
            <item android:offset="0" android:color="#FF14243C"/><item android:offset="1" android:color="#FF0A1220"/>
        </gradient></aapt:attr>
    </path>
    <path android:pathData="M54,54m-44,0a44,44 0 1,0 88,0a44,44 0 1,0 -88,0" android:strokeWidth="3">
        <aapt:attr name="android:strokeColor"><gradient android:type="linear" android:startX="10" android:startY="10" android:endX="98" android:endY="98">
            <item android:offset="0" android:color="#FFE8B84B"/><item android:offset="1" android:color="#FFB8860B"/>
        </gradient></aapt:attr>
    </path>
    <path android:pathData="M64,26 L64,62 A18,18 0 0 1 28,62 L28,54 L40,54 L40,62 A6,6 0 0 0 52,62 L52,26 Z">
        <aapt:attr name="android:fillColor"><gradient android:type="linear" android:startX="28" android:startY="26" android:endX="64" android:endY="80">
            <item android:offset="0" android:color="#FF4DE8FF"/><item android:offset="0.5" android:color="#FFC44DFF"/><item android:offset="1" android:color="#FFFF4DA6"/>
        </gradient></aapt:attr>
    </path>
</vector>
EOF
mkdir -p app/src/main/res/mipmap-anydpi-v26
cat > app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_bg"/>
    <foreground android:drawable="@drawable/ic_jassas"/>
</adaptive-icon>
EOF
cp app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml
grep -q 'name="ic_bg"' app/src/main/res/values/colors.xml 2>/dev/null || \
cat > app/src/main/res/values/colors.xml <<'EOF'
<resources><color name="ic_bg">#0A1220</color></resources>
EOF
sed -i 's|android:icon="@drawable/ic_jassas"|android:icon="@mipmap/ic_launcher"|' app/src/main/AndroidManifest.xml

# ========== 6) تحقق + commit + push ==========
echo "--- تحقق ---"
grep -n "AuthFlowScreen(onDone" $M/MainActivity.kt
grep -n "addFilesSmart" $M/MainActivity.kt $M/Projects.kt | head -4
grep -n "Screen.Info" $M/MainActivity.kt | head -4
grep -n "ic_launcher" app/src/main/AndroidManifest.xml
git add -A
git commit -m "PkgA: auth flow (login/register/recovery/visibility) + info screens + smart upload + doctor goto + neon logo"
git push
echo "✅ الحزمة أ رُفعت"
