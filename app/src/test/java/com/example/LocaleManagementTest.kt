package com.example

import android.content.Context
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.auth.GoogleSignInHelper
import com.example.core.i18n.AnimoraLocaleManager
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalAnimoraStrings
import com.example.core.i18n.LocalAppLanguage
import com.example.core.i18n.rememberLocalizedConfiguration
import com.example.core.i18n.stringsForLanguage
import com.example.core.network.AniListApi
import com.example.core.network.AniListDetailData
import com.example.core.network.AniListDetailResponse
import com.example.core.network.AniListMedia
import com.example.core.network.AniListPageResponse
import com.example.core.network.AniListTitle
import com.example.core.network.GraphQlRequest
import com.example.core.network.JikanApi
import com.example.core.network.JikanEpisodeVideosResponse
import com.example.core.network.JikanEpisodesResponse
import com.example.core.network.SupabaseBridge
import com.example.data.local.AnimoraDatabase
import com.example.data.local.SessionPreferences
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.UserRepository
import com.example.ui.components.AnimoraSideDrawer
import com.example.ui.screens.account.AccountViewModel
import com.example.ui.screens.account.SettingsScreen
import com.example.ui.theme.AnimoraTheme
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocaleManagementTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase
  private lateinit var prefs: SessionPreferences

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java).allowMainThreadQueries().build()
    prefs = SessionPreferences(context)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun localeManagerMapsTagsLayoutDirectionsAndRegionCodesAccurately() {
    assertEquals(AppLanguage.AR, AppLanguage.fromCode("ar-SA"))
    assertEquals(AppLanguage.EN, AppLanguage.fromCode("en-US"))
    assertEquals(AppLanguage.FR, AppLanguage.fromCode("fr_FR"))
    assertEquals(AppLanguage.AR, AppLanguage.fromCode("unknown"))
    assertEquals(AppLanguage.AR, AppLanguage.fromCode(null))

    assertEquals(LayoutDirection.Rtl, AnimoraLocaleManager.layoutDirectionFor(AppLanguage.AR))
    assertEquals(LayoutDirection.Ltr, AnimoraLocaleManager.layoutDirectionFor(AppLanguage.EN))
    assertEquals(LayoutDirection.Ltr, AnimoraLocaleManager.layoutDirectionFor(AppLanguage.FR))

    assertEquals(View.LAYOUT_DIRECTION_RTL, AnimoraLocaleManager.androidLayoutDirectionFor(AppLanguage.AR))
    assertEquals(View.LAYOUT_DIRECTION_LTR, AnimoraLocaleManager.androidLayoutDirectionFor(AppLanguage.EN))
    assertEquals(View.LAYOUT_DIRECTION_LTR, AnimoraLocaleManager.androidLayoutDirectionFor(AppLanguage.FR))

    assertEquals("en", AnimoraLocaleManager.toLocale(AppLanguage.EN).language)
    assertEquals("fr", AnimoraLocaleManager.toLocale(AppLanguage.FR).language)
    assertEquals("ar", AnimoraLocaleManager.toLocale(AppLanguage.AR).language)
  }

  @Test
  fun androidXmlStringResourcesAndConfigurationSwitchAcrossEnglishFrenchAndArabicRtl() {
    val enContext = AnimoraLocaleManager.applyLocaleToContext(context, AppLanguage.EN)
    assertEquals("ANIMORA", enContext.getString(R.string.app_name))
    assertEquals("Home", enContext.getString(R.string.nav_home))
    assertEquals("Settings", enContext.getString(R.string.settings_title))
    assertEquals(View.LAYOUT_DIRECTION_LTR, enContext.resources.configuration.layoutDirection)

    val frContext = AnimoraLocaleManager.applyLocaleToContext(context, AppLanguage.FR)
    assertEquals("ANIMORA", frContext.getString(R.string.app_name))
    assertEquals("Accueil", frContext.getString(R.string.nav_home))
    assertEquals("Paramètres", frContext.getString(R.string.settings_title))
    assertEquals(View.LAYOUT_DIRECTION_LTR, frContext.resources.configuration.layoutDirection)

    val arContext = AnimoraLocaleManager.applyLocaleToContext(context, AppLanguage.AR)
    assertEquals("ANIMORA", arContext.getString(R.string.app_name))
    assertEquals("الرئيسية", arContext.getString(R.string.nav_home))
    assertEquals("الإعدادات", arContext.getString(R.string.settings_title))
    assertEquals(View.LAYOUT_DIRECTION_RTL, arContext.resources.configuration.layoutDirection)
  }

  @Test
  fun syncMirrorAndFormattingRespectActiveLocale() = runTest {
    AnimoraLocaleManager.syncPlatformLocale(context, AppLanguage.FR)
    assertEquals(AppLanguage.FR, AnimoraLocaleManager.readSyncLanguageMirror(context))
    assertEquals(AppLanguage.FR, AnimoraLocaleManager.resolvePlatformOrSystemLanguage(context))

    prefs.setAppLanguage(AppLanguage.EN)
    assertEquals(AppLanguage.EN, prefs.appLanguage.first())
    assertEquals(AppLanguage.EN, AnimoraLocaleManager.readSyncLanguageMirror(context))

    val enDate = AnimoraLocaleManager.formatDate(0L, "MMM yyyy", AppLanguage.EN, TimeZone.getTimeZone("UTC"))
    val frDate = AnimoraLocaleManager.formatDate(0L, "MMM yyyy", AppLanguage.FR, TimeZone.getTimeZone("UTC"))
    assertFalse(enDate.isBlank())
    assertFalse(frDate.isBlank())
    assertTrue(AnimoraLocaleManager.formatDecimal(12.5, 2, AppLanguage.EN).contains("12.50"))
    assertTrue(AnimoraLocaleManager.formatDecimal(12.5, 2, AppLanguage.FR).contains("12,50"))
  }

  @Test
  fun settingsScreenAndDrawerSwitchLiveBetweenEnglishFrenchAndArabicWithRtlDirection() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(testDispatcher)
    try {
      val okHttp = OkHttpClient()
      val bridge = SupabaseBridge(okHttp, "", "")
      val catalogRepo =
        AnimeCatalogRepository(
          aniListApi =
            object : AniListApi {
              override suspend fun queryPage(request: GraphQlRequest) = AniListPageResponse()

              override suspend fun queryDetail(request: GraphQlRequest) =
                AniListDetailResponse(
                  data = AniListDetailData(Media = AniListMedia(id = 1L, title = AniListTitle(english = "Test")))
                )
            },
          jikanApi =
            object : JikanApi {
              override suspend fun getAnimeEpisodes(malId: Long, page: Int) = JikanEpisodesResponse(emptyList())

              override suspend fun getEpisodeThumbnails(malId: Long, page: Int) =
                JikanEpisodeVideosResponse(emptyList())
            },
          animeDao = db.animeDao(),
          seasonAndEpisodeDao = db.seasonAndEpisodeDao(),
          animeDetailCacheDao = db.animeDetailCacheDao(),
          database = db,
        )
      val userRepo =
        UserRepository(
          profileDao = db.profileDao(),
          animeDao = db.animeDao(),
          userActivityDao = db.userActivityDao(),
          notificationDao = db.notificationDao(),
          sessionPreferences = prefs,
          supabaseBridge = bridge,
          followedAnimeDao = db.followedAnimeDao(),
        )
      val vm =
        AccountViewModel(
          userRepository = userRepo,
          sessionPreferences = prefs,
          supabaseBridge = bridge,
          googleSignInHelper = GoogleSignInHelper(bridge),
          catalogRepository = catalogRepo,
        )

      var observedLayoutDirection: LayoutDirection? = null

      composeTestRule.setContent {
        val activeLang by vm.appLanguage.collectAsStateWithLifecycle()
        val strings = remember(activeLang) { stringsForLanguage(activeLang) }
        val direction = remember(activeLang) { AnimoraLocaleManager.layoutDirectionFor(activeLang) }
        val config = rememberLocalizedConfiguration(activeLang)
        observedLayoutDirection = direction

        AnimoraTheme {
          CompositionLocalProvider(
            LocalAppLanguage provides activeLang,
            LocalAnimoraStrings provides strings,
            LocalLayoutDirection provides direction,
            LocalConfiguration provides config,
          ) {
            SettingsScreen(
              viewModel = vm,
              onBack = {},
              onOpenAuth = {},
            )
          }
        }
      }

      advanceUntilIdle()
      composeTestRule.waitForIdle()
      assertEquals(LayoutDirection.Rtl, observedLayoutDirection)
      composeTestRule.onNodeWithText("الإعدادات").assertIsDisplayed()

      suspend fun awaitLang(expected: AppLanguage) {
        val deadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < deadline) {
          advanceUntilIdle()
          composeTestRule.waitForIdle()
          if (prefs.appLanguage.first() == expected && observedLayoutDirection == AnimoraLocaleManager.layoutDirectionFor(expected)) {
            return
          }
          Thread.sleep(20)
        }
      }

      // Switch to English -> LTR
      composeTestRule.onNodeWithTag("settings_lang_en").performScrollTo().performClick()
      awaitLang(AppLanguage.EN)
      assertEquals(AppLanguage.EN, prefs.appLanguage.first())
      assertEquals(LayoutDirection.Ltr, observedLayoutDirection)
      composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
      composeTestRule.onNodeWithText("Layout Direction: Left-to-Right (LTR)").assertIsDisplayed()

      // Switch to French -> LTR
      composeTestRule.onNodeWithTag("settings_lang_fr").performScrollTo().performClick()
      awaitLang(AppLanguage.FR)
      assertEquals(AppLanguage.FR, prefs.appLanguage.first())
      assertEquals(LayoutDirection.Ltr, observedLayoutDirection)
      composeTestRule.onNodeWithText("Paramètres").assertIsDisplayed()
      composeTestRule.onNodeWithText("Sens d'affichage : Gauche à droite (LTR)").assertIsDisplayed()

      // Switch back to Arabic -> RTL
      composeTestRule.onNodeWithTag("settings_lang_ar").performScrollTo().performClick()
      awaitLang(AppLanguage.AR)
      assertEquals(AppLanguage.AR, prefs.appLanguage.first())
      assertEquals(LayoutDirection.Rtl, observedLayoutDirection)
      composeTestRule.onNodeWithText("الإعدادات").assertIsDisplayed()
      composeTestRule.onNodeWithText("اتجاه الواجهة: من اليمين إلى اليسار (RTL)").assertIsDisplayed()
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  fun sideDrawerQuickLanguageSwitcherUpdatesLocale() {
    val selectedLangState = mutableStateOf(AppLanguage.EN)
    composeTestRule.setContent {
      val selectedLang = selectedLangState.value
      val strings = stringsForLanguage(selectedLang)
      val direction = AnimoraLocaleManager.layoutDirectionFor(selectedLang)
      AnimoraTheme {
        CompositionLocalProvider(
          LocalAppLanguage provides selectedLang,
          LocalAnimoraStrings provides strings,
          LocalLayoutDirection provides direction,
        ) {
          AnimoraSideDrawer(
            isOpen = true,
            profile = null,
            unreadNotificationsCount = 0,
            contentLayoutDirection = direction,
            currentLanguage = selectedLang,
            onSelectLanguage = { selectedLangState.value = it },
            onDismiss = {},
            onAction = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_lang_fr").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(AppLanguage.FR, selectedLangState.value)
    composeTestRule.onNodeWithTag("drawer_lang_ar").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(AppLanguage.AR, selectedLangState.value)
  }
}
