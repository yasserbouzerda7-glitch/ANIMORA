package com.example.ui.screens.account

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.NoAdultContent
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.i18n.AnimoraLocaleManager
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.local.AnimoraThemeMode
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.SunsetCrimson
import com.example.ui.theme.SunsetRoseTextSecondary
import com.example.ui.theme.SunsetSkyAction
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  viewModel: AccountViewModel,
  onBack: () -> Unit,
  onOpenAuth: () -> Unit,
  onOpenQuickSupportBreak: () -> Unit = {},
) {
  val strings = LocalAnimoraStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  val profile by viewModel.currentProfile.collectAsStateWithLifecycle()
  val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
  val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
  val orientationMode by viewModel.orientationMode.collectAsStateWithLifecycle()
  val hapticFeedback by viewModel.hapticFeedbackEnabled.collectAsStateWithLifecycle()

  val showContinueWatchingHome by viewModel.showContinueWatchingHome.collectAsStateWithLifecycle()
  val useThumbnailsInHistory by viewModel.useThumbnailsInHistory.collectAsStateWithLifecycle()

  val notificationsAllReleases by viewModel.notificationsAllReleases.collectAsStateWithLifecycle()
  val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()

  val matureContentAllowed by viewModel.matureContentAllowed.collectAsStateWithLifecycle()
  val alwaysWarnMature18 by viewModel.alwaysWarnMature18.collectAsStateWithLifecycle()
  val hiddenTitles by viewModel.hiddenTitles.collectAsStateWithLifecycle()
  val hiddenGenres by viewModel.hiddenGenres.collectAsStateWithLifecycle()

  val preferredVideoPlayer by viewModel.preferredVideoPlayer.collectAsStateWithLifecycle()
  val preferredExternalPlayer by viewModel.preferredExternalPlayer.collectAsStateWithLifecycle()
  val internalPlayerHwPerf by viewModel.internalPlayerHwPerf.collectAsStateWithLifecycle()
  val autoPlayNext by viewModel.autoPlayNext.collectAsStateWithLifecycle()
  val dataSaver by viewModel.dataSaver.collectAsStateWithLifecycle()
  val subtitlePref by viewModel.preferredSubtitleLang.collectAsStateWithLifecycle()
  val preferredQuality by viewModel.preferredQuality.collectAsStateWithLifecycle()
  val defaultSpeed by viewModel.defaultPlaybackSpeed.collectAsStateWithLifecycle()
  val skipIntro by viewModel.skipIntroEnabled.collectAsStateWithLifecycle()
  val skipOutro by viewModel.skipOutroEnabled.collectAsStateWithLifecycle()

  val maxConcurrentDownloads by viewModel.maxConcurrentDownloads.collectAsStateWithLifecycle()
  val wifiOnlyDownloads by viewModel.wifiOnlyDownloads.collectAsStateWithLifecycle()
  val blockedUsers by viewModel.blockedUsers.collectAsStateWithLifecycle()
  val publicProfileEnabled by viewModel.publicProfileEnabled.collectAsStateWithLifecycle()

  var cacheSizeMb by remember { mutableDoubleStateOf(0.0) }
  LaunchedEffect(Unit) {
    cacheSizeMb = viewModel.calculateCacheSizeMb(context)
  }

  var showThemeDialog by remember { mutableStateOf(false) }
  var showOrientationDialog by remember { mutableStateOf(false) }
  var showLanguageDialog by remember { mutableStateOf(false) }
  var showHiddenTitlesDialog by remember { mutableStateOf(false) }
  var showHiddenGenresDialog by remember { mutableStateOf(false) }
  var showPreferredPlayerDialog by remember { mutableStateOf(false) }
  var showExternalPlayerDialog by remember { mutableStateOf(false) }
  var showHwPerfDialog by remember { mutableStateOf(false) }
  var showInternalPlayerPrefsDialog by remember { mutableStateOf(false) }
  var showMaxDownloadsDialog by remember { mutableStateOf(false) }
  var showBlockedUsersDialog by remember { mutableStateOf(false) }
  var showSessionsDialog by remember { mutableStateOf(false) }
  var showDeleteAccountDialog by remember { mutableStateOf(false) }
  var showHelpDialog by remember { mutableStateOf(false) }
  var showWhatsNewDialog by remember { mutableStateOf(false) }
  var showAboutDialog by remember { mutableStateOf(false) }
  var showTermsDialog by remember { mutableStateOf(false) }
  var showPrivacyDialog by remember { mutableStateOf(false) }
  var showActivityInfoDialog by remember { mutableStateOf<String?>(null) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.setNotificationsEnabled(granted)
    }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .padding(innerPadding)
          .statusBarsPadding()
          .navigationBarsPadding()
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
          Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = strings.backAction,
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Text(
          text = strings.settingsTitle,
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // 1. المظهر واللغة
        item { SettingsSectionLabel("المظهر") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionCard(
              icon = Icons.Rounded.Palette,
              title = "تعديل ألوان الثيم",
              subtitle = themeModeLabel(themeMode, strings),
              onClick = { showThemeDialog = true },
            )
            SettingsActionCard(
              icon = Icons.Rounded.ScreenRotation,
              title = "الاتجاه",
              subtitle =
                when (orientationMode) {
                  "PORTRAIT" -> "عمودي فقط"
                  "LANDSCAPE" -> "أفقي فقط"
                  else -> "يُحدّد تلقائياً"
                },
              onClick = { showOrientationDialog = true },
            )
            SettingsToggleCard(
              icon = Icons.Rounded.Vibration,
              title = "الاستجابة اللمسية",
              checked = hapticFeedback,
              onCheckedChange = viewModel::setHapticFeedbackEnabled,
            )
            // Compact Language Selector Card preserving required testTags
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.clickable { showLanguageDialog = true },
                ) {
                  Icon(
                    Icons.Rounded.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    strings.languageSetting,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.testTag("settings_layout_direction_badge"),
                  ) {
                    Text(
                      text = strings.layoutDirectionLabel,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  AnimoraLocaleManager.supportedLanguages.forEach { lang ->
                    FilterChip(
                      selected = appLanguage == lang,
                      onClick = { viewModel.setLanguage(lang) },
                      label = { Text("${lang.displayName} (${lang.code.uppercase()})") },
                      colors =
                        FilterChipDefaults.filterChipColors(
                          selectedContainerColor = SunsetCrimson,
                          selectedLabelColor = Color.White,
                          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                      modifier = Modifier.testTag("settings_lang_${lang.code}"),
                    )
                  }
                }
              }
            }
          }
        }

        // 2. سجل المشاهدة
        item { SettingsSectionLabel("سجل المشاهدة") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsToggleCard(
              icon = Icons.Rounded.History,
              title = "عرض «متابعة المشاهدة» في الصفحة الرئيسية",
              checked = showContinueWatchingHome,
              onCheckedChange = viewModel::setShowContinueWatchingHome,
            )
            SettingsToggleCard(
              icon = Icons.Rounded.Image,
              title = "استخدام الصور المصغّرة في سجل المشاهدة",
              checked = useThumbnailsInHistory,
              onCheckedChange = viewModel::setUseThumbnailsInHistory,
            )
            SettingsActionCard(
              icon = Icons.Rounded.CleaningServices,
              title = strings.clearSearchHistoryAction,
              subtitle = "مسح عمليات البحث المحفوظة",
              onClick = {
                viewModel.clearSearchHistory()
                scope.launch { snackbarHostState.showSnackbar(strings.cacheClearedMessage) }
              },
            )
          }
        }

        // 3. الإشعارات
        item { SettingsSectionLabel("الإشعارات") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsToggleCard(
              icon = Icons.Rounded.Notifications,
              title = "الإشعار عن كل الإصدارات",
              checked = notificationsAllReleases,
              onCheckedChange = viewModel::setNotificationsAllReleases,
            )
            SettingsToggleCard(
              icon = Icons.Rounded.Notifications,
              title = strings.notificationsSetting,
              checked = notificationsEnabled,
              onCheckedChange = { wantEnable ->
                if (wantEnable && Build.VERSION.SDK_INT >= 33) {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                  viewModel.setNotificationsEnabled(wantEnable)
                }
              },
            )
          }
        }

        // 4. قيود المحتوى
        item { SettingsSectionLabel("قيود المحتوى") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionCard(
              icon = Icons.Rounded.NoAdultContent,
              title = "قيود المحتوى",
              subtitle = if (matureContentAllowed) "محتوى 18+ مسموح" else "محتوى +18 مقيد",
              onClick = { viewModel.setMatureContentAllowed(!matureContentAllowed) },
            )
            SettingsToggleCard(
              icon = Icons.Rounded.WarningAmber,
              title = "التنبيه دائماً بخصوص محتوى +18",
              checked = alwaysWarnMature18,
              onCheckedChange = viewModel::setAlwaysWarnMature18,
            )
            SettingsActionCard(
              icon = Icons.Rounded.VisibilityOff,
              title = "العناوين المخفية",
              subtitle = "لديك ${hiddenTitles.size} عناوين مخفية",
              onClick = { showHiddenTitlesDialog = true },
            )
            SettingsActionCard(
              icon = Icons.Rounded.VisibilityOff,
              title = "الأنواع المخفية",
              subtitle = "لديك ${hiddenGenres.size} تصنيفات مخفية",
              onClick = { showHiddenGenresDialog = true },
            )
          }
        }

        // 5. مشغل الفيديو
        item { SettingsSectionLabel("مشغل الفيديو") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionCard(
              icon = Icons.Rounded.PlayCircleOutline,
              title = "مشغل الفيديو المفضل",
              subtitle =
                if (preferredVideoPlayer == "EXTERNAL_ASK") "مشغل خارجي أو اختيار تلقائي"
                else "المشغل الداخلي فقط",
              onClick = { showPreferredPlayerDialog = true },
            )
            SettingsActionCard(
              icon = Icons.Rounded.SmartDisplay,
              title = "مشغل الفيديو الخارجي المفضل",
              subtitle = preferredExternalPlayer.ifBlank { "لم يتم اختيار مشغل بعد" },
              onClick = { showExternalPlayerDialog = true },
            )
            SettingsActionCard(
              icon = Icons.Rounded.Speed,
              title = "أداء العتاد للمشغل الداخلي",
              subtitle =
                when (internalPlayerHwPerf) {
                  "HIGH" -> "أداء عالٍ - تسريع عتاد كامل"
                  "LOW" -> "وضع توفير الطاقة"
                  else -> "أداء متوسط - موصى به"
                },
              onClick = { showHwPerfDialog = true },
            )
            SettingsActionCard(
              icon = Icons.Rounded.Tune,
              title = "إعدادات المشغل الداخلي",
              subtitle = "تخصيص عناصر التحكم والإيماءات والتشغيل",
              onClick = { showInternalPlayerPrefsDialog = true },
            )
          }
        }

        // 6. التنزيلات
        item { SettingsSectionLabel("التنزيلات") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionCard(
              icon = Icons.Rounded.Download,
              title = "الحد الأقصى للتنزيلات المتزامنة",
              subtitle = "تنزيلات في نفس الوقت $maxConcurrentDownloads",
              onClick = { showMaxDownloadsDialog = true },
            )
            SettingsToggleCard(
              icon = Icons.Rounded.Download,
              title = strings.wifiOnlyDownloadsSetting,
              checked = wifiOnlyDownloads,
              onCheckedChange = viewModel::setWifiOnlyDownloads,
            )
          }
        }

        // 7. التعليقات
        item { SettingsSectionLabel("التعليقات") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionCard(
              icon = Icons.Rounded.Forum,
              title = "سجل التعليقات",
              subtitle = "إدارة سجل تعليقاتك",
              onClick = { showActivityInfoDialog = "تستطيع إدارة ومراجعة كافة تعليقاتك من داخل صفحات الأنمي وتبويب المجتمع." },
            )
            SettingsActionCard(
              icon = Icons.Rounded.RateReview,
              title = "سجل المراجعات",
              subtitle = "إدارة سجل مراجعاتك",
              onClick = { showActivityInfoDialog = "تقييماتك ومراجعاتك تظهر في قسم المراجعات داخل تفاصيل كل أنمي." },
            )
            SettingsActionCard(
              icon = Icons.Rounded.SentimentSatisfiedAlt,
              title = "سجل التفاعلات",
              subtitle = "إدارة سجل تفاعلاتك مع التعليقات",
              onClick = { showActivityInfoDialog = "يتم حفظ إعجاباتك بالشخصيات والتعليقات تلقائياً مع حسابك." },
            )
            SettingsActionCard(
              icon = Icons.Rounded.Block,
              title = "المستخدمون المحظورون",
              subtitle = "لقد حظرت ${blockedUsers.size} مستخدمين",
              onClick = { showBlockedUsersDialog = true },
            )
          }
        }

        // 8. التخزين المؤقت
        item { SettingsSectionLabel("التخزين المؤقت") }
        item {
          val formattedCache = AnimoraLocaleManager.formatDecimal(cacheSizeMb, 1, appLanguage)
          SettingsActionCard(
            icon = Icons.Rounded.CleaningServices,
            title = "تنظيف الذاكرة المؤقتة",
            subtitle = "$formattedCache MB",
            modifier = Modifier.testTag("settings_clear_cache"),
            onClick = {
              viewModel.clearImageAndApiCache(context) { freed ->
                scope.launch {
                  cacheSizeMb = viewModel.calculateCacheSizeMb(context)
                  val mb = freed / (1024.0 * 1024.0)
                  val formattedMb = AnimoraLocaleManager.formatDecimal(mb, 2, appLanguage)
                  snackbarHostState.showSnackbar("${strings.cacheClearedMessage} ($formattedMb MB)")
                }
              }
            },
          )
        }

        // 9. الخصوصية والأمان
        item { SettingsSectionLabel("الخصوصية والأمان") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsToggleCard(
              icon = Icons.Rounded.Language,
              title = strings.publicProfileLabel,
              checked = publicProfileEnabled,
              onCheckedChange = viewModel::setPublicProfileEnabled,
            )
            SettingsActionCard(
              icon = Icons.Rounded.Login,
              title = "جلسات تسجيل الدخول",
              subtitle = "إدارة طرق تسجيل الدخول والجلسات النشطة",
              onClick = { showSessionsDialog = true },
            )
            if (profile != null) {
              SettingsActionCard(
                icon = Icons.Rounded.DeleteForever,
                title = "حذف حسابي",
                subtitle = "أرغب في حذف حسابي وجميع بياناتي",
                titleColor = CrimsonError,
                iconTint = CrimsonError,
                onClick = { showDeleteAccountDialog = true },
              )
            }
          }
        }

        // 10. الدعم
        item { SettingsSectionLabel("الدعم") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionCard(
              icon = Icons.Rounded.SupportAgent,
              title = "أحتاج مساعدة",
              subtitle = "شروحات، ملاحظات، اقتراحات، مشاكل تقنية",
              onClick = { showHelpDialog = true },
            )
            SettingsActionCard(
              icon = Icons.Rounded.Favorite,
              title = "استراحة دعم سريعة",
              subtitle = "ادعم استمرارية خوادم ANIMORA بإعلان سريع",
              iconTint = SunsetCrimson,
              onClick = onOpenQuickSupportBreak,
            )
          }
        }

        // 11. حول التطبيق
        item { SettingsSectionLabel("حول التطبيق") }
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsActionCard(
              icon = Icons.Rounded.CheckCircle,
              title = "التحديثات",
              subtitle = "التطبيق محدّث",
              iconTint = EmeraldSuccess,
              onClick = {
                scope.launch {
                  snackbarHostState.showSnackbar("أنت تستخدم أحدث إصدار من ANIMORA (${BuildConfig.VERSION_NAME})")
                }
              },
            )
            SettingsActionCard(
              icon = Icons.Rounded.ListAlt,
              title = "ما الجديد في التطبيق؟",
              subtitle = "اطلع على التغييرات الجديدة في التطبيق",
              onClick = { showWhatsNewDialog = true },
            )
            SettingsActionCard(
              icon = Icons.Rounded.Share,
              title = "شارك التطبيق",
              subtitle = "شارك التطبيق مع أصدقائك!",
              onClick = {
                val shareIntent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                      Intent.EXTRA_TEXT,
                      "شاهد أحدث الأنميات بجودة عالية عبر تطبيق ANIMORA!",
                    )
                  }
                runCatching { context.startActivity(Intent.createChooser(shareIntent, "شارك ANIMORA")) }
              },
            )
          }
        }

        // 12. الجلسة & التذييل
        item { SettingsSectionLabel("الجلسة") }
        item {
          if (profile != null) {
            SettingsActionCard(
              icon = Icons.AutoMirrored.Rounded.Logout,
              title = strings.logoutButton,
              subtitle = null,
              titleColor = CrimsonError,
              iconTint = CrimsonError,
              modifier = Modifier.testTag("settings_logout_button"),
              onClick = { viewModel.logout(context) },
            )
          } else {
            SettingsActionCard(
              icon = Icons.Rounded.Login,
              title = strings.continueWithGoogle,
              subtitle = "سجل الدخول لمزامنة قائمتك وصورتك الشخصية",
              titleColor = SunsetCrimson,
              iconTint = SunsetCrimson,
              onClick = onOpenAuth,
            )
          }
        }

        item {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "تطبيقاتنا ↗",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.clickable { showAboutDialog = true },
            )
            Row(
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "By using our app, you agree to our ",
                style = MaterialTheme.typography.bodySmall,
                color = SunsetRoseTextSecondary,
              )
              Text(
                text = "Terms of service",
                style = MaterialTheme.typography.bodySmall,
                color = SunsetSkyAction,
                modifier = Modifier.clickable { showTermsDialog = true },
              )
              Text(
                text = ", ",
                style = MaterialTheme.typography.bodySmall,
                color = SunsetRoseTextSecondary,
              )
              Text(
                text = "Privacy policy",
                style = MaterialTheme.typography.bodySmall,
                color = SunsetSkyAction,
                modifier = Modifier.clickable { showPrivacyDialog = true },
              )
            }
            Text(
              text = "v${BuildConfig.VERSION_NAME}",
              style = MaterialTheme.typography.labelSmall,
              color = SunsetRoseTextSecondary,
            )
          }
        }
      }
    }
  }

  // Dialogs
  if (showThemeDialog) {
    val options =
      listOf(
        AnimoraThemeMode.SUNSET_FLAMES to strings.themeSunsetFlames,
        AnimoraThemeMode.SYSTEM to strings.themeSystem,
        AnimoraThemeMode.LIGHT to strings.themeLight,
        AnimoraThemeMode.OBSIDIAN_VIOLET to strings.themeObsidian,
        AnimoraThemeMode.MIDNIGHT_BLUE to strings.themeMidnight,
        AnimoraThemeMode.AMOLED_BLACK to strings.themeAmoled,
      )
    AlertDialog(
      onDismissRequest = { showThemeDialog = false },
      title = { Text("تعديل ألوان الثيم") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          options.forEach { (mode, label) ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.setThemeMode(mode)
                    showThemeDialog = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = themeMode == mode, onClick = null)
              Spacer(Modifier.width(8.dp))
              Text(label, color = MaterialTheme.colorScheme.onSurface)
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showThemeDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showOrientationDialog) {
    val options = listOf("AUTO" to "يُحدّد تلقائياً", "PORTRAIT" to "عمودي", "LANDSCAPE" to "أفقي")
    AlertDialog(
      onDismissRequest = { showOrientationDialog = false },
      title = { Text("الاتجاه") },
      text = {
        Column {
          options.forEach { (code, label) ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.setOrientationMode(code)
                    showOrientationDialog = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = orientationMode == code, onClick = null)
              Spacer(Modifier.width(8.dp))
              Text(label)
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showOrientationDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showLanguageDialog) {
    AlertDialog(
      onDismissRequest = { showLanguageDialog = false },
      title = { Text(strings.languageSetting) },
      text = {
        Column {
          AnimoraLocaleManager.supportedLanguages.forEach { lang ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.setLanguage(lang)
                    showLanguageDialog = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = appLanguage == lang, onClick = null)
              Spacer(Modifier.width(8.dp))
              Text("${lang.displayName} (${lang.code.uppercase()})")
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showLanguageDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showHiddenTitlesDialog) {
    var inputTitle by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showHiddenTitlesDialog = false },
      title = { Text("العناوين المخفية") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = inputTitle,
              onValueChange = { inputTitle = it },
              placeholder = { Text("أضف اسم أنمي لإخفائه") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = {
                viewModel.addHiddenTitle(inputTitle)
                inputTitle = ""
              }
            ) {
              Text("إضافة")
            }
          }
          if (hiddenTitles.isEmpty()) {
            Text("لا توجد عناوين مخفية حالياً.", color = SunsetRoseTextSecondary)
          } else {
            hiddenTitles.forEach { title ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(title, modifier = Modifier.weight(1f))
                TextButton(onClick = { viewModel.removeHiddenTitle(title) }) { Text("إزالة") }
              }
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showHiddenTitlesDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showHiddenGenresDialog) {
    val allGenres = listOf("Ecchi", "Harem", "Horror", "Mecha", "Slice of Life", "Sports", "Music")
    AlertDialog(
      onDismissRequest = { showHiddenGenresDialog = false },
      title = { Text("الأنواع المخفية") },
      text = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          allGenres.forEach { genre ->
            FilterChip(
              selected = genre in hiddenGenres,
              onClick = { viewModel.toggleHiddenGenre(genre) },
              label = { Text(genre) },
            )
          }
        }
      },
      confirmButton = { TextButton(onClick = { showHiddenGenresDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showPreferredPlayerDialog) {
    val options = listOf("INTERNAL_ONLY" to "المشغل الداخلي فقط", "EXTERNAL_ASK" to "السؤال قبل التشغيل")
    AlertDialog(
      onDismissRequest = { showPreferredPlayerDialog = false },
      title = { Text("مشغل الفيديو المفضل") },
      text = {
        Column {
          options.forEach { (code, label) ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.setPreferredVideoPlayer(code)
                    showPreferredPlayerDialog = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = preferredVideoPlayer == code, onClick = null)
              Spacer(Modifier.width(8.dp))
              Text(label)
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showPreferredPlayerDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showExternalPlayerDialog) {
    val options = listOf("" to "لم يتم اختيار مشغل بعد", "VLC" to "VLC Media Player", "MX Player" to "MX Player")
    AlertDialog(
      onDismissRequest = { showExternalPlayerDialog = false },
      title = { Text("مشغل الفيديو الخارجي المفضل") },
      text = {
        Column {
          options.forEach { (code, label) ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.setPreferredExternalPlayer(code)
                    showExternalPlayerDialog = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = preferredExternalPlayer == code, onClick = null)
              Spacer(Modifier.width(8.dp))
              Text(label)
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showExternalPlayerDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showHwPerfDialog) {
    val options =
      listOf(
        "HIGH" to "أداء عالٍ",
        "MEDIUM" to "أداء متوسط - موصى به",
        "LOW" to "وضع توفير الطاقة",
      )
    AlertDialog(
      onDismissRequest = { showHwPerfDialog = false },
      title = { Text("أداء العتاد للمشغل الداخلي") },
      text = {
        Column {
          options.forEach { (code, label) ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.setInternalPlayerHwPerf(code)
                    showHwPerfDialog = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = internalPlayerHwPerf == code, onClick = null)
              Spacer(Modifier.width(8.dp))
              Text(label)
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showHwPerfDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showInternalPlayerPrefsDialog) {
    AlertDialog(
      onDismissRequest = { showInternalPlayerPrefsDialog = false },
      title = { Text("إعدادات المشغل الداخلي") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          SettingsToggleRow(strings.autoPlaySetting, autoPlayNext, viewModel::setAutoPlayNext)
          SettingsToggleRow(strings.skipIntroSetting, skipIntro, viewModel::setSkipIntroEnabled)
          SettingsToggleRow(strings.skipOutroSetting, skipOutro, viewModel::setSkipOutroEnabled)
          SettingsToggleRow(strings.dataSaverSetting, dataSaver, viewModel::setDataSaver)
          HorizontalDivider()
          Text(strings.preferredQualitySetting, style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("AUTO", "1080p", "720p", "480p").forEach { q ->
              FilterChip(
                selected = preferredQuality == q,
                onClick = { viewModel.setPreferredQuality(q) },
                label = { Text(q) },
              )
            }
          }
          Text(strings.subtitlePrefSetting, style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("AR", "EN", "FR", "OFF").forEach { code ->
              FilterChip(
                selected = subtitlePref == code,
                onClick = { viewModel.setPreferredSubtitleLang(code) },
                label = { Text(code) },
              )
            }
          }
          Text(strings.playbackSpeedSetting, style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { spd ->
              FilterChip(
                selected = defaultSpeed == spd,
                onClick = { viewModel.setDefaultPlaybackSpeed(spd) },
                label = { Text("${spd}x") },
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showInternalPlayerPrefsDialog = false }) { Text(strings.okButton) }
      },
    )
  }

  if (showMaxDownloadsDialog) {
    AlertDialog(
      onDismissRequest = { showMaxDownloadsDialog = false },
      title = { Text("الحد الأقصى للتنزيلات المتزامنة") },
      text = {
        Column {
          (1..5).forEach { count ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.setMaxConcurrentDownloads(count)
                    showMaxDownloadsDialog = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = maxConcurrentDownloads == count, onClick = null)
              Spacer(Modifier.width(8.dp))
              Text("تنزيلات في نفس الوقت $count")
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showMaxDownloadsDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showBlockedUsersDialog) {
    var inputUser by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showBlockedUsersDialog = false },
      title = { Text("المستخدمون المحظورون") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = inputUser,
              onValueChange = { inputUser = it },
              placeholder = { Text("اسم المستخدم") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = {
                viewModel.blockUser(inputUser)
                inputUser = ""
              }
            ) {
              Text("حظر")
            }
          }
          if (blockedUsers.isEmpty()) {
            Text("لم تقم بحظر أي مستخدم بعد.", color = SunsetRoseTextSecondary)
          } else {
            blockedUsers.forEach { uname ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(uname, modifier = Modifier.weight(1f))
                TextButton(onClick = { viewModel.unblockUser(uname) }) { Text("إلغاء الحظر") }
              }
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showBlockedUsersDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showSessionsDialog) {
    AlertDialog(
      onDismissRequest = { showSessionsDialog = false },
      title = { Text("جلسات تسجيل الدخول") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("الحساب الحالي: ${profile?.username ?: "زائر"}")
          Text("البريد: ${profile?.email ?: "غير مسجل"}")
          Text(
            text = if (viewModel.isSupabaseConfigured) "المزامنة السحابية: مفعّلة" else "المزامنة: وضع محلي آمن",
            color = EmeraldSuccess,
          )
        }
      },
      confirmButton = { TextButton(onClick = { showSessionsDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showDeleteAccountDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteAccountDialog = false },
      title = { Text("تأكيد حذف الحساب", color = CrimsonError) },
      text = {
        Text("سيؤدي هذا إلى حذف بيانات ملفك الشخصي المحلي وسجلك وقائمتك المفضلة نهائياً. هل أنت متأكد؟")
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteCurrentAccount(context) { showDeleteAccountDialog = false }
          },
          colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
        ) {
          Text("حذف نهائي", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteAccountDialog = false }) { Text(strings.cancelButton) }
      },
    )
  }

  if (showHelpDialog) {
    AlertDialog(
      onDismissRequest = { showHelpDialog = false },
      title = { Text("أحتاج مساعدة") },
      text = {
        Text(
          "في حال واجهت مشكلة في تشغيل حلقة، يمكنك التبديل بين المصادر من داخل المشغل أو استخدام قسم الإبلاغ عن المصادر. كافة ملفات الشخصيات وصورتك الشخصية تحفظ تلقائياً."
        )
      },
      confirmButton = { TextButton(onClick = { showHelpDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showWhatsNewDialog) {
    AlertDialog(
      onDismissRequest = { showWhatsNewDialog = false },
      title = { Text("ما الجديد في التطبيق؟") },
      text = {
        Text(
          "• ثيم Sunset Flames الجديد بالكامل.\n" +
            "• تصميم جديد للملف الشخصي وتفاصيل الأنمي مع إحصائيات دائرية.\n" +
            "• حفظ دائم للصورة الشخصية وصورة الغلاف.\n" +
            "• قلوب التفاعل للشخصيات ونافذة تفاصيل الشخصية.\n" +
            "• استراحة الدعم السريعة وإعدادات موسّعة."
        )
      },
      confirmButton = { TextButton(onClick = { showWhatsNewDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showActivityInfoDialog != null) {
    AlertDialog(
      onDismissRequest = { showActivityInfoDialog = null },
      title = { Text("التعليقات والتفاعلات") },
      text = { Text(showActivityInfoDialog.orEmpty()) },
      confirmButton = { TextButton(onClick = { showActivityInfoDialog = null }) { Text(strings.okButton) } },
    )
  }

  if (showAboutDialog) {
    AlertDialog(
      onDismissRequest = { showAboutDialog = false },
      title = { Text("${strings.aboutAnimora} (${BuildConfig.VERSION_NAME})") },
      text = { Text(strings.aboutAnimoraBody, color = MaterialTheme.colorScheme.onSurfaceVariant) },
      confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showTermsDialog) {
    AlertDialog(
      onDismissRequest = { showTermsDialog = false },
      title = { Text(strings.termsOfService) },
      text = { Text(strings.termsOfServiceBody, color = MaterialTheme.colorScheme.onSurfaceVariant) },
      confirmButton = { TextButton(onClick = { showTermsDialog = false }) { Text(strings.okButton) } },
    )
  }

  if (showPrivacyDialog) {
    AlertDialog(
      onDismissRequest = { showPrivacyDialog = false },
      title = { Text(strings.privacyPolicy) },
      text = { Text(strings.privacyPolicyBody, color = MaterialTheme.colorScheme.onSurfaceVariant) },
      confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text(strings.okButton) } },
    )
  }
}

private fun themeModeLabel(mode: AnimoraThemeMode, strings: com.example.core.i18n.AnimoraStrings): String =
  when (mode) {
    AnimoraThemeMode.SUNSET_FLAMES -> strings.themeSunsetFlames
    AnimoraThemeMode.SYSTEM -> strings.themeSystem
    AnimoraThemeMode.LIGHT -> strings.themeLight
    AnimoraThemeMode.OBSIDIAN_VIOLET -> strings.themeObsidian
    AnimoraThemeMode.MIDNIGHT_BLUE -> strings.themeMidnight
    AnimoraThemeMode.AMOLED_BLACK -> strings.themeAmoled
  }

@Composable
private fun SettingsSectionLabel(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
    color = SunsetRoseTextSecondary,
    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
  )
}

@Composable
private fun SettingsActionCard(
  icon: ImageVector,
  title: String,
  subtitle: String?,
  modifier: Modifier = Modifier,
  titleColor: Color = MaterialTheme.colorScheme.onSurface,
  iconTint: Color = MaterialTheme.colorScheme.onSurface,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(22.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = titleColor,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = SunsetRoseTextSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsToggleCard(
  icon: ImageVector,
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = EmeraldSuccess,
          ),
      )
    }
  }
}

@Composable
private fun SettingsToggleRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = Color.White,
          checkedTrackColor = EmeraldSuccess,
        ),
    )
  }
}
