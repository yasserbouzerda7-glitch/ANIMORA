package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.network.AniListApi
import com.example.core.network.AniListQueries
import com.example.core.network.GraphQlRequest
import com.example.core.network.JikanApi
import com.example.data.local.AnimeDao
import com.example.data.local.AnimeDetailCacheDao
import com.example.data.local.AnimeDetailCacheEntity
import com.example.data.local.AnimeSeasonEntity
import com.example.data.local.AnimoraDatabase
import com.example.data.local.EpisodeEntity
import com.example.data.local.ManagedSeasonEntity
import com.example.data.local.SearchHistoryDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SeasonAndEpisodeDao
import com.example.data.local.SyncLogDao
import com.example.data.local.SyncLogEntity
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
import java.io.IOException
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException

class AnimeCatalogRepository(
  private val aniListApi: AniListApi,
  private val jikanApi: JikanApi,
  private val animeDao: AnimeDao,
  private val seasonAndEpisodeDao: SeasonAndEpisodeDao,
  private val searchHistoryDao: SearchHistoryDao? = null,
  private val syncLogDao: SyncLogDao? = null,
  private val animeDetailCacheDao: AnimeDetailCacheDao? = null,
  private val database: AnimoraDatabase? = null,
) {
  private data class CachedPage(val page: CatalogPage, val fetchedAt: Long)

  private data class CachedDetail(val detail: AnimeDetail, val fetchedAt: Long)

  sealed interface DetailSyncResult {
    data class Fresh(val detail: AnimeDetail) : DetailSyncResult

    data class CachedFallback(val detail: AnimeDetail, val cause: Throwable) : DetailSyncResult

    data class Failed(val cause: Throwable) : DetailSyncResult
  }

  private val pageCache = ConcurrentHashMap<String, CachedPage>()
  private val detailCache = ConcurrentHashMap<Long, CachedDetail>()
  private val inFlightSections = ConcurrentHashMap<String, CompletableDeferred<Result<CatalogPage>>>()
  private val inFlightDetails = ConcurrentHashMap<Long, CompletableDeferred<DetailSyncResult>>()
  private val inFlightEpisodeSyncs = ConcurrentHashMap<Long, Job>()
  private val backgroundSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val cacheTtlMs = 15 * 60 * 1000L

  fun observeCachedCatalog(): Flow<List<AnimeSummary>> =
    animeDao.observeAllAnime().map { list -> list.map { it.toSummary() } }

  fun observeFeaturedAnime(): Flow<List<AnimeSummary>> =
    animeDao.observeFeaturedAnime().map { list -> list.map { it.toSummary() } }

  fun observeSeasons(animeId: Long): Flow<List<AnimeSeasonEntity>> =
    seasonAndEpisodeDao.observeSeasons(animeId)

  fun observeManagedSeasons(animeId: Long): Flow<List<ManagedSeasonEntity>> =
    seasonAndEpisodeDao.observeManagedSeasons(animeId)

  fun observeAllManagedSeasons(): Flow<List<ManagedSeasonEntity>> =
    seasonAndEpisodeDao.observeAllManagedSeasons()

  fun observeAllEpisodes(): Flow<List<EpisodeEntity>> =
    seasonAndEpisodeDao.observeAllEpisodes()

  fun observeEpisodes(animeId: Long): Flow<List<EpisodeEntity>> =
    seasonAndEpisodeDao.observeEpisodes(animeId)

  suspend fun getCachedHomeSnapshot(limit: Int = 40): List<AnimeSummary> =
    withContext(Dispatchers.IO) { animeDao.getTopAnimeLimited(limit).map { it.toSummary() } }

  fun observeSearchHistory(): Flow<List<String>> =
    searchHistoryDao?.observeHistory()?.map { list -> list.map { it.query } } ?: flowOf(emptyList())

  suspend fun recordSearchQuery(query: String) {
    val clean = query.trim()
    if (clean.length < 2) return
    searchHistoryDao?.upsertQuery(SearchHistoryEntity(query = clean))
  }

  suspend fun deleteSearchQuery(query: String) {
    searchHistoryDao?.deleteQuery(query)
  }

  suspend fun clearSearchHistory() {
    searchHistoryDao?.clearAll()
  }

  fun observeSyncLogs(): Flow<List<SyncLogEntity>> =
    syncLogDao?.observeSyncLogs() ?: flowOf(emptyList())

  private suspend fun <T> withRetry(
    maxAttempts: Int = 3,
    initialDelayMs: Long = 500L,
    block: suspend () -> T,
  ): T {
    var attempt = 0
    var currentDelay = initialDelayMs
    while (true) {
      try {
        return block()
      } catch (e: Throwable) {
        attempt++
        val retryAfterMs =
          if (e is HttpException && e.code() == 429) {
            (e.response()?.headers()?.get("Retry-After")?.toLongOrNull() ?: 2L) * 1000L
          } else null
        val isRetryable =
          e is IOException || (e is HttpException && (e.code() == 429 || e.code() >= 500))
        if (!isRetryable || attempt >= maxAttempts) {
          throw e
        }
        delay((retryAfterMs ?: currentDelay).coerceAtMost(8000L))
        currentDelay *= 2
      }
    }
  }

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

    inFlightSections[cacheKey]?.let { existing ->
      return existing.await()
    }

    val deferred = CompletableDeferred<Result<CatalogPage>>()
    val prev = inFlightSections.putIfAbsent(cacheKey, deferred)
    if (prev != null) {
      return prev.await()
    }

    val result =
      withContext(Dispatchers.IO) {
        runCatching {
          val variables = buildVariables(filter, page, perPage)
          val response =
            withRetry {
              aniListApi.queryPage(
                GraphQlRequest(query = AniListQueries.CATALOG_PAGE_QUERY, variables = variables)
              )
            }
          val pageData = response.data?.Page
          val mediaList = pageData?.media.orEmpty()
          val existingById =
            if (mediaList.isEmpty()) emptyMap()
            else animeDao.getAnimeByIds(mediaList.map { it.id }).associateBy { it.id }

          val summaries =
            mediaList.map { media ->
              val existing = existingById[media.id]
              media.toSummary(isFeatured = existing?.isFeatured ?: false)
            }
          if (summaries.isNotEmpty()) {
            val entities =
              summaries.map { summary ->
                val existing = existingById[summary.id]
                summary.toEntity(
                  existingFeatured = existing?.isFeatured ?: summary.isFeatured,
                  existingTrailerUrl = existing?.trailerUrl,
                  existingTrailerSite = existing?.trailerSite,
                  existingTrailerThumb = existing?.trailerThumbnailUrl,
                )
              }
            animeDao.upsertAnimeList(entities)
          }
          val catalogPage =
            CatalogPage(
              items = summaries,
              currentPage = pageData?.pageInfo?.currentPage ?: page,
              hasNextPage = pageData?.pageInfo?.hasNextPage ?: false,
            )
          pageCache[cacheKey] = CachedPage(catalogPage, System.currentTimeMillis())
          catalogPage
        }.recoverCatching { throwable ->
          val fallbackList = filterCachedOffline(filter)
          if (fallbackList.isNotEmpty()) {
            CatalogPage(items = fallbackList, currentPage = 1, hasNextPage = false)
          } else {
            throw throwable
          }
        }
      }

    inFlightSections.remove(cacheKey)
    deferred.complete(result)
    return result
  }

  suspend fun filterCachedOffline(filter: SearchFilter): List<AnimeSummary> {
    val allCached = animeDao.getAllAnimeOnce()
    if (allCached.isEmpty()) return emptyList()
    val q = filter.query.trim().lowercase()
    val filtered =
      allCached.filter { item ->
        val matchesQuery =
          q.isBlank() ||
            item.titleRomaji.lowercase().contains(q) ||
            (item.titleEnglish?.lowercase()?.contains(q) == true) ||
            (item.titleNative?.lowercase()?.contains(q) == true) ||
            item.genresCsv.lowercase().contains(q)
        val matchesGenre =
          filter.genre.isNullOrBlank() ||
            item.genresCsv.split(",").any { it.trim().equals(filter.genre, ignoreCase = true) }
        val matchesFormat =
          filter.format.isNullOrBlank() || item.format.equals(filter.format, ignoreCase = true)
        val matchesSeason =
          filter.season.isNullOrBlank() || item.season.equals(filter.season, ignoreCase = true)
        val matchesYear = filter.year == null || item.seasonYear == filter.year
        val matchesStatus =
          filter.status.isNullOrBlank() || item.status.equals(filter.status, ignoreCase = true)
        val matchesScore = filter.minScore == null || item.averageScore >= filter.minScore
        val matchesLen =
          when (filter.episodeLength) {
            EpisodeLengthFilter.ANY -> true
            EpisodeLengthFilter.SHORT_1_12 -> (item.episodesCount ?: 0) in 1..12
            EpisodeLengthFilter.MEDIUM_13_26 -> (item.episodesCount ?: 0) in 13..26
            EpisodeLengthFilter.LONG_27_PLUS -> (item.episodesCount ?: 0) >= 27
          }
        matchesQuery &&
          matchesGenre &&
          matchesFormat &&
          matchesSeason &&
          matchesYear &&
          matchesStatus &&
          matchesScore &&
          matchesLen
      }
    val sorted =
      when (filter.sort) {
        AnimeSort.POPULARITY -> filtered.sortedByDescending { it.popularity }
        AnimeSort.SCORE -> filtered.sortedByDescending { it.averageScore }
        AnimeSort.NEWEST -> filtered.sortedByDescending { it.seasonYear ?: 0 }
        AnimeSort.TRENDING ->
          filtered.sortedByDescending {
            (if (it.status == "RELEASING") 1_000_000 else 0) + it.popularity
          }
      }
    return sorted.take(60).map { it.toSummary() }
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
      val startSeconds = nowSeconds - 86400
      val endSeconds = nowSeconds + daysAhead * 86400
      val response =
        withRetry {
          aniListApi.queryPage(
            GraphQlRequest(
              query = AniListQueries.AIRING_SCHEDULE_QUERY,
              variables =
                mapOf(
                  "page" to 1,
                  "perPage" to 50,
                  "airingAtGreater" to startSeconds,
                  "airingAtLesser" to endSeconds,
                ),
            )
          )
        }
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

  suspend fun fetchRecentReleases(limit: Int = 16): Result<List<AiringScheduleItem>> =
    runCatching {
      val nowSeconds = (System.currentTimeMillis() / 1000L).toInt()
      val pastWindow = nowSeconds - 5 * 86400
      val response =
        withRetry {
          aniListApi.queryPage(
            GraphQlRequest(
              query = AniListQueries.AIRING_SCHEDULE_QUERY,
              variables =
                mapOf(
                  "page" to 1,
                  "perPage" to limit,
                  "airingAtGreater" to pastWindow,
                  "airingAtLesser" to nowSeconds,
                ),
            )
          )
        }
      val schedules = response.data?.Page?.airingSchedules.orEmpty()
      val items =
        schedules
          .mapNotNull { entry ->
            val media = entry.media ?: return@mapNotNull null
            AiringScheduleItem(
              id = entry.id ?: (media.id * 1000L + (entry.episode ?: 1)),
              airingAtSeconds = entry.airingAt ?: 0L,
              episodeNumber = entry.episode ?: 1,
              anime = media.toSummary(),
            )
          }
          .sortedByDescending { it.airingAtSeconds }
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

  suspend fun getCachedAnimeDetail(animeId: Long): AnimeDetail? =
    withContext(Dispatchers.IO) {
      detailCache[animeId]?.detail?.let { return@withContext it }
      val local = animeDao.getAnimeById(animeId) ?: return@withContext null
      buildLocalDetailFromRoom(local.toSummary(), animeId)
    }

  suspend fun fetchAnimeDetail(
    animeId: Long,
    forceRefresh: Boolean = false,
    syncEpisodesInline: Boolean = false,
  ): Result<AnimeDetail> =
    when (val status = fetchAnimeDetailWithStatus(animeId, forceRefresh, syncEpisodesInline)) {
      is DetailSyncResult.Fresh -> Result.success(status.detail)
      is DetailSyncResult.CachedFallback -> Result.success(status.detail)
      is DetailSyncResult.Failed -> Result.failure(status.cause)
    }

  suspend fun fetchAnimeDetailWithStatus(
    animeId: Long,
    forceRefresh: Boolean = false,
    syncEpisodesInline: Boolean = false,
  ): DetailSyncResult {
    val cached = detailCache[animeId]
    if (!forceRefresh && cached != null && System.currentTimeMillis() - cached.fetchedAt < cacheTtlMs) {
      return DetailSyncResult.Fresh(cached.detail)
    }

    inFlightDetails[animeId]?.let { existing ->
      return existing.await()
    }

    val deferred = CompletableDeferred<DetailSyncResult>()
    val prev = inFlightDetails.putIfAbsent(animeId, deferred)
    if (prev != null) {
      return prev.await()
    }

    val outcome =
      try {
        withContext(Dispatchers.IO) {
          try {
          val response =
            withRetry {
              aniListApi.queryDetail(
                GraphQlRequest(
                  query = AniListQueries.ANIME_DETAIL_QUERY,
                  variables = mapOf("id" to animeId.toInt()),
                )
              )
            }
          val media = response.data?.Media ?: error("Anime not found")
          val existing = animeDao.getAnimeById(media.id)
          val summary = media.toSummary(isFeatured = existing?.isFeatured ?: false)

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

          val similar =
            media.recommendations?.nodes.orEmpty().mapNotNull { it.mediaRecommendation?.toSummary() }

          val persistWork: suspend () -> Unit = {
            animeDao.upsertAnime(
              summary.toEntity(
                existingFeatured = existing?.isFeatured ?: summary.isFeatured,
                existingTrailerUrl = existing?.trailerUrl,
                existingTrailerSite = existing?.trailerSite,
                existingTrailerThumb = existing?.trailerThumbnailUrl,
              )
            )

            if (seasonAndEpisodeDao.getManagedSeason(animeId, 1) == null) {
              seasonAndEpisodeDao.upsertManagedSeason(
                ManagedSeasonEntity(
                  id = "${animeId}_1",
                  animeId = animeId,
                  seasonNumber = 1,
                  title = "الموسم 1",
                  releaseYear = summary.seasonYear,
                  episodeCountHint = summary.episodesCount,
                  coverImageUrl = summary.coverImageUrl,
                  status = summary.status,
                )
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

            if (similar.isNotEmpty()) {
              val existingSim = animeDao.getAnimeByIds(similar.map { it.id }).associateBy { it.id }
              animeDao.upsertAnimeList(
                similar.map { sim ->
                  val prevSim = existingSim[sim.id]
                  sim.toEntity(existingFeatured = prevSim?.isFeatured ?: false)
                }
              )
            }

            animeDetailCacheDao?.upsertDetailCache(
              AnimeDetailCacheEntity(
                animeId = animeId,
                charactersJson = encodeCharactersJson(characters),
                similarIdsCsv = similar.joinToString(",") { it.id.toString() },
                detailFetchedAt = System.currentTimeMillis(),
              )
            )
          }

          if (database != null) {
            database.withTransaction { persistWork() }
          } else {
            persistWork()
          }

          val detail =
            AnimeDetail(
              summary = summary,
              characters = characters,
              relatedSeasons = relatedSeasons,
              similarAnime = similar,
            )
          detailCache[animeId] = CachedDetail(detail, System.currentTimeMillis())

          val streamingEps = media.streamingEpisodes.orEmpty()
          if (syncEpisodesInline) {
            syncRealEpisodes(
              animeId = animeId,
              malId = media.idMal,
              totalEpisodes = media.episodes,
              durationMinutes = media.duration ?: 24,
              coverFallback = summary.bannerImageUrl ?: summary.coverImageUrl,
              streamingEpisodes = streamingEps,
            )
          } else {
            scheduleEpisodeSync(
              animeId = animeId,
              malId = media.idMal,
              totalEpisodes = media.episodes,
              durationMinutes = media.duration ?: 24,
              coverFallback = summary.bannerImageUrl ?: summary.coverImageUrl,
              streamingEpisodes = streamingEps,
            )
          }

            DetailSyncResult.Fresh(detail)
          } catch (ce: CancellationException) {
            throw ce
          } catch (err: Throwable) {
            val local = animeDao.getAnimeById(animeId)
            if (local != null) {
              DetailSyncResult.CachedFallback(buildLocalDetailFromRoom(local.toSummary(), animeId), err)
            } else {
              DetailSyncResult.Failed(err)
            }
          }
        }
      } finally {
        inFlightDetails.remove(animeId)
      }

    deferred.complete(outcome)
    return outcome
  }

  private fun scheduleEpisodeSync(
    animeId: Long,
    malId: Long?,
    totalEpisodes: Int?,
    durationMinutes: Int,
    coverFallback: String?,
    streamingEpisodes: List<com.example.core.network.AniListStreamingEpisode>,
  ) {
    if (inFlightEpisodeSyncs[animeId]?.isActive == true) return
    val job =
      backgroundSyncScope.launch {
        try {
          syncRealEpisodes(
            animeId = animeId,
            malId = malId,
            totalEpisodes = totalEpisodes,
            durationMinutes = durationMinutes,
            coverFallback = coverFallback,
            streamingEpisodes = streamingEpsOrEmpty(streamingEpisodes),
          )
        } finally {
          inFlightEpisodeSyncs.remove(animeId)
        }
      }
    inFlightEpisodeSyncs[animeId] = job
  }

  private fun streamingEpsOrEmpty(
    list: List<com.example.core.network.AniListStreamingEpisode>
  ) = list

  private suspend fun buildLocalDetailFromRoom(
    summary: AnimeSummary,
    animeId: Long,
  ): AnimeDetail {
    val cachedRelated =
      seasonAndEpisodeDao.getSeasons(animeId).map { season ->
        RelatedSeason(
          relatedAnimeId = season.relatedAnimeId,
          relationType = season.relationType,
          title = season.seasonLabel,
          coverImageUrl = season.coverImageUrl,
          format = null,
          year = season.releaseYear,
          episodesCount = null,
          averageScore = null,
        )
      }
    val detailCacheEntry = animeDetailCacheDao?.getDetailCache(animeId)
    val characters =
      detailCacheEntry?.charactersJson?.let { decodeCharactersJson(it) }.orEmpty()
    val similarIds =
      detailCacheEntry?.similarIdsCsv
        ?.split(",")
        ?.mapNotNull { it.trim().toLongOrNull() }
        .orEmpty()
    val similarAnime =
      if (similarIds.isEmpty()) emptyList()
      else {
        val byId = animeDao.getAnimeByIds(similarIds).associateBy { it.id }
        similarIds.mapNotNull { byId[it]?.toSummary() }
      }
    return AnimeDetail(
      summary = summary,
      characters = characters,
      relatedSeasons = cachedRelated,
      similarAnime = similarAnime,
    )
  }

  private fun encodeCharactersJson(characters: List<CharacterInfo>): String {
    val arr = JSONArray()
    characters.forEach { c ->
      arr.put(
        JSONObject().apply {
          put("id", c.id)
          put("name", c.name)
          put("nativeName", c.nativeName ?: "")
          put("role", c.role)
          put("imageUrl", c.imageUrl ?: "")
        }
      )
    }
    return arr.toString()
  }

  private fun decodeCharactersJson(raw: String): List<CharacterInfo> =
    runCatching {
      val arr = JSONArray(raw)
      buildList(arr.length()) {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          add(
            CharacterInfo(
              id = obj.optLong("id", 0L),
              name = obj.optString("name", ""),
              nativeName = obj.optString("nativeName").takeIf { it.isNotBlank() },
              role = obj.optString("role", "SUPPORTING"),
              imageUrl = obj.optString("imageUrl").takeIf { it.isNotBlank() },
            )
          )
        }
      }
    }.getOrDefault(emptyList())

  suspend fun searchAniListForAdmin(query: String, page: Int = 1): Result<List<AnimeSummary>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = query.trim()
        require(trimmed.length >= 2) { "أدخل حرفين على الأقل للبحث" }
        val response =
          withRetry(maxAttempts = 2) {
            aniListApi.queryPage(
              GraphQlRequest(
                query = AniListQueries.CATALOG_PAGE_QUERY,
                variables =
                  mapOf(
                    "page" to page,
                    "perPage" to 20,
                    "search" to trimmed,
                    "sort" to listOf(AnimeSort.POPULARITY.aniListValue),
                  ),
              )
            )
          }
        response.data?.Page?.media.orEmpty().map { it.toSummary() }
      }
    }

  suspend fun triggerCatalogSync(): Result<Int> =
    runCatching {
      var count = 0
      val trending =
        fetchSection(
          key = "sync_trending",
          filter = SearchFilter(status = "RELEASING", sort = AnimeSort.TRENDING),
          page = 1,
          perPage = 25,
          forceRefresh = true,
        ).getOrThrow()
      count += trending.items.size
      val schedule = fetchAiringSchedule(daysAhead = 7).getOrDefault(emptyList())
      count += schedule.size
      syncLogDao?.insertLog(
        SyncLogEntity(
          id = UUID.randomUUID().toString(),
          syncType = "CATALOG_AND_SCHEDULE",
          status = "SUCCESS",
          itemsSynced = count,
          message = "تمت مزامنة ${trending.items.size} عملاً رائجاً و${schedule.size} موعد عرض",
        )
      )
      count
    }.onFailure { err ->
      syncLogDao?.insertLog(
        SyncLogEntity(
          id = UUID.randomUUID().toString(),
          syncType = "CATALOG_AND_SCHEDULE",
          status = "FAILED",
          itemsSynced = 0,
          message = err.localizedMessage ?: "Sync error",
        )
      )
    }

  suspend fun syncRealEpisodes(
    animeId: Long,
    malId: Long?,
    totalEpisodes: Int?,
    durationMinutes: Int,
    coverFallback: String?,
    streamingEpisodes: List<com.example.core.network.AniListStreamingEpisode>,
  ) =
    withContext(Dispatchers.IO) {
      val existingList = seasonAndEpisodeDao.getEpisodes(animeId)
      val existingByEp = existingList.associateBy { it.seasonNumber to it.episodeNumber }
      val thumbMap = mutableMapOf<Int, String?>()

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
      val now = System.currentTimeMillis()
      if (malId != null) {
        coroutineScope {
          val thumbsDeferred = async {
            runCatching { jikanApi.getEpisodeThumbnails(malId, page = 1).data }.getOrDefault(emptyList())
          }
          val page1Deferred = async {
            runCatching { jikanApi.getAnimeEpisodes(malId, page = 1) }.getOrNull()
          }

          val jikanThumbs = thumbsDeferred.await()
          jikanThumbs.forEach { vid ->
            val num = vid.mal_id ?: return@forEach
            val img = vid.images?.jpg?.image_url
            if (!img.isNullOrBlank()) thumbMap[num] = img
          }

          val jikanResp = page1Deferred.await()
          if (jikanResp != null) {
            val combinedJikan = jikanResp.data.toMutableList()
            if (jikanResp.pagination?.has_next_page == true) {
              runCatching {
                combinedJikan.addAll(jikanApi.getAnimeEpisodes(malId, page = 2).data)
              }
            }
            combinedJikan.forEach { ep ->
              val title =
                ep.title?.takeIf { it.isNotBlank() }
                  ?: ep.title_romanji?.takeIf { it.isNotBlank() }
                  ?: ep.title_japanese
              val prev = existingByEp[1 to ep.mal_id]
              collected.add(
                EpisodeEntity(
                  id = prev?.id ?: "${animeId}_1_${ep.mal_id}",
                  animeId = animeId,
                  seasonNumber = 1,
                  episodeNumber = ep.mal_id,
                  title = title ?: prev?.title,
                  thumbnailUrl = thumbMap[ep.mal_id] ?: prev?.thumbnailUrl ?: coverFallback,
                  durationSeconds = prev?.durationSeconds ?: (durationMinutes * 60),
                  airDate = ep.aired?.take(10) ?: prev?.airDate,
                  synopsis = prev?.synopsis,
                  isFiller = ep.filler ?: prev?.isFiller ?: false,
                  introStartMs = prev?.introStartMs ?: 0L,
                  introEndMs = prev?.introEndMs ?: 0L,
                  outroStartMs = prev?.outroStartMs ?: 0L,
                  outroEndMs = prev?.outroEndMs ?: 0L,
                  updatedAt = now,
                )
              )
            }
          }
        }
      }

      if (collected.isEmpty() && existingList.isEmpty() && totalEpisodes != null && totalEpisodes > 0) {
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
              updatedAt = now,
            )
          )
        }
      }

      if (collected.isNotEmpty()) {
        seasonAndEpisodeDao.upsertEpisodes(collected)
      }
    }

  private fun buildVariables(filter: SearchFilter, page: Int, perPage: Int): Map<String, Any?> {
    val map =
      mutableMapOf<String, Any?>(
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
      EpisodeLengthFilter.SHORT_1_12 -> map["episodesLesser"] = 13
      EpisodeLengthFilter.MEDIUM_13_26 -> {
        map["episodesGreater"] = 12
        map["episodesLesser"] = 27
      }
      EpisodeLengthFilter.LONG_27_PLUS -> map["episodesGreater"] = 26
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
