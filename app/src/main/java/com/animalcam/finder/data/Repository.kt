package com.animalcam.finder.data

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Хранит камеры, анкеты питомцев и совпадения в файлах JSON. */
class Repository private constructor(ctx: Context) {
    private val camFile = File(ctx.filesDir, "cameras_v2.json")
    private val petFile = File(ctx.filesDir, "pets.json")
    private val sightFile = File(ctx.filesDir, "sightings.json")
    val imgDir = File(ctx.filesDir, "images").apply { mkdirs() }

    private val _cameras = MutableStateFlow(load(camFile, Camera::fromJson) { DefaultCameras.list.also { saveCams(it) } })
    val cameras: StateFlow<List<Camera>> = _cameras

    private val _pets = MutableStateFlow(load(petFile, Pet::fromJson) { emptyList() })
    val pets: StateFlow<List<Pet>> = _pets

    private val _sightings = MutableStateFlow(load(sightFile, Sighting::fromJson) { emptyList() })
    val sightings: StateFlow<List<Sighting>> = _sightings

    private fun <T> load(f: File, parse: (JSONObject) -> T, fallback: () -> List<T>): List<T> = runCatching {
        val arr = JSONArray(f.readText())
        (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
    }.getOrElse { fallback() }

    private fun <T> write(f: File, list: List<T>, json: (T) -> JSONObject) {
        f.writeText(JSONArray().apply { list.forEach { put(json(it)) } }.toString())
    }

    private fun saveCams(l: List<Camera>) = write(camFile, l, Camera::toJson)

    // ----- камеры -----
    @Synchronized fun upsert(c: Camera) {
        val l = _cameras.value.toMutableList()
        val i = l.indexOfFirst { it.id == c.id }
        if (i >= 0) l[i] = c else l.add(0, c)
        _cameras.value = l; saveCams(l)
    }

    @Synchronized fun delete(id: String) {
        val l = _cameras.value.filterNot { it.id == id }
        _cameras.value = l; saveCams(l)
    }

    @Synchronized fun resetCatalog() {
        val custom = _cameras.value.filter { c -> DefaultCameras.list.none { it.url == c.url } && c.type != SourceType.YOUTUBE_SEARCH }
        val l = custom + DefaultCameras.list
        _cameras.value = l; saveCams(l)
    }

    // ----- питомцы -----
    @Synchronized fun upsertPet(p: Pet) {
        val l = _pets.value.toMutableList()
        val i = l.indexOfFirst { it.id == p.id }
        if (i >= 0) l[i] = p else l.add(0, p)
        _pets.value = l; write(petFile, l, Pet::toJson)
    }

    @Synchronized fun deletePet(id: String) {
        _pets.value.find { it.id == id }?.photos?.forEach { File(it).delete() }
        val l = _pets.value.filterNot { it.id == id }
        _pets.value = l; write(petFile, l, Pet::toJson)
        _sightings.value.filter { it.petId == id }.forEach { s -> s.cropPath?.let { File(it).delete() }; s.framePath?.let { File(it).delete() } }
        val s = _sightings.value.filterNot { it.petId == id }
        _sightings.value = s; write(sightFile, s, Sighting::toJson)
    }

    fun saveImage(bmp: Bitmap, name: String, quality: Int = 85): String =
        File(imgDir, "$name.jpg").also { f ->
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        }.absolutePath

    // ----- совпадения -----
    @Synchronized fun addSighting(s: Sighting) {
        val all = listOf(s) + _sightings.value
        val keep = all.take(MAX_SIGHTINGS)
        all.drop(MAX_SIGHTINGS).forEach { o -> o.cropPath?.let { File(it).delete() }; o.framePath?.let { File(it).delete() } }
        _sightings.value = keep; write(sightFile, keep, Sighting::toJson)
    }

    @Synchronized fun markSighting(id: String, confirmed: Boolean?) {
        val l = _sightings.value.map { if (it.id == id) it.copy(confirmed = confirmed) else it }
        _sightings.value = l; write(sightFile, l, Sighting::toJson)
    }

    @Synchronized fun clearSightings(petId: String? = null) {
        val (drop, keep) = _sightings.value.partition { petId == null || it.petId == petId }
        drop.forEach { o -> o.cropPath?.let { File(it).delete() }; o.framePath?.let { File(it).delete() } }
        _sightings.value = keep; write(sightFile, keep, Sighting::toJson)
    }

    /** Последнее совпадение для пары «питомец + камера» — чтобы не дублировать каждые 15 минут. */
    fun lastSighting(petId: String, cameraId: String) =
        _sightings.value.firstOrNull { it.petId == petId && it.cameraId == cameraId }

    companion object {
        private const val MAX_SIGHTINGS = 300
        @Volatile private var inst: Repository? = null
        fun get(ctx: Context) = inst ?: synchronized(this) {
            inst ?: Repository(ctx.applicationContext).also { inst = it }
        }
    }
}
