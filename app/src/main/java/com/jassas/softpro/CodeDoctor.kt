package com.jassas.softpro

import java.io.File

data class PageGuess(val file: String, val kind: String)

data class DoctorReport(
    val score: Int,
    val pages: List<PageGuess>,
    val missing: List<String>,
    val issues: List<String>,
    val fixes: List<String>
)

object CodeDoctor {
    private val loginRx = Regex("(?i)(login|signin|sign-in|password|enter_your_account|تسجيل الدخول|كلمة المرور)")
    private val registerRx = Regex("(?i)(register|signup|sign-up|create_account|إنشاء حساب)")
    private val aboutRx = Regex("(?i)(about|who-we-are|من نحن)")
    private val contactRx = Regex("(?i)(contact|reach-us|تواصل|اتصل)")

    fun classify(f: File): String {
        val ext = f.extension.lowercase()
        if (ext == "css") return "تنسيق CSS"
        if (ext == "js") return "سكربت JS"
        if (ext !in setOf("html", "htm")) return "ملف مساعد"
        val name = f.name.lowercase()
        val text = runCatching { f.readText().take(20000) }.getOrDefault("")
        return when {
            name.contains("login") || name.contains("signin") ||
                (loginRx.containsMatchIn(text) && text.contains("<form")) -> "صفحة تسجيل دخول"
            name.contains("register") || name.contains("signup") ||
                (registerRx.containsMatchIn(text) && text.contains("<form")) -> "صفحة إنشاء حساب"
            name.contains("about") || aboutRx.containsMatchIn(text) -> "صفحة من نحن"
            name.contains("contact") || contactRx.containsMatchIn(text) -> "صفحة تواصل"
            name.contains("index") || name.contains("home") || name.contains("main") -> "الصفحة الرئيسية"
            else -> "صفحة ويب"
        }
    }

    fun analyze(project: ProjectInfo): DoctorReport {
        val files = Projects.files(project)
        val pages = files.map { PageGuess(it.relativeTo(project.dir).path, classify(it)) }
        val htmls = files.filter { it.extension.lowercase() in setOf("html", "htm") }
        val issues = mutableListOf<String>()
        val fixes = mutableListOf<String>()
        val missing = mutableListOf<String>()

        if (htmls.isEmpty()) {
            issues.add("لا توجد أي صفحة HTML في المشروع")
            missing.add("الصفحة الرئيسية")
            fixes.add("index.html")
        } else if (htmls.none { it.name.equals("index.html", true) }) {
            issues.add("لا توجد صفحة بداية باسم index.html — المحرك لن يجد نقطة الدخول")
            fixes.add("index.html")
        }
        if (files.none { it.extension.equals("css", true) }) {
            issues.add("لا يوجد ملف تنسيق CSS — الشكل سيكون خاماً")
            fixes.add("style.css")
        }
        if (files.none { it.extension.equals("js", true) }) {
            issues.add("لا يوجد سكربت JS — لا تفاعل في التطبيق")
            fixes.add("script.js")
        }
        val kinds = pages.map { it.kind }
        if (kinds.none { it.contains("تسجيل دخول") }) missing.add("صفحة تسجيل الدخول")
        if (kinds.none { it.contains("إنشاء حساب") }) missing.add("صفحة إنشاء حساب")
        if (kinds.none { it.contains("تواصل") }) missing.add("صفحة تواصل معنا")

        var score = 40
        if (htmls.isNotEmpty()) score += 20
        if (htmls.any { it.name.equals("index.html", true) }) score += 15
        if (files.any { it.extension.equals("css", true) }) score += 10
        if (files.any { it.extension.equals("js", true) }) score += 10
        if (kinds.any { it.contains("تسجيل دخول") }) score += 5
        return DoctorReport(score.coerceAtMost(100), pages, missing, issues, fixes)
    }

    fun autoFix(project: ProjectInfo, report: DoctorReport) {
        report.fixes.forEach { name ->
            val target = File(project.dir, name)
            if (target.exists()) return@forEach
            when (name) {
                "index.html" -> target.writeText(
                    "<!DOCTYPE html><html lang=\"ar\" dir=\"rtl\"><head><meta charset=\"utf-8\">" +
                    "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
                    "<title>${project.name}</title><link rel=\"stylesheet\" href=\"style.css\"></head>" +
                    "<body><main><h1>${project.name}</h1>" +
                    "<p>صفحة بداية أنشأها Jassas Code Doctor 🩺</p>" +
                    "<nav><a href=\"login.html\">تسجيل الدخول</a> | <a href=\"contact.html\">تواصل</a></nav>" +
                    "</main><script src=\"script.js\"></script></body></html>"
                )
                "style.css" -> target.writeText(
                    "body{font-family:sans-serif;background:#071426;color:#F5F7FF;margin:0}" +
                    "main{padding:24px;text-align:center}h1{color:#FFC857}" +
                    "nav a{color:#2979FF;margin:0 8px}"
                )
                "script.js" -> target.writeText("console.log('Jassas app ready 🇸🇩');")
            }
        }
    }
}
