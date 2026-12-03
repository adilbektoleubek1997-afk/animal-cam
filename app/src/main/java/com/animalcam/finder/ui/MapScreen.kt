package com.animalcam.finder.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.animalcam.finder.BuildConfig
import com.animalcam.finder.data.Camera
import com.animalcam.finder.data.Finding
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState

/** Свежая находка (за последние 2 часа) — камера на карте подсвечивается. */
private fun Finding.isFresh() = System.currentTimeMillis() - time < 2 * 60 * 60 * 1000L

/**
 * Карта камер. С ключом Google Maps — встроенная карта с метками.
 * Без ключа — список, где каждая камера открывается в приложении «Google Карты».
 */
@Composable
fun MapScreen(vm: MainViewModel, pad: PaddingValues, onOpen: (Camera) -> Unit) {
    val cams by vm.repo.cameras.collectAsStateWithLifecycle()
    val findings by vm.repo.findings.collectAsStateWithLifecycle()
    val located = cams.filter { it.lat != null && it.lng != null }
    val latest = located.associate { c -> c.id to findings.firstOrNull { it.cameraId == c.id } }

    if (BuildConfig.MAPS_KEY.isNotBlank()) {
        val pos = rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(LatLng(30.0, 0.0), 1.5f)
        }
        GoogleMap(
            modifier = Modifier.fillMaxSize().padding(pad),
            cameraPositionState = pos,
            uiSettings = MapUiSettings(zoomControlsEnabled = true),
        ) {
            located.forEach { c ->
                val f = latest[c.id]
                val fresh = f?.isFresh() == true
                Marker(
                    state = MarkerState(LatLng(c.lat!!, c.lng!!)),
                    title = c.name,
                    snippet = if (f != null) "Видели: " + f.animals.joinToString { it.first } + " · нажмите, чтобы смотреть"
                    else (c.expected.ifBlank { "Нажмите, чтобы смотреть" }),
                    icon = BitmapDescriptorFactory.defaultMarker(
                        if (fresh) BitmapDescriptorFactory.HUE_GREEN else BitmapDescriptorFactory.HUE_RED
                    ),
                    onInfoWindowClick = { onOpen(c) },
                )
            }
        }
    } else {
        NoKeyMapList(located, latest, pad, onOpen)
    }
}

@Composable
private fun NoKeyMapList(
    located: List<Camera>, latest: Map<String, Finding?>, pad: PaddingValues, onOpen: (Camera) -> Unit,
) {
    val ctx = LocalContext.current
    fun openInMaps(c: Camera) {
        val label = Uri.encode(c.name)
        val geo = Uri.parse("geo:${c.lat},${c.lng}?q=${c.lat},${c.lng}($label)")
        val web = Uri.parse("https://www.google.com/maps/search/?api=1&query=${c.lat},${c.lng}")
        val i = Intent(Intent.ACTION_VIEW, geo).setPackage("com.google.android.apps.maps")
        runCatching { ctx.startActivity(i) }.onFailure { ctx.startActivity(Intent(Intent.ACTION_VIEW, web)) }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "Встроенная карта включится, когда в сборку добавят ключ Google Maps. " +
                    "Пока каждую камеру можно открыть в приложении Google Карты.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        items(located, key = { it.id }) { c ->
            val f = latest[c.id]
            Card(Modifier.fillMaxWidth().clickable { onOpen(c) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text("%.3f, %.3f".format(c.lat, c.lng), style = MaterialTheme.typography.bodySmall)
                        if (f != null) Text("Видели: " + f.animals.joinToString { it.first },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    OutlinedButton(onClick = { openInMaps(c) }) {
                        Icon(Icons.Filled.Map, null); Text(" Карта")
                    }
                }
            }
        }
    }
}
