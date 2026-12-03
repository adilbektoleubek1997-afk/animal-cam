package com.animalcam.finder.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.animalcam.finder.data.Camera
import com.animalcam.finder.data.Repository
import com.animalcam.finder.scan.ScanResult
import com.animalcam.finder.scan.ScanWorker
import com.animalcam.finder.scan.Scanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository.get(app)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _results = MutableStateFlow<List<ScanResult>>(emptyList())
    val results: StateFlow<List<ScanResult>> = _results

    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    val progress: StateFlow<Pair<Int, Int>?> = _progress

    private val _background = MutableStateFlow(prefs.getBoolean("bg", false))
    val background: StateFlow<Boolean> = _background

    private var job: Job? = null

    /** Проверить все камеры прямо сейчас (по 3 параллельно). */
    fun scanAll() {
        if (job?.isActive == true) return
        val cams = repo.cameras.value
        _results.value = emptyList()
        _progress.value = 0 to cams.size
        job = viewModelScope.launch {
            val sem = Semaphore(3)
            cams.map { cam ->
                async {
                    sem.withPermit {
                        val r = Scanner.scan(getApplication(), cam, notify = false)
                        _results.value = (_results.value + r)
                            .sortedWith(compareByDescending<ScanResult> { it.animals.isNotEmpty() }
                                .thenByDescending { it.animals.firstOrNull()?.second ?: 0f })
                        _progress.value = _results.value.size to cams.size
                    }
                }
            }.awaitAll()
            _progress.value = null
        }
    }

    fun setBackground(on: Boolean) {
        prefs.edit().putBoolean("bg", on).apply()
        _background.value = on
        ScanWorker.schedule(getApplication(), on)
    }

    fun save(c: Camera) = repo.upsert(c)
    fun delete(id: String) = repo.delete(id)
}
