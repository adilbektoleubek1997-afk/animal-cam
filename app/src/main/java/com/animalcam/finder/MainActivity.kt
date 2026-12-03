package com.animalcam.finder

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.animalcam.finder.data.Camera
import com.animalcam.finder.ui.AccountScreen
import com.animalcam.finder.ui.AddCameraDialog
import com.animalcam.finder.ui.FeedScreen
import com.animalcam.finder.ui.NewPostScreen
import com.animalcam.finder.ui.PostScreen
import com.animalcam.finder.ui.CamerasScreen
import com.animalcam.finder.ui.MainViewModel
import com.animalcam.finder.ui.MapScreen
import com.animalcam.finder.ui.MatchesScreen
import com.animalcam.finder.ui.PetDetailScreen
import com.animalcam.finder.ui.PetEditScreen
import com.animalcam.finder.ui.PetsScreen
import com.animalcam.finder.ui.ViewerScreen

class MainActivity : ComponentActivity() {
    private val openRoute = mutableStateOf<String?>(null)
    private val sharedUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent { AppTheme { App(openRoute, sharedUrl) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        i ?: return
        i.getStringExtra(EXTRA_OPEN)?.let { openRoute.value = it }
        if (i.action == Intent.ACTION_SEND) {
            i.getStringExtra(Intent.EXTRA_TEXT)?.let { t ->
                sharedUrl.value = Regex("""https?://\S+""").find(t)?.value ?: t
            }
        }
    }

    companion object { const val EXTRA_OPEN = "open_route" }
}

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme())
        darkColorScheme(primary = Color(0xFF90CAF9), tertiary = Color(0xFFFFB74D))
    else lightColorScheme(primary = Color(0xFF1565C0), tertiary = Color(0xFFE65100))
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(openRoute: MutableState<String?>, sharedUrl: MutableState<String?>) {
    val vm: MainViewModel = viewModel()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "pets"
    val argId = entry?.arguments?.getString("id")
    val cams by vm.repo.cameras.collectAsStateWithLifecycle()
    val pets by vm.repo.pets.collectAsStateWithLifecycle()
    var editingCam by remember { mutableStateOf<Camera?>(null) }
    var addingCam by remember { mutableStateOf(false) }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(openRoute.value) {
        openRoute.value?.let { nav.navigate(it) { launchSingleTop = true }; openRoute.value = null }
    }
    LaunchedEffect(sharedUrl.value) { if (sharedUrl.value != null) addingCam = true }

    val tabs = listOf("pets", "map", "feed", "cameras", "matches")
    val profile by vm.profile.collectAsStateWithLifecycle()
    val isTab = route in tabs
    val title = when (route) {
        "pets" -> "Найди питомца"
        "map" -> "Карта"
        "cameras" -> "Камеры"
        "matches" -> "Совпадения"
        "feed" -> "Лента: помогите найти"
        "post/new?pet={pet}" -> "Новое объявление"
        "post/{id}" -> "Объявление"
        "account" -> if (profile != null) "Профиль" else "Регистрация и вход"
        "pet/new" -> "Новая анкета"
        "pet/{id}" -> pets.find { it.id == argId }?.name ?: "Питомец"
        "pet/{id}/edit" -> "Изменить анкету"
        "view/{id}" -> cams.find { it.id == argId }?.name ?: "Камера"
        else -> ""
    }
    fun openCamera(id: String) = nav.navigate("view/$id")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = {
                    if (!isTab) IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                    }
                },
                actions = {
                    if (route == "feed") IconButton(onClick = { nav.navigate("account") }) {
                        Icon(Icons.Filled.AccountCircle, "Профиль")
                    }
                    if (route == "cameras") IconButton(onClick = { vm.repo.resetCatalog() }) {
                        Icon(Icons.Filled.Refresh, "Обновить каталог")
                    }
                },
            )
        },
        bottomBar = {
            if (isTab) NavigationBar {
                listOf(
                    Triple("pets", "Питомцы", Icons.Filled.Pets),
                    Triple("map", "Карта", Icons.Filled.Map),
                    Triple("feed", "Лента", Icons.Filled.Forum),
                    Triple("cameras", "Камеры", Icons.Filled.Videocam),
                    Triple("matches", "Совпадения", Icons.Filled.Search),
                ).forEach { (r, label, icon) ->
                    NavigationBarItem(selected = route == r, onClick = {
                        nav.navigate(r) { popUpTo("pets"); launchSingleTop = true }
                    }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        },
        floatingActionButton = {
            when (route) {
                "cameras" -> FloatingActionButton(onClick = { addingCam = true }) { Icon(Icons.Filled.Add, "Добавить камеру") }
                "feed" -> if (vm.communityOn) FloatingActionButton(onClick = { nav.navigate("post/new") }) {
                    Icon(Icons.Filled.Add, "Новое объявление")
                }
                "pets" -> if (pets.isNotEmpty()) FloatingActionButton(onClick = { nav.navigate("pet/new") }) {
                    Icon(Icons.Filled.Add, "Новая анкета")
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "pets") {
            composable("pets") {
                PetsScreen(vm, pad, onOpen = { nav.navigate("pet/${it.id}") }, onAdd = { nav.navigate("pet/new") })
            }
            composable("pet/new") {
                PetEditScreen(vm, null, pad) { p -> nav.popBackStack(); nav.navigate("pet/${p.id}") }
            }
            composable("pet/{id}") { e ->
                val p = pets.find { it.id == e.arguments?.getString("id") }
                if (p != null) PetDetailScreen(vm, p, pad,
                    onEdit = { nav.navigate("pet/${p.id}/edit") },
                    onDeleted = { nav.popBackStack() },
                    onOpenCamera = ::openCamera,
                    onMatches = { nav.navigate("matches") },
                    onPublish = { nav.navigate("post/new?pet=${p.id}") })
            }
            composable("pet/{id}/edit") { e ->
                val p = pets.find { it.id == e.arguments?.getString("id") }
                if (p != null) PetEditScreen(vm, p, pad) { nav.popBackStack() }
            }
            composable("map") {
                MapScreen(vm, pad, ::openCamera, onOpenPet = { nav.navigate("pet/$it") }, onOpenPost = { nav.navigate("post/$it") })
            }
            composable("feed") { FeedScreen(vm, pad) { nav.navigate("post/${it.id}") } }
            composable("post/new?pet={pet}") { e ->
                val pet = pets.find { it.id == e.arguments?.getString("pet") }
                NewPostScreen(vm, pet, pad,
                    onDone = { id -> nav.popBackStack(); nav.navigate("post/$id") },
                    onNeedLogin = { nav.navigate("account") })
            }
            composable("post/{id}") { e ->
                PostScreen(vm, e.arguments?.getString("id") ?: "", pad,
                    onNeedLogin = { nav.navigate("account") }, onDeleted = { nav.popBackStack() })
            }
            composable("account") { AccountScreen(vm, pad) { nav.popBackStack() } }
            composable("cameras") { CamerasScreen(vm, pad) { openCamera(it.id) } }
            composable("matches") { MatchesScreen(vm, pad, ::openCamera) }
            composable("view/{id}") { e ->
                val cam = cams.find { it.id == e.arguments?.getString("id") }
                if (cam != null) ViewerScreen(cam, pad,
                    onEdit = { editingCam = cam },
                    onDelete = { vm.delete(cam.id); nav.popBackStack() })
            }
        }
    }

    if (addingCam || editingCam != null) {
        AddCameraDialog(
            initial = editingCam,
            prefillUrl = sharedUrl.value,
            onDismiss = { addingCam = false; editingCam = null; sharedUrl.value = null },
            onSave = { vm.save(it); addingCam = false; editingCam = null; sharedUrl.value = null },
        )
    }
}
