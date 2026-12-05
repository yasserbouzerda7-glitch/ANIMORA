package com.example.data.model

import com.example.core.network.AniListMedia
import com.example.data.local.AnimeEntity

enum class AnimeSort(val aniListValue: String) {
  POPULARITY("POPULARITY_DESC"),
  SCORE("SCORE_DESC"),
  TRENDING("TRENDING_DESC"),
  NEWEST("START_DATE_DESC"),
}

enum class EpisodeLengthFilter {
  ANY,
  SHORT_1_12,
  MEDIUM_13_26,
  LONG_27_PLUS,
}

data class SearchFilter(
  val query: String = "",
  val genre: String? = null,
  val format: String? = null,
  val season: String? = null,
  val year: Int? = null,
  val minScore: Int? = null,
  val status: String? = null,
  val episodeLength: EpisodeLengthFilter = EpisodeLengthFilter.ANY,
  val sort: AnimeSort = AnimeSort.POPULARITY,
)

data class AnimeSummary(
  val id: Long,
  val malId: Long?,
  val title: String,
  val titleNative: String?,
  val coverImageUrl: String?,
  val bannerImageUrl: String?,
  val synopsis: String,
  val format: String,
  val genres: List<String>,
  val season: String?,
  val seasonYear: Int?,
  val episodesCount: Int?,
  val status: String,
  val averageScore: Int,
  val popularity: Int,
  val studio: String?,
  val isFeatured: Boolean = false,
  val trailerUrl: String? = null,
  val trailerSite: String? = null,
  val trailerThumbnailUrl: String? = null,
)

data class CharacterInfo(
  val id: Long,
  val name: String,
  val nativeName: String?,
  val role: String,
  val imageUrl: String?,
)

data class RelatedSeason(
  val relatedAnimeId: Long,
  val relationType: String,
  val title: String,
  val coverImageUrl: String?,
  val format: String?,
  val year: Int?,
  val episodesCount: Int?,
  val averageScore: Int?,
)

data class AnimeDetail(
  val summary: AnimeSummary,
  val characters: List<CharacterInfo>,
  val relatedSeasons: List<RelatedSeason>,
  val similarAnime: List<AnimeSummary>,
)

data class CatalogPage(
  val items: List<AnimeSummary>,
  val currentPage: Int,
  val hasNextPage: Boolean,
)

data class ContinueWatchingItem(
  val anime: AnimeSummary,
  val seasonNumber: Int,
  val episodeNumber: Int,
  val positionMs: Long,
  val durationMs: Long,
  val updatedAt: Long,
) {
  val progressFraction: Float
    get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

  val remainingMs: Long
    get() = if (durationMs > positionMs) durationMs - positionMs else 0L
}

private fun resolveTrailerUrl(site: String?, id: String?): String? {
  val cleanId = id?.trim()?.takeIf { it.isNotBlank() } ?: return null
  return when (site?.lowercase()) {
    "youtube" -> "https://www.youtube.com/watch?v=$cleanId"
    "dailymotion" -> "https://www.dailymotion.com/video/$cleanId"
    else -> null
  }
}

fun AniListMedia.toSummary(isFeatured: Boolean = false): AnimeSummary {
  val bestTitle =
    title?.english?.takeIf { it.isNotBlank() }
      ?: title?.romaji?.takeIf { it.isNotBlank() }
      ?: title?.native
      ?: "Anime #$id"
  val cleanSynopsis =
    description
      ?.replace(Regex("<[^>]*>"), "")
      ?.replace("&quot;", "\"")
      ?.replace("&#039;", "'")
      ?.replace("&amp;", "&")
      ?.trim()
      .orEmpty()
  return AnimeSummary(
    id = id,
    malId = idMal,
    title = bestTitle,
    titleNative = title?.native,
    coverImageUrl = coverImage?.extraLarge ?: coverImage?.large ?: coverImage?.medium,
    bannerImageUrl = bannerImage ?: coverImage?.extraLarge ?: coverImage?.large,
    synopsis = cleanSynopsis,
    format = format ?: "TV",
    genres = genres.orEmpty(),
    season = season,
    seasonYear = seasonYear,
    episodesCount = episodes,
    status = status ?: "FINISHED",
    averageScore = averageScore ?: 0,
    popularity = popularity ?: 0,
    studio = studios?.nodes?.firstOrNull()?.name,
    isFeatured = isFeatured,
    trailerUrl = resolveTrailerUrl(trailer?.site, trailer?.id),
    trailerSite = trailer?.site,
    trailerThumbnailUrl = trailer?.thumbnail,
  )
}

fun AnimeSummary.toEntity(
  existingFeatured: Boolean = isFeatured,
  existingTrailerUrl: String? = null,
  existingTrailerSite: String? = null,
  existingTrailerThumb: String? = null,
): AnimeEntity =
  AnimeEntity(
    id = id,
    malId = malId,
    titleRomaji = title,
    titleEnglish = title,
    titleNative = titleNative,
    coverImageUrl = coverImageUrl,
    bannerImageUrl = bannerImageUrl,
    synopsis = synopsis,
    format = format,
    genresCsv = genres.joinToString(","),
    season = season,
    seasonYear = seasonYear,
    episodesCount = episodesCount,
    status = status,
    averageScore = averageScore,
    popularity = popularity,
    studio = studio,
    isFeatured = existingFeatured,
    updatedAt = System.currentTimeMillis(),
    lastSyncedAt = System.currentTimeMillis(),
    trailerUrl = trailerUrl ?: existingTrailerUrl,
    trailerSite = trailerSite ?: existingTrailerSite,
    trailerThumbnailUrl = trailerThumbnailUrl ?: existingTrailerThumb,
  )

fun AnimeEntity.toSummary(): AnimeSummary =
  AnimeSummary(
    id = id,
    malId = malId,
    title = titleEnglish?.takeIf { it.isNotBlank() } ?: titleRomaji,
    titleNative = titleNative,
    coverImageUrl = coverImageUrl,
    bannerImageUrl = bannerImageUrl ?: coverImageUrl,
    synopsis = synopsis,
    format = format,
    genres = genresCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    season = season,
    seasonYear = seasonYear,
    episodesCount = episodesCount,
    status = status,
    averageScore = averageScore,
    popularity = popularity,
    studio = studio,
    isFeatured = isFeatured,
    trailerUrl = trailerUrl,
    trailerSite = trailerSite,
    trailerThumbnailUrl = trailerThumbnailUrl,
  )
