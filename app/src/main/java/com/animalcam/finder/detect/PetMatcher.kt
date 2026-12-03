package com.animalcam.finder.detect

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import com.animalcam.finder.data.PetKind
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imageembedder.ImageEmbedder
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Найденное на кадре животное: вид, рамка, уверенность детектора, вырезка и её «отпечаток». */
class Detected(
    val kind: PetKind,
    val box: RectF,
    val score: Float,
    val crop: Bitmap,
    val embedding: FloatArray,
)

/**
 * Всё работает на телефоне:
 * 1) EfficientDet-Lite (классы COCO) находит собак и кошек и даёт рамки;
 * 2) MobileNet-V3 Image Embedder превращает вырезку в вектор;
 * 3) косинусное сходство вектора с фото питомца = насколько похож.
 * Модели скачиваются при сборке в assets (см. app/build.gradle.kts).
 */
object PetMatcher {
    private const val DETECTOR = "efficientdet_lite0.tflite"
    private const val EMBEDDER = "mobilenet_v3_small.tflite"

    @Volatile private var detector: ObjectDetector? = null
    @Volatile private var embedder: ImageEmbedder? = null

    @Synchronized private fun init(ctx: Context) {
        if (detector == null) detector = ObjectDetector.createFromOptions(
            ctx.applicationContext,
            ObjectDetector.ObjectDetectorOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(DETECTOR).build())
                .setRunningMode(RunningMode.IMAGE)
                .setScoreThreshold(0.3f)
                .setMaxResults(15)
                .build()
        )
        if (embedder == null) embedder = ImageEmbedder.createFromOptions(
            ctx.applicationContext,
            ImageEmbedder.ImageEmbedderOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(EMBEDDER).build())
                .setRunningMode(RunningMode.IMAGE)
                .setL2Normalize(true)
                .setQuantize(false)
                .build()
        )
    }

    private fun argb(b: Bitmap): Bitmap =
        if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)

    /** Собаки и кошки на кадре. */
    @Synchronized fun detect(ctx: Context, frame: Bitmap): List<Detected> {
        init(ctx)
        val bmp = argb(frame)
        val res = detector!!.detect(BitmapImageBuilder(bmp).build())
        return res.detections().mapNotNull { d ->
            val cat = d.categories().firstOrNull() ?: return@mapNotNull null
            val kind = PetKind.entries.find { it.coco == cat.categoryName() } ?: return@mapNotNull null
            val crop = cropWithMargin(bmp, d.boundingBox()) ?: return@mapNotNull null
            Detected(kind, d.boundingBox(), cat.score(), crop, embed(crop))
        }
    }

    /** «Отпечаток» фото питомца: ищем на фото самого питомца, иначе берём фото целиком. */
    @Synchronized fun embedPetPhoto(ctx: Context, photo: Bitmap, kind: PetKind): FloatArray {
        init(ctx)
        val bmp = argb(photo)
        val best = runCatching {
            detector!!.detect(BitmapImageBuilder(bmp).build()).detections()
                .filter { it.categories().firstOrNull()?.categoryName() == kind.coco }
                .maxByOrNull { it.categories().first().score() }
        }.getOrNull()
        val crop = best?.let { cropWithMargin(bmp, it.boundingBox()) } ?: bmp
        return embed(crop)
    }

    private fun embed(b: Bitmap): FloatArray =
        embedder!!.embed(BitmapImageBuilder(b).build()).embeddingResult().embeddings().first().floatEmbedding()

    /** Косинусное сходство 0..1 (1 — одинаковые, отрицательное считаем нулём). */
    fun similarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0f; var na = 0f; var nb = 0f
        for (i in a.indices) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        val cos = dot / (sqrt(na) * sqrt(nb) + 1e-6f)
        return cos.coerceIn(0f, 1f)
    }

    /** Лучшее сходство с любым из фото питомца. */
    fun bestSimilarity(e: FloatArray, pet: List<FloatArray>): Float = pet.maxOfOrNull { similarity(e, it) } ?: 0f

    private fun cropWithMargin(b: Bitmap, r: RectF): Bitmap? {
        val mx = r.width() * 0.1f; val my = r.height() * 0.1f
        val l = max(0f, r.left - mx).toInt(); val t = max(0f, r.top - my).toInt()
        val rr = min(b.width.toFloat(), r.right + mx).toInt(); val bb = min(b.height.toFloat(), r.bottom + my).toInt()
        if (rr - l < 16 || bb - t < 16) return null
        return Bitmap.createBitmap(b, l, t, rr - l, bb - t)
    }
}
