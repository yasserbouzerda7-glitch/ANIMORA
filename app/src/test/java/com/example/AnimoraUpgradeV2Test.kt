package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.network.AniListApi
import com.example.core.network.AniListCharacterConnection
import com.example.core.network.AniListCharacterEdge
import com.example.core.network.AniListCharacterName
import com.example.core.network.AniListCharacterNode
import com.example.core.network.AniListCoverImage
import com.example.core.network.AniListDetailData
import com.example.core.network.AniListDetailResponse
import com.example.core.network.AniListImage
import com.example.core.network.AniListMedia
import com.example.core.network.AniListPageResponse
import com.example.core.network.AniListRecommendationConnection
import com.example.core.network.AniListRecommendationNode
import com.example.core.network.AniListRelationConnection
import com.example.core.network.AniListRelationEdge
import com.example.core.network.AniListTitle
import com.example.core.network.GraphQlRequest
import com.example.core.network.JikanApi
import com.example.core.network.JikanEpisodeDto
import com.example.core.network.JikanEpisodeVideoDto
import com.example.core.network.JikanEpisodeVideosResponse
import com.example.core.network.JikanEpisodesResponse
import com.example.core.network.JikanPagination
import com.example.core.network.SupabaseBridge
import com.example.data.local.AnimeEntity
import com.example.data.local.AnimoraDatabase
import com.example.data.local.EpisodeEntity
import com.example.data.local.ProfileEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.UserRole
import com.example.data.model.AnimeSummary
import com.example.data.repository.AdminRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.BulkConflictPolicy
import com.example.data.repository.CommunityRepository
import com.example.data.repository.DuplicateAnimeConflictException
import com.example.data.repository.StreamingSourceRepository
import com.example.data.repository.UserRepository
import com.example.ui.screens.detail.AnimeDetailViewModel
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimoraUpgradeV2Test {

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase
  private lateinit var prefs: SessionPreferences
  private lateinit var bridge: SupabaseBridge
  private lateinit var sourceRepo: StreamingSourceRepository
  private lateinit var adminRepo: AdminRepository
  private lateinit var userRepo: UserRepository
  private lateinit var communityRepo: CommunityRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db =
      Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    prefs = SessionPreferences(context)
    bridge = SupabaseBridge(OkHttpClient(), rawSupabaseUrl = "", rawSupabaseAnonKey = "")
    sourceRepo = StreamingSourceRepository(db.videoSourceDao(), db.profileDao(), bridge)
    adminRepo =
      AdminRepository(
        profileDao = db.profileDao(),
        animeDao = db.animeDao(),
        seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
        videoSourceDao = db.videoSourceDao(),
        communityDao = db.communityDao(),
        appSettingsDao = db.appSettingsDao(),
        auditLogDao = db.auditLogDao(),
        syncLogDao = db.syncLogDao(),
        supabaseBridge = bridge,
        database = db,
      )
    userRepo =
      UserRepository(
        profileDao = db.profileDao(),
        animeDao = db.animeDao(),
        userActivityDao = db.userActivityDao(),
        notificationDao = db.notificationDao(),
        sessionPreferences = prefs,
        supabaseBridge = bridge,
        followedAnimeDao = db.followedAnimeDao(),
      )
    communityRepo = CommunityRepository(db.communityDao(), db.profileDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `cache-first anime detail loads persistent cache immediately, deduplicates network calls, and retains cache on failure`() =
    runTest {
      val detailCalls = AtomicInteger(0)
      var shouldFailNetwork = false

      val stubAniList =
        object : AniListApi {
          override suspend fun queryPage(request: GraphQlRequest) = AniListPageResponse()

          override suspend fun queryDetail(request: GraphQlRequest): AniListDetailResponse {
            detailCalls.incrementAndGet()
            if (shouldFailNetwork) throw IOException("Network unreachable")
            return AniListDetailResponse(
              data =
                AniListDetailData(
                  Media =
                    AniListMedia(
                      id = 301L,
                      idMal = 9001L,
                      title = AniListTitle(romaji = "Starlight Blade", english = "Starlight Blade"),
                      description = "Epic story",
                      format = "TV",
                      seasonYear = 2025,
                      episodes = 12,
                      averageScore = 88,
                      popularity = 10000,
                      characters =
                        AniListCharacterConnection(
                          edges =
                            listOf(
                              AniListCharacterEdge(
                                role = "MAIN",
                                node =
                                  AniListCharacterNode(
                                    id = 51L,
                                    name = AniListCharacterName(full = "Kaito"),
                                    image = AniListImage(large = "https://img.example.com/kaito.jpg"),
                                  ),
                              )
                            )
                        ),
                      relations =
                        AniListRelationConnection(
                          edges =
                            listOf(
                              AniListRelationEdge(
                                relationType = "SEQUEL",
                                node =
                                  AniListMedia(
                                    id = 302L,
                                    title = AniListTitle(english = "Starlight Blade S2"),
                                    format = "TV",
                                    seasonYear = 2026,
                                  ),
                              )
                            )
                        ),
                      recommendations =
                        AniListRecommendationConnection(
                          nodes =
                            listOf(
                              AniListRecommendationNode(
                                mediaRecommendation =
                                  AniListMedia(
                                    id = 303L,
                                    title = AniListTitle(english = "Moon Blade"),
                                    format = "TV",
                                  )
                              )
                            )
                        ),
                    )
                )
            )
          }
        }

      val slowJikan =
        object : JikanApi {
          override suspend fun getAnimeEpisodes(malId: Long, page: Int): JikanEpisodesResponse {
            delay(50)
            return JikanEpisodesResponse(
              data = listOf(JikanEpisodeDto(mal_id = 1, title = "Dawn", aired = "2025-01-05")),
              pagination = JikanPagination(has_next_page = false),
            )
          }

          override suspend fun getEpisodeThumbnails(malId: Long, page: Int) =
            JikanEpisodeVideosResponse(listOf(JikanEpisodeVideoDto(mal_id = 1)))
        }

      val repo1 =
        AnimeCatalogRepository(
          aniListApi = stubAniList,
          jikanApi = slowJikan,
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          animeDetailCacheDao = db.animeDetailCacheDao(),
          database = db,
        )

      // 1. Concurrent detail calls deduplicate to single network query
      val d1 = async { repo1.fetchAnimeDetail(301L, syncEpisodesInline = true) }
      val d2 = async { repo1.fetchAnimeDetail(301L, syncEpisodesInline = true) }
      val firstDetail = d1.await().getOrThrow()
      val secondDetail = d2.await().getOrThrow()
      assertEquals("Starlight Blade", firstDetail.summary.title)
      assertEquals(secondDetail.summary.id, firstDetail.summary.id)
      assertEquals(1, firstDetail.characters.size)
      assertEquals(1, firstDetail.relatedSeasons.size)
      assertEquals(1, firstDetail.similarAnime.size)
      assertEquals(1, detailCalls.get())

      // Default season 1 + episode synced
      assertNotNull(db.seasonAndEpisodeDao().getManagedSeason(301L, 1))
      assertEquals(1, db.seasonAndEpisodeDao().getEpisodesForSeason(301L, 1).size)

      // 2. Fresh repository instance (cold RAM cache) restores complete detail straight from Room cache
      val repoCold =
        AnimeCatalogRepository(
          aniListApi = stubAniList,
          jikanApi = slowJikan,
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          animeDetailCacheDao = db.animeDetailCacheDao(),
          database = db,
        )
      val cached = repoCold.getCachedAnimeDetail(301L)
      assertNotNull(cached)
      assertEquals("Kaito", cached!!.characters.first().name)
      assertEquals(1, cached.relatedSeasons.size)
      assertEquals(303L, cached.similarAnime.first().id)

      // 3. Offline refresh failure still returns cached Room detail without throwing
      shouldFailNetwork = true
      val offlineDetail = repoCold.fetchAnimeDetail(301L, forceRefresh = true).getOrThrow()
      assertEquals("Starlight Blade", offlineDetail.summary.title)
      assertEquals(1, offlineDetail.characters.size)
    }

  @Test
  fun `detail viewModel emits cached detail immediately and retains it when refresh fails`() =
    runTest {
      val testDispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(testDispatcher)
      try {
        db.animeDao().upsertAnime(
          AnimeEntity(
            id = 404L,
            titleRomaji = "Cached Echo",
            titleEnglish = "Cached Echo",
            genresCsv = "Action",
            averageScore = 91,
          )
        )

        val failingApi =
          object : AniListApi {
            override suspend fun queryPage(request: GraphQlRequest) = AniListPageResponse()

            override suspend fun queryDetail(request: GraphQlRequest): AniListDetailResponse {
              delay(100)
              throw IOException("Offline")
            }
          }
        val emptyJikan =
          object : JikanApi {
            override suspend fun getAnimeEpisodes(malId: Long, page: Int) =
              JikanEpisodesResponse(emptyList())

            override suspend fun getEpisodeThumbnails(malId: Long, page: Int) =
              JikanEpisodeVideosResponse(emptyList())
          }

        val repo =
          AnimeCatalogRepository(
            aniListApi = failingApi,
            jikanApi = emptyJikan,
            animeDao = db.animeDao(),
            seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
            animeDetailCacheDao = db.animeDetailCacheDao(),
            database = db,
          )

        val vm =
          AnimeDetailViewModel(
            animeId = 404L,
            catalogRepository = repo,
            streamingSourceRepository = sourceRepo,
            userRepository = userRepo,
            communityRepository = communityRepo,
          )
        val cacheDeadline = System.currentTimeMillis() + 5_000L
        while (vm.uiState.value.detail == null && System.currentTimeMillis() < cacheDeadline) {
          advanceUntilIdle()
          Thread.sleep(20)
        }
        assertNotNull(vm.uiState.value.detail)
        assertFalse(vm.uiState.value.isLoading)

        val refreshDeadline = System.currentTimeMillis() + 5_000L
        while (vm.uiState.value.isRefreshing && System.currentTimeMillis() < refreshDeadline) {
          advanceUntilIdle()
          Thread.sleep(25)
        }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        assertNotNull(state.detail)
        assertEquals("Cached Echo", state.detail?.summary?.title)
        assertTrue(state.isOfflineFallback)
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `admin season CRUD, bulk episode creation, AniList duplicate guard, source reorder, and RBAC work end to end`() =
    runTest {
      val admin =
        ProfileEntity(
          id = "admin-1",
          username = "AdminUser",
          email = "admin@animora.app",
          role = UserRole.ADMIN.name,
        )
      val viewer =
        ProfileEntity(
          id = "user-1",
          username = "NormalUser",
          email = "user@animora.app",
          role = UserRole.USER.name,
        )
      db.profileDao().upsertProfile(admin)
      db.profileDao().upsertProfile(viewer)

      val summary =
        AnimeSummary(
          id = 888L,
          malId = 7788L,
          title = "Crimson Horizon",
          titleNative = "紅の地平",
          coverImageUrl = "https://cdn.example.com/cover.jpg",
          bannerImageUrl = null,
          synopsis = "Synopsis",
          format = "TV",
          genres = listOf("Action"),
          season = "SPRING",
          seasonYear = 2026,
          episodesCount = 12,
          status = "RELEASING",
          averageScore = 90,
          popularity = 5000,
          studio = "Bones",
        )

      // RBAC: non-admin rejected on admin operations
      val forbiddenImport = adminRepo.importAnimeFromAniList(viewer.id, summary, overwriteExisting = false)
      assertTrue(forbiddenImport.exceptionOrNull() is SecurityException)

      // 1. AniList import creates anime + default Season 1
      adminRepo.importAnimeFromAniList(admin.id, summary, overwriteExisting = false).getOrThrow()
      assertNotNull(db.animeDao().getAnimeById(888L))
      assertNotNull(db.seasonAndEpisodeDao().getManagedSeason(888L, 1))

      // Duplicate AniList import raises DuplicateAnimeConflictException unless overwriteExisting = true
      val duplicateAttempt = adminRepo.importAnimeFromAniList(admin.id, summary, overwriteExisting = false)
      assertTrue(duplicateAttempt.exceptionOrNull() is DuplicateAnimeConflictException)
      assertTrue(adminRepo.importAnimeFromAniList(admin.id, summary, overwriteExisting = true).isSuccess)

      // 2. Managed season CRUD + duplicate prevention
      val duplicateS1 =
        adminRepo.upsertManagedSeason(admin.id, 888L, 1, "Duplicate S1", isEdit = false)
      assertTrue(duplicateS1.isFailure)
      adminRepo.upsertManagedSeason(admin.id, 888L, 2, "الآرك الثاني", releaseYear = 2027, isEdit = false).getOrThrow()
      assertEquals(2, db.seasonAndEpisodeDao().getManagedSeasons(888L).size)

      // 3. Single episode duplicate guard
      adminRepo.upsertEpisode(
        admin.id,
        EpisodeEntity(id = "888_2_1", animeId = 888L, seasonNumber = 2, episodeNumber = 1, title = "بداية"),
        isEdit = false,
      ).getOrThrow()
      val dupEp =
        adminRepo.upsertEpisode(
          admin.id,
          EpisodeEntity(id = "888_2_1", animeId = 888L, seasonNumber = 2, episodeNumber = 1, title = "مكررة"),
          isEdit = false,
        )
      assertTrue(dupEp.isFailure)

      // 4. Bulk episode creation: SKIP_DUPLICATES preserves ep 1 and adds 2..5
      val skipRes =
        adminRepo.bulkCreateEpisodes(
          adminUserId = admin.id,
          animeId = 888L,
          seasonNumber = 2,
          startEpisode = 1,
          endEpisode = 5,
          titlePattern = "الحلقة {n}",
          durationMinutes = 24,
          conflictPolicy = BulkConflictPolicy.SKIP_DUPLICATES,
        ).getOrThrow()
      assertEquals(4, skipRes.createdCount)
      assertEquals(1, skipRes.skippedCount)
      assertEquals(0, skipRes.updatedCount)
      assertEquals("بداية", db.seasonAndEpisodeDao().getEpisode(888L, 2, 1)?.title)

      // Bulk episode creation: UPDATE_EXISTING updates 1..2 and creates 6
      val updateRes =
        adminRepo.bulkCreateEpisodes(
          adminUserId = admin.id,
          animeId = 888L,
          seasonNumber = 2,
          startEpisode = 1,
          endEpisode = 6,
          titlePattern = "ح {n} المعدلة",
          durationMinutes = 25,
          conflictPolicy = BulkConflictPolicy.UPDATE_EXISTING,
        ).getOrThrow()
      assertEquals(1, updateRes.createdCount)
      assertEquals(5, updateRes.updatedCount)
      assertEquals("ح 1 المعدلة", db.seasonAndEpisodeDao().getEpisode(888L, 2, 1)?.title)

      // 5. Video source creation + compatibility validation + priority reorder + stats
      assertNotNull(
        StreamingSourceRepository.validateSourceCompatibility(
          SourceType.DIRECT_MP4,
          "https://cdn.example.com/playlist.m3u8",
        )
      )
      assertNull(
        StreamingSourceRepository.validateSourceCompatibility(
          SourceType.HLS_M3U8,
          "https://cdn.example.com/playlist.m3u8",
        )
      )

      val s1 =
        sourceRepo.upsertSource(
          adminUserId = admin.id,
          animeId = 888L,
          seasonNumber = 2,
          episodeNumber = 1,
          sourceName = "CDN A",
          sourceType = SourceType.HLS_M3U8,
          url = "https://cdn.example.com/a.m3u8",
          language = "JA",
          subtitleLanguage = "AR",
          quality = "1080p",
          status = SourceStatus.ACTIVE,
          isPrimary = true,
          priorityOrder = 0,
        ).getOrThrow()
      val s2 =
        sourceRepo.upsertSource(
          adminUserId = admin.id,
          animeId = 888L,
          seasonNumber = 2,
          episodeNumber = 1,
          sourceName = "CDN B",
          sourceType = SourceType.DIRECT_MP4,
          url = "https://cdn.example.com/b.mp4",
          language = "JA",
          subtitleLanguage = "AR",
          quality = "720p",
          status = SourceStatus.DISABLED,
          isPrimary = false,
          priorityOrder = 1,
        ).getOrThrow()

      val stats = adminRepo.loadStats(admin.id).getOrThrow()
      assertEquals(1, stats.totalAnimeCached)
      assertEquals(2, stats.totalSeasons)
      assertEquals(6, stats.totalEpisodes)
      assertEquals(2, stats.totalVideoSources)
      assertEquals(1, stats.activeVideoSources)
      assertEquals(1, stats.disabledOrBrokenSources)

      // Reorder non-primary up relative to siblings works cleanly
      sourceRepo.reorderSourcePriority(admin.id, s2, moveUp = true).getOrThrow()
      val reordered = db.videoSourceDao().getSourcesForEpisode(888L, 2, 1)
      assertEquals(2, reordered.size)
      assertEquals(s1.id, reordered.first().id)

      // 6. Deleting season cascades to episodes & sources of that season
      adminRepo.deleteManagedSeason(admin.id, 888L, 2, deleteEpisodesAndSources = true).getOrThrow()
      assertTrue(db.seasonAndEpisodeDao().getEpisodesForSeason(888L, 2).isEmpty())
      assertTrue(db.videoSourceDao().getSourcesForEpisode(888L, 2, 1).isEmpty())
      assertEquals(1, db.seasonAndEpisodeDao().getManagedSeasons(888L).size)
    }
}
