#!/data/data/com.termux/files/usr/bin/bash
set -e

echo "🔨 إنشاء Core Module..."

# 1. تحديث settings.gradle.kts
cat > settings.gradle.kts << 'EOF'
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "JassasStudioPro"
include(":app", ":webtemplate", ":core")
EOF

# 2. إنشاء مجلدات core
mkdir -p core/src/main/java/com/jassas/softpro/core
mkdir -p core/src/test/java/com/jassas/softpro/test

# 3. إنشاء core/build.gradle.kts
cat > core/build.gradle.kts << 'EOF'
plugins {
    kotlin("jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("com.android.tools.build:apksig:8.7.0")
    implementation("org.eclipse.jgit:org.eclipse.jgit:5.13.3.202401111512-r")
    
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    testImplementation("org.bouncycastle:bcpkix-jdk18on:1.78.1")
}
EOF

# 4. AuthCrypto.kt
cat > core/src/main/java/com/jassas/softpro/core/AuthCrypto.kt << 'EOF'
package com.jassas.softpro.core

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object AuthCrypto {
    const val ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }
    fun newToken(): ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) }

    fun derive(pin: String, salt: ByteArray, iterations: Int = ITERATIONS): SecretKey {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    fun verifier(pin: String, salt: ByteArray): ByteArray = derive(pin, salt).encoded
    fun verify(pin: String, salt: ByteArray, expected: ByteArray): Boolean =
        MessageDigest.isEqual(verifier(pin, salt), expected)

    fun encrypt(plain: ByteArray, key: SecretKey): ByteArray {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return iv + c.doFinal(plain)
    }

    fun decrypt(blob: ByteArray, key: SecretKey): ByteArray {
        require(blob.size > IV_BYTES) { "blob تالف" }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob.copyOfRange(0, IV_BYTES)))
        return c.doFinal(blob.copyOfRange(IV_BYTES, blob.size))
    }

    fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
    fun unhex(s: String): ByteArray {
        require(s.length % 2 == 0) { "hex غير صالح" }
        return ByteArray(s.length / 2) {
            ((Character.digit(s[it * 2], 16) shl 4) + Character.digit(s[it * 2 + 1], 16)).toByte()
        }
    }
}
EOF

# 5. ZipSafety.kt
cat > core/src/main/java/com/jassas/softpro/core/ZipSafety.kt << 'EOF'
package com.jassas.softpro.core

import java.io.File

object ZipSafety {
    const val MAX_FILES = 5_000
    const val MAX_BYTES = 200L * 1024 * 1024
    const val MAX_ENTRY = 50L * 1024 * 1024
    fun normalize(name: String): String = name.replace('\\', '/')
    fun isUnsafe(name: String): Boolean {
        val n = normalize(name)
        return n.startsWith("/") || n.split("/").any { it == ".." } || n.contains(":")
    }
    fun resolve(dir: File, rel: String): File {
        require(!isUnsafe(rel)) { "مسار غير آمن داخل الأرشيف" }
        val out = File(dir, rel)
        require(out.canonicalPath.startsWith(dir.canonicalPath + File.separator)) { "مسار غير آمن (Zip-Slip)" }
        return out
    }
    fun commonRoot(names: List<String>): String? {
        var root: String? = null; var sawRootFile = false
        for (raw in names) {
            val n = normalize(raw); val first = n.substringBefore('/', "")
            if (!n.contains('/') || first.isEmpty()) sawRootFile = true
            else if (root == null) root = first else if (root != first) sawRootFile = true
        }
        return if (!sawRootFile && root != null) root else null
    }
}
EOF

# 6. ApkZip.kt
cat > core/src/main/java/com/jassas/softpro/core/ApkZip.kt << 'EOF'
package com.jassas.softpro.core

import java.io.File
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object ApkZip {
    fun stored(name: String, data: ByteArray): ZipEntry = ZipEntry(name).apply {
        method = ZipEntry.STORED
        size = data.size.toLong(); compressedSize = data.size.toLong()
        crc = CRC32().apply { update(data) }.value
    }
    fun isSignature(name: String): Boolean {
        val u = name.uppercase(Locale.US)
        return u.startsWith("META-INF/") &&
            (u.endsWith(".SF") || u.endsWith(".RSA") || u.endsWith(".DSA") ||
             u.endsWith(".EC") || u == "META-INF/MANIFEST.MF")
    }
    fun rebuild(template: File, out: File, drop: (String) -> Boolean,
                replace: (String, ByteArray) -> ByteArray?,
                add: Map<String, ByteArray> = emptyMap(),
                addFiles: List<Pair<String, File>> = emptyList(),
                storedNames: Set<String> = setOf("resources.arsc")) {
        ZipInputStream(template.inputStream().buffered()).use { zin ->
            ZipOutputStream(out.outputStream().buffered()).use { zout ->
                var e = zin.nextEntry
                while (e != null) {
                    val n = e.name
                    if (!drop(n)) {
                        val original = zin.readBytes()
                        val data = replace(n, original) ?: original
                        zout.putNextEntry(if (n in storedNames) stored(n, data) else ZipEntry(n))
                        zout.write(data); zout.closeEntry()
                    }
                    zin.closeEntry(); e = zin.nextEntry
                }
                add.forEach { (name, data) ->
                    zout.putNextEntry(if (name in storedNames) stored(name, data) else ZipEntry(name))
                    zout.write(data); zout.closeEntry()
                }
                addFiles.forEach { (name, file) ->
                    zout.putNextEntry(if (name in storedNames) stored(name, file.readBytes()) else ZipEntry(name))
                    file.inputStream().buffered().use { it.copyTo(zout) }; zout.closeEntry()
                }
            }
        }
    }
}
EOF

# 7. ArscLabelPatcher.kt
cat > core/src/main/java/com/jassas/softpro/core/ArscLabelPatcher.kt << 'EOF'
package com.jassas.softpro.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

object ArscLabelPatcher {
    fun patch(arsc: ByteArray, target: String, replacement: String): Boolean {
        if (arsc.size < 40) return false
        val b = ByteBuffer.wrap(arsc).order(ByteOrder.LITTLE_ENDIAN)
        if (b.getShort(0).toInt() != 0x0002) return false
        val poolOff = b.getShort(2).toInt() and 0xFFFF
        if (poolOff + 28 > arsc.size) return false
        if ((b.getShort(poolOff).toInt() and 0xFFFF) != 0x0001) return false
        val stringCount = b.getInt(poolOff + 8)
        val flags = b.getInt(poolOff + 16)
        val stringsStart = b.getInt(poolOff + 20)
        val utf8 = (flags and 0x100) != 0
        val dataBase = poolOff + stringsStart
        if (stringCount <= 0 || stringCount > 100_000) return false
        for (i in 0 until stringCount) {
            val offPos = poolOff + 28 + 4 * i
            if (offPos + 4 > arsc.size) return false
            val off = dataBase + b.getInt(offPos)
            if (off < 0 || off >= arsc.size) return false
            var p = off; val byteLen: Int; val lenBytes: Int
            if (utf8) {
                val c1 = b.get(p).toInt() and 0xFF; p++
                if (c1 and 0x80 != 0) p++
                val b1 = b.get(p).toInt() and 0xFF; p++
                byteLen = if (b1 and 0x80 != 0) { val r = ((b1 and 0x7F) shl 8) or (b.get(p).toInt() and 0xFF); p++; r } else b1
                lenBytes = p - off
            } else {
                val c1 = b.getShort(p).toInt() and 0xFFFF; p += 2
                val chars = if (c1 and 0x8000 != 0) { val r = ((c1 and 0x7FFF) shl 16) or (b.getShort(p).toInt() and 0xFFFF); p += 2; r } else c1
                byteLen = chars * 2; lenBytes = p - off
            }
            if (p + byteLen > arsc.size) return false
            val data = ByteArray(byteLen); System.arraycopy(arsc, p, data, 0, byteLen)
            if (String(data, if (utf8) Charsets.UTF_8 else Charsets.UTF_16LE) != target) continue
            val nb = replacement.toByteArray(if (utf8) Charsets.UTF_8 else Charsets.UTF_16LE)
            val nChars = replacement.length
            val entrySize = lenBytes + byteLen + (if (utf8) 1 else 2)
            var q = off
            if (utf8) {
                if (replacement.any { it.isSurrogate() }) return false
                if (nChars >= 0x80 || nb.size >= 0x80) return false
                if (lenBytes + nb.size + 1 > entrySize) return false
                b.put(q++, nChars.toByte()); b.put(q++, nb.size.toByte())
                nb.forEach { b.put(q++, it) }; b.put(q++, 0)
            } else {
                if (nChars >= 0x8000) return false
                if (lenBytes + nb.size + 2 > entrySize) return false
                b.putShort(q, nChars.toShort()); q += 2
                nb.forEach { b.put(q++, it) }; b.putShort(q, 0); q += 2
            }
            while (q < off + entrySize) b.put(q++, 0)
            return true
        }
        return false
    }
}
EOF

echo "✅ Core Module مُنشأ بنجاح"
