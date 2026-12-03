package com.animalcam.finder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.animalcam.finder.data.Camera
import com.animalcam.finder.data.SourceType

fun SourceType.title() = when (this) {
    SourceType.YOUTUBE_SEARCH -> "Поиск эфира YouTube"
    SourceType.YOUTUBE -> "Ссылка YouTube"
    SourceType.HLS -> "Поток HLS (.m3u8)"
    SourceType.SNAPSHOT -> "JPEG-снимок"
}

/** Угадывает тип источника по тексту. */
fun guessType(s: String): SourceType {
    val t = s.trim().lowercase()
    return when {
        "youtube.com" in t || "youtu.be" in t || t.startsWith("@") -> SourceType.YOUTUBE
        ".m3u8" in t -> SourceType.HLS
        t.startsWith("http") && (".jpg" in t || ".jpeg" in t || "snapshot" in t || ".png" in t) -> SourceType.SNAPSHOT
        t.startsWith("http") -> SourceType.HLS
        else -> SourceType.YOUTUBE_SEARCH
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AddCameraDialog(initial: Camera?, prefillUrl: String?, onDismiss: () -> Unit, onSave: (Camera) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: prefillUrl ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: guessType(prefillUrl ?: "")) }
    var expected by remember { mutableStateOf(initial?.expected ?: "") }
    var typeTouched by remember { mutableStateOf(initial != null) }
    var coords by remember {
        mutableStateOf(if (initial?.lat != null) "${initial.lat}, ${initial.lng}" else "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новая камера" else "Изменить камеру") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    url, { url = it; if (!typeTouched) type = guessType(it) },
                    label = { Text("Ссылка или поисковый запрос") },
                )
                Spacer(Modifier.height(8.dp))
                Text("Тип источника", style = MaterialTheme.typography.labelMedium)
                FlowRow {
                    SourceType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t, onClick = { type = t; typeTouched = true },
                            label = { Text(t.title()) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(expected, { expected = it }, label = { Text("Что видно: улица, двор, парк") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    coords, { coords = it }, singleLine = true,
                    label = { Text("Координаты для карты") },
                    placeholder = { Text("58.55, -155.78") },
                    supportingText = { Text("Можно скопировать из Google Карт: долгое нажатие на место") },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Добавляйте только трансляции, которые владельцы сами открыли для всех: " +
                        "городские эфиры на YouTube, камеры на сайтах ТРЦ, ЖК, парков. Чужие закрытые камеры подключать нельзя.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = url.isNotBlank(), onClick = {
                val n = name.ifBlank { url.take(40) }
                val (la, lo) = parseCoords(coords)
                onSave(
                    initial?.copy(name = n, url = url.trim(), type = type, expected = expected, lat = la, lng = lo)
                        ?: Camera(name = n, url = url.trim(), type = type, expected = expected, lat = la, lng = lo)
                )
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

/** "58.55, -155.78" -> (58.55, -155.78); всё остальное -> (null, null). */
fun parseCoords(s: String): Pair<Double?, Double?> {
    val parts = s.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
    val a = parts.getOrNull(0)?.toDoubleOrNull()
    val b = parts.getOrNull(1)?.toDoubleOrNull()
    return if (a != null && b != null && a in -90.0..90.0 && b in -180.0..180.0) a to b else null to null
}
