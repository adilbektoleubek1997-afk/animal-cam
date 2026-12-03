package com.animalcam.finder.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.animalcam.finder.data.Pet
import com.animalcam.finder.data.PetKind
import com.animalcam.finder.scan.Scanner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun pct(c: Float) = "${(c * 100).toInt()}%"

@Composable
fun rememberFileImage(path: String?): ImageBitmap? =
    remember(path) { path?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() } }

@Composable
fun Thumb(path: String?, size: Int = 64) {
    val img = rememberFileImage(path)
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(10.dp))) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Filled.Pets, null, Modifier.align(Alignment.Center))
    }
}

// ---------- Список питомцев ----------
@Composable
fun PetsScreen(vm: MainViewModel, pad: PaddingValues, onOpen: (Pet) -> Unit, onAdd: () -> Unit) {
    val pets by vm.repo.pets.collectAsStateWithLifecycle()
    val sightings by vm.repo.sightings.collectAsStateWithLifecycle()
    if (pets.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Pets, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text("Пропал питомец?", style = MaterialTheme.typography.headlineSmall)
            Text("Создайте анкету: фото, где пропал и радиус поиска. Приложение будет проверять открытые " +
                "городские камеры рядом и покажет собак или кошек, похожих на вашего.",
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAdd) { Text("Создать анкету") }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 80.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(pets, key = { it.id }) { p ->
            val n = sightings.count { it.petId == p.id && it.confirmed != false }
            Card(Modifier.fillMaxWidth().clickable { onOpen(p) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(p.photos.firstOrNull())
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Text("${p.kind.title} · радиус ${p.radiusKm.toInt()} км", style = MaterialTheme.typography.bodySmall)
                        Text(if (p.active) "Поиск включён" else "Поиск остановлен",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (p.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    }
                    if (n > 0) Text("$n совп.", color = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }
}

// ---------- Анкета (создание / редактирование) ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PetEditScreen(vm: MainViewModel, initial: Pet?, pad: PaddingValues, onSaved: (Pet) -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var kind by remember { mutableStateOf(initial?.kind ?: PetKind.DOG) }
    var desc by remember { mutableStateOf(initial?.description ?: "") }
    var lat by remember { mutableStateOf(initial?.lat) }
    var lng by remember { mutableStateOf(initial?.lng) }
    var radius by remember { mutableStateOf((initial?.radiusKm ?: 5.0).toFloat()) }
    val oldPhotos = remember { mutableStateListOf<String>().apply { addAll(initial?.photos ?: emptyList()) } }
    val newPhotos = remember { mutableStateListOf<Uri>() }
    val saving by vm.saving.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        newPhotos.addAll(uris)
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text("Кличка") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PetKind.entries.forEach { k -> FilterChip(kind == k, { kind = k }, label = { Text(k.title) }) }
        }
        OutlinedTextField(desc, { desc = it }, label = { Text("Приметы: порода, окрас, ошейник") },
            modifier = Modifier.fillMaxWidth(), minLines = 2)

        Text("Фото (чем больше и разнообразнее, тем точнее поиск)", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            oldPhotos.forEach { path ->
                Box(Modifier.clickable { oldPhotos.remove(path) }) { Thumb(path, 80) }
            }
            newPhotos.forEach { uri ->
                val bmp = remember(uri) { runCatching { MainViewModel.scaleDown(MainViewModel.loadBitmap(ctx, uri), 240).asImageBitmap() }.getOrNull() }
                Box(Modifier.size(80.dp).clip(RoundedCornerShape(10.dp)).clickable { newPhotos.remove(uri) }) {
                    bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
            }
            OutlinedButton(onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, modifier = Modifier.size(80.dp), contentPadding = PaddingValues(0.dp)) {
                Icon(Icons.Filled.AddAPhoto, "Добавить фото")
            }
        }
        Text("Нажмите на фото, чтобы убрать его.", style = MaterialTheme.typography.bodySmall)

        Text("Где пропал: нажмите на карту", style = MaterialTheme.typography.titleSmall)
        val pts = if (lat != null && lng != null) listOf(MapPoint("pet", lat!!, lng!!, "Здесь пропал", color = Color(0xFFD32F2F))) else emptyList()
        val circ = if (lat != null && lng != null) listOf(MapCircle(lat!!, lng!!, radius * 1000.0, Color(0xFFD32F2F))) else emptyList()
        AppMap(
            Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)),
            points = pts, circles = circ,
            center = if (lat != null && lng != null) lat!! to lng!! else DEFAULT_CENTER,
            zoom = 11.0,
            onMapTap = { a, b -> lat = a; lng = b },
        )
        Text("Радиус поиска: ${radius.toInt()} км", style = MaterialTheme.typography.titleSmall)
        Slider(radius, { radius = it }, valueRange = 1f..30f, steps = 28)

        Button(
            enabled = !saving && name.isNotBlank() && (oldPhotos.isNotEmpty() || newPhotos.isNotEmpty()),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val base = (initial ?: Pet(name = name, kind = kind)).copy(
                    name = name.trim(), kind = kind, description = desc.trim(),
                    photos = oldPhotos.toList(), lat = lat, lng = lng, radiusKm = radius.toDouble(),
                )
                vm.savePet(base, newPhotos.toList(), onSaved)
            },
        ) {
            if (saving) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text("Анализирую фото…") }
            else Text("Сохранить и искать")
        }
        if (name.isBlank() || (oldPhotos.isEmpty() && newPhotos.isEmpty()))
            Text("Нужны кличка и хотя бы одно фото.", style = MaterialTheme.typography.bodySmall)
    }
}

// ---------- Карточка питомца + поиск ----------
@Composable
fun PetDetailScreen(
    vm: MainViewModel, pet: Pet, pad: PaddingValues,
    onEdit: () -> Unit, onDeleted: () -> Unit, onOpenCamera: (String) -> Unit, onMatches: () -> Unit,
    onPublish: () -> Unit,
) {
    val results by vm.results.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val bg by vm.background.collectAsStateWithLifecycle()
    val threshold by vm.threshold.collectAsStateWithLifecycle()
    val cams by vm.repo.cameras.collectAsStateWithLifecycle()
    val sightings by vm.repo.sightings.collectAsStateWithLifecycle()
    val inRadius = remember(pet, cams) { Scanner.camerasFor(pet, cams) }
    val fmt = remember { SimpleDateFormat("d MMM yyyy", Locale("ru")) }
    val mine = results[pet.id] ?: emptyList()
    val prog = progress[pet.id]

    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pet.photos) { Thumb(it, 120) }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${pet.kind.title} · пропал(а) ${fmt.format(Date(pet.lostAt))}", style = MaterialTheme.typography.bodyMedium)
                    if (pet.description.isNotBlank()) Text(pet.description, style = MaterialTheme.typography.bodyMedium)
                    Text("Камер в радиусе ${pet.radiusKm.toInt()} км: ${inRadius.size}", style = MaterialTheme.typography.bodySmall)
                    if (pet.embeddings.isEmpty()) Text("Не удалось обработать фото. Добавьте другие снимки.",
                        color = MaterialTheme.colorScheme.error)
                    val n = sightings.count { it.petId == pet.id && it.confirmed != false }
                    if (n > 0) TextButton(onClick = onMatches) { Text("Возможных совпадений: $n →") }

                    Button(onClick = { vm.scanPet(pet) }, enabled = prog == null && pet.embeddings.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Search, null); Spacer(Modifier.width(8.dp)); Text("Искать сейчас")
                    }
                    prog?.let { (d, t) ->
                        LinearProgressIndicator(progress = { if (t == 0) 0f else d / t.toFloat() }, modifier = Modifier.fillMaxWidth())
                        Text("Проверено камер: $d из $t", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Искать этого питомца", Modifier.weight(1f))
                        Switch(pet.active, { vm.setPetActive(pet, it) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Проверять камеры в фоне")
                            Text("Раз в 15 минут, с уведомлением о совпадении", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(bg, vm::setBackground)
                    }
                    Text("Порог совпадения: ${pct(threshold)}", style = MaterialTheme.typography.bodySmall)
                    Slider(threshold, vm::setThreshold, valueRange = 0.4f..0.9f)
                    Text("Ниже порог — больше находок, но и больше чужих животных.", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onPublish, modifier = Modifier.fillMaxWidth()) {
                        Text("Опубликовать в ленте, чтобы люди помогли")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onEdit) { Text("Изменить") }
                        OutlinedButton(onClick = { vm.deletePet(pet.id); onDeleted() }) { Text("Удалить") }
                    }
                }
            }
        }
        items(mine, key = { it.camera.id }) { r ->
            Card(Modifier.fillMaxWidth().clickable { onOpenCamera(r.camera.id) }) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val best = r.candidates.firstOrNull()
                    if (best != null) Image(best.detected.crop.asImageBitmap(), null,
                        Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                    else r.frame?.let { Image(it.asImageBitmap(), null,
                        Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.camera.name, style = MaterialTheme.typography.titleSmall)
                        when {
                            best != null -> Text(
                                "${pet.kind.title}: ${r.candidates.size} · сходство ${pct(best.similarity)}" +
                                    if (best.similarity >= threshold) " — возможно, это ${pet.name}!" else "",
                                color = if (best.similarity >= threshold) MaterialTheme.colorScheme.tertiary else Color.Unspecified,
                                style = MaterialTheme.typography.bodySmall)
                            r.error != null -> Text(r.error, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error)
                            else -> Text("${pet.kind.title} в кадре не видно", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
