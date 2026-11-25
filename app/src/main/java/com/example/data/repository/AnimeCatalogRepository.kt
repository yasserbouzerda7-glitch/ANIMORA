package com.example.data.repository

import com.example.core.network.AniListApi
import com.example.core.network.AniListQueries
import com.example.core.network.GraphQlRequest
import com.example.core.network.JikanApi
import com.example.data.local.AnimeDao
import com.example.data.local.AnimeSeasonEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.SeasonAndEpisodeDao
import com.example.data.model.AnimeDetail
import com.example.data.model.AnimeSort
import com.example.data.model.AnimeSummary
import com.example.data.model.CatalogPage
import com.example.data.model.CharacterInfo
import com.example.data.model.EpisodeLengthFilter
import com.example.data.model.RelatedSeason
import com.example.data.model.SearchFilter
import com.example.data.model.toEntity
import com.example.data.model.toSummary
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AnimeCatalogRepository(
  private val aniListApi: AniListApi,
  private val jikanApi: JikanApi,
  private val animeDao: AnimeDao,
  private val seasonAndEpisodeDao: SeasonAndEpisodeDao,
) {
  private data class CachedPage(val page: CatalogPage, val fetchedAt: Long)

  private data class CachedDetail(val detail: AnimeDetail, val fetchedAt: Long)

  private val pageCache = ConcurrentHashMap<String, CachedPage>()
  private val detailCache = ConcurrentHashMap<Long, CachedDetail>()
  private val cacheTtlMs = 15 * 60 * 1000L

  fun observeCachedCatalog(): Flow<List<AnimeSummary>> =
    animeDao.observeAllAnime().map { list -> list.map { it.toSummary() } }

  fun observeFeaturedAnime(): Flow<List<AnimeSummary>> =
    animeDao.observeFeaturedAnime().map { list -> list.map { it.toSummary() } }

  fun observeSeasons(animeId: Long): Flow<List<AnimeSeasonEntity>> =
    seasonAndEpisodeDao.observeSeasons(animeId)

  fun observeEpisodes(animeId: Long): Flow<List<EpisodeEntity>> =
    seasonAndEpisodeDao.observeEpisodes(animeId)

  suspend fun fetchSection(
    key: String,
    filter: SearchFilter,
    page: Int = 1,
    perPage: Int = 15,
    forceRefresh: Boolean = false,
  ): Result<CatalogPage> {
    val cacheKey = "$key:$page:$perPage:${filter.hashCode()}"
    val cached = pageCache[cacheKey]
    if (!forceRefresh && cached != null && System.currentTimeMillis() - cached.fetchedAt < cacheTtlMs) {
      return Result.success(cached.page)
    }

    return runCatching {
      val variables = buildVariables(filter, page, perPage)
      val response =
        aniListApi.queryPage(
          GraphQlRequest(query = AniListQueries.CATALOG_PAGE_QUERY, variables = variables)
        )
      val pageData = response.data?.Page
      val mediaList = pageData?.media.orEmpty()
      val summaries =
        mediaList.map { media ->
          val existing = animeDao.getAnimeById(media.id)
          media.toSummary(isFeatured = existing?.isFeatured ?: false)
        }
      if (summaries.isNotEmpty()) {
        animeDao.upsertAnimeList(summaries.map { it.toEntity(it.isFeatured) })
      }
      val result =
        CatalogPage(
          items = summaries,
          currentPage = pageData?.pageInfo?.currentPage ?: page,
          hasNextPage = pageData?.pageInfo?.hasNextPage ?: false,
        )
      pageCache[cacheKey] = CachedPage(result, System.currentTimeMillis())
      result
    }.recoverCatching { throwable ->
      // Offline / network failure fallback from Room cache
      val fallbackList =
        if (filter.query.isNotBlank()) animeDao.searchCached(filter.query).map { it.toSummary() }
        else emptyList()
      if (fallbackList.isNotEmpty()) {
        CatalogPage(items = fallbackList, currentPage = 1, hasNextPage = false)
      } else {
        throw throwable
      }
    }
  }

  suspend fun fetchCurrentSeason(page: Int = 1, forceRefresh: Boolean = false): Result<CatalogPage> {
    val (season, year) = currentSeasonAndYear()
    return fetchSection(
      key = "seasonal_$season-$year",
      filter = SearchFilter(season = season, year = year, sort = AnimeSort.POPULARITY),
      page = page,
      perPage = 15,
      forceRefresh = forceRefresh,
    )
  }

  data class AiringScheduleItem(
    val id: Long,
    val airingAtSeconds: Long,
    val episodeNumber: Int,
    val anime: AnimeSummary,
  )

  suspend fun fetchAiringSchedule(daysAhead: Int = 7): Result<List<AiringScheduleItem>> =
    runCatching {
      val nowSeconds = (System.currentTimeMillis() / 1000L).toInt()
      val endSeconds = nowSeconds + daysAhead * 86400
      val response =
        aniListApi.queryPage(
          GraphQlRequest(
            query = AniListQueries.AIRING_SCHEDULE_QUERY,
            variables =
              mapOf(
                "page" to 1,
                "perPage" to 36,
                "airingAtGreater" to nowSeconds,
                "airingAtLesser" to endSeconds,
              ),
          )
        )
      val schedules = response.data?.Page?.airingSchedules.orEmpty()
      val items =
        schedules.mapNotNull { entry ->
          val media = entry.media ?: return@mapNotNull null
          AiringScheduleItem(
            id = entry.id ?: (media.id * 1000L + (entry.episode ?: 1)),
            airingAtSeconds = entry.airingAt ?: 0L,
            episodeNumber = entry.episode ?: 1,
            anime = media.toSummary(),
          )
        }
      if (items.isNotEmpty()) {
        animeDao.upsertAnimeList(items.map { it.anime.toEntity() }.distinctBy { it.id })
      }
      items
    }

  suspend fun fetchRandomAnime(): Result<AnimeSummary> =
    runCatching {
      val randomPage = (1..12).random()
      val page =
        fetchSection(
          key = "random_pool_$randomPage",
          filter = SearchFilter(sort = AnimeSort.POPULARITY, minScore = 70),
          page = randomPage,
          perPage = 20,
        ).getOrThrow()
      page.items.randomOrNull() ?: error("No anime available")
    }.recoverCatching {
      val cached = animeDao.searchCached("")
      cached.randomOrNull()?.toSummary() ?: throw it
    }

  suspend fun fetchAnimeDetail(animeId: Long, forceRefresh: Boolean = false): Result<AnimeDetail> {
    val cached = detailCache[animeId]
    if (!forceRefresh && cached != null && System.currentTimeMillis() - cached.fetchedAt < cacheTtlMs) {
      return Result.success(cached.detail)
    }

    return runCatching {
      val response =
        aniListApi.queryDetail(
          GraphQlRequest(
            query = AniListQueries.ANIME_DETAIL_QUERY,
            variables = mapOf("id" to animeId.toInt()),
          )
        )
      val media = response.data?.Media ?: error("Anime not found")
      val existing = animeDao.getAnimeById(media.id)
      val summary = media.toSummary(isFeatured = existing?.isFeatured ?: false)
      animeDao.upsertAnime(summary.toEntity(summary.isFeatured))

      val characters =
        media.characters?.edges.orEmpty().mapNotNull { edge ->
          val node = edge.node ?: return@mapNotNull null
          CharacterInfo(
            id = node.id ?: 0L,
            name = node.name?.full ?: "",
            nativeName = node.name?.native,
            role = edge.role ?: "SUPPORTING",
            imageUrl = node.image?.large ?: node.image?.medium,
          )
        }

      val relatedSeasons =
        media.relations?.edges.orEmpty()
          .filter {
            it.relationType in
              setOf("SEQUEL", "PREQUEL", "SIDE_STORY", "PARENT", "ALTERNATIVE", "SPIN_OFF")
          }
          .mapNotNull { edge ->
            val node = edge.node ?: return@mapNotNull null
            val relTitle = node.title?.english ?: node.title?.romaji ?: node.title?.native ?: ""
            RelatedSeason(
              relatedAnimeId = node.id,
              relationType = edge.relationType ?: "RELATED",
              title = relTitle,
              coverImageUrl = node.coverImage?.large ?: node.coverImage?.medium,
              format = node.format,
              year = node.seasonYear,
              episodesCount = node.episodes,
              averageScore = node.averageScore,
            )
          }

      if (relatedSeasons.isNotEmpty()) {
        seasonAndEpisodeDao.upsertSeasons(
          relatedSeasons.mapIndexed { idx, rel ->
            AnimeSeasonEntity(
              id = "${animeId}_${rel.relatedAnimeId}",
              animeId = animeId,
              relatedAnimeId = rel.relatedAnimeId,
              relationType = rel.relationType,
              seasonLabel = rel.title,
              coverImageUrl = rel.coverImageUrl,
              sortOrder = idx + 1,
              releaseYear = rel.year,
            )
          }
        )
      }

      val similar =
        media.recommendations?.nodes.orEmpty().mapNotNull { it.mediaRecommendation?.toSummary() }
      if (similar.isNotEmpty()) {
        animeDao.upsertAnimeList(similar.map { it.toEntity() })
      }

      // Sync real episode metadata from Jikan & AniList streamingEpisodes
      syncRealEpisodes(
        animeId = animeId,
        malId = media.idMal,
        totalEpisodes = media.episodes,
        durationMinutes = media.duration ?: 24,
        coverFallback = summary.bannerImageUrl ?: summary.coverImageUrl,
        streamingEpisodes = media.streamingEpisodes.orEmpty(),
      )

      val detail =
        AnimeDetail(
          summary = summary,
          characters = characters,
          relatedSeasons = relatedSeasons,
          similarAnime = similar,
        )
      detailCache[animeId] = CachedDetail(detail, System.currentTimeMillis())
      detail
    }.recoverCatching { err ->
      val local = animeDao.getAnimeById(animeId) ?: throw err
      AnimeDetail(
        summary = local.toSummary(),
        characters = emptyList(),
        relatedSeasons = emptyList(),
        similarAnime = emptyList(),
      )
    }
  }

  private suspend fun syncRealEpisodes(
    animeId: Long,
    malId: Long?,
    totalEpisodes: Int?,
    durationMinutes: Int,
    coverFallback: String?,
    streamingEpisodes: List<com.example.core.network.AniListStreamingEpisode>,
  ) {
    val existingEpisodes = seasonAndEpisodeDao.getEpisodes(animeId)
    val thumbMap = mutableMapOf<Int, String?>()

    // Extract thumbnails from AniList streamingEpisodes if available
    streamingEpisodes.forEachIndexed { idx, ep ->
      val parsedNum =
        Regex("Episode\\s+(\\d+)", RegexOption.IGNORE_CASE)
          .find(ep.title.orEmpty())
          ?.groupValues
          ?.getOrNull(1)
          ?.toIntOrNull()
          ?: (idx + 1)
      if (!ep.thumbnail.isNullOrBlank()) {
        thumbMap[parsedNum] = ep.thumbnail
      }
    }

    val collected = mutableListOf<EpisodeEntity>()
    if (malId != null) {
      runCatching {
        val jikanThumbs = jikanApi.getEpisodeThumbnails(malId, page = 1).data
        jikanThumbs.forEach { vid ->
          val num = vid.mal_id ?: return@forEach
          val img = vid.images?.jpg?.image_url
          if (!img.isNullOrBlank()) thumbMap[num] = img
        }
      }
      runCatching {
        val jikanEpisodes = jikanApi.getAnimeEpisodes(malId, page = 1).data
        jikanEpisodes.forEach { ep ->
          val title =
            ep.title?.takeIf { it.isNotBlank() }
              ?: ep.title_romanji?.takeIf { it.isNotBlank() }
              ?: ep.title_japanese
          collected.add(
            EpisodeEntity(
              id = "${animeId}_1_${ep.mal_id}",
              animeId = animeId,
              seasonNumber = 1,
              episodeNumber = ep.mal_id,
              title = title,
              thumbnailUrl = thumbMap[ep.mal_id] ?: coverFallback,
              durationSeconds = durationMinutes * 60,
              airDate = ep.aired?.take(10),
              isFiller = ep.filler == true,
            )
          )
        }
      }
    }

    // Only build numbered placeholders for known aired/announced episode count when Jikan returned none
    if (collected.isEmpty() && existingEpisodes.isEmpty() && totalEpisodes != null && totalEpisodes > 0) {
      val cappedCount = totalEpisodes.coerceAtMost(100)
      for (epNum in 1..cappedCount) {
        val streamEp = streamingEpisodes.getOrNull(epNum - 1)
        collected.add(
          EpisodeEntity(
            id = "${animeId}_1_$epNum",
            animeId = animeId,
            seasonNumber = 1,
            episodeNumber = epNum,
            title = streamEp?.title,
            thumbnailUrl = thumbMap[epNum] ?: coverFallback,
            durationSeconds = durationMinutes * 60,
          )
        )
      }
    }

    if (collected.isNotEmpty()) {
      seasonAndEpisodeDao.upsertEpisodes(collected)
    }
  }

  private fun buildVariables(filter: SearchFilter, page: Int, perPage: Int): Map<String, Any?> {
    val map = mutableMapOf<String, Any?>(
      "page" to page,
      "perPage" to perPage,
      "sort" to listOf(filter.sort.aniListValue),
    )
    if (filter.query.isNotBlank()) map["search"] = filter.query.trim()
    if (!filter.genre.isNullOrBlank()) map["genre"] = filter.genre
    if (!filter.format.isNullOrBlank()) map["format"] = filter.format
    if (!filter.season.isNullOrBlank()) map["season"] = filter.season
    if (filter.year != null) map["seasonYear"] = filter.year
    if (!filter.status.isNullOrBlank()) map["status"] = filter.status
    if (filter.minScore != null && filter.minScore > 0) {
      map["averageScoreGreater"] = filter.minScore - 1
    }
    when (filter.episodeLength) {
      EpisodeLengthFilter.SHORT_1_12 -> {
        map["episodesLesser"] = 13
      }
      EpisodeLengthFilter.MEDIUM_13_26 -> {
        map["episodesGreater"] = 12
        map["episodesLesser"] = 27
      }
      EpisodeLengthFilter.LONG_27_PLUS -> {
        map["episodesGreater"] = 26
      }
      EpisodeLengthFilter.ANY -> Unit
    }
    return map
  }

  private fun currentSeasonAndYear(): Pair<String, Int> {
    val cal = Calendar.getInstance()
    val month = cal.get(Calendar.MONTH) + 1
    val year = cal.get(Calendar.YEAR)
    val season =
      when (month) {
        in 1..3 -> "WINTER"
        in 4..6 -> "SPRING"
        in 7..9 -> "SUMMER"
        else -> "FALL"
      }
    return season to year
  }
}
