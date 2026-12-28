package com.cinehub.app
import java.io.File

object Config {
    // EDIT HERE, then rebuild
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
    fun get(k: String) = defaults.getValue(k)
    lateinit var cacheDir: File
}
