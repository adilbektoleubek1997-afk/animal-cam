package com.animalcam.finder.scan

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.animalcam.finder.MainActivity
import com.animalcam.finder.data.Camera
import com.animalcam.finder.data.Net
import com.animalcam.finder.data.Pet
import com.animalcam.finder.data.Repository
import com.animalcam.finder.data.Sighting
import com.animalcam.finder.data.SourceType
import com.animalcam.finder.data.YouTube
import com.animalcam.finder.data.distanceKm
import com.animalcam.finder.detect.Detected
import com.animalcam.finder.detect.PetMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Животное на кадре и насколько оно похоже на питомца. */
class Candidate(val detected: Detected, val similarity: Float)

/** Результат проверки одной камеры для одного питомца. */
class ScanResult(
    val camera: Camera,
    val frame: Bitmap?,
    val candidates: List<Candidate>,
    val error: String? = null,
)

object Scanner {
    const val CHANNEL = "matches"
    private const val PREFS = "settings"

    /** Порог «возможного совпадения» (0..1), настраивается в приложении. */
    fun threshold(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("threshold", 0.6f)
    fun setThreshold(ctx: Context, v: Float) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("threshold", v).apply()

    /** Камеры, которые попадают в радиус поиска питомца (камеры без координат проверяются всегда). */
    fun camerasFor(pet: Pet, all: List<Camera>): List<Camera> = all.filter { c ->
        c.monitor && (pet.lat == null || c.lat == null || c.lng == null ||
            distanceKm(pet.lat, pet.lng!!, c.lat, c.lng) <= pet.radiusKm)
    }

    /** Текущий кадр камеры без воспроизведения видео. HLS проверяется только на экране просмотра. */
    suspend fun grabFrame(cam: Camera): Bitmap? = when (cam.type) {
        SourceType.SNAPSHOT -> {
            val sep = if (cam.url.contains('?')) '&' else '?'
            Net.bitmap("${cam.url}${sep}_t=${System.currentTimeMillis()}") ?: Net.bitmap(cam.url)
        }
        SourceType.YOUTUBE, SourceType.YOUTUBE_SEARCH -> YouTube.resolve(cam)?.let { YouTube.liveFrame(it) }
        SourceType.HLS -> null
    }

    /** Найти на кадре собак/кошек нужного вида и сравнить с питомцем. */
    suspend fun analyze(ctx: Context, frame: Bitmap, pet: Pet): List<Candidate> = withContext(Dispatchers.Default) {
        PetMatcher.detect(ctx, frame)
            .filter { it.kind == pet.kind }
            .map { Candidate(it, PetMatcher.bestSimilarity(it.embedding, pet.embeddings)) }
            .sortedByDescending { it.similarity }
    }

    suspend fun scan(ctx: Context, cam: Camera, pet: Pet, notify: Boolean): ScanResult {
        val frame = runCatching { grabFrame(cam) }.getOrNull()
            ?: return ScanResult(cam, null, emptyList(),
                if (cam.type == SourceType.HLS) "Поток HLS проверяется при просмотре камеры" else "Нет кадра: эфир не найден или офлайн")
        val cands = runCatching { analyze(ctx, frame, pet) }.getOrElse {
            return ScanResult(cam, frame, emptyList(), "Ошибка распознавания: ${it.message}")
        }
        cands.firstOrNull()?.let { if (it.similarity >= threshold(ctx)) record(ctx, cam, pet, it, frame, notify) }
        return ScanResult(cam, frame, cands)
    }

    /** Сохранить возможное совпадение (не чаще раза в 30 минут на пару «питомец + камера»). */
    fun record(ctx: Context, cam: Camera, pet: Pet, c: Candidate, frame: Bitmap, notify: Boolean) {
        val repo = Repository.get(ctx)
        val last = repo.lastSighting(pet.id, cam.id)
        if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000 && last.similarity >= c.similarity) return
        val s0 = Sighting(petId = pet.id, cameraId = cam.id, cameraName = cam.name, time = System.currentTimeMillis(),
            similarity = c.similarity, cropPath = null, framePath = null, lat = cam.lat, lng = cam.lng)
        val s = s0.copy(
            cropPath = repo.saveImage(c.detected.crop, "crop_${s0.id}"),
            framePath = repo.saveImage(frame, "frame_${s0.id}", 75),
        )
        repo.addSighting(s)
        if (notify) notify(ctx, pet, cam, c.similarity)
    }

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Возможные совпадения", NotificationManager.IMPORTANCE_HIGH)
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun notify(ctx: Context, pet: Pet, cam: Camera, sim: Float) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val pi = PendingIntent.getActivity(
            ctx, pet.id.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "matches")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("Похоже на ${pet.name}!")
            .setContentText("${cam.name}: сходство ${(sim * 100).toInt()}%. Проверьте кадр.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify((pet.id + cam.id).hashCode(), n)
    }
}
