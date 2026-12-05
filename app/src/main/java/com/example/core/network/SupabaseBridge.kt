package com.example.core.network

import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class SupabaseGoogleSession(
  val userId: String,
  val accessToken: String,
  val refreshToken: String?,
  val expiresAtEpochSec: Long? = null,
  val email: String,
  val displayName: String,
  val avatarUrl: String?,
  val googleSub: String?,
  val emailConfirmed: Boolean = true,
)

data class SupabaseRemoteProfile(
  val id: String,
  val username: String,
  val bio: String,
  val avatarUrl: String?,
  val role: String,
  val accountStatus: String = "ACTIVE",
)

sealed interface SupabaseEmailSignUpResponse {
  data class Authenticated(val session: SupabaseGoogleSession) : SupabaseEmailSignUpResponse
  data class ConfirmationRequired(val email: String, val userId: String?) : SupabaseEmailSignUpResponse
}

class SupabaseHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

class SupabaseBridge(
  private val client: OkHttpClient,
  private val rawSupabaseUrl: String = BuildConfig.SUPABASE_URL,
  private val rawSupabaseAnonKey: String = BuildConfig.SUPABASE_ANON_KEY,
) {
  val baseUrl: String?
    get() = normalizeSupabaseUrl(rawSupabaseUrl)

  val isConfigured: Boolean
    get() {
      val resolvedUrl = baseUrl
      val key = rawSupabaseAnonKey.trim()
      return !resolvedUrl.isNullOrBlank() &&
        key.length > 16 &&
        !key.contains("YOUR_SUPABASE_ANON_KEY")
    }

  fun buildGoogleOAuthAuthorizeUrl(
    redirectTo: String = REDIRECT_URI,
    codeChallenge: String? = null,
  ): String? {
    val resolvedBase = baseUrl ?: return null
    if (!isConfigured) return null
    val uriBuilder =
      Uri.parse("$resolvedBase/auth/v1/authorize")
        .buildUpon()
        .appendQueryParameter("provider", "google")
        .appendQueryParameter("redirect_to", redirectTo)
    if (!codeChallenge.isNullOrBlank()) {
      uriBuilder
        .appendQueryParameter("code_challenge", codeChallenge)
        .appendQueryParameter("code_challenge_method", "s256")
    }
    return uriBuilder.build().toString()
  }

  suspend fun signUpWithEmail(
    email: String,
    password: String,
    username: String,
    redirectTo: String = REDIRECT_URI,
  ): Result<SupabaseEmailSignUpResponse> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val bodyJson =
          JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("data", JSONObject().apply { put("full_name", username.trim()) })
          }
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/signup?redirect_to=${Uri.encode(redirectTo)}")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Sign up failed (${res.code})"),
            )
          }
          val obj = JSONObject(text)
          val token = obj.optString("access_token")
          if (token.isNotBlank()) {
            SupabaseEmailSignUpResponse.Authenticated(parseAuthSessionResponse(obj, null))
          } else {
            val uid = obj.optString("id").ifBlank { obj.optJSONObject("user")?.optString("id") }
            SupabaseEmailSignUpResponse.ConfirmationRequired(email = email.trim(), userId = uid)
          }
        }
      }
    }

  suspend fun signInWithEmail(email: String, password: String): Result<SupabaseGoogleSession> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val bodyJson =
          JSONObject().apply {
            put("email", email.trim())
            put("password", password)
          }
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/token?grant_type=password")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Invalid email or password"),
            )
          }
          parseAuthSessionResponse(JSONObject(text), fallbackToken = null)
        }
      }
    }

  suspend fun sendPasswordRecovery(
    email: String,
    redirectTo: String = REDIRECT_URI,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val bodyJson = JSONObject().apply { put("email", email.trim()) }
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/recover?redirect_to=${Uri.encode(redirectTo)}")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Unable to send recovery email (${res.code})"),
            )
          }
        }
      }
    }

  suspend fun resendVerificationEmail(email: String, redirectTo: String = REDIRECT_URI): Result<Unit> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val bodyJson =
          JSONObject().apply {
            put("type", "signup")
            put("email", email.trim())
          }
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/resend?redirect_to=${Uri.encode(redirectTo)}")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Failed to resend verification email (${res.code})"),
            )
          }
        }
      }
    }

  suspend fun updatePassword(accessToken: String, newPassword: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val bodyJson = JSONObject().apply { put("password", newPassword) }
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/user")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .put(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Failed to update password (${res.code})"),
            )
          }
        }
      }
    }

  suspend fun exchangePkceCode(
    authCode: String,
    codeVerifier: String,
  ): Result<SupabaseGoogleSession> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val bodyJson =
          JSONObject().apply {
            put("auth_code", authCode)
            put("code_verifier", codeVerifier)
          }
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/token?grant_type=pkce")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Supabase PKCE exchange failed (${res.code})"),
            )
          }
          parseAuthSessionResponse(JSONObject(text), fallbackToken = null)
        }
      }
    }

  suspend fun signInWithGoogleIdToken(
    idToken: String,
    nonce: String?,
  ): Result<SupabaseGoogleSession> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val bodyJson =
          JSONObject().apply {
            put("provider", "google")
            put("id_token", idToken)
            if (!nonce.isNullOrBlank()) put("nonce", nonce)
          }
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/token?grant_type=id_token")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Supabase Google sign-in failed (${res.code})"),
            )
          }
          parseAuthSessionResponse(JSONObject(text), fallbackToken = null)
        }
      }
    }

  suspend fun refreshSession(refreshToken: String): Result<SupabaseGoogleSession> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val bodyJson = JSONObject().apply { put("refresh_token", refreshToken) }
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/token?grant_type=refresh_token")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Supabase session refresh failed (${res.code})"),
            )
          }
          parseAuthSessionResponse(JSONObject(text), fallbackToken = null)
        }
      }
    }

  suspend fun fetchUserFromAccessToken(accessToken: String): Result<SupabaseGoogleSession> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/user")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { res ->
          val text = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(
              res.code,
              extractSupabaseError(text, "Supabase user fetch failed (${res.code})"),
            )
          }
          val userObj = JSONObject(text)
          val meta = userObj.optJSONObject("user_metadata") ?: JSONObject()
          val email = userObj.optString("email")
          SupabaseGoogleSession(
            userId = userObj.optString("id"),
            accessToken = accessToken,
            refreshToken = null,
            expiresAtEpochSec = null,
            email = email,
            displayName =
              meta.optString("full_name").ifBlank {
                meta.optString("name").ifBlank { email.substringBefore("@") }
              },
            avatarUrl =
              meta.optString("avatar_url").ifBlank { meta.optString("picture").ifBlank { null } },
            googleSub = meta.optString("provider_id").ifBlank { meta.optString("sub").ifBlank { null } },
            emailConfirmed = userObj.optString("email_confirmed_at").isNotBlank(),
          )
        }
      }
    }

  suspend fun signOut(accessToken: String?): Result<Unit> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null || accessToken.isNullOrBlank()) {
        return@withContext Result.success(Unit)
      }
      runCatching {
        val req =
          Request.Builder()
            .url("$resolvedBase/auth/v1/logout")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Authorization", "Bearer $accessToken")
            .post("".toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().close()
      }
    }

  suspend fun fetchProfile(userId: String, accessToken: String?): Result<SupabaseRemoteProfile?> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val reqBuilder =
          Request.Builder()
            .url(
              "$resolvedBase/rest/v1/profiles?id=eq.${Uri.encode(userId)}&select=id,username,bio,avatar_url,role,account_status"
            )
            .addHeader("apikey", rawSupabaseAnonKey.trim())
        applyAuthHeaderIfAvailable(reqBuilder, accessToken)
        client.newCall(reqBuilder.get().build()).execute().use { res ->
          if (!res.isSuccessful) return@use null
          val arr = JSONArray(res.body?.string().orEmpty())
          val row = arr.optJSONObject(0) ?: return@use null
          SupabaseRemoteProfile(
            id = row.optString("id"),
            username = row.optString("username"),
            bio = row.optString("bio"),
            avatarUrl = row.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" },
            role = row.optString("role").ifBlank { "USER" },
            accountStatus = row.optString("account_status").ifBlank { "ACTIVE" },
          )
        }
      }
    }

  suspend fun fetchProfileRole(userId: String, accessToken: String?): Result<String?> =
    fetchProfile(userId, accessToken).map { it?.role }

  suspend fun verifyAdminOnServer(userId: String, accessToken: String?): Boolean {
    if (!isConfigured) return true
    if (accessToken.isNullOrBlank()) return false
    val remote = fetchProfile(userId, accessToken).getOrNull() ?: return false
    return remote.role == "ADMIN" && remote.accountStatus == "ACTIVE"
  }

  suspend fun patchProfileAdminFields(
    targetUserId: String,
    role: String? = null,
    accountStatus: String? = null,
    accessToken: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val payload =
          JSONObject().apply {
            if (!role.isNullOrBlank()) put("role", role)
            if (!accountStatus.isNullOrBlank()) put("account_status", accountStatus)
          }
        val req =
          Request.Builder()
            .url("$resolvedBase/rest/v1/profiles?id=eq.${Uri.encode(targetUserId)}")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .patch(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { res ->
          if (!res.isSuccessful) {
            throw SupabaseHttpException(res.code, "Profile update rejected (${res.code})")
          }
        }
      }
    }

  suspend fun syncOwnProfile(
    userId: String,
    googleSub: String?,
    username: String,
    email: String,
    avatarUrl: String?,
    bio: String?,
    remoteExists: Boolean,
    accessToken: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        if (remoteExists) {
          val patchPayload =
            JSONObject().apply {
              if (!googleSub.isNullOrBlank()) put("google_id", googleSub)
              put("username", username)
              if (email.isNotBlank()) put("email", email)
              if (avatarUrl != null) put("avatar_url", avatarUrl)
              if (bio != null) put("bio", bio)
            }
          val req =
            Request.Builder()
              .url("$resolvedBase/rest/v1/profiles?id=eq.${Uri.encode(userId)}")
              .addHeader("apikey", rawSupabaseAnonKey.trim())
              .addHeader("Authorization", "Bearer $accessToken")
              .addHeader("Content-Type", "application/json")
              .patch(patchPayload.toString().toRequestBody(JSON_MEDIA_TYPE))
              .build()
          client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
              throw SupabaseHttpException(res.code, "Profile update failed (${res.code})")
            }
          }
        } else {
          suspend fun postInsert(candidateUsername: String): Int {
            val insertPayload =
              JSONObject().apply {
                put("id", userId)
                if (!googleSub.isNullOrBlank()) put("google_id", googleSub)
                put("username", candidateUsername)
                put("email", email)
                put("avatar_url", avatarUrl ?: JSONObject.NULL)
                put("bio", bio ?: "")
                put("role", "USER")
                put("account_status", "ACTIVE")
              }
            val req =
              Request.Builder()
                .url("$resolvedBase/rest/v1/profiles")
                .addHeader("apikey", rawSupabaseAnonKey.trim())
                .addHeader("Authorization", "Bearer $accessToken")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .addHeader("Content-Type", "application/json")
                .post(JSONArray().put(insertPayload).toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            return client.newCall(req).execute().use { it.code }
          }
          var code = postInsert(username)
          if (code == 409) {
            val disambiguated = "${username.take(22)}_${userId.take(6)}"
            code = postInsert(disambiguated)
          }
          if (code !in 200..299) {
            throw SupabaseHttpException(code, "Profile insert failed ($code)")
          }
        }
      }
    }

  suspend fun fetchTableRows(
    table: String,
    queryParams: String = "select=*",
    accessToken: String? = null,
  ): Result<JSONArray> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val reqBuilder =
          Request.Builder()
            .url("$resolvedBase/rest/v1/$table?$queryParams")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
        applyAuthHeaderIfAvailable(reqBuilder, accessToken)
        client.newCall(reqBuilder.get().build()).execute().use { res ->
          val body = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            throw SupabaseHttpException(res.code, "Supabase read failed (${res.code})")
          }
          JSONArray(body.ifBlank { "[]" })
        }
      }
    }

  suspend fun upsertTableRow(
    table: String,
    payload: JSONObject,
    accessToken: String? = null,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val reqBuilder =
          Request.Builder()
            .url("$resolvedBase/rest/v1/$table")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .addHeader("Prefer", "resolution=merge-duplicates")
            .addHeader("Content-Type", "application/json")
            .post(JSONArray().put(payload).toString().toRequestBody(JSON_MEDIA_TYPE))
        applyAuthHeaderIfAvailable(reqBuilder, accessToken)
        client.newCall(reqBuilder.build()).execute().use { res ->
          if (!res.isSuccessful) {
            throw SupabaseHttpException(res.code, "Supabase upsert failed (${res.code})")
          }
        }
      }
    }

  suspend fun deleteTableRow(
    table: String,
    filterQuery: String,
    accessToken: String? = null,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      val resolvedBase = baseUrl
      if (!isConfigured || resolvedBase == null) {
        return@withContext Result.failure(IllegalStateException("Supabase not configured"))
      }
      runCatching {
        val reqBuilder =
          Request.Builder()
            .url("$resolvedBase/rest/v1/$table?$filterQuery")
            .addHeader("apikey", rawSupabaseAnonKey.trim())
            .delete()
        applyAuthHeaderIfAvailable(reqBuilder, accessToken)
        client.newCall(reqBuilder.build()).execute().use { res ->
          if (!res.isSuccessful) {
            throw SupabaseHttpException(res.code, "Supabase delete failed (${res.code})")
          }
        }
      }
    }

  private fun applyAuthHeaderIfAvailable(reqBuilder: Request.Builder, accessToken: String?) {
    val userBearer = accessToken?.takeIf { it.isNotBlank() }
    val anonKey = rawSupabaseAnonKey.trim()
    when {
      userBearer != null -> reqBuilder.addHeader("Authorization", "Bearer $userBearer")
      anonKey.startsWith("eyJ") -> reqBuilder.addHeader("Authorization", "Bearer $anonKey")
    }
  }

  private fun parseAuthSessionResponse(
    obj: JSONObject,
    fallbackToken: String?,
  ): SupabaseGoogleSession {
    val accessToken = obj.optString("access_token").ifBlank { fallbackToken.orEmpty() }
    val refreshToken = obj.optString("refresh_token").ifBlank { null }
    val expiresAt =
      obj.optLong("expires_at", 0L).takeIf { it > 0L }
        ?: obj.optLong("expires_in", 0L).takeIf { it > 0L }?.let {
          (System.currentTimeMillis() / 1000L) + it
        }
    val userObj = obj.optJSONObject("user") ?: JSONObject()
    val meta = userObj.optJSONObject("user_metadata") ?: JSONObject()
    val email = userObj.optString("email")
    return SupabaseGoogleSession(
      userId = userObj.optString("id"),
      accessToken = accessToken,
      refreshToken = refreshToken,
      expiresAtEpochSec = expiresAt,
      email = email,
      displayName =
        meta.optString("full_name").ifBlank {
          meta.optString("name").ifBlank { email.substringBefore("@") }
        },
      avatarUrl =
        meta.optString("avatar_url").ifBlank { meta.optString("picture").ifBlank { null } },
      googleSub = meta.optString("provider_id").ifBlank { meta.optString("sub").ifBlank { null } },
      emailConfirmed = true,
    )
  }

  private fun extractSupabaseError(body: String, fallback: String): String {
    if (body.isBlank()) return fallback
    val parsed =
      runCatching {
        val obj = JSONObject(body)
        obj.optString("error_description")
          .ifBlank { obj.optString("msg") }
          .ifBlank { obj.optString("message") }
          .ifBlank { obj.optString("error") }
      }.getOrNull()
    return parsed?.takeIf { it.isNotBlank() } ?: fallback
  }

  companion object {
    const val REDIRECT_URI = "animora://auth/callback"
    private val PROJECT_REF_REGEX = Regex("^[a-z0-9-]{8,64}$")
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    fun normalizeSupabaseUrl(raw: String): String? {
      val trimmed = raw.trim().trimEnd('/')
      if (trimmed.isBlank() || trimmed.contains("YOUR_SUPABASE_URL")) return null
      return when {
        trimmed.startsWith("https://") -> trimmed
        trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
        PROJECT_REF_REGEX.matches(trimmed) -> "https://$trimmed.supabase.co"
        trimmed.contains(".supabase.") -> "https://$trimmed"
        else -> null
      }
    }
  }
}
