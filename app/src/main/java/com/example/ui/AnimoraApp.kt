package com.example.ui

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppContainer
import com.example.core.i18n.AnimoraLocaleManager
import com.example.core.i18n.LocalAnimoraStrings
import com.example.core.i18n.LocalAppLanguage
import com.example.core.i18n.rememberLocalizedConfiguration
import com.example.core.i18n.stringsForLanguage
import com.example.data.local.UserRole
import com.example.ui.components.AnimoraSideDrawer
import com.example.ui.components.AnimoraSplashOverlay
import com.example.ui.components.DrawerAction
import com.example.ui.components.QuickSupportAdBreakSheet
import com.example.ui.screens.account.AccountViewModel
import com.example.ui.screens.account.AuthScreen
import com.example.ui.screens.account.DownloadsScreen
import com.example.ui.screens.account.LibraryScreen
import com.example.ui.screens.account.NotificationsScreen
import com.example.ui.screens.account.ProfileScreen
import com.example.ui.screens.account.PublicProfileScreen
import com.example.ui.screens.account.ScheduleScreen
import com.example.ui.screens.account.SettingsScreen
import com.example.ui.screens.admin.AdminScreen
import com.example.ui.screens.admin.AdminViewModel
import com.example.ui.screens.community.CommunityScreen
import com.example.ui.screens.community.CommunityViewModel
import com.example.ui.screens.detail.AnimeDetailScreen
import com.example.ui.screens.detail.AnimeDetailViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.player.PlayerScreen
import com.example.ui.screens.player.PlayerViewModel
import com.example.ui.screens.search.SearchScreen
import com.example.ui.screens.search.SearchViewModel

object AnimoraRoutes {
  const val HOME = "home"
  const val SEARCH_BASE = "search"
  const val SEARCH = "search?preset={preset}&genre={genre}"
  const val LIBRARY_BASE = "library"
  const val LIBRARY = "library?tab={tab}"
  const val COMMUNITY = "community"
  const val PROFILE = "profile"
  const val AUTH = "auth"
  const val SETTINGS = "settings"
  const val NOTIFICATIONS = "notifications"
  const val SCHEDULE = "schedule"
  const val DOWNLOADS = "downloads"
  const val ADMIN = "admin"
  const val DETAIL = "detail/{animeId}"
  const val PLAYER = "player/{animeId}/{season}/{episode}?provider={provider}&track={track}&epId={epId}"
  const val PUBLIC_PROFILE = "public_profile/{userId}"

  fun search(preset: String = "", genre: String = ""): String =
    "search?preset=$preset&genre=$genre"

  fun library(tab: Int = 0): String = "library?tab=$tab"
  fun detail(animeId: Long) = "detail/$animeId"
  fun player(
    animeId: Long,
    season: Int,
    episode: Int,
    providerKey: String? = null,
    track: String? = null,
    providerEpisodeId: String? = null,
  ): String {
    val p = android.net.Uri.encode(providerKey.orEmpty())
    val t = android.net.Uri.encode(track.orEmpty())
    val e = android.net.Uri.encode(providerEpisodeId.orEmpty())
    return "player/$animeId/$season/$episode?provider=$p&track=$t&epId=$e"
  }
  fun publicProfile(userId: String) = "public_profile/$userId"
}

@Composable
fun AnimoraApp(container: AppContainer) {
  val accountViewModel: AccountViewModel =
    viewModel(
      factory =
        viewModelFactory {
          initializer {
            AccountViewModel(
              userRepository = container.userRepository,
              sessionPreferences = container.sessionPreferences,
              supabaseBridge = container.supabaseBridge,
              googleSignInHelper = container.googleSignInHelper,
              catalogRepository = container.catalogRepository,
              connectivityObserver = container.connectivityObserver,
              downloadManager = container.downloadManager,
              adMonetizationManager = container.adMonetizationManager,
            )
          }
        }
    )

  val context = LocalContext.current
  LaunchedEffect(container) {
    accountViewModel.observeOAuthCallbacks(
      payloadFlow = container.oauthCallbackPayload,
      onConsumed = container::consumeOAuthCallback,
    )
    accountViewModel.attemptFirebaseAutoSignIn(context)
  }

  val appLanguage by accountViewModel.appLanguage.collectAsStateWithLifecycle()
  val currentProfile by accountViewModel.currentProfile.collectAsStateWithLifecycle()
  val unreadNotifications by accountViewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
  val isInPictureInPictureMode by container.isInPictureInPictureMode.collectAsStateWithLifecycle()
  val strings = remember(appLanguage) { stringsForLanguage(appLanguage) }
  val layoutDirection = remember(appLanguage) { AnimoraLocaleManager.layoutDirectionFor(appLanguage) }
  val localizedConfiguration = rememberLocalizedConfiguration(appLanguage)
  val currentUserId = currentProfile?.id
  val isAdmin = currentProfile?.role == UserRole.ADMIN.name

  LaunchedEffect(appLanguage) {
    AnimoraLocaleManager.syncPlatformLocale(context, appLanguage)
  }

  val adsEnabled by accountViewModel.adsEnabled.collectAsStateWithLifecycle()
  val quickSupportNextAllowedAtMs by
    accountViewModel.quickSupportNextAllowedAtMs.collectAsStateWithLifecycle()

  var isDrawerOpen by remember { mutableStateOf(false) }
  var showAboutDialog by remember { mutableStateOf(false) }
  var isBottomNavVisible by remember { mutableStateOf(true) }
  var showSplash by rememberSaveable { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
  var showQuickSupportSheet by remember { mutableStateOf(false) }
  var autoQuickSupportOfferedThisSession by rememberSaveable { mutableStateOf(false) }

  val smartScrollConnection = remember {
    object : NestedScrollConnection {
      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
      ): Offset {
        if (source == NestedScrollSource.UserInput) {
          if (consumed.y < -8f) {
            isBottomNavVisible = false
          } else if (consumed.y > 4f) {
            isBottomNavVisible = true
          }
        }
        return Offset.Zero
      }
    }
  }

  CompositionLocalProvider(
    LocalAppLanguage provides appLanguage,
    LocalAnimoraStrings provides strings,
    LocalLayoutDirection provides layoutDirection,
    LocalConfiguration provides localizedConfiguration,
  ) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    LaunchedEffect(currentRoute) {
      isBottomNavVisible = true
    }

    val animatorsEnabledGlobal = remember { ValueAnimator.areAnimatorsEnabled() }
    LaunchedEffect(showSplash, currentRoute, adsEnabled, quickSupportNextAllowedAtMs) {
      if (
        !showSplash &&
          animatorsEnabledGlobal &&
          adsEnabled &&
          !autoQuickSupportOfferedThisSession &&
          currentRoute == AnimoraRoutes.HOME &&
          System.currentTimeMillis() >= quickSupportNextAllowedAtMs
      ) {
        kotlinx.coroutines.delay(2200L)
        if (
          !autoQuickSupportOfferedThisSession &&
            System.currentTimeMillis() >= quickSupportNextAllowedAtMs
        ) {
          autoQuickSupportOfferedThisSession = true
          showQuickSupportSheet = true
        }
      }
    }

    val topLevelRoutes =
      remember {
        setOf(
          AnimoraRoutes.HOME,
          AnimoraRoutes.SEARCH,
          AnimoraRoutes.LIBRARY,
          AnimoraRoutes.COMMUNITY,
          AnimoraRoutes.PROFILE,
        )
      }
    val showNavBar = currentRoute in topLevelRoutes

    val navItems =
      remember(strings) {
        listOf(
          Triple(AnimoraRoutes.HOME, strings.navHome, Icons.Rounded.Home),
          Triple(AnimoraRoutes.SEARCH, strings.navDiscover, Icons.Rounded.Explore),
          Triple(AnimoraRoutes.LIBRARY, strings.navLibrary, Icons.Rounded.Bookmarks),
          Triple(AnimoraRoutes.COMMUNITY, strings.navCommunity, Icons.Rounded.Forum),
          Triple(AnimoraRoutes.PROFILE, strings.navAccount, Icons.Rounded.Person),
        )
      }

    fun navigateTopTab(routePattern: String) {
      val destination =
        when (routePattern) {
          AnimoraRoutes.SEARCH -> AnimoraRoutes.search()
          AnimoraRoutes.LIBRARY -> AnimoraRoutes.library(0)
          else -> routePattern
        }
      navController.navigate(destination) {
        popUpTo(AnimoraRoutes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavRail = maxWidth >= 600.dp

      Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
          if (showNavBar && useNavRail) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
              navItems.forEach { (route, label, icon) ->
                NavigationRailItem(
                  selected = currentRoute == route,
                  onClick = { navigateTopTab(route) },
                  icon = { Icon(icon, contentDescription = label) },
                  label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
              }
            }
          }

          Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
          ) { innerPadding ->
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .padding(innerPadding)
                  .nestedScroll(smartScrollConnection)
            ) {
              val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
              NavHost(
                navController = navController,
                startDestination = AnimoraRoutes.HOME,
                enterTransition = {
                  if (animatorsEnabled) fadeIn(animationSpec = tween(160)) else EnterTransition.None
                },
                exitTransition = {
                  if (animatorsEnabled) fadeOut(animationSpec = tween(120)) else ExitTransition.None
                },
                popEnterTransition = {
                  if (animatorsEnabled) fadeIn(animationSpec = tween(160)) else EnterTransition.None
                },
                popExitTransition = {
                  if (animatorsEnabled) fadeOut(animationSpec = tween(120)) else ExitTransition.None
                },
                modifier = Modifier.fillMaxSize(),
              ) {
                composable(AnimoraRoutes.HOME) {
                  val homeViewModel: HomeViewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            HomeViewModel(
                              catalogRepository = container.catalogRepository,
                              userRepository = container.userRepository,
                              recommendationProvider = container.recommendationProvider,
                              connectivityObserver = container.connectivityObserver,
                              sessionPreferences = container.sessionPreferences,
                            )
                          }
                        }
                    )
                  HomeScreen(
                    viewModel = homeViewModel,
                    currentUserId = currentUserId,
                    currentUserAvatarUrl = currentProfile?.avatarUrl,
                    unreadNotificationsCount = unreadNotifications,
                    onOpenDrawer = { isDrawerOpen = true },
                    onOpenNotifications = { navController.navigate(AnimoraRoutes.NOTIFICATIONS) },
                    onOpenSearch = { navigateTopTab(AnimoraRoutes.SEARCH) },
                    onOpenProfile = { navigateTopTab(AnimoraRoutes.PROFILE) },
                    onOpenAnimeDetail = { animeId ->
                      navController.navigate(AnimoraRoutes.detail(animeId))
                    },
                    onWatchAnime = { animeId, season, ep ->
                      navController.navigate(AnimoraRoutes.player(animeId, season, ep))
                    },
                    onRequireAuth = { navController.navigate(AnimoraRoutes.AUTH) },
                  )
                }

                composable(
                  route = AnimoraRoutes.SEARCH,
                  arguments =
                    listOf(
                      navArgument("preset") {
                        type = NavType.StringType
                        defaultValue = ""
                      },
                      navArgument("genre") {
                        type = NavType.StringType
                        defaultValue = ""
                      },
                    ),
                ) { entry ->
                  val preset = entry.arguments?.getString("preset")?.takeIf { it.isNotBlank() }
                  val genre = entry.arguments?.getString("genre")?.takeIf { it.isNotBlank() }
                  val searchViewModel: SearchViewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer { SearchViewModel(container.catalogRepository) }
                        }
                    )
                  SearchScreen(
                    viewModel = searchViewModel,
                    initialPreset = preset,
                    initialGenre = genre,
                    onOpenAnimeDetail = { animeId ->
                      navController.navigate(AnimoraRoutes.detail(animeId))
                    },
                  )
                }

                composable(
                  route = AnimoraRoutes.LIBRARY,
                  arguments =
                    listOf(
                      navArgument("tab") {
                        type = NavType.IntType
                        defaultValue = 0
                      }
                    ),
                ) { entry ->
                  val tab = entry.arguments?.getInt("tab") ?: 0
                  LibraryScreen(
                    viewModel = accountViewModel,
                    initialTab = tab,
                    onOpenAnimeDetail = { animeId ->
                      navController.navigate(AnimoraRoutes.detail(animeId))
                    },
                    onWatchEpisode = { animeId, season, ep ->
                      navController.navigate(AnimoraRoutes.player(animeId, season, ep))
                    },
                    onOpenDownloads = { navController.navigate(AnimoraRoutes.DOWNLOADS) },
                    onRequireAuth = { navController.navigate(AnimoraRoutes.AUTH) },
                  )
                }

                composable(AnimoraRoutes.COMMUNITY) {
                  val communityViewModel: CommunityViewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            CommunityViewModel(
                              communityRepository = container.communityRepository,
                              catalogRepository = container.catalogRepository,
                            )
                          }
                        }
                    )
                  CommunityScreen(
                    viewModel = communityViewModel,
                    currentUserId = currentUserId,
                    isAdmin = isAdmin,
                    onOpenAnimeDetail = { animeId ->
                      navController.navigate(AnimoraRoutes.detail(animeId))
                    },
                    onOpenUserProfile = { uid ->
                      navController.navigate(AnimoraRoutes.publicProfile(uid))
                    },
                    onRequireAuth = { navController.navigate(AnimoraRoutes.AUTH) },
                  )
                }

                composable(AnimoraRoutes.PROFILE) {
                  ProfileScreen(
                    viewModel = accountViewModel,
                    onOpenAuth = { navController.navigate(AnimoraRoutes.AUTH) },
                    onOpenSettings = { navController.navigate(AnimoraRoutes.SETTINGS) },
                    onOpenLibraryTab = { tab ->
                      navController.navigate(AnimoraRoutes.library(tab))
                    },
                    onOpenDownloads = { navController.navigate(AnimoraRoutes.DOWNLOADS) },
                    onOpenAdmin = { navController.navigate(AnimoraRoutes.ADMIN) },
                  )
                }

                composable(AnimoraRoutes.AUTH) {
                  AuthScreen(
                    viewModel = accountViewModel,
                    onAuthSuccess = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                  )
                }

                composable(AnimoraRoutes.SETTINGS) {
                  SettingsScreen(
                    viewModel = accountViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAuth = { navController.navigate(AnimoraRoutes.AUTH) },
                    onOpenQuickSupportBreak = { showQuickSupportSheet = true },
                  )
                }

                composable(AnimoraRoutes.NOTIFICATIONS) {
                  NotificationsScreen(
                    viewModel = accountViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAnime = { animeId ->
                      navController.navigate(AnimoraRoutes.detail(animeId))
                    },
                  )
                }

                composable(AnimoraRoutes.SCHEDULE) {
                  ScheduleScreen(
                    viewModel = accountViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAnimeDetail = { animeId ->
                      navController.navigate(AnimoraRoutes.detail(animeId))
                    },
                  )
                }

                composable(AnimoraRoutes.DOWNLOADS) {
                  DownloadsScreen(
                    viewModel = accountViewModel,
                    onBack = { navController.popBackStack() },
                    onPlayDownloadedEpisode = { animeId, season, ep ->
                      navController.navigate(AnimoraRoutes.player(animeId, season, ep))
                    },
                    onOpenAnimeDetail = { animeId ->
                      navController.navigate(AnimoraRoutes.detail(animeId))
                    },
                  )
                }

                composable(AnimoraRoutes.ADMIN) {
                  val adminViewModel: AdminViewModel =
                    viewModel(
                      factory =
                        viewModelFactory {
                          initializer {
                            AdminViewModel(
                              adminRepository = container.adminRepository,
                              streamingSourceRepository = container.streamingSourceRepository,
                              catalogRepository = container.catalogRepository,
                              sylnVideoProvider = container.sylnVideoProvider,
                              sourceHealthRepository = container.sourceHealthRepository,
                              anivexaVideoProvider = container.anivexaVideoProvider,
                              animeDocVideoProvider = container.animeDocVideoProvider,
                              managedAddonVideoProvider = container.managedAddonVideoProvider,
                              adMonetizationManager = container.adMonetizationManager,
                            )
                          }
                        }
                    )
                  AdminScreen(
                    viewModel = adminViewModel,
                    currentProfile = currentProfile,
                    onBack = { navController.popBackStack() },
                  )
                }

                composable(
                  route = AnimoraRoutes.DETAIL,
                  arguments = listOf(navArgument("animeId") { type = NavType.LongType }),
                ) { entry ->
                  val animeId = entry.arguments?.getLong("animeId") ?: 1L
                  val detailViewModel: AnimeDetailViewModel =
                    viewModel(
                      key = "detail_$animeId",
                      factory =
                        viewModelFactory {
                          initializer {
                            AnimeDetailViewModel(
                              animeId = animeId,
                              catalogRepository = container.catalogRepository,
                              streamingSourceRepository = container.streamingSourceRepository,
                              userRepository = container.userRepository,
                              communityRepository = container.communityRepository,
                              downloadManager = container.downloadManager,
                              sourceHealthRepository = container.sourceHealthRepository,
                              anivexaVideoProvider = container.anivexaVideoProvider,
                              animeDocVideoProvider = container.animeDocVideoProvider,
                              sessionPreferences = container.sessionPreferences,
                            )
                          }
                        },
                    )
                  AnimeDetailScreen(
                    viewModel = detailViewModel,
                    currentUserId = currentUserId,
                    isAdmin = isAdmin,
                    onBack = { navController.popBackStack() },
                    onWatchEpisode = { id, season, ep ->
                      navController.navigate(AnimoraRoutes.player(id, season, ep))
                    },
                    onWatchEpisodeWithProvider = { id, season, ep, providerKey, track, epId ->
                      navController.navigate(
                        AnimoraRoutes.player(
                          animeId = id,
                          season = season,
                          episode = ep,
                          providerKey = providerKey,
                          track = track,
                          providerEpisodeId = epId,
                        )
                      )
                    },
                    onOpenRelatedAnime = { relId ->
                      navController.navigate(AnimoraRoutes.detail(relId))
                    },
                    onOpenUserProfile = { uid ->
                      navController.navigate(AnimoraRoutes.publicProfile(uid))
                    },
                    onRequireAuth = { navController.navigate(AnimoraRoutes.AUTH) },
                  )
                }

                composable(
                  route = AnimoraRoutes.PLAYER,
                  arguments =
                    listOf(
                      navArgument("animeId") { type = NavType.LongType },
                      navArgument("season") { type = NavType.IntType },
                      navArgument("episode") { type = NavType.IntType },
                      navArgument("provider") {
                        type = NavType.StringType
                        defaultValue = ""
                      },
                      navArgument("track") {
                        type = NavType.StringType
                        defaultValue = ""
                      },
                      navArgument("epId") {
                        type = NavType.StringType
                        defaultValue = ""
                      },
                    ),
                ) { entry ->
                  val animeId = entry.arguments?.getLong("animeId") ?: 1L
                  val season = entry.arguments?.getInt("season") ?: 1
                  val episode = entry.arguments?.getInt("episode") ?: 1
                  val preferredProvider =
                    entry.arguments?.getString("provider")?.takeIf { it.isNotBlank() }
                  val preferredTrack =
                    entry.arguments?.getString("track")?.takeIf { it.isNotBlank() }
                  val preferredEpId =
                    entry.arguments?.getString("epId")?.takeIf { it.isNotBlank() }
                  val playerViewModel: PlayerViewModel =
                    viewModel(
                      key = "player_${animeId}_${season}_${episode}_${preferredProvider.orEmpty()}",
                      factory =
                        viewModelFactory {
                          initializer {
                            PlayerViewModel(
                              initialAnimeId = animeId,
                              initialSeason = season,
                              initialEpisode = episode,
                              catalogRepository = container.catalogRepository,
                              streamingSourceRepository = container.streamingSourceRepository,
                              userRepository = container.userRepository,
                              sessionPreferences = container.sessionPreferences,
                              videoProviderRegistry = container.videoProviderRegistry,
                              connectivityObserver = container.connectivityObserver,
                              sourceHealthRepository = container.sourceHealthRepository,
                              anivexaVideoProvider = container.anivexaVideoProvider,
                              animeDocVideoProvider = container.animeDocVideoProvider,
                              initialPreferredProvider = preferredProvider,
                              initialPreferredTrack = preferredTrack,
                              initialPreferredProviderEpisodeId = preferredEpId,
                              adMonetizationManager = container.adMonetizationManager,
                            )
                          }
                        },
                    )
                  PlayerScreen(
                    viewModel = playerViewModel,
                    currentUserId = currentUserId,
                    isAdmin = isAdmin,
                    isInPictureInPictureMode = isInPictureInPictureMode,
                    onBack = { navController.popBackStack() },
                    onOpenAdminSources = { navController.navigate(AnimoraRoutes.ADMIN) },
                  )
                }

                composable(
                  route = AnimoraRoutes.PUBLIC_PROFILE,
                  arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) { entry ->
                  val userId = entry.arguments?.getString("userId").orEmpty()
                  PublicProfileScreen(
                    userId = userId,
                    viewModel = accountViewModel,
                    onBack = { navController.popBackStack() },
                  )
                }
              }

              // Smart Auto-Hide 5-Tab Bottom Navigation Bar
              androidx.compose.animation.AnimatedVisibility(
                visible = showNavBar && !useNavRail && isBottomNavVisible,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
              ) {
                Surface(
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(horizontal = 12.dp, vertical = 10.dp)
                      .navigationBarsPadding(),
                  shape = RoundedCornerShape(24.dp),
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  tonalElevation = 8.dp,
                ) {
                  NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.0f),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                  ) {
                    navItems.forEach { (route, label, icon) ->
                      NavigationBarItem(
                        selected = currentRoute == route,
                        onClick = { navigateTopTab(route) },
                        icon = { Icon(icon, contentDescription = label) },
                        label = {
                          Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        },
                        colors =
                          NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.secondary,
                            selectedTextColor = MaterialTheme.colorScheme.secondary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                          ),
                        modifier = Modifier.testTag("nav_$route"),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Physical Left-Side Navigation Drawer Overlay
        AnimoraSideDrawer(
          isOpen = isDrawerOpen,
          profile = currentProfile,
          unreadNotificationsCount = unreadNotifications,
          contentLayoutDirection = layoutDirection,
          currentLanguage = appLanguage,
          onSelectLanguage = accountViewModel::setLanguage,
          onDismiss = { isDrawerOpen = false },
          onAction = { action ->
            when (action) {
              DrawerAction.Home -> navigateTopTab(AnimoraRoutes.HOME)
              DrawerAction.Notifications -> navController.navigate(AnimoraRoutes.NOTIFICATIONS)
              DrawerAction.Search -> navigateTopTab(AnimoraRoutes.SEARCH)
              DrawerAction.RandomAnime -> {
                accountViewModel.openRandomAnime(
                  onFound = { animeId -> navController.navigate(AnimoraRoutes.detail(animeId)) }
                )
              }
              DrawerAction.Community -> navigateTopTab(AnimoraRoutes.COMMUNITY)
              DrawerAction.Popular -> {
                navController.navigate(AnimoraRoutes.search(preset = "popular")) {
                  launchSingleTop = true
                }
              }
              DrawerAction.LatestReleases -> {
                navController.navigate(AnimoraRoutes.search(preset = "latest")) {
                  launchSingleTop = true
                }
              }
              DrawerAction.AiringSchedule -> navController.navigate(AnimoraRoutes.SCHEDULE)
              DrawerAction.Upcoming -> {
                navController.navigate(AnimoraRoutes.search(preset = "upcoming")) {
                  launchSingleTop = true
                }
              }
              DrawerAction.Library -> navigateTopTab(AnimoraRoutes.LIBRARY)
              DrawerAction.Favorites -> navController.navigate(AnimoraRoutes.library(0))
              DrawerAction.WatchHistory -> navController.navigate(AnimoraRoutes.library(4))
              DrawerAction.MyList -> navController.navigate(AnimoraRoutes.library(2))
              DrawerAction.Downloads -> navController.navigate(AnimoraRoutes.DOWNLOADS)
              DrawerAction.Settings -> navController.navigate(AnimoraRoutes.SETTINGS)
              DrawerAction.About -> showAboutDialog = true
              DrawerAction.AccountOrSignIn -> {
                if (currentProfile != null) navigateTopTab(AnimoraRoutes.PROFILE)
                else navController.navigate(AnimoraRoutes.AUTH)
              }
            }
          },
        )

        if (showAboutDialog) {
          AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(strings.aboutAnimora) },
            text = { Text(strings.aboutAnimoraBody, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
              TextButton(onClick = { showAboutDialog = false }) {
                Text(strings.okButton, color = MaterialTheme.colorScheme.onSurface)
              }
            },
          )
        }

        if (showQuickSupportSheet) {
          QuickSupportAdBreakSheet(
            onTryShowAdMob = accountViewModel::tryShowAdMobInterstitial,
            onPreloadAd = accountViewModel::preloadInterstitialAd,
            onWatchedCompleted = { accountViewModel.recordQuickSupportWatched() },
            onSnooze = { accountViewModel.snoozeQuickSupportBreak() },
            onDismiss = { showQuickSupportSheet = false },
          )
        }

        AnimoraSplashOverlay(
          visible = showSplash,
          onFinished = { showSplash = false },
        )
      }
    }
  }
}
