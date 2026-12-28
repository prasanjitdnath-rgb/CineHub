package com.cinehub.app
import android.content.Context
import android.content.SharedPreferences

object Config {
    // EDIT HERE to change the website or parameter names for every install
    val defaults = linkedMapOf(
        "base_url" to "https://mapi.elochkaigolochla.com/api/v1/catalog",
        "bollywood" to "bollywood",
        "hollywood" to "hollywood",
        "serials" to "serials",
        "page_param" to "page",
        "limit_param" to "limit",
        "limit" to "20",
        "search_param" to "title"
    )
    lateinit var prefs: SharedPreferences
    fun init(c: Context) { prefs = c.getSharedPreferences("config", Context.MODE_PRIVATE) }
    fun get(k: String) = prefs.getString(k, null) ?: defaults.getValue(k)
    fun save(values: Map<String, String>) = prefs.edit().apply {
        values.forEach { (k, v) -> if (v.isBlank() || v == defaults[k]) remove(k) else putString(k, v.trim()) }
    }.apply()
}
