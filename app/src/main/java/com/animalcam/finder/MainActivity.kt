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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.animalcam.finder.data.Camera
import com.animalcam.finder.ui.AddCameraDialog
import com.animalcam.finder.ui.CamerasScreen
import com.animalcam.finder.ui.FindingsScreen
import com.animalcam.finder.ui.MainViewModel
import com.animalcam.finder.ui.MapScreen
import com.animalcam.finder.ui.ScanScreen
import com.animalcam.finder.ui.ViewerScreen

class MainActivity : ComponentActivity() {
    private val openCamera = mutableStateOf<String?>(null)
    private val sharedUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent { AppTheme { App(openCamera, sharedUrl) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        i ?: return
        i.getStringExtra(EXTRA_CAMERA)?.let { openCamera.value = it }
        if (i.action == Intent.ACTION_SEND) {
            i.getStringExtra(Intent.EXTRA_TEXT)?.let { t ->
                sharedUrl.value = Regex("""https?://\S+""").find(t)?.value ?: t
            }
        }
    }

    companion object { const val EXTRA_CAMERA = "camera_id" }
}

@Composable
private fun AppTheme(content: @Composable () -> Unit) {
    val green = Color(0xFF2E7D32)
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF81C784))
    else lightColorScheme(primary = green)
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(
    openCamera: androidx.compose.runtime.MutableState<String?>,
    sharedUrl: androidx.compose.runtime.MutableState<String?>,
) {
    val vm: MainViewModel = viewModel()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "cameras"
    val cams by vm.repo.cameras.collectAsStateWithLifecycle()
    var editing by androidx.compose.runtime.remember { mutableStateOf<Camera?>(null) }
    var adding by androidx.compose.runtime.remember { mutableStateOf(false) }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(openCamera.value) {
        openCamera.value?.let { nav.navigate("view/$it"); openCamera.value = null }
    }
    LaunchedEffect(sharedUrl.value) { if (sharedUrl.value != null) adding = true }

    val viewing = if (route.startsWith("view/")) cams.find { it.id == entry?.arguments?.getString("id") } else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(viewing?.name ?: when (route) {
                    "scan" -> "Поиск животных"; "findings" -> "Находки"; "map" -> "Карта камер"; else -> "ЗвероКам"
                }, maxLines = 1) },
                navigationIcon = {
                    if (viewing != null) IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                    }
                },
                actions = {
                    if (route == "cameras") IconButton(onClick = { vm.repo.resetCatalog() }) {
                        Icon(Icons.Filled.Refresh, "Вернуть стандартный каталог")
                    }
                },
            )
        },
        bottomBar = {
            if (viewing == null) NavigationBar {
                listOf(
                    Triple("cameras", "Камеры", Icons.Filled.Videocam),
                    Triple("scan", "Поиск", Icons.Filled.Pets),
                    Triple("map", "Карта", Icons.Filled.Map),
                    Triple("findings", "Находки", Icons.Filled.Collections),
                ).forEach { (r, label, icon) ->
                    NavigationBarItem(selected = route == r, onClick = {
                        nav.navigate(r) { popUpTo("cameras"); launchSingleTop = true }
                    }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        },
        floatingActionButton = {
            if (route == "cameras") FloatingActionButton(onClick = { adding = true }) {
                Icon(Icons.Filled.Add, "Добавить камеру")
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "cameras") {
            composable("cameras") { CamerasScreen(vm, pad) { nav.navigate("view/${it.id}") } }
            composable("scan") { ScanScreen(vm, pad) { nav.navigate("view/${it.id}") } }
            composable("map") { MapScreen(vm, pad) { nav.navigate("view/${it.id}") } }
            composable("findings") { FindingsScreen(vm, pad) { id -> nav.navigate("view/$id") } }
            composable("view/{id}") { e ->
                val cam = cams.find { it.id == e.arguments?.getString("id") }
                if (cam != null) ViewerScreen(cam, pad,
                    onEdit = { editing = cam },
                    onDelete = { vm.delete(cam.id); nav.popBackStack() })
            }
        }
    }

    if (adding || editing != null) {
        AddCameraDialog(
            initial = editing,
            prefillUrl = sharedUrl.value,
            onDismiss = { adding = false; editing = null; sharedUrl.value = null },
            onSave = { vm.save(it); adding = false; editing = null; sharedUrl.value = null },
        )
    }
}
