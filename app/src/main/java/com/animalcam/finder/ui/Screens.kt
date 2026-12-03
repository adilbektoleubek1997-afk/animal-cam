package com.animalcam.finder.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.animalcam.finder.data.Camera
import com.animalcam.finder.data.Finding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun pct(c: Float) = "${(c * 100).toInt()}%"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimalChips(animals: List<Pair<String, Float>>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        animals.forEach { (n, c) ->
            AssistChip(onClick = {}, label = { Text("$n · ${pct(c)}") },
                leadingIcon = { Icon(Icons.Filled.Pets, null, Modifier.size(16.dp)) })
        }
    }
}

// ---------- Камеры ----------
@Composable
fun CamerasScreen(vm: MainViewModel, pad: PaddingValues, onOpen: (Camera) -> Unit) {
    val cams by vm.repo.cameras.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 80.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(cams, key = { it.id }) { c ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(c) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Videocam, null)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        val sub = listOf(c.region, c.expected).filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall)
                        Text(c.type.title(), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(c.monitor, { vm.save(c.copy(monitor = it)) })
                        Text("в фоне", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

// ---------- Поиск сейчас ----------
@Composable
fun ScanScreen(vm: MainViewModel, pad: PaddingValues, onOpen: (Camera) -> Unit) {
    val results by vm.results.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val bg by vm.background.collectAsStateWithLifecycle()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Где сейчас есть животные?", style = MaterialTheme.typography.titleLarge)
                    Text("Приложение берёт свежий кадр с каждой камеры и ищет на нём животных прямо на телефоне.",
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = vm::scanAll, enabled = progress == null, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Pets, null); Spacer(Modifier.width(8.dp)); Text("Найти животных")
                    }
                    progress?.let { (d, t) ->
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { if (t == 0) 0f else d / t.toFloat() }, modifier = Modifier.fillMaxWidth())
                        Text("Проверено $d из $t", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Следить в фоне", style = MaterialTheme.typography.titleSmall)
                            Text("Раз в 15 минут по Wi-Fi, с уведомлением о находке", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(bg, vm::setBackground)
                    }
                }
            }
        }
        items(results, key = { it.camera.id }) { r ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(r.camera) }) {
                Row(Modifier.padding(10.dp)) {
                    Box(Modifier.size(120.dp, 68.dp).clip(RoundedCornerShape(8.dp))) {
                        r.frame?.let {
                            Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.camera.name, style = MaterialTheme.typography.titleSmall)
                        when {
                            r.animals.isNotEmpty() -> AnimalChips(r.animals)
                            r.error != null -> Text(r.error, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error)
                            else -> Text("Животных не видно", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

// ---------- Находки ----------
@Composable
fun FindingsScreen(vm: MainViewModel, pad: PaddingValues, onOpen: (String) -> Unit) {
    val list by vm.repo.findings.collectAsStateWithLifecycle()
    val fmt = remember { SimpleDateFormat("d MMM, HH:mm", Locale("ru")) }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(pad).padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Пока пусто. Нажмите «Найти животных» или включите слежение в фоне.",
                style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Всего: ${list.size}", Modifier.weight(1f))
                TextButton(onClick = { vm.repo.clearFindings() }) { Text("Очистить") }
            }
        }
        items(list, key = { it.id }) { f -> FindingCard(f, fmt) { onOpen(f.cameraId) } }
    }
}

@Composable
private fun FindingCard(f: Finding, fmt: SimpleDateFormat, onClick: () -> Unit) {
    val bmp = remember(f.imagePath) { f.imagePath?.let { BitmapFactory.decodeFile(it) } }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column {
            bmp?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(180.dp), contentScale = ContentScale.Crop)
            }
            Column(Modifier.padding(12.dp)) {
                Text(f.cameraName, style = MaterialTheme.typography.titleMedium)
                Text(fmt.format(Date(f.time)), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(4.dp))
                AnimalChips(f.animals)
            }
        }
    }
}
