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
import com.animalcam.finder.data.Repository
import com.animalcam.finder.data.SourceType
import com.animalcam.finder.data.YouTube
import com.animalcam.finder.detect.AnimalDetector

/** Результат проверки одной камеры. */
data class ScanResult(
    val camera: Camera,
    val frame: Bitmap?,
    val animals: List<Pair<String, Float>>,
    val error: String? = null,
)

object Scanner {
    const val CHANNEL = "animals"

    /** Достаёт текущий кадр камеры без воспроизведения видео. HLS кадр берётся только на экране просмотра. */
    suspend fun grabFrame(cam: Camera): Bitmap? = when (cam.type) {
        SourceType.SNAPSHOT -> {
            val sep = if (cam.url.contains('?')) '&' else '?'
            Net.bitmap("${cam.url}${sep}_t=${System.currentTimeMillis()}") ?: Net.bitmap(cam.url)
        }
        SourceType.YOUTUBE, SourceType.YOUTUBE_SEARCH ->
            YouTube.resolve(cam)?.let { YouTube.liveFrame(it) }
        SourceType.HLS -> null
    }

    suspend fun scan(ctx: Context, cam: Camera, notify: Boolean): ScanResult {
        val frame = runCatching { grabFrame(cam) }.getOrNull()
            ?: return ScanResult(cam, null, emptyList(),
                if (cam.type == SourceType.HLS) "HLS проверяется только при просмотре" else "Нет кадра (эфир не найден или офлайн)")
        val animals = runCatching { AnimalDetector.detect(frame) }.getOrElse {
            return ScanResult(cam, frame, emptyList(), "Ошибка распознавания: ${it.message}")
        }
        if (animals.isNotEmpty()) record(ctx, cam, animals, frame, notify)
        return ScanResult(cam, frame, animals)
    }

    /** Сохраняет находку; уведомляет, если это новый зверь на камере (или прошло > 30 минут). */
    fun record(ctx: Context, cam: Camera, animals: List<Pair<String, Float>>, frame: Bitmap?, notify: Boolean) {
        val repo = Repository.get(ctx)
        val last = repo.lastFinding(cam.id)
        val names = animals.map { it.first }.toSet()
        val fresh = last == null ||
            System.currentTimeMillis() - last.time > 30 * 60_000 ||
            !last.animals.map { it.first }.toSet().containsAll(names)
        if (!fresh) return
        repo.addFinding(cam, animals, frame)
        if (notify) notify(ctx, cam, animals)
    }

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Найденные животные", NotificationManager.IMPORTANCE_DEFAULT)
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun notify(ctx: Context, cam: Camera, animals: List<Pair<String, Float>>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val pi = PendingIntent.getActivity(
            ctx, cam.id.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_CAMERA, cam.id)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val what = animals.joinToString { "${it.first} ${(it.second * 100).toInt()}%" }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("${cam.name}: замечено животное")
            .setContentText(what)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(cam.id.hashCode(), n)
    }
}
