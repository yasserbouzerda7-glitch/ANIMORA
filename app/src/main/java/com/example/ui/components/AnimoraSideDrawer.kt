package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Upcoming
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.local.ProfileEntity
import com.example.ui.theme.AnimoraBrandViolet
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DeepMidnight
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoyalViolet
import com.example.ui.theme.SurfaceBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

sealed interface DrawerAction {
  data object Home : DrawerAction
  data object Notifications : DrawerAction
  data object Search : DrawerAction
  data object RandomAnime : DrawerAction
  data object Community : DrawerAction
  data object Popular : DrawerAction
  data object LatestReleases : DrawerAction
  data object AiringSchedule : DrawerAction
  data object Upcoming : DrawerAction
  data object Library : DrawerAction
  data object Favorites : DrawerAction
  data object WatchHistory : DrawerAction
  data object MyList : DrawerAction
  data object Settings : DrawerAction
  data object About : DrawerAction
  data object AccountOrSignIn : DrawerAction
}

@Composable
fun AnimoraSideDrawer(
  isOpen: Boolean,
  profile: ProfileEntity?,
  unreadNotificationsCount: Int,
  contentLayoutDirection: LayoutDirection,
  onDismiss: () -> Unit,
  onAction: (DrawerAction) -> Unit,
) {
  val strings = LocalAnimoraStrings.current

  BackHandler(enabled = isOpen) {
    onDismiss()
  }

  // Always enforce physical LTR for the outer overlay so drawer ALWAYS slides from the physical LEFT edge
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(modifier = Modifier.fillMaxSize()) {
      AnimatedVisibility(
        visible = isOpen,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(ObsidianBlack.copy(alpha = 0.68f))
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
              )
        )
      }

      AnimatedVisibility(
        visible = isOpen,
        enter = slideInHorizontally(initialOffsetX = { -it }),
        exit = slideOutHorizontally(targetOffsetX = { -it }),
        modifier = Modifier.align(Alignment.CenterStart),
      ) {
        CompositionLocalProvider(LocalLayoutDirection provides contentLayoutDirection) {
          Surface(
            modifier =
              Modifier.fillMaxHeight()
                .fillMaxWidth(0.76f)
                .widthIn(min = 260.dp, max = 340.dp)
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  onClick = {},
                )
                .testTag("animora_left_drawer"),
            color = DeepMidnight,
            border = BorderStroke(1.dp, SurfaceBorder),
            shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
          ) {
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .statusBarsPadding()
                  .navigationBarsPadding()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              // Top Logo + Close Button
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                AnimoraLogo(iconSize = 26.dp, showWordmark = true)
                IconButton(
                  onClick = onDismiss,
                  modifier = Modifier.size(44.dp).testTag("close_drawer_button"),
                ) {
                  Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextPrimary)
                }
              }

              // User Card
              Surface(
                onClick = {
                  onDismiss()
                  onAction(DrawerAction.AccountOrSignIn)
                },
                shape = RoundedCornerShape(16.dp),
                color = CharcoalSurface,
                border = BorderStroke(1.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  if (!profile?.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                      model = profile!!.avatarUrl,
                      contentDescription = profile.username,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.size(42.dp).clip(CircleShape),
                    )
                  } else {
                    Surface(
                      modifier = Modifier.size(42.dp),
                      shape = CircleShape,
                      color = RoyalViolet,
                    ) {
                      Icon(
                        Icons.Rounded.Person,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.padding(9.dp),
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = profile?.username ?: strings.continueWithGoogle,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = TextPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = profile?.email ?: strings.googleAuthVerifiedNote,
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }

              // Account & Main
              DrawerGroupCard(title = strings.drawerAccountSection) {
                DrawerMenuRow(Icons.Rounded.Home, strings.navHome) {
                  onDismiss(); onAction(DrawerAction.Home)
                }
                DrawerMenuRow(
                  icon = Icons.Rounded.Notifications,
                  label = strings.notificationsTitle,
                  badgeCount = unreadNotificationsCount,
                ) {
                  onDismiss(); onAction(DrawerAction.Notifications)
                }
              }

              // Discover
              DrawerGroupCard(title = strings.drawerDiscoverSection) {
                DrawerMenuRow(Icons.Rounded.Search, strings.navDiscover) {
                  onDismiss(); onAction(DrawerAction.Search)
                }
                DrawerMenuRow(Icons.Rounded.Casino, strings.randomAnime) {
                  onDismiss(); onAction(DrawerAction.RandomAnime)
                }
              }

              // Community
              DrawerGroupCard(title = strings.drawerCommunitySection) {
                DrawerMenuRow(Icons.Rounded.Forum, strings.navCommunity) {
                  onDismiss(); onAction(DrawerAction.Community)
                }
              }

              // Anime
              DrawerGroupCard(title = strings.drawerAnimeSection) {
                DrawerMenuRow(Icons.Rounded.Whatshot, strings.popularAnime) {
                  onDismiss(); onAction(DrawerAction.Popular)
                }
                DrawerMenuRow(Icons.Rounded.NewReleases, strings.latestReleases) {
                  onDismiss(); onAction(DrawerAction.LatestReleases)
                }
                DrawerMenuRow(Icons.Rounded.CalendarMonth, strings.airingSchedule) {
                  onDismiss(); onAction(DrawerAction.AiringSchedule)
                }
                DrawerMenuRow(Icons.Rounded.Upcoming, strings.upcomingAnime) {
                  onDismiss(); onAction(DrawerAction.Upcoming)
                }
              }

              // My Space
              DrawerGroupCard(title = strings.drawerMySpaceSection) {
                DrawerMenuRow(Icons.Rounded.Bookmark, strings.navLibrary) {
                  onDismiss(); onAction(DrawerAction.Library)
                }
                DrawerMenuRow(Icons.Rounded.Favorite, strings.favoritesTab) {
                  onDismiss(); onAction(DrawerAction.Favorites)
                }
                DrawerMenuRow(Icons.Rounded.History, strings.historyTab) {
                  onDismiss(); onAction(DrawerAction.WatchHistory)
                }
                DrawerMenuRow(Icons.AutoMirrored.Rounded.PlaylistPlay, strings.watchlistTab) {
                  onDismiss(); onAction(DrawerAction.MyList)
                }
              }

              // Settings & Info
              DrawerGroupCard(title = strings.drawerSettingsSection) {
                DrawerMenuRow(Icons.Rounded.Settings, strings.settingsTitle) {
                  onDismiss(); onAction(DrawerAction.Settings)
                }
              }

              DrawerGroupCard(title = strings.drawerInfoSection) {
                DrawerMenuRow(Icons.Rounded.Info, strings.aboutAnimora) {
                  onDismiss(); onAction(DrawerAction.About)
                }
              }

              Spacer(modifier = Modifier.height(12.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DrawerGroupCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
      color = TextSecondary,
      modifier = Modifier.padding(horizontal = 6.dp),
    )
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = CharcoalSurface,
      border = BorderStroke(1.dp, SurfaceBorder),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(vertical = 4.dp)) {
        content()
      }
    }
  }
}

@Composable
private fun DrawerMenuRow(
  icon: ImageVector,
  label: String,
  badgeCount: Int = 0,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = ElectricBlue,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
      color = TextPrimary,
      modifier = Modifier.weight(1f),
    )
    if (badgeCount > 0) {
      Surface(
        shape = CircleShape,
        color = AnimoraBrandViolet,
      ) {
        Text(
          text = badgeCount.coerceAtMost(99).toString(),
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
      }
    }
  }
}
