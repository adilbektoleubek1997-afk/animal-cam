package com.animalcam.finder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Полная карта: синие — камеры (нажмите, чтобы смотреть в реальном времени),
 * красные — где пропал питомец (с радиусом поиска), оранжевые — возможные совпадения,
 * фиолетовые — объявления из ленты, розовые — где питомца видели в последний раз.
 */
@Composable
fun MapScreen(
    vm: MainViewModel, pad: PaddingValues,
    onOpenCamera: (String) -> Unit, onOpenPet: (String) -> Unit, onOpenPost: (String) -> Unit,
) {
    val cams by vm.repo.cameras.collectAsStateWithLifecycle()
    val pets by vm.repo.pets.collectAsStateWithLifecycle()
    val sightings by vm.repo.sightings.collectAsStateWithLifecycle()
    val posts by vm.posts.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<MapPoint?>(null) }

    val points = buildList {
        cams.filter { it.lat != null && it.lng != null }.forEach {
            add(MapPoint("cam:${it.id}", it.lat!!, it.lng!!, it.name, "Камера · нажмите «Смотреть»", CAM_COLOR))
        }
        pets.filter { it.lat != null && it.lng != null }.forEach {
            add(MapPoint("pet:${it.id}", it.lat!!, it.lng!!, "Здесь пропал(а) ${it.name}", it.kind.title, PET_COLOR))
        }
        sightings.filter { it.confirmed != false && it.lat != null && it.lng != null }
            .distinctBy { it.petId + it.cameraId }.forEach { s ->
                val p = pets.find { it.id == s.petId }
                // Совпадение стоит на месте камеры, сдвигаем чуть-чуть, чтобы обе метки были видны.
                add(MapPoint("cam:${s.cameraId}", s.lat!! + 0.0004, s.lng!! + 0.0004,
                    "Похоже на ${p?.name ?: "питомца"} (${pct(s.similarity)})", s.cameraName, MATCH_COLOR))
            }
    }
    val community = posts.filter { !it.resolved }.flatMap { p ->
        val label = "${p.type.title}: ${p.kind.title}${if (p.petName.isNotBlank()) " " + p.petName else ""}"
        buildList {
            if (p.lat != null && p.lng != null) add(MapPoint("post:${p.id}", p.lat, p.lng, label, "Объявление · ${fmt(p.createdAt)}", POST_COLOR))
            if (p.lastLat != null && p.lastLng != null) add(MapPoint("post:${p.id}", p.lastLat, p.lastLng,
                "Последний раз видели: $label", p.lastAt?.let { fmt(it) } ?: "", LAST_SEEN_COLOR))
        }
    }
    val allPoints = points + community
    val circles = pets.filter { it.active && it.lat != null && it.lng != null }
        .map { MapCircle(it.lat!!, it.lng!!, it.radiusKm * 1000, PET_COLOR) }
    val center = pets.firstOrNull { it.lat != null }?.let { it.lat!! to it.lng!! } ?: DEFAULT_CENTER

    Box(Modifier.fillMaxSize().padding(pad)) {
        AppMap(Modifier.fillMaxSize(), allPoints, circles, center, 11.5, onPointClick = { selected = it }, onMapTap = { _, _ -> selected = null })
        selected?.let { p ->
            Card(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text(p.title, style = MaterialTheme.typography.titleMedium)
                    if (p.snippet.isNotBlank()) Text(p.snippet, style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val (type, id) = p.key.split(":", limit = 2).let { it[0] to it[1] }
                        if (type == "cam") Button(onClick = { onOpenCamera(id) }) {
                            Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Смотреть")
                        }
                        if (type == "pet") Button(onClick = { onOpenPet(id) }) { Text("Открыть анкету") }
                        if (type == "post") Button(onClick = { onOpenPost(id) }) { Text("Открыть объявление и чат") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { selected = null }) { Text("Закрыть") }
                    }
                }
            }
        }
        if (!hasGoogleKey) Text("© OpenStreetMap", Modifier.align(Alignment.TopEnd).padding(6.dp),
            style = MaterialTheme.typography.labelSmall)
    }
}
