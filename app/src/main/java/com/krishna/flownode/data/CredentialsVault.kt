package com.krishna.flownode.data

import android.content.Context
import android.util.Base64

class CredentialsVault(context: Context) {

    private val prefs = context.getSharedPreferences("flownode_credentials_vault", Context.MODE_PRIVATE)

    fun set(name: String, secret: String) {
        val clean = name.trim().lowercase().replace(" ", "_")
        if (clean.isBlank()) return
        val encoded = Base64.encodeToString(secret.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        prefs.edit().putString(clean, encoded).apply()
    }

    fun get(name: String): String {
        val clean = name.trim().lowercase().replace(" ", "_")
        val encoded = prefs.getString(clean, null) ?: return ""
        return runCatching { String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault("")
    }

    fun remove(name: String) {
        prefs.edit().remove(name.trim().lowercase().replace(" ", "_")).apply()
    }

    fun listMasked(): Map<String, String> {
        return prefs.all.keys.sorted().associateWith { k ->
            val v = get(k)
            if (v.length <= 6) "••••••" else "${v.take(3)}••••${v.takeLast(3)}"
        }
    }

    fun allRaw(): Map<String, String> = prefs.all.keys.associateWith { get(it) }
}
