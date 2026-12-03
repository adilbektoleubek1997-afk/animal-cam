package com.animalcam.finder.detect

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.tasks.await

/**
 * Распознавание на устройстве через ML Kit Image Labeling (встроенная модель, ~400 классов).
 * Оставляем только метки-животных и переводим их на русский.
 */
object AnimalDetector {
    private val labeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder().setConfidenceThreshold(0.5f).build()
        )
    }

    /** Английская метка ML Kit -> русское название. Метки, которых нет в модели, просто не сработают. */
    val ANIMALS = mapOf(
        "Bear" to "Медведь", "Bird" to "Птица", "Butterfly" to "Бабочка", "Cat" to "Кошка",
        "Cattle" to "Корова/бык", "Dog" to "Собака", "Duck" to "Утка", "Fish" to "Рыба",
        "Horse" to "Лошадь", "Insect" to "Насекомое", "Penguin" to "Пингвин", "Shark" to "Акула",
        "Turtle" to "Черепаха", "Crab" to "Краб", "Jellyfish" to "Медуза", "Bee" to "Пчела",
        "Pet" to "Домашнее животное", "Lizard" to "Ящерица", "Reptile" to "Рептилия",
        "Elephant" to "Слон", "Giraffe" to "Жираф", "Zebra" to "Зебра", "Lion" to "Лев",
        "Tiger" to "Тигр", "Leopard" to "Леопард", "Monkey" to "Обезьяна", "Deer" to "Олень",
        "Moose" to "Лось", "Wolf" to "Волк", "Fox" to "Лиса", "Rabbit" to "Кролик",
        "Squirrel" to "Белка", "Owl" to "Сова", "Eagle" to "Орёл", "Swan" to "Лебедь",
        "Goose" to "Гусь", "Parrot" to "Попугай", "Frog" to "Лягушка", "Snake" to "Змея",
        "Crocodile" to "Крокодил", "Dolphin" to "Дельфин", "Whale" to "Кит", "Seal" to "Тюлень",
        "Sheep" to "Овца", "Goat" to "Коза", "Pig" to "Свинья", "Chicken" to "Курица",
        "Panda" to "Панда", "Hippopotamus" to "Бегемот", "Rhinoceros" to "Носорог",
        "Camel" to "Верблюд", "Kangaroo" to "Кенгуру", "Bat" to "Летучая мышь", "Larva" to "Личинка",
        "Snail" to "Улитка", "Starfish" to "Морская звезда",
    )

    /** Возвращает список (название по-русски, уверенность 0..1), самые уверенные первыми. */
    suspend fun detect(bmp: Bitmap, minConfidence: Float = 0.6f): List<Pair<String, Float>> {
        val labels = labeler.process(InputImage.fromBitmap(bmp, 0)).await()
        return labels
            .filter { it.confidence >= minConfidence && ANIMALS.containsKey(it.text) }
            .sortedByDescending { it.confidence }
            .map { ANIMALS.getValue(it.text) to it.confidence }
    }

    /** Все метки (для экрана просмотра — видно, что модель вообще "видит"). */
    suspend fun allLabels(bmp: Bitmap): List<Pair<String, Float>> =
        labeler.process(InputImage.fromBitmap(bmp, 0)).await()
            .sortedByDescending { it.confidence }
            .map { (ANIMALS[it.text] ?: it.text) to it.confidence }
}
