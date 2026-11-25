package com.example

import android.app.Application
import android.content.Intent
import android.net.Uri
import com.example.core.auth.GoogleSignInHelper
import com.example.core.network.AniListApi
import com.example.core.network.ConnectivityObserver
import com.example.core.network.JikanApi
import com.example.core.network.SupabaseBridge
import com.example.data.local.AnimoraDatabase
import com.example.data.local.SessionPreferences
import com.example.data.repository.AdminRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.PersonalizedRecommendationEngine
import com.example.data.repository.RecommendationProvider
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class AnimoraApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}

class AppContainer(application: Application) {
  val database: AnimoraDatabase by lazy { AnimoraDatabase.build(application) }
  val sessionPreferences: SessionPreferences by lazy { SessionPreferences(application) }
  val connectivityObserver: ConnectivityObserver by lazy { ConnectivityObserver(application) }

  sealed interface OAuthCallbackPayload {
    data class PkceCode(val code: String) : OAuthCallbackPayload
    data class ImplicitAccessToken(
      val accessToken: String,
      val refreshToken: String? = null,
      val expiresAtEpochSec: Long? = null,
    ) : OAuthCallbackPayload
    data class Failure(val message: String) : OAuthCallbackPayload
  }

  private val _oauthCallbackPayload = MutableStateFlow<OAuthCallbackPayload?>(null)
  val oauthCallbackPayload: StateFlow<OAuthCallbackPayload?> = _oauthCallbackPayload.asStateFlow()

  fun consumeOAuthCallback() {
    _oauthCallbackPayload.value = null
  }

  fun handleOAuthRedirectIntent(intent: Intent?) {
    val data: Uri = intent?.data ?: return
    if (data.scheme != "animora" || data.host != "auth") return
    val fragmentParams =
      data.fragment
        ?.split("&")
        ?.mapNotNull { pair ->
          val idx = pair.indexOf('=')
          if (idx > 0) pair.substring(0, idx) to Uri.decode(pair.substring(idx + 1)) else null
        }
        ?.toMap()
        .orEmpty()

    val error =
      data.getQueryParameter("error_description")
        ?: fragmentParams["error_description"]
        ?: data.getQueryParameter("error")
        ?: fragmentParams["error"]
    if (!error.isNullOrBlank()) {
      _oauthCallbackPayload.value = OAuthCallbackPayload.Failure(error)
      return
    }

    val pkceCode = data.getQueryParameter("code") ?: fragmentParams["code"]
    if (!pkceCode.isNullOrBlank()) {
      _oauthCallbackPayload.value = OAuthCallbackPayload.PkceCode(pkceCode)
      return
    }

    val accessToken =
      fragmentParams["access_token"] ?: data.getQueryParameter("access_token")
    if (!accessToken.isNullOrBlank()) {
      val refreshToken = fragmentParams["refresh_token"] ?: data.getQueryParameter("refresh_token")
      val expiresIn =
        (fragmentParams["expires_in"] ?: data.getQueryParameter("expires_in"))?.toLongOrNull()
      val expiresAt = expiresIn?.let { (System.currentTimeMillis() / 1000L) + it }
      _oauthCallbackPayload.value =
        OAuthCallbackPayload.ImplicitAccessToken(
          accessToken = accessToken,
          refreshToken = refreshToken,
          expiresAtEpochSec = expiresAt,
        )
    }
  }

  private val moshi: Moshi by lazy {
    Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  }

  private val okHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .addInterceptor(
        HttpLoggingInterceptor().apply {
          redactHeader("Authorization")
          redactHeader("apikey")
          redactHeader("Cookie")
          redactHeader("Set-Cookie")
          level =
            if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
        }
      )
      .build()
  }

  private val aniListApi: AniListApi by lazy {
    Retrofit.Builder()
      .baseUrl("https://graphql.anilist.co/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(AniListApi::class.java)
  }

  private val jikanApi: JikanApi by lazy {
    Retrofit.Builder()
      .baseUrl("https://api.jikan.moe/v4/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(JikanApi::class.java)
  }

  val supabaseBridge: SupabaseBridge by lazy { SupabaseBridge(okHttpClient) }

  val googleSignInHelper: GoogleSignInHelper by lazy { GoogleSignInHelper(supabaseBridge) }

  val catalogRepository: AnimeCatalogRepository by lazy {
    AnimeCatalogRepository(
      aniListApi = aniListApi,
      jikanApi = jikanApi,
      animeDao = database.animeDao(),
      seasonAndEpisodeDao = database.seasonAndEpisodeDao(),
    )
  }

  val streamingSourceRepository: StreamingSourceRepository by lazy {
    StreamingSourceRepository(
      videoSourceDao = database.videoSourceDao(),
      profileDao = database.profileDao(),
      supabaseBridge = supabaseBridge,
    )
  }

  val userRepository: UserRepository by lazy {
    UserRepository(
      profileDao = database.profileDao(),
      animeDao = database.animeDao(),
      userActivityDao = database.userActivityDao(),
      notificationDao = database.notificationDao(),
      sessionPreferences = sessionPreferences,
      supabaseBridge = supabaseBridge,
    )
  }

  val communityRepository: CommunityRepository by lazy {
    CommunityRepository(
      communityDao = database.communityDao(),
      profileDao = database.profileDao(),
    )
  }

  val adminRepository: AdminRepository by lazy {
    AdminRepository(
      profileDao = database.profileDao(),
      animeDao = database.animeDao(),
      seasonAndEpisodeDao = database.seasonAndEpisodeDao(),
      videoSourceDao = database.videoSourceDao(),
      communityDao = database.communityDao(),
      appSettingsDao = database.appSettingsDao(),
    )
  }

  val recommendationProvider: RecommendationProvider by lazy {
    PersonalizedRecommendationEngine(
      animeDao = database.animeDao(),
      userActivityDao = database.userActivityDao(),
    )
  }
}
