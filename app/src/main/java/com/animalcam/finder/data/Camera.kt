package com.animalcam.finder.data

import org.json.JSONObject
import java.util.UUID

/**
 * Источник видео. Только официально опубликованные открытые трансляции.
 *
 * YOUTUBE_SEARCH  — запрос, по которому ищется текущая прямая трансляция на YouTube
 *                   (ID трансляций у природных камер иногда меняются, поиск это переживает).
 * YOUTUBE         — конкретная ссылка: watch?v=, youtu.be, /live/ID или страница канала /@имя/live.
 * HLS             — прямая ссылка на поток .m3u8 (например, с сайта парка или зоопарка).
 * SNAPSHOT        — ссылка на JPEG-снимок, который камера регулярно обновляет.
 */
enum class SourceType { YOUTUBE_SEARCH, YOUTUBE, HLS, SNAPSHOT }

data class Camera(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: SourceType,
    val url: String,
    val region: String = "",
    val expected: String = "",
    val monitor: Boolean = true,
    /** Примерное место камеры (для карты). null — неизвестно. */
    val lat: Double? = null,
    val lng: Double? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("type", type.name).put("url", url)
        .put("region", region).put("expected", expected).put("monitor", monitor)
        .apply { if (lat != null && lng != null) put("lat", lat).put("lng", lng) }

    companion object {
        fun fromJson(o: JSONObject) = Camera(
            id = o.getString("id"),
            name = o.getString("name"),
            type = SourceType.valueOf(o.getString("type")),
            url = o.getString("url"),
            region = o.optString("region"),
            expected = o.optString("expected"),
            monitor = o.optBoolean("monitor", true),
            lat = if (o.has("lat")) o.getDouble("lat") else null,
            lng = if (o.has("lng")) o.getDouble("lng") else null,
        )
    }
}

/** Одна находка: на какой камере, когда, что увидели и кадр. */
data class Finding(
    val id: String = UUID.randomUUID().toString(),
    val cameraId: String,
    val cameraName: String,
    val time: Long,
    val animals: List<Pair<String, Float>>,
    val imagePath: String?,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("cameraId", cameraId).put("cameraName", cameraName)
        .put("time", time).put("imagePath", imagePath ?: "")
        .put("animals", org.json.JSONArray().apply {
            animals.forEach { put(JSONObject().put("l", it.first).put("c", it.second.toDouble())) }
        })

    companion object {
        fun fromJson(o: JSONObject): Finding {
            val arr = o.getJSONArray("animals")
            return Finding(
                id = o.getString("id"),
                cameraId = o.getString("cameraId"),
                cameraName = o.getString("cameraName"),
                time = o.getLong("time"),
                animals = (0 until arr.length()).map {
                    val a = arr.getJSONObject(it); a.getString("l") to a.getDouble("c").toFloat()
                },
                imagePath = o.optString("imagePath").ifBlank { null },
            )
        }
    }
}
