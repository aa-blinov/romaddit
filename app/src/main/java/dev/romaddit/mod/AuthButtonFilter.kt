package dev.romaddit.mod

import java.util.Locale

/**
 * Pure-JVM classifier that identifies non-email sign-in options (Google, Phone, Apple, Passkey)
 * so self-signed builds can hide broken SSO buttons and keep only Email/Username and Magic Link login.
 * Uses only java.* APIs so injected bytecode never depends on host R8-shrunk kotlin-stdlib.
 */
object AuthButtonFilter {
    fun shouldHideDrawableName(entryName: String?): Boolean {
        if (entryName == null || entryName.isEmpty()) return false
        val lower = (entryName as java.lang.String).toLowerCase(Locale.ROOT)
        val jLower = lower as java.lang.String
        if (jLower.contains("google") || jLower.contains("phone") || jLower.contains("apple")) {
            return true
        }
        return lower == "icon_key" || jLower.startsWith("icon_key_")
    }

    fun shouldHideLabel(label: String?): Boolean {
        if (label == null || label.isEmpty()) return false
        val lower = (label as java.lang.String).toLowerCase(Locale.ROOT) as java.lang.String
        return lower.contains("google") ||
            lower.contains("phone") ||
            lower.contains("\u0442\u0435\u043b\u0435\u0444\u043e\u043d") || // телефон
            lower.contains("apple") ||
            lower.contains("passkey") ||
            lower.contains("\u043a\u043b\u044e\u0447 \u0434\u043e\u0441\u0442\u0443\u043f\u0430") // ключ доступа
    }
}
