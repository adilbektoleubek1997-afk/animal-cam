package com.animalcam.finder.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.animalcam.finder.data.Camera
import com.animalcam.finder.data.Community
import com.animalcam.finder.data.Post
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import com.animalcam.finder.data.Pet
import com.animalcam.finder.data.Repository
import com.animalcam.finder.detect.PetMatcher
import com.animalcam.finder.scan.ScanResult
import com.animalcam.finder.scan.ScanWorker
import com.animalcam.finder.scan.Scanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository.get(app)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Результаты ручного поиска: id питомца -> результаты по камерам. */
    private val _results = MutableStateFlow<Map<String, List<ScanResult>>>(emptyMap())
    val results: StateFlow<Map<String, List<ScanResult>>> = _results

    private val _progress = MutableStateFlow<Map<String, Pair<Int, Int>>>(emptyMap())
    val progress: StateFlow<Map<String, Pair<Int, Int>>> = _progress

    private val _background = MutableStateFlow(prefs.getBoolean("bg", false))
    val background: StateFlow<Boolean> = _background

    private val _threshold = MutableStateFlow(Scanner.threshold(app))
    val threshold: StateFlow<Float> = _threshold

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    private val jobs = mutableMapOf<String, Job>()

    /** Сообщество (Firebase). Если google-services.json нет, лента показывает инструкцию. */
    val communityOn: Boolean = Community.isConfigured(app)
    val profile = Community.profile
    val posts: StateFlow<List<Post>> =
        (if (communityOn) Community.posts().catch { emit(emptyList()) } else flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (communityOn) viewModelScope.launch { runCatching { Community.restore() } }
    }

    /** Проверить камеры в радиусе поиска питомца прямо сейчас (по 3 параллельно). */
    fun scanPet(pet: Pet) {
        if (jobs[pet.id]?.isActive == true) return
        val cams = Scanner.camerasFor(pet, repo.cameras.value)
        _results.value = _results.value + (pet.id to emptyList())
        _progress.value = _progress.value + (pet.id to (0 to cams.size))
        jobs[pet.id] = viewModelScope.launch {
            val sem = Semaphore(3)
            cams.map { cam ->
                async {
                    sem.withPermit {
                        val r = Scanner.scan(getApplication(), cam, pet, notify = false)
                        synchronized(this@MainViewModel) {
                            val list = ((_results.value[pet.id] ?: emptyList()) + r).sortedByDescending {
                                it.candidates.firstOrNull()?.similarity ?: -1f
                            }
                            _results.value = _results.value + (pet.id to list)
                            _progress.value = _progress.value + (pet.id to (list.size to cams.size))
                        }
                    }
                }
            }.awaitAll()
            _progress.value = _progress.value - pet.id
        }
    }

    /** Сохранить анкету: скопировать фото к себе и посчитать «отпечатки» внешности. */
    fun savePet(pet: Pet, newPhotos: List<Uri>, onDone: (Pet) -> Unit) {
        _saving.value = true
        viewModelScope.launch {
            val ctx: Context = getApplication()
            val saved = withContext(Dispatchers.IO) {
                newPhotos.mapNotNull { uri ->
                    runCatching { loadBitmap(ctx, uri) }.getOrNull()?.let { bmp ->
                        repo.saveImage(scaleDown(bmp, 1024), "pet_${pet.id}_${UUID.randomUUID()}")
                    }
                }
            }
            val photos = pet.photos + saved
            val embeddings = withContext(Dispatchers.Default) {
                photos.mapNotNull { path ->
                    android.graphics.BitmapFactory.decodeFile(path)?.let {
                        runCatching { PetMatcher.embedPetPhoto(ctx, it, pet.kind) }.getOrNull()
                    }
                }
            }
            val p = pet.copy(photos = photos, embeddings = embeddings)
            repo.upsertPet(p)
            _saving.value = false
            if (p.active && _background.value) ScanWorker.schedule(ctx, true)
            onDone(p)
        }
    }

    fun setPetActive(p: Pet, on: Boolean) = repo.upsertPet(p.copy(active = on))
    fun deletePet(id: String) = repo.deletePet(id)

    fun setBackground(on: Boolean) {
        prefs.edit().putBoolean("bg", on).apply()
        _background.value = on
        ScanWorker.schedule(getApplication(), on)
    }

    fun setThreshold(v: Float) {
        Scanner.setThreshold(getApplication(), v); _threshold.value = v
    }

    fun save(c: Camera) = repo.upsert(c)
    fun delete(id: String) = repo.delete(id)

    companion object {
        fun loadBitmap(ctx: Context, uri: Uri): Bitmap =
            if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, _, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(ctx.contentResolver, uri)
            }

        fun scaleDown(b: Bitmap, max: Int): Bitmap {
            val s = max.toFloat() / maxOf(b.width, b.height)
            return if (s >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
        }
    }
}
