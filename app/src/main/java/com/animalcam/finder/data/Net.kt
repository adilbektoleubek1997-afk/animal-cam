package com.animalcam.finder.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object Net {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private fun get(url: String): Request = Request.Builder().url(url)
        .header("User-Agent", UA)
        .header("Accept-Language", "en-US,en;q=0.8")
        // Обходит страницу согласия на cookies в ЕС
        .header("Cookie", "CONSENT=YES+1; SOCS=CAI")
        .build()

    suspend fun text(url: String): String = withContext(Dispatchers.IO) {
        http.newCall(get(url)).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            r.body!!.string()
        }
    }

    suspend fun bitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(get(url)).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val bytes = r.body!!.bytes()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }.getOrNull()
    }
}

/** Превращает источник YouTube в ID текущей прямой трансляции. */
object YouTube {
    private val cache = ConcurrentHashMap<String, Pair<String, Long>>()
    private const val TTL = 30 * 60 * 1000L

    private val idRe = Regex("""^[\w-]{11}$""")

    /** Пытается достать ID прямо из ссылки (без сети). */
    fun idFromUrl(url: String): String? {
        val u = url.trim()
        if (idRe.matches(u)) return u
        listOf(
            Regex("""[?&]v=([\w-]{11})"""),
            Regex("""youtu\.be/([\w-]{11})"""),
            Regex("""/live/([\w-]{11})"""),
            Regex("""/embed/([\w-]{11})"""),
            Regex("""/shorts/([\w-]{11})"""),
        ).forEach { re -> re.find(u)?.let { return it.groupValues[1] } }
        return null
    }

    suspend fun resolve(cam: Camera, force: Boolean = false): String? {
        val key = cam.type.name + cam.url
        if (!force) cache[key]?.let { (id, t) -> if (System.currentTimeMillis() - t < TTL) return id }
        val id = when (cam.type) {
            SourceType.YOUTUBE -> idFromUrl(cam.url) ?: fromChannelPage(cam.url)
            SourceType.YOUTUBE_SEARCH -> searchLive(cam.url)
            else -> null
        }
        if (id != null) cache[key] = id to System.currentTimeMillis()
        return id
    }

    /** Страница канала, например https://www.youtube.com/@explorebirds/live */
    private suspend fun fromChannelPage(url: String): String? = runCatching {
        var u = url.trim().removeSuffix("/")
        if (u.startsWith("@")) u = "https://www.youtube.com/$u"
        if (!u.endsWith("/live") && !u.endsWith("/streams")) u += "/live"
        val html = Net.text(u)
        Regex("""<link rel="canonical" href="https://www\.youtube\.com/watch\?v=([\w-]{11})""")
            .find(html)?.groupValues?.get(1)
            ?: Regex(""""videoId":"([\w-]{11})"""").find(html)?.groupValues?.get(1)
    }.getOrNull()

    /**
     * Поиск на YouTube с фильтром «Сейчас в эфире» (sp=EgJAAQ).
     * «запрос #3» — взять третий найденный эфир (чтобы разные камеры каталога не совпадали).
     */
    private suspend fun searchLive(raw: String): String? = runCatching {
        val m = Regex("""^(.*?)\s*#(\d+)\s*$""").find(raw)
        val query = m?.groupValues?.get(1) ?: raw
        val index = (m?.groupValues?.get(2)?.toIntOrNull() ?: 1).coerceAtLeast(1)
        val q = URLEncoder.encode(query, "UTF-8")
        val html = Net.text("https://www.youtube.com/results?search_query=$q&sp=EgJAAQ%253D%253D")
        val ids = Regex(""""videoRenderer":\{"videoId":"([\w-]{11})"""").findAll(html)
            .map { it.groupValues[1] }.distinct().toList()
            .ifEmpty { Regex(""""videoId":"([\w-]{11})"""").findAll(html).map { it.groupValues[1] }.distinct().toList() }
        ids.getOrNull(index - 1) ?: ids.lastOrNull()
    }.getOrNull()

    /**
     * Кадр прямой трансляции. YouTube сам периодически обновляет превью эфира
     * (hqdefault_live.jpg), поэтому для фонового поиска хватает картинки, без видео.
     */
    suspend fun liveFrame(videoId: String): android.graphics.Bitmap? {
        val bust = System.currentTimeMillis() / 60_000
        return Net.bitmap("https://i.ytimg.com/vi/$videoId/maxresdefault_live.jpg?t=$bust")
            ?: Net.bitmap("https://i.ytimg.com/vi/$videoId/hqdefault_live.jpg?t=$bust")
    }
}
