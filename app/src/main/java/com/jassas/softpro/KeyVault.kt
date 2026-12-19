package com.jassas.softpro

import android.content.Context
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date

object KeyVault {
    private val bc = BouncyCastleProvider()

    fun dir(context: Context): File {
        return File(context.filesDir, "keys").apply { mkdirs() }
    }

    fun list(context: Context): List<File> {
        return dir(context).listFiles { f -> f.extension == "p12" }?.sortedBy { it.name } ?: emptyList()
    }

    fun create(context: Context, alias: String, password: CharArray): File {
        require(alias.isNotBlank() && password.size >= 8) { "الاسم مطلوب وكلمة المرور 8 أحرف على الأقل" }
        val safe = alias.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val out = File(dir(context), "$safe.p12")
        require(!out.exists()) { "يوجد مفتاح بنفس الاسم" }
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val dn = X500Name("CN=$alias, O=Jassas Soft Pro, C=SD")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            dn,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 10_950L * 86_400_000L),
            dn,
            kp.public
        )
        val cert = JcaX509CertificateConverter()
            .getCertificate(builder.build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)))
        val ks = KeyStore.getInstance("PKCS12", bc)
        ks.load(null, null)
        ks.setKeyEntry(safe, kp.private, password, arrayOf(cert))
        out.outputStream().use { ks.store(it, password) }
        return out
    }

    fun load(file: File, password: CharArray): Pair<PrivateKey, X509Certificate> {
        val ks = KeyStore.getInstance("PKCS12", bc)
        file.inputStream().use { ks.load(it, password) }
        val alias = ks.aliases().toList().firstOrNull() ?: error("الملف لا يحتوي مفتاحاً")
        val key = ks.getKey(alias, password) as? PrivateKey ?: error("تعذر فك المفتاح — تحقق من كلمة المرور")
        val cert = ks.getCertificate(alias) as X509Certificate
        return key to cert
    }

    fun describe(cert: X509Certificate): String {
        val fp = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            .joinToString(":") { "%02X".format(it) }
        return "CN: ${cert.subjectX500Principal.name}\nصالح حتى: ${cert.notAfter}\nSHA-256: $fp"
    }
}
