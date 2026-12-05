package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.EpisodeIssueReportStatus
import com.example.data.local.HealthCheckOrigin
import com.example.data.local.HealthFailureCategory
import com.example.data.local.ReportStatus
import com.example.data.local.SourceHealthState
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.model.AnimeSummary
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess

fun translateFormatAr(format: String?): String =
  when (format?.uppercase()) {
    "TV" -> "مسلسل TV"
    "TV_SHORT" -> "مسلسل قصير"
    "MOVIE" -> "فيلم"
    "OVA" -> "OVA"
    "ONA" -> "ONA"
    "SPECIAL" -> "حلقة خاصة"
    else -> format ?: "TV"
  }

fun translateAnimeStatusAr(status: String?): String =
  when (status?.uppercase()) {
    "RELEASING" -> "يعرض حالياً"
    "FINISHED" -> "مكتمل"
    "NOT_YET_RELEASED" -> "قريباً"
    "CANCELLED" -> "ملغى"
    "HIATUS" -> "متوقف مؤقتاً"
    else -> status ?: "مكتمل"
  }

fun translateSourceTypeAr(type: String?): String =
  when (type) {
    SourceType.DIRECT_MP4.name -> "MP4 مباشر"
    SourceType.HLS_M3U8.name -> "بث HLS (.m3u8)"
    SourceType.OFFICIAL_EMBED.name -> "تضمين رسمي"
    else -> type ?: ""
  }

fun translateSourceStatusAr(status: String?): String =
  when (status) {
    SourceStatus.ACTIVE.name -> "نشط"
    SourceStatus.AVAILABLE.name -> "متاح"
    SourceStatus.DISABLED.name -> "معطّل"
    SourceStatus.BROKEN.name -> "تالف"
    SourceStatus.TEMPORARILY_UNAVAILABLE.name -> "متوقف مؤقتاً"
    SourceStatus.EXPIRED.name -> "منتهي الصلاحية"
    SourceStatus.REQUIRES_REVIEW.name -> "بانتظار المراجعة"
    else -> status ?: ""
  }

fun sourceStatusColor(status: String?): Color =
  when (status) {
    SourceStatus.ACTIVE.name, SourceStatus.AVAILABLE.name -> EmeraldSuccess
    SourceStatus.DISABLED.name, SourceStatus.TEMPORARILY_UNAVAILABLE.name, SourceStatus.REQUIRES_REVIEW.name ->
      AmberGold
    else -> CrimsonError
  }

fun translateReportStatusAr(status: String?): String =
  when (status) {
    ReportStatus.OPEN.name -> "مفتوح"
    ReportStatus.RESOLVED.name -> "تمت المعالجة"
    ReportStatus.DISMISSED.name -> "مغلق"
    else -> status ?: ""
  }

fun translateAuditActionAr(action: String): String =
  when (action) {
    "SET_FEATURED" -> "تغيير التمييز"
    "UPSERT_ANIME" -> "حفظ/تعديل أنمي"
    "IMPORT_ANILIST_ANIME" -> "استيراد من AniList"
    "DELETE_ANIME" -> "حذف أنمي"
    "CREATE_SEASON" -> "إضافة موسم"
    "UPDATE_SEASON" -> "تعديل موسم"
    "DELETE_SEASON" -> "حذف موسم"
    "CREATE_EPISODE" -> "إضافة حلقة"
    "UPSERT_EPISODE" -> "تعديل حلقة"
    "BULK_CREATE_EPISODES" -> "إنشاء حلقات دفعة واحدة"
    "DELETE_EPISODE" -> "حذف حلقة"
    "UPDATE_ROLE" -> "تغيير صلاحية مستخدم"
    "UPDATE_ACCOUNT_STATUS" -> "تعديل حالة حساب"
    "RESOLVE_REPORT" -> "معالجة بلاغ"
    "DELETE_COMMENT" -> "حذف تعليق"
    "UPDATE_SETTING" -> "تحديث إعداد"
    "SYLN_CONNECTION_TEST" -> "فحص اتصال Syln.dev"
    "SYLN_CONFIG_UPDATE" -> "تحديث إعدادات Syln.dev"
    "ANIVEXA_CONFIG_UPDATE" -> "تحديث إعدادات Anivexa"
    "ANIVEXA_CONNECTION_TEST" -> "فحص اتصال خادم Anivexa"
    "ANIVEXA_SOURCE_TEST" -> "فحص مصدر حلقة عبر Anivexa"
    "HEALTH_CHECK_SOURCE" -> "فحص صحة مصدر فيديو"
    "REVIEW_EPISODE_REPORT" -> "مراجعة بلاغ حلقة"
    "UPDATE_HEALTH_CHECK_TIMEOUT" -> "تعديل مهلة فحص المصادر"
    else -> action
  }

fun translateHealthStateAr(state: String?): String =
  when (state) {
    SourceHealthState.ACCESSIBLE_VERIFIED.name -> "تم التحقق (سليم)"
    SourceHealthState.EMBED_REACHABLE.name -> "تضمين متاح (غير مؤكد البث)"
    SourceHealthState.PENDING_TEST.name -> "قيد الفحص"
    SourceHealthState.TEMPORARILY_UNAVAILABLE.name -> "غير متاح مؤقتاً"
    SourceHealthState.TIMED_OUT.name -> "انتهت المهلة"
    SourceHealthState.FAILED.name -> "فشل الوصول"
    SourceHealthState.UNSUPPORTED.name -> "تنسيق غير مدعوم"
    else -> "غير مفحوص"
  }

fun healthStateColor(state: String?): Color =
  when (state) {
    SourceHealthState.ACCESSIBLE_VERIFIED.name -> EmeraldSuccess
    SourceHealthState.EMBED_REACHABLE.name,
    SourceHealthState.PENDING_TEST.name -> ElectricBlue
    SourceHealthState.TEMPORARILY_UNAVAILABLE.name,
    SourceHealthState.TIMED_OUT.name -> AmberGold
    SourceHealthState.FAILED.name,
    SourceHealthState.UNSUPPORTED.name -> CrimsonError
    else -> Color(0xFF94A3B8)
  }

fun translateFailureCategoryAr(category: String?): String =
  when (category) {
    HealthFailureCategory.TIMEOUT.name -> "انتهاء المهلة"
    HealthFailureCategory.NETWORK_ERROR.name -> "خطأ شبكة / DNS"
    HealthFailureCategory.HTTP_ERROR.name -> "استجابة HTTP غير صالحة"
    HealthFailureCategory.UNAVAILABLE_EMBED.name -> "تضمين غير متاح"
    HealthFailureCategory.UNSUPPORTED_CONTENT.name -> "نوع محتوى غير مدعوم"
    HealthFailureCategory.PLAYBACK_DECODE_ERROR.name -> "خطأ فك ترميز المشغل"
    else -> "لا يوجد"
  }

fun translateCheckOriginAr(origin: String?): String =
  when (origin) {
    HealthCheckOrigin.AUTOMATED_CHECK.name -> "فحص تقني"
    HealthCheckOrigin.USER_REPORT.name -> "بلاغات المشاهدين"
    HealthCheckOrigin.BOTH.name -> "فحص تقني + بلاغات"
    else -> "لم يُفحص بعد"
  }

fun translateIssueReportStatusAr(status: String?): String =
  when (status) {
    EpisodeIssueReportStatus.OPEN.name -> "مفتوح"
    EpisodeIssueReportStatus.REVIEWED.name -> "تمت المراجعة"
    EpisodeIssueReportStatus.DISMISSED.name -> "مغلق"
    else -> status ?: ""
  }

@Composable
fun AdminBadgeChip(
  text: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = color.copy(alpha = 0.16f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    modifier = modifier,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = color,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}

@Composable
fun AdminAnimeSelectorCard(
  selectedAnime: AnimeSummary?,
  cachedAnime: List<AnimeSummary>,
  placeholder: String = "اختر الأنمي من القائمة",
  onSelectAnime: (AnimeSummary) -> Unit,
) {
  var showPicker by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border =
      BorderStroke(
        1.dp,
        if (selectedAnime != null) MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.outline,
      ),
    modifier = Modifier.fillMaxWidth().clickable { showPicker = true },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (selectedAnime?.coverImageUrl != null) {
        AsyncImage(
          model =
            ImageRequest.Builder(LocalContext.current)
              .data(selectedAnime.coverImageUrl)
              .size(96, 132)
              .crossfade(true)
              .build(),
          contentDescription = selectedAnime.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(width = 44.dp, height = 60.dp).clip(RoundedCornerShape(8.dp)),
        )
      } else {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.size(width = 44.dp, height = 60.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Rounded.Movie,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = selectedAnime?.title ?: placeholder,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (selectedAnime != null) {
          Text(
            text =
              "معرّف #${selectedAnime.id} • ${translateFormatAr(selectedAnime.format)} • ${selectedAnime.seasonYear ?: "—"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Text(
            text = "اضغط للبحث واختيار العمل دون إدخال أرقام يدوياً",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      OutlinedButton(onClick = { showPicker = true }) {
        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(if (selectedAnime == null) "اختيار" else "تغيير")
      }
    }
  }

  if (showPicker) {
    SearchableAnimePickerDialog(
      cachedAnime = cachedAnime,
      onDismiss = { showPicker = false },
      onPick = { picked ->
        onSelectAnime(picked)
        showPicker = false
      },
    )
  }
}

@Composable
fun SearchableAnimePickerDialog(
  cachedAnime: List<AnimeSummary>,
  onDismiss: () -> Unit,
  onPick: (AnimeSummary) -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val filtered =
    remember(cachedAnime, query) {
      val q = query.trim().lowercase()
      if (q.isBlank()) {
        cachedAnime.take(60)
      } else {
        cachedAnime
          .filter { a ->
            a.title.lowercase().contains(q) ||
              (a.titleNative?.lowercase()?.contains(q) == true) ||
              a.id.toString().contains(q) ||
              (a.malId?.toString()?.contains(q) == true)
          }
          .take(60)
      }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("اختر الأنمي") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("بحث بالاسم أو المعرّف أو MAL ID") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (filtered.isEmpty()) {
          Text(
            text =
              if (cachedAnime.isEmpty()) "الكتالوج المحلي فارغ حالياً — أضف أو استورد أنمي أولاً."
              else "لا توجد نتائج مطابقة للبحث.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(filtered, key = { it.id }) { anime ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().clickable { onPick(anime) },
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  AsyncImage(
                    model =
                      ImageRequest.Builder(LocalContext.current)
                        .data(anime.coverImageUrl)
                        .size(80, 112)
                        .crossfade(true)
                        .build(),
                    contentDescription = anime.title,
                    contentScale = ContentScale.Crop,
                    modifier =
                      Modifier.size(width = 36.dp, height = 50.dp).clip(RoundedCornerShape(6.dp)),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      anime.title,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      "#${anime.id} • ${translateFormatAr(anime.format)} • ${anime.seasonYear ?: "—"}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
  )
}

@Composable
fun ConfirmActionDialog(
  title: String,
  message: String,
  confirmLabel: String = "تأكيد",
  isDestructive: Boolean = true,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        Icons.Rounded.WarningAmber,
        contentDescription = null,
        tint = if (isDestructive) CrimsonError else AmberGold,
      )
    },
    title = { Text(title) },
    text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor =
              if (isDestructive) CrimsonError else MaterialTheme.colorScheme.primary
          ),
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
