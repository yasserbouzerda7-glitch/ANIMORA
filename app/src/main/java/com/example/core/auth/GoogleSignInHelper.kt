package com.example.core.auth

import android.content.Context
import android.content.MutableContextWrapper
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.example.core.network.SupabaseBridge
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom
import org.json.JSONObject

data class GoogleAccountInfo(
  val googleSub: String,
  val email: String,
  val displayName: String,
  val avatarUrl: String?,
  val idToken: String,
  val nonce: String?,
)

sealed interface GoogleSignInAttempt {
  data class Success(val account: GoogleAccountInfo) : GoogleSignInAttempt
  data class LaunchBrowserOAuth(val authorizeUrl: String, val codeVerifier: String) : GoogleSignInAttempt
  data class NotConfigured(val reason: String) : GoogleSignInAttempt
  data object Cancelled : GoogleSignInAttempt
  data class Error(val message: String) : GoogleSignInAttempt
}

class GoogleSignInHelper(private val supabaseBridge: SupabaseBridge) {
  val isGoogleClientConfigured: Boolean
    get() {
      val id = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
      return id.isNotBlank() && !id.contains("YOUR_GOOGLE_WEB_CLIENT_ID")
    }

  suspend fun signInWithGoogle(activityContext: Context): GoogleSignInAttempt {
    if (!isGoogleClientConfigured) {
      val pkce = createPkcePair()
      val oauthUrl = supabaseBridge.buildGoogleOAuthAuthorizeUrl(codeChallenge = pkce.codeChallenge)
      return if (!oauthUrl.isNullOrBlank()) {
        GoogleSignInAttempt.LaunchBrowserOAuth(oauthUrl, pkce.codeVerifier)
      } else {
        GoogleSignInAttempt.NotConfigured(
          "Google Sign-In requires GOOGLE_WEB_CLIENT_ID (or SUPABASE_URL + SUPABASE_ANON_KEY with Google OAuth enabled) configured in the AI Studio Secrets panel."
        )
      }
    }

    val rawNonce = generateSecureRandomNonce()
    val hashedNonce = sha256Hex(rawNonce)
    val credentialManager = CredentialManager.create(activityContext)
    val signInOption =
      GetSignInWithGoogleOption.Builder(serverClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim())
        .setNonce(hashedNonce)
        .build()

    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    val mutableContext = MutableContextWrapper(activityContext)

    return try {
      val response = credentialManager.getCredential(context = mutableContext, request = request)
      val credential = response.credential
      if (
        credential is CustomCredential &&
          credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
        val claims = decodeJwtClaims(googleCred.idToken)
        val sub = claims?.optString("sub").orEmpty().ifBlank { googleCred.id }
        val email = claims?.optString("email").orEmpty().ifBlank { googleCred.id }
        val displayName =
          googleCred.displayName?.takeIf { it.isNotBlank() }
            ?: claims?.optString("name")?.takeIf { it.isNotBlank() }
            ?: email.substringBefore("@")
        val avatarUrl =
          googleCred.profilePictureUri?.toString()
            ?: claims?.optString("picture")?.takeIf { it.isNotBlank() }

        GoogleSignInAttempt.Success(
          GoogleAccountInfo(
            googleSub = sub,
            email = email,
            displayName = displayName,
            avatarUrl = avatarUrl,
            idToken = googleCred.idToken,
            nonce = rawNonce,
          )
        )
      } else {
        GoogleSignInAttempt.Error("Unsupported credential type returned by provider")
      }
    } catch (_: GetCredentialCancellationException) {
      GoogleSignInAttempt.Cancelled
    } catch (e: NoCredentialException) {
      fallbackToSupabaseOAuth(e.errorMessage?.toString() ?: "No Google account available on this device")
    } catch (e: GetCredentialException) {
      fallbackToSupabaseOAuth(e.errorMessage?.toString() ?: e.localizedMessage ?: "Google Sign-In failed")
    } catch (e: Exception) {
      GoogleSignInAttempt.Error(e.localizedMessage ?: "Google Sign-In failed")
    }
  }

  private fun fallbackToSupabaseOAuth(fallbackError: String): GoogleSignInAttempt {
    val pkce = createPkcePair()
    val oauthUrl = supabaseBridge.buildGoogleOAuthAuthorizeUrl(codeChallenge = pkce.codeChallenge)
    return if (!oauthUrl.isNullOrBlank()) {
      GoogleSignInAttempt.LaunchBrowserOAuth(oauthUrl, pkce.codeVerifier)
    } else {
      GoogleSignInAttempt.Error(fallbackError)
    }
  }

  suspend fun clearCredentialState(context: Context) {
    runCatching {
      CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
  }

  private fun decodeJwtClaims(idToken: String): JSONObject? {
    val parts = idToken.split(".")
    if (parts.size < 2) return null
    return runCatching {
      val decoded = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
      JSONObject(String(decoded, Charsets.UTF_8))
    }.getOrNull()
  }

  private fun generateSecureRandomNonce(byteLength: Int = 32): String {
    val randomBytes = ByteArray(byteLength)
    SecureRandom().nextBytes(randomBytes)
    return Base64.encodeToString(
      randomBytes,
      Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING,
    )
  }

  private fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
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
