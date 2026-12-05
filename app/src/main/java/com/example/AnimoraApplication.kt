package com.example

import android.app.Application
import android.content.Intent
import android.net.Uri
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.core.ads.AdMonetizationManager
import com.example.core.auth.GoogleSignInHelper
import com.example.core.firebase.FirebaseProfileSync
import com.example.core.health.SourceHealthChecker
import com.example.core.network.AniListApi
import com.example.core.network.ConnectivityObserver
import com.example.core.network.JikanApi
import com.example.core.network.SupabaseBridge
import com.example.core.notifications.AnimoraNotificationHelper
import com.example.core.player.LocalDownloadVideoProvider
import com.example.core.player.OfficialEmbedVideoProvider
import com.example.core.player.SupabaseCatalogVideoProvider
import com.example.core.player.VideoProviderRegistry
import com.example.core.provider.addons.AddonProtocolClient
import com.example.core.provider.addons.ManagedAddonVideoProvider
import com.example.core.provider.animedoc.AnimeDocClient
import com.example.core.provider.animedoc.AnimeDocMappingStore
import com.example.core.provider.animedoc.AnimeDocVideoProvider
import com.example.core.provider.anivexa.AnivexaClient
import com.example.core.provider.anivexa.AnivexaVideoProvider
import com.example.core.provider.syln.SylnHealthClient
import com.example.core.provider.syln.SylnVideoProvider
import com.example.data.download.AnimeDownloadManager
import com.example.data.local.AnimoraDatabase
import com.example.data.local.SessionPreferences
import com.example.data.repository.AdminRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.PersonalizedRecommendationEngine
import com.example.data.repository.RecommendationProvider
import com.example.data.repository.SourceHealthRepository
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class AnimoraApplication : Application(), ImageLoaderFactory {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    container.notificationHelper.ensureChannel()
    container.adMonetizationManager.initializeSdkAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      container.downloadManager.reconcileInterruptedDownloads()
    }
  }

  override fun newImageLoader(): ImageLoader {
    return ImageLoader.Builder(this)
      .okHttpClient { container.okHttpClient }
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(0.22)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(File(cacheDir, "animora_image_cache"))
          .maxSizeBytes(100L * 1024L * 1024L)
          .build()
      }
      .crossfade(160)
      .respectCacheHeaders(false)
      .build()
  }
}

class AppContainer(private val application: Application) {
  val database: AnimoraDatabase by lazy { AnimoraDatabase.build(application) }
  val sessionPreferences: SessionPreferences by lazy { SessionPreferences(application) }
  val adMonetizationManager: AdMonetizationManager by lazy {
    AdMonetizationManager(application = application, sessionPreferences = sessionPreferences)
  }
  val connectivityObserver: ConnectivityObserver by lazy { ConnectivityObserver(application) }
  val notificationHelper: AnimoraNotificationHelper by lazy {
    AnimoraNotificationHelper(application)
  }

  private val _isInPictureInPictureMode = MutableStateFlow(false)
  val isInPictureInPictureMode: StateFlow<Boolean> = _isInPictureInPictureMode.asStateFlow()

  fun updatePictureInPictureMode(inPip: Boolean) {
    _isInPictureInPictureMode.value = inPip
  }

  sealed interface OAuthCallbackPayload {
    data class PkceCode(val code: String) : OAuthCallbackPayload
    data class ImplicitAccessToken(
      val accessToken: String,
      val refreshToken: String? = null,
      val expiresAtEpochSec: Long? = null,
      val type: String? = null,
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
      val type = fragmentParams["type"] ?: data.getQueryParameter("type")
      val expiresIn =
        (fragmentParams["expires_in"] ?: data.getQueryParameter("expires_in"))?.toLongOrNull()
      val expiresAt = expiresIn?.let { (System.currentTimeMillis() / 1000L) + it }
      _oauthCallbackPayload.value =
        OAuthCallbackPayload.ImplicitAccessToken(
          accessToken = accessToken,
          refreshToken = refreshToken,
          expiresAtEpochSec = expiresAt,
          type = type,
        )
    }
  }

  private val moshi: Moshi by lazy {
    Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  }

  val okHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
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

  val firebaseProfileSync: FirebaseProfileSync by lazy { FirebaseProfileSync(application) }

  val catalogRepository: AnimeCatalogRepository by lazy {
    AnimeCatalogRepository(
      aniListApi = aniListApi,
      jikanApi = jikanApi,
      animeDao = database.animeDao(),
      seasonAndEpisodeDao = database.seasonAndEpisodeDao(),
      searchHistoryDao = database.searchHistoryDao(),
      syncLogDao = database.syncLogDao(),
      animeDetailCacheDao = database.animeDetailCacheDao(),
      database = database,
    )
  }

  val streamingSourceRepository: StreamingSourceRepository by lazy {
    StreamingSourceRepository(
      videoSourceDao = database.videoSourceDao(),
      profileDao = database.profileDao(),
      supabaseBridge = supabaseBridge,
    )
  }

  val downloadManager: AnimeDownloadManager by lazy {
    AnimeDownloadManager(
      context = application,
      okHttpClient = okHttpClient,
      downloadDao = database.downloadDao(),
      sessionPreferences = sessionPreferences,
      connectivityObserver = connectivityObserver,
      notificationHelper = notificationHelper,
    )
  }

  val sylnHealthClient: SylnHealthClient by lazy {
    SylnHealthClient(
      okHttpClient = okHttpClient,
      configuredBaseUrl = null,
      apiKeyProvider = { null },
    )
  }

  val sylnVideoProvider: SylnVideoProvider by lazy {
    SylnVideoProvider(
      healthClient = sylnHealthClient,
      configStore = sessionPreferences,
    )
  }

  val anivexaClient: AnivexaClient by lazy {
    AnivexaClient(okHttpClient = okHttpClient)
  }

  val anivexaVideoProvider: AnivexaVideoProvider by lazy {
    AnivexaVideoProvider(
      client = anivexaClient,
      configStore = sessionPreferences,
      connectivityObserver = connectivityObserver,
    )
  }

  val animeDocMappingStore: AnimeDocMappingStore by lazy {
    AnimeDocMappingStore(storageFile = File(application.filesDir, "animedoc_mappings.json"))
  }

  val animeDocClient: AnimeDocClient by lazy {
    AnimeDocClient(
      okHttpClient = okHttpClient,
      supabaseAnonKey = if (supabaseBridge.isConfigured) BuildConfig.SUPABASE_ANON_KEY.trim() else "",
      configStore = sessionPreferences,
    )
  }

  val animeDocVideoProvider: AnimeDocVideoProvider by lazy {
    val defaultProxyUrl =
      supabaseBridge.baseUrl?.takeIf { it.isNotBlank() }?.let { "$it/functions/v1/animedoc-proxy" }.orEmpty()
    AnimeDocVideoProvider(
      client = animeDocClient,
      mappingStore = animeDocMappingStore,
      animeDao = database.animeDao(),
      configStore = sessionPreferences,
      connectivityObserver = connectivityObserver,
      defaultBackendProxyUrl = defaultProxyUrl,
    )
  }

  val addonProtocolClient: AddonProtocolClient by lazy {
    AddonProtocolClient(okHttpClient = okHttpClient)
  }

  val managedAddonVideoProvider: ManagedAddonVideoProvider by lazy {
    ManagedAddonVideoProvider(
      client = addonProtocolClient,
      animeDao = database.animeDao(),
      configStore = sessionPreferences,
      connectivityObserver = connectivityObserver,
    )
  }

  val videoProviderRegistry: VideoProviderRegistry by lazy {
    VideoProviderRegistry(
      providers =
        listOf(
          LocalDownloadVideoProvider(database.downloadDao()),
          SupabaseCatalogVideoProvider(database.videoSourceDao()),
          OfficialEmbedVideoProvider(database.videoSourceDao()),
          managedAddonVideoProvider,
          sylnVideoProvider,
          animeDocVideoProvider,
          anivexaVideoProvider,
        )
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
      followedAnimeDao = database.followedAnimeDao(),
      firebaseProfileSync = firebaseProfileSync,
    )
  }

  val communityRepository: CommunityRepository by lazy {
    CommunityRepository(
      communityDao = database.communityDao(),
      profileDao = database.profileDao(),
      minPostIntervalMs = 5_000L,
    )
  }

  val sourceHealthChecker: SourceHealthChecker by lazy {
    SourceHealthChecker(okHttpClient = okHttpClient)
  }

  val sourceHealthRepository: SourceHealthRepository by lazy {
    SourceHealthRepository(
      sourceHealthDao = database.sourceHealthDao(),
      episodeIssueReportDao = database.episodeIssueReportDao(),
      videoSourceDao = database.videoSourceDao(),
      animeDao = database.animeDao(),
      profileDao = database.profileDao(),
      healthChecker = sourceHealthChecker,
      appSettingsDao = database.appSettingsDao(),
      auditLogDao = database.auditLogDao(),
      supabaseBridge = supabaseBridge,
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
      auditLogDao = database.auditLogDao(),
      syncLogDao = database.syncLogDao(),
      supabaseBridge = supabaseBridge,
      database = database,
      sourceHealthDao = database.sourceHealthDao(),
      episodeIssueReportDao = database.episodeIssueReportDao(),
    )
  }

  val recommendationProvider: RecommendationProvider by lazy {
    PersonalizedRecommendationEngine(
      animeDao = database.animeDao(),
      userActivityDao = database.userActivityDao(),
    )
  }
}
