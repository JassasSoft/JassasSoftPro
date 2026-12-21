package com.jassas.softpro

import android.content.Context
import java.security.MessageDigest

object Auth {
    private const val PREFS = "jassas_auth"
    private const val KEY_USER_HASH = "user_hash"
    private const val KEY_SALT = "salt"
    private const val KEY_ADMIN_HASH = "admin_hash"
    private const val KEY_SESSION = "session"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun hash(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun hasAccount(ctx: Context): Boolean = prefs(ctx).getString(KEY_USER_HASH, null) != null

    fun createAccount(ctx: Context, pin: String): Boolean {
        if (pin.length < 4) return false
        val salt = System.currentTimeMillis().toString(36) + pin.hashCode().toString(36)
        prefs(ctx).edit().putString(KEY_SALT, salt).putString(KEY_USER_HASH, hash(pin, salt)).apply()
        return true
    }

    fun login(ctx: Context, pin: Boolean = false, pinText: String = ""): Boolean = login(ctx, pinText)

    fun login(ctx: Context, pin: String): Boolean {
        val salt = prefs(ctx).getString(KEY_SALT, "") ?: ""
        val stored = prefs(ctx).getString(KEY_USER_HASH, null) ?: return false
        val ok = hash(pin, salt) == stored
        if (ok) prefs(ctx).edit().putBoolean(KEY_SESSION, true).apply()
        return ok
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
