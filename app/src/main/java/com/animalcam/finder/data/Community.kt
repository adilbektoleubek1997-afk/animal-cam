package com.animalcam.finder.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream

enum class PostType(val title: String) { LOST("Пропал"), FOUND("Найден"), SEEN("Видели") }

/** Объявление в общей ленте. */
data class Post(
    val id: String,
    val type: PostType,
    val kind: PetKind,
    val petName: String,
    val text: String,
    val contact: String,
    val photoB64: String?,
    val lat: Double?,
    val lng: Double?,
    val authorId: String,
    val authorName: String,
    val createdAt: Long,
    val resolved: Boolean,
    val messages: Long,
    /** Последнее место, где питомца видели (из сообщений «Я видел(а)»). */
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val lastAt: Long? = null,
)

/** Сообщение в чате объявления. «Я видел(а)» — сообщение с точкой на карте. */
data class Message(
    val id: String,
    val text: String,
    val authorId: String,
    val authorName: String,
    val createdAt: Long,
    val lat: Double?,
    val lng: Double?,
    val photoB64: String?,
)

/**
 * Общая лента и чат на Firebase (регистрация по почте и паролю, фото сжимаются и хранятся прямо в документах,
 * поэтому хватает бесплатного тарифа Spark).
 */
object Community {
    fun isConfigured(ctx: Context): Boolean = runCatching {
        FirebaseApp.getApps(ctx).isNotEmpty() || FirebaseApp.initializeApp(ctx) != null
    }.getOrDefault(false)

    private val db get() = FirebaseFirestore.getInstance()
    private val auth get() = FirebaseAuth.getInstance()

    val myId: String? get() = runCatching { auth.currentUser?.uid }.getOrNull()

    /** Профиль текущего пользователя (null — не вошёл). */
    data class Profile(val uid: String, val email: String, val name: String, val phone: String)

    private val _profile = kotlinx.coroutines.flow.MutableStateFlow<Profile?>(null)
    val profile: kotlinx.coroutines.flow.StateFlow<Profile?> = _profile

    /** Подтянуть профиль, если пользователь уже входил на этом телефоне. */
    suspend fun restore() {
        val u = runCatching { auth.currentUser }.getOrNull() ?: return
        if (u.isAnonymous) return
        loadProfile(u.uid, u.email ?: "")
    }

    private suspend fun loadProfile(uid: String, email: String) {
        val d = runCatching { db.collection("users").document(uid).get().await() }.getOrNull()
        _profile.value = Profile(uid, email, d?.getString("name") ?: email.substringBefore('@'), d?.getString("phone") ?: "")
    }

    suspend fun register(email: String, password: String, name: String, phone: String) {
        val u = auth.createUserWithEmailAndPassword(email.trim(), password).await().user!!
        db.collection("users").document(u.uid).set(hashMapOf(
            "name" to name.trim(), "phone" to phone.trim(), "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        _profile.value = Profile(u.uid, email.trim(), name.trim(), phone.trim())
    }

    suspend fun login(email: String, password: String) {
        val u = auth.signInWithEmailAndPassword(email.trim(), password).await().user!!
        loadProfile(u.uid, u.email ?: email)
    }

    suspend fun updateProfile(name: String, phone: String) {
        val p = _profile.value ?: return
        db.collection("users").document(p.uid).set(hashMapOf("name" to name.trim(), "phone" to phone.trim())).await()
        _profile.value = p.copy(name = name.trim(), phone = phone.trim())
    }

    suspend fun resetPassword(email: String) { auth.sendPasswordResetEmail(email.trim()).await() }

    fun logout() { auth.signOut(); _profile.value = null }

    private fun signIn(): String = _profile.value?.uid ?: error("Войдите в аккаунт")

    /** Понятный текст ошибки Firebase по-русски. */
    fun errorText(e: Throwable): String {
        val m = e.message ?: ""
        return when {
            "password is invalid" in m || "INVALID_LOGIN_CREDENTIALS" in m || "credential is incorrect" in m -> "Неверная почта или пароль"
            "no user record" in m -> "Такого пользователя нет"
            "already in use" in m -> "Эта почта уже зарегистрирована"
            "badly formatted" in m -> "Неправильный адрес почты"
            "at least 6" in m || "WEAK_PASSWORD" in m -> "Пароль должен быть не короче 6 символов"
            "network" in m.lowercase() -> "Нет связи с сервером"
            "PERMISSION_DENIED" in m -> "Нет доступа: проверьте правила Firestore"
            else -> m.ifBlank { "Ошибка" }
        }
    }

    /** Фото -> маленький JPEG в base64 (≈30–60 КБ), чтобы не нужен был платный Storage. */
    fun encodePhoto(b: Bitmap, max: Int = 480): String {
        val s = max.toFloat() / maxOf(b.width, b.height)
        val small = if (s < 1f) Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true) else b
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 65, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun decodePhoto(b64: String?): Bitmap? = b64?.let {
        runCatching { Base64.decode(it, Base64.DEFAULT).let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } }.getOrNull()
    }

    private fun ts(v: Any?): Long = (v as? com.google.firebase.Timestamp)?.toDate()?.time ?: System.currentTimeMillis()

    fun posts(): Flow<List<Post>> = callbackFlow {
        val reg = db.collection("posts").orderBy("createdAt", Query.Direction.DESCENDING).limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                trySend(snap?.documents?.mapNotNull { d ->
                    runCatching {
                        Post(
                            id = d.id,
                            type = PostType.valueOf(d.getString("type") ?: "LOST"),
                            kind = PetKind.valueOf(d.getString("kind") ?: "DOG"),
                            petName = d.getString("petName") ?: "",
                            text = d.getString("text") ?: "",
                            contact = d.getString("contact") ?: "",
                            photoB64 = d.getString("photo"),
                            lat = d.getDouble("lat"), lng = d.getDouble("lng"),
                            authorId = d.getString("authorId") ?: "",
                            authorName = d.getString("authorName") ?: "Аноним",
                            createdAt = ts(d.get("createdAt")),
                            resolved = d.getBoolean("resolved") ?: false,
                            messages = d.getLong("messages") ?: 0,
                            lastLat = d.getDouble("lastLat"), lastLng = d.getDouble("lastLng"),
                            lastAt = d.get("lastAt")?.let { ts(it) },
                        )
                    }.getOrNull()
                } ?: emptyList())
            }
        awaitClose { reg.remove() }
    }

    fun messages(postId: String): Flow<List<Message>> = callbackFlow {
        val reg = db.collection("posts").document(postId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING).limit(500)
            .addSnapshotListener { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                trySend(snap?.documents?.map { d ->
                    Message(
                        id = d.id, text = d.getString("text") ?: "",
                        authorId = d.getString("authorId") ?: "", authorName = d.getString("authorName") ?: "Аноним",
                        createdAt = ts(d.get("createdAt")),
                        lat = d.getDouble("lat"), lng = d.getDouble("lng"), photoB64 = d.getString("photo"),
                    )
                } ?: emptyList())
            }
        awaitClose { reg.remove() }
    }

    suspend fun createPost(
        type: PostType, kind: PetKind, petName: String, text: String, contact: String,
        photo: Bitmap?, lat: Double?, lng: Double?,
    ): String {
        val authorName = _profile.value?.name ?: "Аноним"
        val uid = signIn()
        val data = hashMapOf<String, Any?>(
            "type" to type.name, "kind" to kind.name, "petName" to petName, "text" to text,
            "contact" to contact, "photo" to photo?.let { encodePhoto(it) },
            "lat" to lat, "lng" to lng, "authorId" to uid, "authorName" to authorName,
            "createdAt" to FieldValue.serverTimestamp(), "resolved" to false, "messages" to 0L,
        )
        return db.collection("posts").add(data).await().id
    }

    suspend fun sendMessage(postId: String, text: String, lat: Double? = null, lng: Double? = null, photo: Bitmap? = null) {
        val uid = signIn()
        val authorName = _profile.value?.name ?: "Аноним"
        val post = db.collection("posts").document(postId)
        post.collection("messages").add(hashMapOf<String, Any?>(
            "text" to text, "authorId" to uid, "authorName" to authorName,
            "createdAt" to FieldValue.serverTimestamp(), "lat" to lat, "lng" to lng,
            "photo" to photo?.let { encodePhoto(it, 360) },
        )).await()
        val upd = hashMapOf<String, Any>("messages" to FieldValue.increment(1))
        if (lat != null && lng != null) {
            upd["lastLat"] = lat; upd["lastLng"] = lng; upd["lastAt"] = FieldValue.serverTimestamp()
        }
        runCatching { post.update(upd).await() }
    }

    suspend fun setResolved(postId: String, resolved: Boolean) {
        db.collection("posts").document(postId).update("resolved", resolved).await()
    }

    suspend fun deletePost(postId: String) {
        db.collection("posts").document(postId).delete().await()
    }

    /** Правила доступа Firestore, которые надо вставить в консоли Firebase. */
    const val RULES = """rules_version = '2';
service cloud.firestore {
  match /databases/{db}/documents {
    match /users/{uid} {
      allow read: if request.auth != null;
      allow write: if request.auth != null && request.auth.uid == uid;
    }
    match /posts/{postId} {
      allow read: if true;
      allow create: if request.auth != null && request.resource.data.authorId == request.auth.uid;
      allow delete: if request.auth != null && resource.data.authorId == request.auth.uid;
      allow update: if request.auth != null && (resource.data.authorId == request.auth.uid
        || request.resource.data.diff(resource.data).affectedKeys().hasOnly(['messages', 'lastLat', 'lastLng', 'lastAt']));
      match /messages/{msgId} {
        allow read: if true;
        allow create: if request.auth != null && request.resource.data.authorId == request.auth.uid
          && request.resource.data.text is string && request.resource.data.text.size() < 2000;
        allow delete: if request.auth != null && resource.data.authorId == request.auth.uid;
      }
    }
  }
}"""
}
