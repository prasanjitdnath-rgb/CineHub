package com.cinehub.app
import java.io.File

object Config {
    // EDIT HERE, then rebuild
    val defaults = linkedMapOf(
        "live_url" to "https://iptv-org.github.io/iptv/countries/in.m3u",
        "omdb_key" to "792b3302", // free key from omdbapi.com, fills missing IMDb ratings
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
