package com.example.core.player

import android.net.Uri
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadStatus
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceDao
import com.example.data.local.VideoSourceEntity
import java.io.File

data class ExternalSubtitleTrack(
  val url: String,
  val language: String,
  val label: String,
  val mimeType: String,
)

data class ResolvedVideoSource(
  val source: VideoSourceEntity,
  val playbackUri: String,
  val isLocalOffline: Boolean,
  val providerId: String,
  val providerDisplayName: String,
  val externalSubtitles: List<ExternalSubtitleTrack> = emptyList(),
  val playbackHeaders: Map<String, String> = emptyMap(),
  val explicitMimeType: String? = null,
)

data class PlaybackPreferenceContext(
  val preferredSubtitleLang: String = "AR",
  val preferredQuality: String = "AUTO",
  val dataSaver: Boolean = false,
  val isOnline: Boolean = true,
  val preferredProviderKey: String? = null,
  val preferredTrack: String? = null,
  val preferredProviderEpisodeId: String? = null,
)

interface VideoProvider {
  val providerId: String
  val displayName: String
  val supportedFormats: Set<SourceType>

  suspend fun resolveSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<ResolvedVideoSource>

  fun isPlayable(source: VideoSourceEntity, nowMs: Long = System.currentTimeMillis()): Boolean {
    val status = SourceStatus.entries.firstOrNull { it.name == source.status } ?: return false
    if (!status.isPlayable()) return false
    val exp = source.expiresAt
    if (exp != null && exp > 0L && exp < nowMs) return false
    return true
  }
}

class LocalDownloadVideoProvider(
  private val downloadDao: DownloadDao,
) : VideoProvider {
  override val providerId: String = "local_offline"
  override val displayName: String = "Downloaded Offline"
  override val supportedFormats: Set<SourceType> = setOf(SourceType.DIRECT_MP4)

  override suspend fun resolveSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<ResolvedVideoSource> {
    val dl = downloadDao.getDownloadForEpisode(animeId, seasonNumber, episodeNumber) ?: return emptyList()
    if (dl.status != DownloadStatus.COMPLETED.name) return emptyList()
    val file = File(dl.localFilePath)
    if (!file.exists() || file.length() <= 0L) return emptyList()
    val offlineEntity =
      VideoSourceEntity(
        id = "offline_${dl.id}",
        animeId = dl.animeId,
        seasonNumber = dl.seasonNumber,
        episodeNumber = dl.episodeNumber,
        sourceName = "Offline • Downloaded Copy",
        sourceType = SourceType.DIRECT_MP4.name,
        url = Uri.fromFile(file).toString(),
        language = "JA",
        subtitleLanguage = "AR",
        quality = "Offline",
        status = SourceStatus.AVAILABLE.name,
        isPrimary = false,
        priorityOrder = -1,
        providerId = providerId,
      )
    return listOf(
      ResolvedVideoSource(
        source = offlineEntity,
        playbackUri = Uri.fromFile(file).toString(),
        isLocalOffline = true,
        providerId = providerId,
        providerDisplayName = displayName,
      )
    )
  }
}

class SupabaseCatalogVideoProvider(
  private val videoSourceDao: VideoSourceDao,
) : VideoProvider {
  override val providerId: String = "supabase"
  override val displayName: String = "Authorized Direct Stream"
  override val supportedFormats: Set<SourceType> =
    setOf(SourceType.DIRECT_MP4, SourceType.HLS_M3U8, SourceType.DASH_MPD)

  override suspend fun resolveSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<ResolvedVideoSource> {
    val now = System.currentTimeMillis()
    return videoSourceDao
      .getSourcesForEpisode(animeId, seasonNumber, episodeNumber)
      .filter { src ->
        val type = SourceType.entries.firstOrNull { it.name == src.sourceType }
        type in supportedFormats &&
          isPlayable(src, now) &&
          UrlSafetyValidator.isSafeHttpsUrl(src.url)
      }
      .map { src ->
        ResolvedVideoSource(
          source = src,
          playbackUri = src.url,
          isLocalOffline = false,
          providerId = src.providerId.ifBlank { providerId },
          providerDisplayName = src.sourceName,
        )
      }
  }
}

class OfficialEmbedVideoProvider(
  private val videoSourceDao: VideoSourceDao,
) : VideoProvider {
  override val providerId: String = "official_embed"
  override val displayName: String = "Official Partner Embed"
  override val supportedFormats: Set<SourceType> = setOf(SourceType.OFFICIAL_EMBED)

  override suspend fun resolveSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
  ): List<ResolvedVideoSource> {
    val now = System.currentTimeMillis()
    return videoSourceDao
      .getSourcesForEpisode(animeId, seasonNumber, episodeNumber)
      .filter { src ->
        src.sourceType == SourceType.OFFICIAL_EMBED.name &&
          isPlayable(src, now) &&
          UrlSafetyValidator.isSafeHttpsUrl(src.url)
      }
      .map { src ->
        ResolvedVideoSource(
          source = src,
          playbackUri = src.url,
          isLocalOffline = false,
          providerId = providerId,
          providerDisplayName = src.sourceName,
        )
      }
  }
}

class VideoProviderRegistry(
  private val providers: List<VideoProvider>,
) {
  suspend fun resolveRankedSources(
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    prefs: PlaybackPreferenceContext = PlaybackPreferenceContext(),
  ): List<ResolvedVideoSource> {
    val prefKey = prefs.preferredProviderKey?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    val explicitNonAnimeDocProvider =
      prefKey != null && prefKey != com.example.core.provider.animedoc.AnimeDocVideoProvider.PROVIDER_ID

    val addonProvider =
      providers.filterIsInstance<com.example.core.provider.addons.ManagedAddonVideoProvider>()
        .firstOrNull()

    val allResolved =
      providers.flatMap { provider ->
        when (provider) {
          is com.example.core.provider.addons.ManagedAddonVideoProvider -> {
            provider.resolveSourcesWithPreferredSubtitles(
              animeId = animeId,
              seasonNumber = seasonNumber,
              episodeNumber = episodeNumber,
              preferredSubtitleLang = prefs.preferredSubtitleLang,
            )
          }
          is com.example.core.provider.animedoc.AnimeDocVideoProvider -> {
            // Respect AnimeDoc 20 req/day quota: skip AnimeDoc lookup if caller explicitly picked an Anivexa sub-provider
            if (explicitNonAnimeDocProvider) {
              emptyList()
            } else {
              provider.resolveSourcesForEpisode(
                animeId = animeId,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                allowAutoDiscoverySearch = true,
              )
            }
          }
          is com.example.core.provider.anivexa.AnivexaVideoProvider -> {
            if (prefKey != null || !prefs.preferredTrack.isNullOrBlank() || !prefs.preferredProviderEpisodeId.isNullOrBlank()) {
              provider.resolveSourcesForPlayback(
                animeId = animeId,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                preferredProviderKey = prefKey,
                preferredTrack = prefs.preferredTrack,
                directProviderEpisodeId = prefs.preferredProviderEpisodeId,
              )
            } else {
              provider.resolveSources(animeId, seasonNumber, episodeNumber)
            }
          }
          else -> provider.resolveSources(animeId, seasonNumber, episodeNumber)
        }
      }

    // Automatically enrich non-embed sources with OpenSubtitles v3 tracks when none were attached yet
    val sharedOpenSubtitles: List<ExternalSubtitleTrack> =
      if (addonProvider != null && allResolved.any { !it.isLocalOffline && it.source.sourceType != SourceType.OFFICIAL_EMBED.name && it.externalSubtitles.isEmpty() }) {
        runCatching {
          addonProvider.resolveSubtitlesForAnime(
            animeId = animeId,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            preferredSubtitleLang = prefs.preferredSubtitleLang,
          )
        }.getOrDefault(emptyList())
      } else {
        emptyList()
      }

    return allResolved
      .distinctBy { it.source.id }
      .distinctBy { it.playbackUri.trim().ifBlank { it.source.id } }
      .map { item ->
        val sanitizedName = com.example.core.provider.addons.AddonDisplayMasker.sanitizeViewerLabel(item.source.sourceName)
        val sanitizedDisplay = com.example.core.provider.addons.AddonDisplayMasker.sanitizeViewerLabel(item.providerDisplayName)
        val mergedSubs =
          if (sharedOpenSubtitles.isNotEmpty() &&
            !item.isLocalOffline &&
            item.source.sourceType != SourceType.OFFICIAL_EMBED.name
          ) {
            (item.externalSubtitles + sharedOpenSubtitles).distinctBy { it.url }
          } else {
            item.externalSubtitles
          }
        item.copy(
          source = item.source.copy(sourceName = sanitizedName),
          providerDisplayName = sanitizedDisplay,
          externalSubtitles = mergedSubs,
        )
      }
      .sortedByDescending { item ->
        scoreSource(item, prefs)
      }
  }

  fun pickFailoverCandidate(
    rankedSources: List<ResolvedVideoSource>,
    failedSourceIds: Set<String>,
  ): ResolvedVideoSource? =
    rankedSources.firstOrNull { it.source.id !in failedSourceIds }

  private fun scoreSource(item: ResolvedVideoSource, prefs: PlaybackPreferenceContext): Int {
    var score = 0
    if (item.isLocalOffline) {
      // If offline, strongly prioritize downloaded local copy; if online, still keep accessible near top
      score += if (!prefs.isOnline) 10_000 else 150
    }
    val prefKey = prefs.preferredProviderKey?.lowercase()
    if (!prefKey.isNullOrBlank()) {
      if (prefKey == item.providerId.lowercase() ||
        item.source.id.startsWith("anivexa_${prefKey}_")
      ) {
        score += 1200
      }
    }
    if (!prefs.preferredTrack.isNullOrBlank() &&
      item.source.id.contains("_${prefs.preferredTrack.lowercase()}_")
    ) {
      score += 200
    }
    if (item.source.isPrimary) score += 500
    if (item.source.subtitleLanguage.equals(prefs.preferredSubtitleLang, ignoreCase = true)) {
      score += 120
    }
    if (prefs.dataSaver) {
      if (item.source.quality.contains("480") || item.source.quality.contains("720")) score += 80
    } else if (prefs.preferredQuality != "AUTO") {
      if (item.source.quality.equals(prefs.preferredQuality, ignoreCase = true)) score += 90
    }
    // Strongly prefer native direct/HLS/DASH over web embed
    if (item.source.sourceType != SourceType.OFFICIAL_EMBED.name) score += 450
    if (item.playbackUri.contains("&error", ignoreCase = true)) score -= 1200
    score -= item.source.priorityOrder * 10
    return score
  }
}
