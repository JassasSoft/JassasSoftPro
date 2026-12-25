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
