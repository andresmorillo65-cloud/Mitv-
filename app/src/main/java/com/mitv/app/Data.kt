package com.mitv.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

data class Channel(val name: String, val url: String, val logo: String?, val group: String)

object M3u {
    private val attr = Regex("""([\w-]+)="([^"]*)"""")

    fun parse(text: String): List<Channel> {
        val out = mutableListOf<Channel>()
        var name = ""; var logo: String? = null; var group = "Otros"
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            when {
                l.startsWith("#EXTINF") -> {
                    val a = attr.findAll(l).associate { it.groupValues[1] to it.groupValues[2] }
                    logo = a["tvg-logo"]?.ifBlank { null }
                    group = a["group-title"]?.ifBlank { null } ?: "Otros"
                    name = l.substringAfterLast(",").trim()
                }
                l.isNotEmpty() && !l.startsWith("#") -> {
                    out += Channel(name.ifBlank { l }, l, logo, group)
                    name = ""; logo = null; group = "Otros"
                }
            }
        }
        return out
    }

    suspend fun load(url: String): List<Channel> = withContext(Dispatchers.IO) {
        parse(URL(url).readText())
    }
}
