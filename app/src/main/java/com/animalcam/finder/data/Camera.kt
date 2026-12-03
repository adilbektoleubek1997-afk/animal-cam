package com.animalcam.finder.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Источник видео. Только трансляции, которые владельцы сами открыли для всех
 * (городские порталы, веб-камеры на YouTube, сайты организаций). Никаких взломанных или «найденных» камер.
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

enum class PetKind(val title: String, val coco: String) { DOG("Собака", "dog"), CAT("Кошка", "cat") }

/** Анкета пропавшего питомца. */
data class Pet(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: PetKind,
    val description: String = "",
    val photos: List<String> = emptyList(),
    /** Векторы-«отпечатки» внешности по каждому фото (MediaPipe Image Embedder). */
    val embeddings: List<FloatArray> = emptyList(),
    val lat: Double? = null,
    val lng: Double? = null,
    val radiusKm: Double = 5.0,
    val lostAt: Long = System.currentTimeMillis(),
    val active: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("kind", kind.name).put("description", description)
        .put("photos", JSONArray(photos))
        .put("emb", JSONArray().apply { embeddings.forEach { e -> put(JSONArray().apply { e.forEach { put(it.toDouble()) } }) } })
        .put("radiusKm", radiusKm).put("lostAt", lostAt).put("active", active)
        .apply { if (lat != null && lng != null) put("lat", lat).put("lng", lng) }

    companion object {
        fun fromJson(o: JSONObject): Pet {
            val ph = o.optJSONArray("photos") ?: JSONArray()
            val em = o.optJSONArray("emb") ?: JSONArray()
            return Pet(
                id = o.getString("id"), name = o.getString("name"),
                kind = PetKind.valueOf(o.getString("kind")),
                description = o.optString("description"),
                photos = (0 until ph.length()).map { ph.getString(it) },
                embeddings = (0 until em.length()).map { i ->
                    val a = em.getJSONArray(i); FloatArray(a.length()) { a.getDouble(it).toFloat() }
                },
                lat = if (o.has("lat")) o.getDouble("lat") else null,
                lng = if (o.has("lng")) o.getDouble("lng") else null,
                radiusKm = o.optDouble("radiusKm", 5.0),
                lostAt = o.optLong("lostAt", System.currentTimeMillis()),
                active = o.optBoolean("active", true),
            )
        }
    }
}

/** Возможное совпадение: на камере замечено животное, похожее на питомца. */
data class Sighting(
    val id: String = UUID.randomUUID().toString(),
    val petId: String,
    val cameraId: String,
    val cameraName: String,
    val time: Long,
    val similarity: Float,
    val cropPath: String?,
    val framePath: String?,
    val lat: Double?,
    val lng: Double?,
    /** null — не проверено, true — это он, false — не он. */
    val confirmed: Boolean? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("petId", petId).put("cameraId", cameraId).put("cameraName", cameraName)
        .put("time", time).put("sim", similarity.toDouble())
        .put("crop", cropPath ?: "").put("frame", framePath ?: "")
        .apply {
            if (lat != null && lng != null) put("lat", lat).put("lng", lng)
            if (confirmed != null) put("confirmed", confirmed)
        }

    companion object {
        fun fromJson(o: JSONObject) = Sighting(
            id = o.getString("id"), petId = o.getString("petId"),
            cameraId = o.getString("cameraId"), cameraName = o.getString("cameraName"),
            time = o.getLong("time"), similarity = o.getDouble("sim").toFloat(),
            cropPath = o.optString("crop").ifBlank { null },
            framePath = o.optString("frame").ifBlank { null },
            lat = if (o.has("lat")) o.getDouble("lat") else null,
            lng = if (o.has("lng")) o.getDouble("lng") else null,
            confirmed = if (o.has("confirmed")) o.getBoolean("confirmed") else null,
        )
    }
}

/** Расстояние между точками в км (формула гаверсинусов). */
fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = Math.sin(dLat / 2).let { it * it } +
        Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2).let { it * it }
    return 2 * r * Math.asin(Math.sqrt(a))
}
