package com.example.core.ads

import android.app.Activity
import android.app.Application
import com.example.data.local.SessionPreferences
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Enforces the 3-episode ad cadence:
 * - Episode 1, 4, 7, 10... -> mandatory ad (cannot skip)
 * - Episode 2, 3, 5, 6, 8, 9... -> shows same ad prompt with Skip button
 */
object EpisodeAdCadence {
  fun shouldRequireMandatoryAd(episodeNumber: Int): Boolean {
    if (episodeNumber <= 1) return true
    return (episodeNumber - 1) % 3 == 0
  }

  fun episodeKey(animeId: Long, seasonNumber: Int, episodeNumber: Int): String =
    "${animeId}_${seasonNumber}_${episodeNumber}"
}

sealed interface AdGateState {
  data object Cleared : AdGateState

  data class PromptRequired(
    val episodeKey: String,
    val episodeNumber: Int,
    val isMandatory: Boolean,
  ) : AdGateState
}

data class AdMonetizationSnapshot(
  val adsEnabled: Boolean = true,
  val interstitialUnitId: String = SessionPreferences.DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID,
  val impressionsCount: Int = 0,
  val skipsCount: Int = 0,
  val isAdLoadedReady: Boolean = false,
)

class AdMonetizationManager(
  private val application: Application,
  private val sessionPreferences: SessionPreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  @Volatile
  private var cachedInterstitialAd: InterstitialAd? = null
  @Volatile
  private var isLoadingAd: Boolean = false

  private val _isAdLoadedReady = MutableStateFlow(false)
  val isAdLoadedReady: StateFlow<Boolean> = _isAdLoadedReady.asStateFlow()

  val adsEnabledFlow: Flow<Boolean> = sessionPreferences.adsEnabled
  val interstitialUnitIdFlow: Flow<String> = sessionPreferences.adMobInterstitialUnitId
  val adImpressionsCountFlow: Flow<Int> = sessionPreferences.adImpressionsCount
  val adSkipsCountFlow: Flow<Int> = sessionPreferences.adSkipsCount

  fun initializeSdkAsync() {
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val enabled = sessionPreferences.adsEnabled.firstOrNull() ?: true
        val unitId =
          sessionPreferences.adMobInterstitialUnitId.firstOrNull()
            ?: SessionPreferences.DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID
        MobileAds.initialize(application) {
          if (enabled) {
            preloadInterstitial(unitId)
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Throwable) {
      }
    }
  }

  fun preloadInterstitial(unitId: String) {
    val cleanUnitId = unitId.trim().ifBlank { SessionPreferences.DEFAULT_ADMOB_INTERSTITIAL_UNIT_ID }
    if (cachedInterstitialAd != null || isLoadingAd) return
    isLoadingAd = true
    scope.launch {
      runCatching {
        val request = AdRequest.Builder().build()
        InterstitialAd.load(
          application,
          cleanUnitId,
          request,
          object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) {
              cachedInterstitialAd = ad
              isLoadingAd = false
              _isAdLoadedReady.value = true
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
              cachedInterstitialAd = null
              isLoadingAd = false
              _isAdLoadedReady.value = false
            }
          },
        )
      }.onFailure {
        cachedInterstitialAd = null
        isLoadingAd = false
        _isAdLoadedReady.value = false
      }
    }
  }

  fun tryShowInterstitial(
    activity: Activity?,
    unitId: String,
    onCompleted: () -> Unit,
    onUnavailable: () -> Unit,
  ): Boolean {
    val ad = cachedInterstitialAd
    if (activity == null || ad == null) {
      preloadInterstitial(unitId)
      onUnavailable()
      return false
    }
    cachedInterstitialAd = null
    _isAdLoadedReady.value = false
    var finished = false
    ad.fullScreenContentCallback =
      object : FullScreenContentCallback() {
        override fun onAdDismissedFullScreenContent() {
          if (!finished) {
            finished = true
            preloadInterstitial(unitId)
            onCompleted()
          }
        }

        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
          if (!finished) {
            finished = true
            preloadInterstitial(unitId)
            onUnavailable()
          }
        }
      }
    return runCatching {
      ad.show(activity)
      true
    }.getOrElse {
      preloadInterstitial(unitId)
      if (!finished) {
        finished = true
        onUnavailable()
      }
      false
    }
  }

  suspend fun recordAdWatched() {
    sessionPreferences.recordAdImpressionCompleted()
  }

  suspend fun recordAdSkipped() {
    sessionPreferences.recordAdSkipped()
  }

  suspend fun setAdsEnabled(enabled: Boolean) {
    sessionPreferences.setAdsEnabled(enabled)
  }

  suspend fun setInterstitialUnitId(unitId: String) {
    cachedInterstitialAd = null
    _isAdLoadedReady.value = false
    sessionPreferences.setAdMobInterstitialUnitId(unitId)
  }

  suspend fun resetInterstitialUnitIdToDefault() {
    cachedInterstitialAd = null
    _isAdLoadedReady.value = false
    sessionPreferences.setAdMobInterstitialUnitId("")
  }
}
