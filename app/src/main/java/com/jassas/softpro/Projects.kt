package com.jassas.softpro

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

data class ProjectInfo(
    val id: String,
    val name: String,
    val type: String,
    val dir: File,
    val updatedAt: Long
)

object Projects {
    const val QUOTA_BYTES = 500L * 1024L * 1024L
    private const val MAX_FILES = 5_000
    private const val MAX_BYTES = 200L * 1024L * 1024L
    private const val HISTORY_KEEP = 10

    fun root(context: Context): File {
        return File(context.filesDir, "projects").apply { mkdirs() }
    }

    private fun meta(dir: File): JSONObject {
        return runCatching { JSONObject(File(dir, "jassas.json").readText()) }.getOrElse { JSONObject() }
    }

    private fun writeMeta(dir: File, name: String, type: String) {
        File(dir, "jassas.json").writeText(
            JSONObject()
                .put("name", name)
                .put("type", type)
                .put("updatedAt", System.currentTimeMillis())
                .toString()
        )
    }

    fun list(context: Context): List<ProjectInfo> {
        val dirs = root(context).listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { d ->
            val m = meta(d)
            ProjectInfo(
                d.name,
                m.optString("name", d.name),
                m.optString("type", "غير معروف"),
                d,
                m.optLong("updatedAt", d.lastModified())
            )
        }.sortedByDescending { it.updatedAt }
    }

    fun totalBytes(context: Context): Long {
        return root(context).walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun createWeb(context: Context, name: String): ProjectInfo {
        val id = "p" + System.currentTimeMillis().toString(36)
        val dir = File(root(context), id).apply { mkdirs() }
        File(dir, "index.html").writeText(
            """<!DOCTYPE html>
<html lang="ar" dir="rtl"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>$name</title><link rel="stylesheet" href="style.css"></head>
<body><main><h1>مرحباً يا مبدع 👋</h1><p>هذا تطبيقك الأول من جساس سوفت برو 🇸🇩</p>
<button id="btn">اضغطني</button><p id="out"></p></main>
<script src="script.js"></script></body></html>"""
        )
        File(dir, "style.css").writeText(
            "body{font-family:sans-serif;background:#071426;color:#F5F7FF;display:grid;place-items:center;min-height:100vh;margin:0}main{text-align:center;padding:24px}h1{color:#FFC857}button{background:#2979FF;color:#fff;border:0;border-radius:12px;padding:12px 28px;font-size:18px}"
        )
        File(dir, "script.js").writeText(
            "document.getElementById('btn').onclick=function(){document.getElementById('out').textContent='شغال! 🎉 '+new Date().toLocaleTimeString('ar')};"
        )
        writeMeta(dir, name, "Web Application")
        return ProjectInfo(id, name, "Web Application", dir, System.currentTimeMillis())
    }

    fun importZip(context: Context, uri: Uri, report: ProjectReport): ProjectInfo {
        val id = "p" + System.currentTimeMillis().toString(36)
        val dir = File(root(context), id).apply { mkdirs() }
        try {
            var commonRoot: String? = null
            var sawRootFile = false
            openZip(context, uri).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val n = e.name.replace('\\', '/')
                    val first = n.substringBefore('/', "")
                    if (!n.contains('/') || first.isEmpty()) {
                        sawRootFile = true
                    } else if (commonRoot == null) {
                        commonRoot = first
                    } else if (commonRoot != first) {
                        sawRootFile = true
                    }
                    e = z.nextEntry
                }
            }
            val strip = if (!sawRootFile && commonRoot != null) "$commonRoot/" else ""
            var count = 0
            var total = 0L
            openZip(context, uri).use { z ->
                val buf = ByteArray(8192)
                var e = z.nextEntry
                while (e != null) {
                    val raw = e.name.replace('\\', '/')
                    require(!raw.startsWith("/") && raw.split("/").none { it == ".." }) { "مسار غير آمن داخل الأرشيف" }
                    val rel = if (strip.isNotEmpty()) raw.removePrefix(strip) else raw
                    if (rel.isNotEmpty() && !e.isDirectory) {
                        require(++count <= MAX_FILES) { "عدد الملفات يتجاوز الحد" }
                        val out = File(dir, rel)
                        require(out.canonicalPath.startsWith(dir.canonicalPath + File.separator)) { "مسار غير آمن (Zip-Slip)" }
                        out.parentFile?.mkdirs()
                        out.outputStream().use { o ->
                            while (true) {
                                val c = z.read(buf)
                                if (c == -1) break
                                total += c
                                require(total <= MAX_BYTES) { "الحجم الكلي يتجاوز الحد" }
                                o.write(buf, 0, c)
                            }
                        }
                    }
                    z.closeEntry()
                    e = z.nextEntry
                }
            }
            require(count > 0) { "الأرشيف فارغ" }
            val name = "مشروع " + id.takeLast(4)
            writeMeta(dir, name, report.type)
            return ProjectInfo(id, name, report.type, dir, System.currentTimeMillis())
        } catch (t: Throwable) {
            dir.deleteRecursively()
            throw t
        }
    }

    private fun openZip(context: Context, uri: Uri): ZipInputStream {
        val input = context.contentResolver.openInputStream(uri) ?: error("تعذر فتح الملف")
        return ZipInputStream(input.buffered())
    }

    fun files(project: ProjectInfo): List<File> {
        return project.dir.walkTopDown().filter { f ->
            if (!f.isFile) return@filter false
            val rel = f.relativeTo(project.dir).path.replace('\\', '/')
            !rel.startsWith(".jassas/") && rel != "jassas.json" && !rel.startsWith("build/") && rel != "build"
        }.sortedBy { it.path }.toList()
    }

    fun read(project: ProjectInfo, file: File): String {
        require(file.length() <= 300_000) { "الملف أكبر من 300KB — افتحه من تطبيق خارجي حالياً" }
        return file.readText()
    }

    fun save(project: ProjectInfo, file: File, content: String) {
        if (file.exists()) {
            val rel = file.relativeTo(project.dir).path.replace('/', '_').replace('\\', '_')
            val histDir = File(project.dir, ".jassas/history/$rel").apply { mkdirs() }
            file.copyTo(File(histDir, System.currentTimeMillis().toString() + ".bak"), overwrite = true)
            histDir.listFiles()?.sortedByDescending { it.name }?.drop(HISTORY_KEEP)?.forEach { it.delete() }
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(content)
        require(tmp.renameTo(file)) { "تعذر حفظ الملف" }
        val m = meta(project.dir)
        writeMeta(project.dir, m.optString("name", project.name), m.optString("type", project.type))
    }

    fun history(project: ProjectInfo, file: File): List<File> {
        val rel = file.relativeTo(project.dir).path.replace('/', '_').replace('\\', '_')
        return File(project.dir, ".jassas/history/$rel").listFiles()?.sortedByDescending { it.name } ?: emptyList()
    }

    fun restore(project: ProjectInfo, file: File, snapshot: File) {
        save(project, file, snapshot.readText())
    }

    fun delete(project: ProjectInfo) {
        project.dir.deleteRecursively()
    }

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
                t = t.replace("\"$old\"", "\"$rel\"").replace("'$old'", "'$rel'").replace("($old)", "($rel)")
            }
            f.writeText(t)
        }
    }
}
