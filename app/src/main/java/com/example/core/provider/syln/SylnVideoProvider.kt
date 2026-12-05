package com.example.core.provider.syln

import com.example.core.player.ResolvedVideoSource
import com.example.core.player.VideoProvider
import com.example.data.local.SourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

interface SylnConfigStore {
  val sylnConfig: Flow<SylnLocalPrefs>

  suspend fun setSylnEnabled(enabled: Boolean)

  suspend fun setSylnStrictAniListMatch(strict: Boolean)

  suspend fun recordSylnCheckResult(
    checkedAtMs: Long,
    statusCodeLabel: String,
    diagnosticMessageAr: String,
  )
}

/**
 * Isolated, independently switchable VideoProvider scaffold for Syln.dev.
 *
 * Design guarantees:
 * 1. Disabled by default and strictly gated by [capabilities.canResolvePlayableSources()].
 * 2. When unverified or disabled, [resolveSources] immediately returns emptyList() so
 *    AniList/Jikan, local downloads, Supabase sources, and official embeds are never disrupted.
 * 3. No invented endpoints, JSON fields, quotas, or unauthorized stream extraction.
 */
class SylnVideoProvider(
  private val healthClient: SylnHealthClient,
  private val configStore: SylnConfigStore? = null,
  val capabilities: SylnProviderCapabilities = SylnProviderCapabilities(),
) : VideoProvider {

  override val providerId: String = PROVIDER_ID

  override val displayName: String =
    if (capabilities.canResolvePlayableSources()) "Syln.dev"
    else "Syln.dev (غير موثّق)"

  override val supportedFormats: Set<SourceType> =
    buildSet {
      if (capabilities.supportsDirectStream) {
        add(SourceType.DIRECT_MP4)
        add(SourceType.HLS_M3U8)
      }
      if (capabilities.supportsOfficialEmbed) {
        add(SourceType.OFFICIAL_EMBED)
      }
    }

  val snapshotFlow: Flow<SylnProviderSnapshot> =
    (configStore?.sylnConfig ?: flowOf(SylnLocalPrefs())).map { prefs ->
      SylnProviderSnapshot(
        prefs = prefs,
        capabilities = capabilities,
        hasConfiguredBaseUrl = healthClient.hasConfiguredBaseUrl(),
        hasConfiguredApiKey = healthClient.hasConfiguredApiKey(),
      )
    }

  override suspend fun resolveSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<ResolvedVideoSource> {
    val prefs = configStore?.sylnConfig?.first() ?: SylnLocalPrefs()
    if (!prefs.enabled || !capabilities.canResolvePlayableSources()) {
      return emptyList()
    }
    // Intentionally returns empty until verified Syln.dev endpoints and usage rights exist.
    return emptyList()
  }

  suspend fun verifyMatchSafely(
    criteria: SylnMatchCriteria,
    candidate: SylnCandidateMatch?,
  ): SylnMatchDecision {
    val prefs = configStore?.sylnConfig?.first() ?: SylnLocalPrefs()
    return SylnSafeMatcher.verifyMatch(
      criteria = criteria,
      candidate = candidate,
      strictAniListMatchOnly = prefs.strictAniListMatchOnly,
      capabilities = capabilities,
    )
  }

  suspend fun runConnectionCheck(): SylnConnectionTestResult {
    val result = healthClient.testConnection(capabilities)
    configStore?.recordSylnCheckResult(
      checkedAtMs = result.checkedAtMs,
      statusCodeLabel = result.statusCodeLabel,
      diagnosticMessageAr = result.diagnosticMessageAr,
    )
    return result
  }

  suspend fun setEnabled(enabled: Boolean) {
    configStore?.setSylnEnabled(enabled)
  }

  suspend fun setStrictAniListMatch(strict: Boolean) {
    configStore?.setSylnStrictAniListMatch(strict)
  }

  companion object {
    const val PROVIDER_ID = "syln"
  }
}
