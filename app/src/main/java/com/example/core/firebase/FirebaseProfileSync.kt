package com.example.core.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

@Keep
@IgnoreExtraProperties
data class FirebaseUserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val googleSub: String? = null,
  val username: String = "",
  val email: String = "",
  val avatarUrl: String? = null,
  val bio: String = "",
  val role: String = "USER",
  val accountStatus: String = "ACTIVE",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

suspend fun <T> Task<T>.awaitResult(): T =
  suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
      if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exc ->
      if (cont.isActive) cont.resumeWithException(exc)
    }
    addOnCanceledListener {
      if (cont.isActive) cont.cancel()
    }
  }

class FirebaseProfileSync(
  private val firestoreProvider: () -> FirebaseFirestore?,
  private val authProvider: () -> FirebaseAuth?,
) {
  constructor(context: Context) : this(
    firestoreProvider = {
      val appCtx = context.applicationContext
      if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
        val dbId = runCatching { appCtx.getString(R.string.firestore_database_id) }.getOrNull()
        if (!dbId.isNullOrBlank()) FirebaseFirestore.getInstance(dbId) else null
      } else {
        null
      }
    },
    authProvider = {
      if (FirebaseApp.getApps(context.applicationContext).isNotEmpty()) Firebase.auth else null
    },
  )

  private fun requireUserId(): String {
    val auth =
      authProvider() ?: throw IllegalStateException("Firebase Auth is not initialized.")
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  suspend fun fetchUserProfile(userId: String): Result<FirebaseUserProfile?> {
    val db =
      firestoreProvider()
        ?: return Result.failure(IllegalStateException("Firestore is not initialized."))
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Refusing cross-user Firestore profile read." }
      val snapshot = db.collection("users").document(uid).get().awaitResult()
      val profile =
        if (snapshot.exists()) {
          snapshot.toObject(
            FirebaseUserProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        } else {
          null
        }
      Result.success(profile)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
      Result.failure(e)
    }
  }

  suspend fun upsertUserProfileOnSignIn(
    userId: String,
    googleSub: String?,
    username: String,
    email: String,
    avatarUrl: String?,
    bio: String,
  ): Result<FirebaseUserProfile?> {
    val db =
      firestoreProvider()
        ?: return Result.failure(IllegalStateException("Firestore is not initialized."))
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user mismatch; refusing cross-user write." }

      val docRef = db.collection("users").document(uid)
      val existingSnap = docRef.get().awaitResult()
      val cleanUsername = username.trim().ifBlank { email.substringBefore("@") }.take(40).ifBlank { "user" }
      val cleanEmail = email.trim().lowercase().take(160)
      val cleanBio = bio.trim().take(300)
      val cleanAvatar = avatarUrl?.trim()?.takeIf { it.isNotBlank() }?.take(600)
      val cleanGoogleSub = googleSub?.trim()?.takeIf { it.isNotBlank() }?.take(128)

      if (!existingSnap.exists()) {
        val createPayload =
          mapOf<String, Any?>(
            "userId" to uid,
            "googleSub" to cleanGoogleSub,
            "username" to cleanUsername,
            "email" to cleanEmail,
            "avatarUrl" to cleanAvatar,
            "bio" to cleanBio,
            "role" to "USER",
            "accountStatus" to "ACTIVE",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null }
        docRef.set(createPayload).awaitResult()
      } else {
        val updatePayload =
          mapOf<String, Any?>(
            "username" to cleanUsername,
            "email" to cleanEmail,
            "googleSub" to cleanGoogleSub,
            "avatarUrl" to cleanAvatar,
            "bio" to cleanBio,
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null }
        docRef.update(updatePayload).awaitResult()
      }

      val refreshed =
        docRef
          .get()
          .awaitResult()
          .toObject(
            FirebaseUserProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
      Result.success(refreshed)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun updateUserProfile(
    userId: String,
    username: String,
    bio: String,
    avatarUrl: String?,
  ): Result<Unit> {
    val db =
      firestoreProvider()
        ?: return Result.failure(IllegalStateException("Firestore is not initialized."))
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user mismatch; refusing cross-user update." }
      val cleanUsername = username.trim()
      require(cleanUsername.length in 1..40) { "Username must be 1–40 characters" }
      val cleanBio = bio.trim().take(300)
      val cleanAvatar = avatarUrl?.trim()?.takeIf { it.isNotBlank() }?.take(600)

      val payload =
        mapOf<String, Any?>(
          "username" to cleanUsername,
          "bio" to cleanBio,
          "avatarUrl" to cleanAvatar,
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
      db.collection("users").document(uid).update(payload).awaitResult()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }
}
