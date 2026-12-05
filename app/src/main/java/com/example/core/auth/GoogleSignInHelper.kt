package com.example.core.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Base64
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.core.firebase.awaitResult
import com.example.core.network.SupabaseBridge
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class GoogleAccountInfo(
  val googleSub: String,
  val email: String,
  val displayName: String,
  val avatarUrl: String?,
  val idToken: String,
  val nonce: String?,
  val firebaseUid: String? = null,
)

sealed interface GoogleSignInAttempt {
  data class Success(val account: GoogleAccountInfo) : GoogleSignInAttempt
  data class LaunchBrowserOAuth(val authorizeUrl: String, val codeVerifier: String) : GoogleSignInAttempt
  data class NotConfigured(val reason: String) : GoogleSignInAttempt
  data object Cancelled : GoogleSignInAttempt
  data class Error(val message: String) : GoogleSignInAttempt
}

class GoogleSignInHelper(private val supabaseBridge: SupabaseBridge) {
  companion object {
    private const val TAG = "Auth"
  }

  val isGoogleClientConfigured: Boolean
    get() = supabaseBridge.isConfigured

  fun isFirebaseGoogleConfigured(context: Context): Boolean =
    resolveWebClientId(context) != null

  private fun resolveWebClientId(context: Context): String? =
    runCatching {
      context.getString(R.string.default_web_client_id).trim().takeIf { it.isNotBlank() }
    }.getOrNull()

  private fun resolveFirebaseAuth(context: Context): FirebaseAuth? {
    val appCtx = context.applicationContext
    return runCatching {
      if (FirebaseApp.getApps(appCtx).isEmpty()) {
        FirebaseApp.initializeApp(appCtx)
      }
      if (FirebaseApp.getApps(appCtx).isNotEmpty()) Firebase.auth else null
    }.getOrNull()
  }

  fun currentFirebaseAccount(context: Context): GoogleAccountInfo? {
    val user = resolveFirebaseAuth(context)?.currentUser ?: return null
    return mapFirebaseUser(user, idToken = "")
  }

  suspend fun attemptAutoSignIn(context: Context): GoogleAccountInfo? {
    val auth = resolveFirebaseAuth(context) ?: return null
    auth.currentUser?.let { existingUser ->
      return mapFirebaseUser(existingUser, idToken = "")
    }
    val clientId = resolveWebClientId(context) ?: return null
    val googleIdOption =
      GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
    val credentialManager = CredentialManager.create(context)
    return try {
      val hostContext = context.findActivity() ?: context
      val cred = credentialManager.getCredential(hostContext, request).credential
      if (
        cred is CustomCredential &&
          cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
        val authResult =
          auth.signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
            .awaitResult()
        val firebaseUser = authResult.user ?: return null
        mapFirebaseUser(firebaseUser, googleCred.idToken, googleCred)
      } else {
        null
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      null
    }
  }

  suspend fun signInWithGoogle(activityContext: Context): GoogleSignInAttempt {
    val clientId =
      resolveWebClientId(activityContext)
        ?: return GoogleSignInAttempt.NotConfigured(
          "Google Sign-In configuration missing: default_web_client_id not found"
        )

    val credentialManager = CredentialManager.create(activityContext)
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    val hostContext = activityContext.findActivity() ?: activityContext

    return try {
      val response = credentialManager.getCredential(context = hostContext, request = request)
      val credential = response.credential
      if (
        credential is CustomCredential &&
          credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseAuth =
          resolveFirebaseAuth(activityContext)
            ?: return GoogleSignInAttempt.Error("Firebase Auth is not initialized")

        val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
        val authResult = firebaseAuth.signInWithCredential(firebaseCred).awaitResult()
        val firebaseUser =
          authResult.user
            ?: return GoogleSignInAttempt.Error("Firebase authentication returned no user")

        GoogleSignInAttempt.Success(
          mapFirebaseUser(firebaseUser, googleCred.idToken, googleCred)
        )
      } else {
        GoogleSignInAttempt.Error("Unsupported credential type returned by provider")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      GoogleSignInAttempt.Cancelled
    } catch (e: NoCredentialException) {
      Log.w(TAG, "No Google account available on device: ${e.message}", e)
      GoogleSignInAttempt.Error(
        e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
          ?: "No Google account available on this device"
      )
    } catch (e: GetCredentialException) {
      Log.e(TAG, "Google Credential Manager error: ${e.message}", e)
      GoogleSignInAttempt.Error(
        e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
          ?: e.localizedMessage
          ?: "Google Sign-In failed"
      )
    } catch (e: Exception) {
      Log.e(TAG, "Firebase Google Sign-In failed", e)
      GoogleSignInAttempt.Error(e.localizedMessage ?: "Google Sign-In failed")
    }
  }

  suspend fun clearCredentialState(context: Context) {
    withContext(NonCancellable) {
      try {
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w(TAG, "Failed to clear credential state: ${e.message}")
      } finally {
        runCatching { resolveFirebaseAuth(context)?.signOut() }
      }
    }
  }

  private fun mapFirebaseUser(
    user: FirebaseUser,
    idToken: String,
    googleCred: GoogleIdTokenCredential? = null,
  ): GoogleAccountInfo {
    val claims = if (idToken.isNotBlank()) decodeJwtClaims(idToken) else null
    val email =
      user.email?.takeIf { it.isNotBlank() }
        ?: claims?.optString("email")?.takeIf { it.isNotBlank() }
        ?: googleCred?.id
        ?: "${user.uid}@firebase.local"
    val displayName =
      user.displayName?.takeIf { it.isNotBlank() }
        ?: googleCred?.displayName?.takeIf { it.isNotBlank() }
        ?: claims?.optString("name")?.takeIf { it.isNotBlank() }
        ?: email.substringBefore("@")
    val avatarUrl =
      user.photoUrl?.toString()?.takeIf { it.isNotBlank() }
        ?: googleCred?.profilePictureUri?.toString()
        ?: claims?.optString("picture")?.takeIf { it.isNotBlank() }
    val googleSub =
      user.providerData
        .firstOrNull { it.providerId == GoogleAuthProvider.PROVIDER_ID }
        ?.uid
        ?.takeIf { it.isNotBlank() }
        ?: claims?.optString("sub")?.takeIf { it.isNotBlank() }
        ?: googleCred?.id
        ?: user.uid
    return GoogleAccountInfo(
      googleSub = googleSub,
      email = email,
      displayName = displayName,
      avatarUrl = avatarUrl,
      idToken = idToken,
      nonce = null,
      firebaseUid = user.uid,
    )
  }

  private tailrec fun Context.findActivity(): Activity? =
    when (this) {
      is Activity -> this
      is ContextWrapper -> baseContext.findActivity()
      else -> null
    }

  private fun decodeJwtClaims(idToken: String): JSONObject? {
    val parts = idToken.split(".")
    if (parts.size < 2) return null
    return runCatching {
      val decoded = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
      JSONObject(String(decoded, Charsets.UTF_8))
    }.getOrNull()
  }

  data class PkcePair(
    val codeVerifier: String,
    val codeChallenge: String,
  )

  fun createPkcePair(): PkcePair {
    val randomBytes = ByteArray(48)
    SecureRandom().nextBytes(randomBytes)
    val verifier =
      Base64.encodeToString(randomBytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    val challengeBytes =
      MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
    val challenge =
      Base64.encodeToString(challengeBytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    return PkcePair(codeVerifier = verifier, codeChallenge = challenge)
  }
}
