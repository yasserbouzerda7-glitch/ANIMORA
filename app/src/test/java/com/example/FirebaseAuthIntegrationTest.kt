package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.auth.GoogleAccountInfo
import com.example.core.auth.GoogleSignInHelper
import com.example.core.network.SupabaseBridge
import com.example.data.local.AnimoraDatabase
import com.example.data.local.SessionPreferences
import com.example.data.local.UserRole
import com.example.data.repository.UserRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseAuthIntegrationTest {

  private lateinit var context: Context
  private lateinit var db: AnimoraDatabase
  private lateinit var prefs: SessionPreferences
  private lateinit var bridge: SupabaseBridge
  private lateinit var userRepo: UserRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db =
      Room.inMemoryDatabaseBuilder(context, AnimoraDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    prefs = SessionPreferences(context)
    bridge = SupabaseBridge(OkHttpClient(), rawSupabaseUrl = "", rawSupabaseAnonKey = "")
    userRepo =
      UserRepository(
        profileDao = db.profileDao(),
        animeDao = db.animeDao(),
        userActivityDao = db.userActivityDao(),
        notificationDao = db.notificationDao(),
        sessionPreferences = prefs,
        supabaseBridge = bridge,
        followedAnimeDao = db.followedAnimeDao(),
        firebaseProfileSync = null,
      )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun googleServicesWebClientIdAndFirestoreDatabaseIdAreGeneratedAndValid() {
    val webClientId = context.getString(R.string.default_web_client_id)
    val firestoreDbId = context.getString(R.string.firestore_database_id)
    assertTrue(webClientId.isNotBlank())
    assertTrue(webClientId.endsWith(".apps.googleusercontent.com"))
    assertEquals("ai-studio-android-animora-da56e712-0d78-4dbf-b790-33b2d8bbce07", firestoreDbId)
    assertTrue(GoogleSignInHelper(bridge).isFirebaseGoogleConfigured(context))
  }

  @Test
  fun firebaseGoogleSignInPersistsFirebaseUidProfileAndAllowsCleanSignOut() = runTest {
    val account =
      GoogleAccountInfo(
        googleSub = "google-sub-firebase-1",
        email = "otaku.firebase@gmail.com",
        displayName = "Otaku Firebase",
        avatarUrl = "https://lh3.googleusercontent.com/a/firebase-avatar",
        idToken = "mock-firebase-id-token",
        nonce = null,
        firebaseUid = "firebaseUid123ABC",
      )

    val profile = userRepo.signInWithGoogleAccount(account).getOrThrow()
    assertEquals("firebaseUid123ABC", profile.id)
    assertEquals("google-sub-firebase-1", profile.googleId)
    assertEquals("otaku.firebase@gmail.com", profile.email)
    assertEquals("Otaku Firebase", profile.username)
    assertEquals(UserRole.ADMIN.name, profile.role)
    assertEquals("firebaseUid123ABC", prefs.currentUserId.first())

    val stored = db.profileDao().getProfileById("firebaseUid123ABC")
    assertNotNull(stored)

    userRepo.logout()
    assertNull(prefs.currentUserId.first())
  }
}
