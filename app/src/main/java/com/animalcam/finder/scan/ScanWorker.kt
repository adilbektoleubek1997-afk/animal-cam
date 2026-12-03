package com.animalcam.finder.scan

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.animalcam.finder.data.Repository
import java.util.concurrent.TimeUnit

/** Фоновая проверка камер для всех активных анкет (Android разрешает не чаще раза в 15 минут). */
class ScanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val repo = Repository.get(applicationContext)
        val pets = repo.pets.value.filter { it.active && it.embeddings.isNotEmpty() }
        pets.forEach { pet ->
            Scanner.camerasFor(pet, repo.cameras.value).forEach { cam ->
                runCatching { Scanner.scan(applicationContext, cam, pet, notify = true) }
            }
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "pet-scan"

        fun schedule(ctx: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(ctx)
            if (!enabled) { wm.cancelUniqueWork(NAME); return }
            val req = PeriodicWorkRequestBuilder<ScanWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
