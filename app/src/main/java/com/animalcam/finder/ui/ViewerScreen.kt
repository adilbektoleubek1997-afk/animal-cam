package com.animalcam.finder.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.TextureView
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.animalcam.finder.data.Camera
import com.animalcam.finder.data.SourceType
import com.animalcam.finder.data.YouTube
import com.animalcam.finder.data.Repository
import com.animalcam.finder.detect.PetMatcher
import com.animalcam.finder.scan.Scanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Экран просмотра: видео + распознавание того, что на кадре. */
@Composable
fun ViewerScreen(cam: Camera, pad: PaddingValues, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    var summary by remember { mutableStateOf("") }
    var matches by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf("Загрузка…") }
    var lastFrame by remember { mutableStateOf<Bitmap?>(null) }
    var videoId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    /** Ищем на кадре собак и кошек и сравниваем с каждым питомцем, которого сейчас ищем. */
    suspend fun analyze(bmp: Bitmap) {
        lastFrame = bmp
        val found = withContext(Dispatchers.Default) { runCatching { PetMatcher.detect(ctx, bmp) }.getOrDefault(emptyList()) }
        val dogs = found.count { it.kind == com.animalcam.finder.data.PetKind.DOG }
        val cats = found.size - dogs
        summary = "В кадре: собак $dogs, кошек $cats"
        val pets = Repository.get(ctx).pets.value.filter { it.active && it.embeddings.isNotEmpty() }
        val thr = Scanner.threshold(ctx)
        val lines = mutableListOf<String>()
        pets.forEach { pet ->
            val best = found.filter { it.kind == pet.kind }
                .map { com.animalcam.finder.scan.Candidate(it, PetMatcher.bestSimilarity(it.embedding, pet.embeddings)) }
                .maxByOrNull { it.similarity } ?: return@forEach
            lines += "${pet.name}: сходство ${pct(best.similarity)}" + if (best.similarity >= thr) " — возможно, это он(а)!" else ""
            if (best.similarity >= thr) Scanner.record(ctx, cam, pet, best, bmp, notify = false)
        }
        matches = lines
        status = if (found.isEmpty()) "Собак и кошек в кадре не видно" else "Проверено"
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            when (cam.type) {
                SourceType.YOUTUBE, SourceType.YOUTUBE_SEARCH -> {
                    LaunchedEffect(cam) {
                        status = "Ищу эфир…"
                        videoId = YouTube.resolve(cam)
                        if (videoId == null) status = "Прямой эфир не найден. Попробуйте позже или измените ссылку."
                    }
                    videoId?.let { YouTubePlayer(it) } ?: CircularProgressIndicator()
                    // Кадр эфира для распознавания: YouTube обновляет его раз в несколько минут.
                    LaunchedEffect(videoId) {
                        val id = videoId ?: return@LaunchedEffect
                        while (isActive) {
                            YouTube.liveFrame(id)?.let { analyze(it) } ?: run { status = "Не удалось получить кадр эфира" }
                            delay(60_000)
                        }
                    }
                }
                SourceType.HLS -> HlsPlayer(cam.url) { bmp -> analyze(bmp) }
                SourceType.SNAPSHOT -> {
                    LaunchedEffect(cam) {
                        while (isActive) {
                            Scanner.grabFrame(cam)?.let { analyze(it) } ?: run { status = "Снимок недоступен" }
                            delay(5_000)
                        }
                    }
                    lastFrame?.let {
                        Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    } ?: CircularProgressIndicator()
                }
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(cam.name, style = MaterialTheme.typography.headlineSmall)
            Text("Прямой эфир", style = MaterialTheme.typography.labelMedium, color = Color(0xFFD32F2F))
            Text(status, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodyMedium)
            matches.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MATCH_COLOR) }

            if (cam.type == SourceType.YOUTUBE || cam.type == SourceType.YOUTUBE_SEARCH) {
                Text("Видео идёт в реальном времени. Для поиска питомца берётся кадр эфира, который YouTube обновляет раз в несколько минут.",
                    style = MaterialTheme.typography.bodySmall)
                lastFrame?.let {
                    Image(it.asImageBitmap(), "Кадр для анализа", Modifier.fillMaxWidth().height(160.dp), contentScale = ContentScale.Fit)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = videoId != null, onClick = {
                        scope.launch { videoId?.let { id -> YouTube.liveFrame(id)?.let { analyze(it) } } }
                    }) { Text("Проверить сейчас") }
                    OutlinedButton(enabled = videoId != null, onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId")))
                    }) { Text("Открыть в YouTube") }
                }
                if (cam.type == SourceType.YOUTUBE_SEARCH) OutlinedButton(onClick = {
                    scope.launch { status = "Ищу другой эфир…"; videoId = YouTube.resolve(cam, force = true) }
                }) { Text("Найти эфир заново") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onEdit) { Text("Изменить") }
                OutlinedButton(onClick = onDelete) { Text("Удалить") }
            }
        }
    }
}

/** Встроенный плеер YouTube. Нужен https-адрес страницы, иначе YouTube отказывается играть во WebView. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubePlayer(videoId: String) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                webChromeClient = WebChromeClient()
            }
        },
        update = { wv ->
            if (wv.tag == videoId) return@AndroidView
            wv.tag = videoId
            val html = """
                <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>html,body{margin:0;height:100%;background:#000}iframe{border:0;width:100%;height:100%}</style>
                </head><body>
                <iframe src="https://www.youtube.com/embed/$videoId?autoplay=1&mute=1&playsinline=1&origin=https://com.animalcam.finder"
                  allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowfullscreen
                  referrerpolicy="strict-origin-when-cross-origin"></iframe>
                </body></html>
            """.trimIndent()
            wv.loadDataWithBaseURL("https://com.animalcam.finder/", html, "text/html", "utf-8", null)
        },
        onRelease = { it.destroy() },
    )
}

/** HLS-поток через ExoPlayer. Кадры берём с TextureView каждые 3 секунды. */
@Composable
private fun HlsPlayer(url: String, onFrame: suspend (Bitmap) -> Unit) {
    val ctx = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            volume = 0f
            repeatMode = Player.REPEAT_MODE_OFF
            prepare(); playWhenReady = true
        }
    }
    var texture by remember { mutableStateOf<TextureView?>(null) }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c -> TextureView(c).also { player.setVideoTextureView(it); texture = it } },
    )
    LaunchedEffect(texture) {
        val tv = texture ?: return@LaunchedEffect
        delay(2_000)
        while (isActive) {
            if (tv.isAvailable) tv.getBitmap(640, 360)?.let { onFrame(it) }
            delay(3_000)
        }
    }
}
