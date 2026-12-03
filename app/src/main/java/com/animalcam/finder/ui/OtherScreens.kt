package com.animalcam.finder.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.animalcam.finder.data.Camera
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val CAM_COLOR = Color(0xFF1976D2)
val PET_COLOR = Color(0xFFD32F2F)
val MATCH_COLOR = Color(0xFFF57C00)

// ---------- Камеры ----------
@Composable
fun CamerasScreen(vm: MainViewModel, pad: PaddingValues, onOpen: (Camera) -> Unit) {
    val cams by vm.repo.cameras.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 80.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Только трансляции, которые владельцы сами открыли для всех. Камеры полиции и акимата " +
                "закрыты. Нашли открытую камеру (YouTube, сайт ТРЦ, ЖК)? Добавьте её кнопкой «+».",
                style = MaterialTheme.typography.bodySmall)
        }
        items(cams, key = { it.id }) { c ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(c) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Videocam, null, tint = CAM_COLOR)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text(c.type.title() + if (c.lat == null) " · нет координат" else "",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(c.monitor, { vm.save(c.copy(monitor = it)) })
                        Text("в поиске", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

// ---------- Совпадения ----------
@Composable
fun MatchesScreen(vm: MainViewModel, pad: PaddingValues, onOpenCamera: (String) -> Unit) {
    val list by vm.repo.sightings.collectAsStateWithLifecycle()
    val pets by vm.repo.pets.collectAsStateWithLifecycle()
    var hideRejected by remember { mutableStateOf(true) }
    val ctx = LocalContext.current
    val fmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale("ru")) }
    val shown = list.filter { !hideRejected || it.confirmed != false }

    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(pad).padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Пока совпадений нет. Создайте анкету питомца и нажмите «Искать сейчас» или включите поиск в фоне.",
                style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(hideRejected, { hideRejected = !hideRejected }, label = { Text("Скрыть «не он»") })
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.repo.clearSightings() }) { Text("Очистить") }
            }
        }
        items(shown, key = { it.id }) { s ->
            val pet = pets.find { it.id == s.petId }
            Card(Modifier.fillMaxWidth()) {
                Column {
                    val frame = rememberFileImage(s.framePath)
                    frame?.let { Image(it, null, Modifier.fillMaxWidth().height(190.dp), contentScale = ContentScale.Crop) }
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Thumb(s.cropPath, 72)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Похоже на ${pet?.name ?: "питомца"}: ${pct(s.similarity)}",
                                style = MaterialTheme.typography.titleMedium, color = MATCH_COLOR)
                            Text("${s.cameraName} · ${fmt.format(Date(s.time))}", style = MaterialTheme.typography.bodySmall)
                            when (s.confirmed) {
                                true -> Text("Отмечено: это он(а)", color = MaterialTheme.colorScheme.primary)
                                false -> Text("Отмечено: не он(а)", color = MaterialTheme.colorScheme.outline)
                                null -> {}
                            }
                        }
                        pet?.photos?.firstOrNull()?.let { Thumb(it, 56) }
                    }
                    Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { onOpenCamera(s.cameraId) }) {
                            Icon(Icons.Filled.PlayArrow, null); Text("Смотреть")
                        }
                        OutlinedButton(onClick = { vm.repo.markSighting(s.id, true) }) { Text("Он") }
                        OutlinedButton(onClick = { vm.repo.markSighting(s.id, false) }) { Text("Не он") }
                    }
                    if (s.lat != null && s.lng != null) TextButton(
                        modifier = Modifier.padding(start = 4.dp),
                        onClick = {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${s.lat},${s.lng}")))
                        }) { Text("Маршрут до камеры") }
                }
            }
        }
    }
}
