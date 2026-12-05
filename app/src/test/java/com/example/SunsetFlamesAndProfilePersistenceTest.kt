package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.auth.GoogleAccountInfo
import com.example.core.network.SupabaseBridge
import com.example.core.storage.LocalProfileMediaStore
import com.example.data.local.AnimoraDatabase
import com.example.data.local.AnimoraThemeMode
import com.example.data.local.FavoriteCharacterRecord
import com.example.data.local.SessionPreferences
import com.example.data.repository.UserRepository
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SunsetFlamesAndProfilePersistenceTest {

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase
  private lateinit var prefs: SessionPreferences
  private lateinit var userRepo: UserRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db =
      Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    prefs = SessionPreferences(context)
    userRepo =
      UserRepository(
        profileDao = db.profileDao(),
        animeDao = db.animeDao(),
        userActivityDao = db.userActivityDao(),
        notificationDao = db.notificationDao(),
        sessionPreferences = prefs,
        supabaseBridge = SupabaseBridge(OkHttpClient(), rawSupabaseUrl = "", rawSupabaseAnonKey = ""),
        followedAnimeDao = db.followedAnimeDao(),
      )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `default theme mode is Sunset Flames`() = runTest {
    prefs.clearThemeModeOverride()
    val defaultTheme = prefs.themeMode.first()
    assertEquals(AnimoraThemeMode.SUNSET_FLAMES, defaultTheme)
  }

  @Test
  fun `gallery image persists into app filesDir and survives logout and Google re-login`() = runTest {
    // 1. Create a real temporary PNG bitmap file to simulate a gallery URI
    val tempSource = File(context.cacheDir, "picked_avatar_source.png")
    val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
    ByteArrayOutputStream().use { baos ->
      bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
      tempSource.writeBytes(baos.toByteArray())
    }
    bmp.recycle()

    // 2. Sign in initially with Google
    val googleAccount =
      GoogleAccountInfo(
        googleSub = "sub-12345",
        email = "otaku@example.com",
        displayName = "OtakuUser",
        avatarUrl = "https://example.com/google-initial.png",
        idToken = "token-1",
        nonce = null,
        firebaseUid = "uid-otaku-1",
      )
    val initialProfile = userRepo.signInWithGoogleAccount(googleAccount).getOrThrow()

    // 3. Copy gallery image into internal storage and update profile avatar
    val savedResult =
      LocalProfileMediaStore.savePickedImageToInternalStorage(
        context = context,
        userId = initialProfile.id,
        kind = "avatar",
        sourceUri = Uri.fromFile(tempSource),
      )
    assertTrue(savedResult.isSuccess)
    val persistentFileUri = savedResult.getOrThrow()
    assertTrue(persistentFileUri.startsWith("file://"))
    assertTrue(LocalProfileMediaStore.isLocalManagedMediaUri(persistentFileUri))

    userRepo.updateProfile(
      userId = initialProfile.id,
      username = "OtakuUser",
      bio = "Loving Sunset Flames",
      avatarUrl = persistentFileUri,
    )

    val beforeLogout = userRepo.currentProfileFlow.first()
    assertEquals(persistentFileUri, beforeLogout?.avatarUrl)

    // 4. Logout and re-login with a DIFFERENT remote Google avatar URL
    userRepo.logout()
    val reSignedIn =
      userRepo
        .signInWithGoogleAccount(
          googleAccount.copy(avatarUrl = "https://example.com/google-should-not-overwrite.png")
        )
        .getOrThrow()

    // Explicit local gallery avatar override MUST be preserved
    assertEquals(persistentFileUri, reSignedIn.avatarUrl)
    val observedAfterRelogin = userRepo.currentProfileFlow.first()
    assertEquals(persistentFileUri, observedAfterRelogin?.avatarUrl)
  }

  @Test
  fun `favorite character toggle persists and removes cleanly`() = runTest {
    val uid = "user-char-test"
    val charMomonga =
      FavoriteCharacterRecord(
        id = 11622L,
        name = "Momonga",
        nativeName = "モモンガ",
        role = "MAIN",
        imageUrl = "https://example.com/momonga.jpg",
        animeId = 20832L,
        animeTitle = "Overlord",
        baseHearts = 14000,
      )

    val added = prefs.toggleFavoriteCharacter(uid, charMomonga)
    assertTrue(added)
    var list = prefs.observeFavoriteCharacters(uid).first()
    assertEquals(1, list.size)
    assertEquals(11622L, list.first().id)

    val removed = prefs.toggleFavoriteCharacter(uid, charMomonga)
    assertFalse(removed)
    list = prefs.observeFavoriteCharacters(uid).first()
    assertTrue(list.isEmpty())
  }

  @Test
  fun `quick support ad break cooldown and snooze intervals match spec`() = runTest {
    val baseNow = 1_700_000_000_000L

    prefs.snoozeQuickSupportBreak(nowMs = baseNow)
    val afterSnooze = prefs.quickSupportNextAllowedAtMs.first()
    assertEquals(baseNow + SessionPreferences.QUICK_SUPPORT_SNOOZE_MS, afterSnooze)
    assertEquals(5 * 60_000L, SessionPreferences.QUICK_SUPPORT_SNOOZE_MS)

    prefs.recordQuickSupportWatched(nowMs = baseNow)
    val afterWatch = prefs.quickSupportNextAllowedAtMs.first()
    assertEquals(baseNow + SessionPreferences.QUICK_SUPPORT_COOLDOWN_MS, afterWatch)
    assertEquals(60 * 60_000L, SessionPreferences.QUICK_SUPPORT_COOLDOWN_MS)
  }

  @Test
  fun `expanded settings preferences persist cleanly`() = runTest {
    prefs.setOrientationMode("PORTRAIT")
    prefs.setHapticFeedbackEnabled(false)
    prefs.setShowContinueWatchingHome(false)
    prefs.setUseThumbnailsInHistory(false)
    prefs.setAlwaysWarnMature18(false)
    prefs.setMaxConcurrentDownloads(3)
    prefs.setPreferredVideoPlayer("EXTERNAL_ASK")
    prefs.setPreferredExternalPlayer("VLC")
    prefs.setInternalPlayerHwPerf("HIGH")
    prefs.setHiddenTitles(setOf("TitleOne"))
    prefs.setHiddenGenres(setOf("Ecchi"))
    prefs.setBlockedUsers(setOf("spammer"))

    assertEquals("PORTRAIT", prefs.orientationMode.first())
    assertFalse(prefs.hapticFeedbackEnabled.first())
    assertFalse(prefs.showContinueWatchingHome.first())
    assertFalse(prefs.useThumbnailsInHistory.first())
    assertFalse(prefs.alwaysWarnMature18.first())
    assertEquals(3, prefs.maxConcurrentDownloads.first())
    assertEquals("EXTERNAL_ASK", prefs.preferredVideoPlayer.first())
    assertEquals("VLC", prefs.preferredExternalPlayer.first())
    assertEquals("HIGH", prefs.internalPlayerHwPerf.first())
    assertEquals(setOf("TitleOne"), prefs.hiddenTitles.first())
    assertEquals(setOf("Ecchi"), prefs.hiddenGenres.first())
    assertEquals(setOf("spammer"), prefs.blockedUsers.first())
    assertNotNull(prefs.observeUserMedia("any").first())
  }
}
