package com.animalcam.finder.data

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.io.File

/** Хранит камеры и находки в файлах JSON (без баз данных — так проще). */
class Repository private constructor(private val ctx: Context) {
    private val camFile = File(ctx.filesDir, "cameras.json")
    private val findFile = File(ctx.filesDir, "findings.json")
    private val imgDir = File(ctx.filesDir, "frames").apply { mkdirs() }

    private val _cameras = MutableStateFlow(loadCameras())
    val cameras: StateFlow<List<Camera>> = _cameras

    private val _findings = MutableStateFlow(loadFindings())
    val findings: StateFlow<List<Finding>> = _findings

    private fun loadCameras(): List<Camera> = runCatching {
        val arr = JSONArray(camFile.readText())
        (0 until arr.length()).map { Camera.fromJson(arr.getJSONObject(it)) }
            // Камеры, сохранённые до появления карты, получают координаты из каталога.
            .map { c ->
                if (c.lat != null) c
                else DefaultCameras.list.find { it.name == c.name }?.let { d -> c.copy(lat = d.lat, lng = d.lng) } ?: c
            }
    }.getOrElse { DefaultCameras.list.also { save(it) } }

    private fun loadFindings(): List<Finding> = runCatching {
        val arr = JSONArray(findFile.readText())
        (0 until arr.length()).map { Finding.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun save(list: List<Camera>) {
        camFile.writeText(JSONArray().apply { list.forEach { put(it.toJson()) } }.toString())
    }

    @Synchronized fun upsert(c: Camera) {
        val l = _cameras.value.toMutableList()
        val i = l.indexOfFirst { it.id == c.id }
        if (i >= 0) l[i] = c else l.add(0, c)
        _cameras.value = l; save(l)
    }

    @Synchronized fun delete(id: String) {
        val l = _cameras.value.filterNot { it.id == id }
        _cameras.value = l; save(l)
    }

    @Synchronized fun resetCatalog() {
        _cameras.value = DefaultCameras.list; save(DefaultCameras.list)
    }

    @Synchronized fun addFinding(cam: Camera, animals: List<Pair<String, Float>>, frame: Bitmap?) {
        val f0 = Finding(cameraId = cam.id, cameraName = cam.name, time = System.currentTimeMillis(),
            animals = animals, imagePath = null)
        val path = frame?.let { bmp ->
            File(imgDir, "${f0.id}.jpg").also { file ->
                file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            }.absolutePath
        }
        val all = (listOf(f0.copy(imagePath = path)) + _findings.value)
        val keep = all.take(MAX_FINDINGS)
        all.drop(MAX_FINDINGS).forEach { it.imagePath?.let { p -> File(p).delete() } }
        _findings.value = keep
        findFile.writeText(JSONArray().apply { keep.forEach { put(it.toJson()) } }.toString())
    }

    @Synchronized fun clearFindings() {
        _findings.value.forEach { it.imagePath?.let { p -> File(p).delete() } }
        _findings.value = emptyList(); findFile.delete()
    }

    /** Последняя находка по камере — чтобы не слать уведомление про того же зверя каждые 15 минут. */
    fun lastFinding(cameraId: String): Finding? = _findings.value.firstOrNull { it.cameraId == cameraId }

    companion object {
        private const val MAX_FINDINGS = 200
        @Volatile private var inst: Repository? = null
        fun get(ctx: Context) = inst ?: synchronized(this) {
            inst ?: Repository(ctx.applicationContext).also { inst = it }
        }
    }
}
