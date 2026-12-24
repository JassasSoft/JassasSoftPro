package com.jassas.softpro

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONObject
import java.io.File
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class StageState { PENDING, RUNNING, DONE, FAILED }

sealed class BuildEvent {
    data class Stage(val index: Int, val state: StageState) : BuildEvent()
    data class Log(val line: String) : BuildEvent()
    data class Done(val apk: File) : BuildEvent()
    data class Failed(val message: String) : BuildEvent()
}

object WebApkBuilder {
    const val PLACEHOLDER = "Jassas Web Application Placeholder Name"
    val STAGES = listOf(
        "استيراد المشروع", "فحص الملفات", "تجهيز القالب",
        "حقن ملفات الويب", "تخصيص الاسم والأيقونة", "التوقيع الرقمي", "التحقق النهائي"
    )
    private val ICON_ENTRY = Regex("res/mipmap[^/]*/ic_launcher\\.png")
    private val WEB_EXT = setOf(
        "html", "htm", "css", "js", "json", "png", "jpg", "jpeg", "gif", "svg",
        "webp", "woff", "woff2", "ttf", "otf", "ico", "txt", "mp3", "mp4", "wasm", "map"
    )

    suspend fun build(
        context: Context,
        project: ProjectInfo,
        appName: String,
        iconPng: ByteArray?,
        key: PrivateKey,
        cert: X509Certificate
    ): Flow<BuildEvent> = flow {
        var stage = -1
        suspend fun begin(i: Int) {
            currentCoroutineContext().ensureActive()
            if (stage >= 0) emit(BuildEvent.Stage(stage, StageState.DONE))
            stage = i
            emit(BuildEvent.Stage(i, StageState.RUNNING))
        }
        try {
            begin(0)
            require(project.dir.isDirectory) { "مجلد المشروع غير موجود" }
            emit(BuildEvent.Log("المشروع: ${project.name}"))

            begin(1)
            val webFiles = Projects.files(project).filter { it.extension.lowercase() in WEB_EXT }
            val index = webFiles.firstOrNull { it.name.equals("index.html", true) }
                ?: error("لا يوجد index.html — أضف صفحة البداية أولاً")
            val webRoot = index.parentFile ?: project.dir
            val totalWeb = webFiles.sumOf { it.length() }
            require(totalWeb <= 100L * 1024 * 1024) { "ملفات الويب أكبر من 100MB" }
            emit(BuildEvent.Log("✅ ${webFiles.size} ملف ويب (${totalWeb / 1024} KB)"))

            begin(2)
            val template = File(context.cacheDir, "template.apk")
            runCatching { context.assets.open("templates/webview-template.apk") }.getOrElse {
                error("قالب WebView غير موجود داخل التطبيق — أعد بناء Jassas Soft Pro")
            }.use { input -> template.outputStream().use { input.copyTo(it) } }
            emit(BuildEvent.Log("القالب جاهز (${template.length() / 1024} KB)"))

            begin(3)
            val unsigned = File(context.cacheDir, "unsigned.apk")
            var arscBytes: ByteArray? = null
            var injected = 0
            ZipInputStream(template.inputStream().buffered()).use { zin ->
                ZipOutputStream(unsigned.outputStream().buffered()).use { zout ->
                    fun entry(name: String, bytes: ByteArray) {
                        zout.putNextEntry(ZipEntry(name))
                        zout.write(bytes)
                        zout.closeEntry()
                    }
                    val buf = ByteArray(8192)
                    var e = zin.nextEntry
                    while (e != null) {
                        val n = e.name
                        val u = n.uppercase(Locale.US)
                        val isSig = u.startsWith("META-INF/") &&
                            (u.endsWith(".SF") || u.endsWith(".RSA") || u.endsWith(".DSA") ||
                             u.endsWith(".EC") || u == "META-INF/MANIFEST.MF")
                        when {
                            isSig -> {}
                            n.startsWith("assets/") -> {}
                            n == "resources.arsc" -> arscBytes = zin.readBytes()
                            ICON_ENTRY.matches(n) && iconPng != null -> entry(n, iconPng)
                            else -> {
                                zout.putNextEntry(ZipEntry(n))
                                while (true) {
                                    val c = zin.read(buf)
                                    if (c == -1) break
                                    zout.write(buf, 0, c)
                                }
                                zout.closeEntry()
                            }
                        }
                        zin.closeEntry()
                        e = zin.nextEntry
                    }

                    begin(4)
                    val arsc = arscBytes
                    if (arsc != null) {
                        if (appName == PLACEHOLDER || appName.isBlank()) {
                            emit(BuildEvent.Log("الاسم الافتراضي للقالب مستخدم"))
                        } else if (ArscLabelPatcher.patch(arsc, PLACEHOLDER, appName)) {
                            emit(BuildEvent.Log("🏷️ تم تعيين اسم التطبيق: $appName"))
                        } else {
                            emit(BuildEvent.Log("⚠️ الاسم أطول من مساحة القالب — سيظهر داخل التطبيق فقط"))
                        }
                        run {
                            val e = ZipEntry("resources.arsc")
                            e.method = ZipEntry.STORED
                            e.size = arsc.size.toLong()
                            e.compressedSize = arsc.size.toLong()
                            e.crc = java.util.zip.CRC32().apply { update(arsc) }.value
                            zout.putNextEntry(e); zout.write(arsc); zout.closeEntry()
                        }
                    }
                    if (iconPng != null) emit(BuildEvent.Log("🎨 تم استبدال الأيقونة"))
                    entry(
                        "assets/jassas-config.json",
                        JSONObject().put("name", appName).put("start", index.name).toString().toByteArray()
                    )
                    webFiles.filter { it.canonicalPath.startsWith(webRoot.canonicalPath) }.forEach { f ->
                        currentCoroutineContext().ensureActive()
                        val rel = f.relativeTo(webRoot).path.replace('\\', '/')
                        entry("assets/www/$rel", f.readBytes())
                        injected++
                    }
                    emit(BuildEvent.Log("💉 حُقن $injected ملفاً داخل assets/www"))
                }
            }

            begin(5)
            val outDir = File(project.dir, "build").apply { mkdirs() }
            val safeName = appName.ifBlank { project.name }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val apk = File(outDir, "$safeName.apk")
            val config = ApkSigner.SignerConfig.Builder("jassas", key, listOf(cert)).build()
            ApkSigner.Builder(listOf(config))
                .setInputApk(unsigned)
                .setOutputApk(apk)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(false)
                .setMinSdkVersion(21)
                .build()
                .sign()
            emit(BuildEvent.Log("🔏 وُقّع بمفتاحك (v1+v2) — ${apk.length() / 1024} KB"))

            begin(6)
            val result = ApkVerifier.Builder(apk).setMinCheckedPlatformVersion(21).build().verify()
            if (!result.isVerified) {
                error("فشل التحقق: ${result.errors.joinToString { it.toString() }}")
            }
            emit(BuildEvent.Log("✅ تحقق: v1=${result.isVerifiedUsingV1Scheme} v2=${result.isVerifiedUsingV2Scheme}"))
            emit(BuildEvent.Stage(6, StageState.DONE))
            unsigned.delete()
            template.delete()
            emit(BuildEvent.Done(apk))
        } catch (t: Throwable) {
            if (stage >= 0) emit(BuildEvent.Stage(stage, StageState.FAILED))
            emit(BuildEvent.Failed(t.message ?: "خطأ غير معروف أثناء البناء"))
        }
    }.flowOn(Dispatchers.IO)

    fun canInstall(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun shareIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            "مشاركة التطبيق"
        )
    }

    fun unknownSourcesIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            android.net.Uri.parse("package:${context.packageName}")
        )
    }
}
