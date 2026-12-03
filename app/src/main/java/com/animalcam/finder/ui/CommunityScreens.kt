package com.animalcam.finder.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.animalcam.finder.data.Community
import com.animalcam.finder.data.Message
import com.animalcam.finder.data.Pet
import com.animalcam.finder.data.PetKind
import com.animalcam.finder.data.Post
import com.animalcam.finder.data.PostType
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val POST_COLOR = Color(0xFF7B1FA2)
val LAST_SEEN_COLOR = Color(0xFFC2185B)

private val fmtTime = SimpleDateFormat("d MMM, HH:mm", Locale("ru"))
fun fmt(t: Long): String = fmtTime.format(Date(t))

@Composable
fun B64Image(b64: String?, modifier: Modifier) {
    val bmp = remember(b64) { Community.decodePhoto(b64)?.asImageBitmap() }
    if (bmp != null) Image(bmp, null, modifier, contentScale = ContentScale.Crop)
}

/** Экран, если сервер ещё не подключён. */
@Composable
fun CommunitySetupNeeded(pad: PaddingValues) {
    Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Лента пока не подключена", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Для общения нужен сервер Firebase. Эта сборка сделана без файла google-services.json. " +
            "Когда его добавят в проект, появятся лента, чат и регистрация.", style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------- Лента ----------
@Composable
fun FeedScreen(vm: MainViewModel, pad: PaddingValues, onOpen: (Post) -> Unit) {
    if (!vm.communityOn) { CommunitySetupNeeded(pad); return }
    val posts by vm.posts.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<PostType?>(null) }
    var showResolved by remember { mutableStateOf(false) }
    val shown = posts.filter { (filter == null || it.type == filter) && (showResolved || !it.resolved) }

    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, pad.calculateTopPadding() + 8.dp, 12.dp, pad.calculateBottomPadding() + 80.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(filter == null, { filter = null }, label = { Text("Все") })
                PostType.entries.forEach { t -> FilterChip(filter == t, { filter = t }, label = { Text(t.title) }) }
                FilterChip(showResolved, { showResolved = !showResolved }, label = { Text("Закрытые") })
            }
        }
        if (shown.isEmpty()) item {
            Text("Объявлений пока нет. Нажмите «+», чтобы рассказать о пропаже или находке.",
                Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        }
        items(shown, key = { it.id }) { p -> PostCard(p) { onOpen(p) } }
    }
}

@Composable
private fun PostCard(p: Post, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(10.dp)) {
            Box(Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                B64Image(p.photoB64, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TypeBadge(p.type, p.resolved)
                    Spacer(Modifier.width(6.dp))
                    Text("${p.kind.title}${if (p.petName.isNotBlank()) " · " + p.petName else ""}",
                        style = MaterialTheme.typography.titleSmall)
                }
                Text(p.text, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                p.lastAt?.let {
                    Text("Последний раз видели: ${fmt(it)}", style = MaterialTheme.typography.labelSmall, color = LAST_SEEN_COLOR)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${p.authorName} · ${fmt(p.createdAt)}", style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ChatBubbleOutline, null, Modifier.size(14.dp))
                    Text(" ${p.messages}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun TypeBadge(t: PostType, resolved: Boolean) {
    val c = when { resolved -> Color.Gray; t == PostType.LOST -> PET_COLOR; t == PostType.FOUND -> Color(0xFF2E7D32); else -> MATCH_COLOR }
    Text(if (resolved) "Закрыто" else t.title, color = Color.White, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c).padding(horizontal = 6.dp, vertical = 2.dp))
}

// ---------- Новое объявление ----------
@Composable
fun NewPostScreen(vm: MainViewModel, pet: Pet?, pad: PaddingValues, onDone: (String) -> Unit, onNeedLogin: () -> Unit) {
    if (!vm.communityOn) { CommunitySetupNeeded(pad); return }
    val profile by vm.profile.collectAsStateWithLifecycle()
    if (profile == null) {
        Column(Modifier.fillMaxSize().padding(pad).padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Чтобы публиковать объявления, нужно зарегистрироваться.", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onNeedLogin) { Text("Регистрация и вход") }
        }
        return
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(PostType.LOST) }
    var kind by remember { mutableStateOf(pet?.kind ?: PetKind.DOG) }
    var name by remember { mutableStateOf(pet?.name ?: "") }
    var text by remember { mutableStateOf(pet?.description ?: "") }
    var contact by remember { mutableStateOf(profile?.phone ?: "") }
    var lat by remember { mutableStateOf(pet?.lat) }
    var lng by remember { mutableStateOf(pet?.lng) }
    var photo by remember { mutableStateOf<Bitmap?>(pet?.photos?.firstOrNull()?.let { BitmapFactory.decodeFile(it) }) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let { photo = runCatching { MainViewModel.scaleDown(MainViewModel.loadBitmap(ctx, it), 1024) }.getOrNull() }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PostType.entries.forEach { t -> FilterChip(type == t, { type = t }, label = { Text(t.title) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PetKind.entries.forEach { k -> FilterChip(kind == k, { kind = k }, label = { Text(k.title) }) }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Кличка (если знаете)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(text, { text = it }, label = { Text("Описание: приметы, когда и где") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(contact, { contact = it }, label = { Text("Контакт: телефон или WhatsApp") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                photo?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Spacer(Modifier.width(12.dp))
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Icon(Icons.Filled.AddAPhoto, null); Text(" Фото")
            }
        }
        Text(if (type == PostType.LOST) "Где пропал: нажмите на карту" else "Где нашли / видели: нажмите на карту",
            style = MaterialTheme.typography.titleSmall)
        AppMap(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(12.dp)),
            points = if (lat != null && lng != null) listOf(MapPoint("p", lat!!, lng!!, "Здесь", color = POST_COLOR)) else emptyList(),
            center = if (lat != null && lng != null) lat!! to lng!! else DEFAULT_CENTER,
            onMapTap = { a, b -> lat = a; lng = b })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = !busy && text.isNotBlank() && lat != null, modifier = Modifier.fillMaxWidth(), onClick = {
            busy = true; error = null
            scope.launch {
                runCatching { Community.createPost(type, kind, name.trim(), text.trim(), contact.trim(), photo, lat, lng) }
                    .onSuccess { onDone(it) }
                    .onFailure { error = Community.errorText(it) }
                busy = false
            }
        }) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Опубликовать") }
        Text("Объявление увидят все пользователи приложения. Не публикуйте домашний адрес.",
            style = MaterialTheme.typography.bodySmall)
    }
}

// ---------- Объявление + чат ----------
@Composable
fun PostScreen(vm: MainViewModel, postId: String, pad: PaddingValues, onNeedLogin: () -> Unit, onDeleted: () -> Unit) {
    val ctx = LocalContext.current
    val posts by vm.posts.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val post = posts.find { it.id == postId } ?: run {
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val messages by remember(postId) { Community.messages(postId) }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var seenDialog by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.size) }
    val mine = profile?.uid == post.authorId

    Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
        LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (post.photoB64 != null) B64Image(post.photoB64,
                        Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TypeBadge(post.type, post.resolved); Spacer(Modifier.width(6.dp))
                        Text("${post.kind.title}${if (post.petName.isNotBlank()) " · " + post.petName else ""}",
                            style = MaterialTheme.typography.titleLarge)
                    }
                    Text(post.text, style = MaterialTheme.typography.bodyMedium)
                    Text("${post.authorName} · ${fmt(post.createdAt)}", style = MaterialTheme.typography.labelSmall)
                    if (post.contact.isNotBlank()) OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + post.contact.filter { it.isDigit() || it == '+' })))
                    }) { Icon(Icons.Filled.Call, null); Text(" ${post.contact}") }

                    // Карта: место объявления + где видели в последний раз
                    val pts = buildList {
                        if (post.lat != null && post.lng != null)
                            add(MapPoint("post", post.lat, post.lng, post.type.title, fmt(post.createdAt), POST_COLOR))
                        if (post.lastLat != null && post.lastLng != null)
                            add(MapPoint("last", post.lastLat, post.lastLng, "Последний раз видели",
                                post.lastAt?.let { fmt(it) } ?: "", LAST_SEEN_COLOR))
                        messages.filter { it.lat != null && it.lng != null }.forEach { m ->
                            if (m.lat != post.lastLat || m.lng != post.lastLng)
                                add(MapPoint("m${m.id}", m.lat!!, m.lng!!, "Видели: ${m.authorName}", fmt(m.createdAt), MATCH_COLOR))
                        }
                    }
                    if (pts.isNotEmpty()) {
                        val c = pts.last()
                        AppMap(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)), pts,
                            center = c.lat to c.lng, zoom = 13.0)
                        post.lastAt?.let {
                            Text("Последний раз видели: ${fmt(it)} (розовая метка)", color = LAST_SEEN_COLOR,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (mine) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { scope.launch { runCatching { Community.setResolved(post.id, !post.resolved) } } }) {
                            Text(if (post.resolved) "Открыть снова" else "Нашёлся! Закрыть")
                        }
                        OutlinedButton(onClick = { scope.launch { runCatching { Community.deletePost(post.id) }.onSuccess { onDeleted() } } }) {
                            Text("Удалить")
                        }
                    }
                    Text("Обсуждение", style = MaterialTheme.typography.titleMedium)
                }
            }
            items(messages, key = { it.id }) { m -> MessageBubble(m, m.authorId == profile?.uid) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
        if (profile == null) {
            Button(onClick = onNeedLogin, modifier = Modifier.fillMaxWidth().padding(12.dp)) { Text("Войдите, чтобы написать") }
        } else Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { seenDialog = true }) { Icon(Icons.Filled.LocationOn, "Я видел(а)", tint = LAST_SEEN_COLOR) }
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Сообщение") }, maxLines = 4)
            IconButton(enabled = input.isNotBlank(), onClick = {
                val t = input.trim(); input = ""
                scope.launch { runCatching { Community.sendMessage(post.id, t) }.onFailure { error = Community.errorText(it) } }
            }) { Icon(Icons.AutoMirrored.Filled.Send, "Отправить") }
        }
    }

    if (seenDialog) SeenDialog(
        start = (post.lastLat ?: post.lat ?: DEFAULT_CENTER.first) to (post.lastLng ?: post.lng ?: DEFAULT_CENTER.second),
        onDismiss = { seenDialog = false },
        onSend = { text, la, lo ->
            seenDialog = false
            scope.launch {
                runCatching { Community.sendMessage(post.id, "Я видел(а): " + text.ifBlank { "здесь" }, la, lo) }
                    .onFailure { error = Community.errorText(it) }
            }
        },
    )
}

@Composable
private fun MessageBubble(m: Message, mine: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(12.dp))
            .background(if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
            .padding(10.dp)) {
            if (!mine) Text(m.authorName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(m.text, style = MaterialTheme.typography.bodyMedium)
            if (m.lat != null) Text("📍 точка на карте", style = MaterialTheme.typography.labelSmall, color = LAST_SEEN_COLOR)
            Text(fmt(m.createdAt), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** «Я видел(а)»: отметить точку на карте и коротко написать, когда и что видели. */
@Composable
private fun SeenDialog(start: Pair<Double, Double>, onDismiss: () -> Unit, onSend: (String, Double, Double) -> Unit) {
    var lat by remember { mutableStateOf<Double?>(null) }
    var lng by remember { mutableStateOf<Double?>(null) }
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Я видел(а) питомца") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Нажмите на карту, где видели", style = MaterialTheme.typography.bodySmall)
                AppMap(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)),
                    points = if (lat != null && lng != null) listOf(MapPoint("s", lat!!, lng!!, "Здесь", color = LAST_SEEN_COLOR)) else emptyList(),
                    center = start, zoom = 13.0, onMapTap = { a, b -> lat = a; lng = b })
                OutlinedTextField(text, { text = it }, label = { Text("Когда и что видели") }, maxLines = 3)
            }
        },
        confirmButton = { TextButton(enabled = lat != null, onClick = { onSend(text.trim(), lat!!, lng!!) }) { Text("Отправить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

// ---------- Регистрация / вход / профиль ----------
@Composable
fun AccountScreen(vm: MainViewModel, pad: PaddingValues, onDone: () -> Unit) {
    if (!vm.communityOn) { CommunitySetupNeeded(pad); return }
    val profile by vm.profile.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var registerMode by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(profile?.name ?: "") }
    var phone by remember { mutableStateOf(profile?.phone ?: "") }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    fun run(block: suspend () -> Unit, after: () -> Unit = {}) {
        busy = true; info = null
        scope.launch {
            runCatching { block() }.onSuccess { after() }.onFailure { info = Community.errorText(it) }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val p = profile
        if (p != null) {
            Text("Вы вошли как ${p.email}", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(name, { name = it }, label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(phone, { phone = it }, label = { Text("Телефон для связи") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            Button(enabled = !busy && name.isNotBlank(), onClick = { run({ Community.updateProfile(name, phone) }) { info = "Сохранено" } },
                modifier = Modifier.fillMaxWidth()) { Text("Сохранить профиль") }
            OutlinedButton(onClick = { Community.logout() }, modifier = Modifier.fillMaxWidth()) { Text("Выйти") }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(registerMode, { registerMode = true }, label = { Text("Регистрация") })
                FilterChip(!registerMode, { registerMode = false }, label = { Text("Вход") })
            }
            if (registerMode) {
                OutlinedTextField(name, { name = it }, label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Телефон (необязательно)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(email, { email = it }, label = { Text("Почта") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Пароль (от 6 символов)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
            Button(
                enabled = !busy && email.isNotBlank() && pass.length >= 6 && (!registerMode || name.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (registerMode) run({ Community.register(email, pass, name, phone) }, onDone)
                    else run({ Community.login(email, pass) }, onDone)
                },
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (registerMode) "Зарегистрироваться" else "Войти")
            }
            if (!registerMode) TextButton(enabled = email.isNotBlank(), onClick = {
                run({ Community.resetPassword(email) }) { info = "Письмо для сброса пароля отправлено" }
            }) { Text("Забыли пароль?") }
        }
        info?.let { Text(it, color = MaterialTheme.colorScheme.tertiary) }
    }
}
