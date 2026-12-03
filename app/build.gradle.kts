import java.net.URI
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase (лента и чат) включается, только если рядом лежит google-services.json.
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

android {
    namespace = "com.animalcam.finder"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.animalcam.finder"
        minSdk = 24
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0"

        // Ключ Google Maps: из переменной окружения MAPS_API_KEY (секрет GitHub) или local.properties.
        val localProps = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        }
        val mapsKey = System.getenv("MAPS_API_KEY") ?: localProps.getProperty("MAPS_API_KEY") ?: ""
        manifestPlaceholders["MAPS_API_KEY"] = mapsKey
        buildConfigField("String", "MAPS_KEY", "\"$mapsKey\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Подписываем debug-ключом, чтобы release-APK можно было сразу установить.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // MediaPipe читает модели напрямую из APK — их нельзя сжимать.
    androidResources { noCompress += "tflite" }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Модели MediaPipe скачиваются при сборке в assets (в git их не храним).
val downloadModels by tasks.registering {
    val dir = file("src/main/assets")
    val models = mapOf(
        "efficientdet_lite0.tflite" to
            "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite",
        "mobilenet_v3_small.tflite" to
            "https://storage.googleapis.com/mediapipe-models/image_embedder/mobilenet_v3_small/float32/1/mobilenet_v3_small.tflite",
    )
    outputs.files(models.keys.map { File(dir, it) })
    doLast {
        dir.mkdirs()
        models.forEach { (name, url) ->
            val f = File(dir, name)
            if (!f.exists() || f.length() == 0L) {
                println("Скачиваю $name")
                URI(url).toURL().openStream().use { input -> f.outputStream().use { input.copyTo(it) } }
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(downloadModels) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Видео: HLS-потоки
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    // Распознавание на устройстве: поиск собак/кошек и сравнение с фото питомца
    implementation("com.google.mediapipe:tasks-vision:0.10.14")

    // Карта без ключа (OpenStreetMap), если нет ключа Google Maps
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    // Google Карты
    implementation("com.google.maps.android:maps-compose:6.2.1")
    implementation("com.google.android.gms:play-services-maps:19.0.0")

    // Сообщество: лента объявлений и чат (Firebase, бесплатный тариф)
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
}
