package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.provider.animedoc.ANIMEDOC_DAILY_FREE_QUOTA
import com.example.core.provider.animedoc.AnimeDocCatalogData
import com.example.core.provider.animedoc.AnimeDocDetailData
import com.example.core.provider.animedoc.AnimeDocMapping
import com.example.core.provider.animedoc.AnimeDocMediaSourcesData
import com.example.core.provider.animedoc.AnimeDocProviderSnapshot
import com.example.core.provider.animedoc.AnimeDocRequestStatus
import com.example.core.provider.animedoc.AnimeDocSuccessLevel
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAnimeDocDiagnosticsCard(
  snapshot: AnimeDocProviderSnapshot,
  isTesting: Boolean,
  lastTestMessage: String?,
  lastSearchResult: AnimeDocCatalogData?,
  lastDetailResult: AnimeDocDetailData?,
  lastMediaResult: AnimeDocMediaSourcesData?,
  mappings: List<AnimeDocMapping>,
  onToggleEnabled: (Boolean) -> Unit,
  onSaveBackendUrl: (String, Boolean) -> Unit,
  onToggleLocalDev: (Boolean) -> Unit,
  onSetMediaCacheTtl: (Long) -> Unit,
  onTestBackendStatus: () -> Unit,
  onTestSearch: (String) -> Unit,
  onTestDetail: (String) -> Unit,
  onTestMediaSources: (detailPath: String, subjectId: String, season: Int, episode: Int) -> Unit,
  onClearCaches: () -> Unit,
  onRemoveMapping: (Long) -> Unit,
  diagnosticSummaryProvider: (() -> String)? = null,
) {
  val prefs = snapshot.prefs
  val diag = snapshot.diagnostics
  val clipboardManager = LocalClipboardManager.current
  val fmt = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()) }

  var backendUrlInput by remember(snapshot.effectiveBackendUrl) { mutableStateOf(snapshot.effectiveBackendUrl) }
  var allowLocalDevInput by remember(prefs.allowLocalDevOrigin) { mutableStateOf(prefs.allowLocalDevOrigin) }
  var searchKeywordInput by remember { mutableStateOf("Attack on Titan") }
  var detailPathInput by remember(lastSearchResult) {
    mutableStateOf(lastSearchResult?.subjects?.firstOrNull()?.detailPath.orEmpty())
  }
  var subjectIdInput by remember(lastSearchResult, lastDetailResult) {
    mutableStateOf(
      lastDetailResult?.subjectId
        ?: lastSearchResult?.subjects?.firstOrNull()?.subjectId.orEmpty()
    )
  }
  var seasonInput by remember { mutableStateOf("1") }
  var episodeInput by remember { mutableStateOf("1") }
  var copiedSummary by remember { mutableStateOf(false) }

  val statusBadgeColor =
    when {
      !prefs.enabled -> MaterialTheme.colorScheme.secondary
      diag.quotaExhausted || diag.apiResponseStatus == AnimeDocRequestStatus.RATE_LIMITED -> AmberGold
      diag.apiResponseStatus == AnimeDocRequestStatus.BACKEND_UNREACHABLE ||
        diag.apiResponseStatus == AnimeDocRequestStatus.FAILED ||
        diag.apiResponseStatus == AnimeDocRequestStatus.PARSE_ERROR -> CrimsonError
      diag.backendReachable == true && diag.backendKeyConfigured == true -> EmeraldSuccess
      snapshot.isReadyForRequests -> ElectricBlue
      else -> AmberGold
    }
  val statusLabel =
    when {
      !prefs.enabled -> "معطّل"
      diag.quotaExhausted -> "استُنفدت الحصة (${diag.requestsUsedToday}/$ANIMEDOC_DAILY_FREE_QUOTA)"
      diag.backendReachable == true && diag.backendKeyConfigured == false -> "ينقص سر الخادم"
      diag.backendReachable == true && diag.backendKeyConfigured == true -> "متصل ومهيأ"
      !snapshot.isBackendUrlValid -> "ينتظر رابط الوسيط"
      else -> diag.apiResponseStatus.labelAr
    }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().testTag("admin_animedoc_provider_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            "مزوّد AnimeDoc API v2 (عبر وسيط آمن)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            "مفتاح ANIMEDOC_API_KEY محفوظ حصرياً داخل Supabase Edge Function Secrets ولا يُخزَّن في التطبيق أو APK.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        AdminBadgeChip(text = statusLabel, color = statusBadgeColor)
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("تفعيل مزوّد AnimeDoc", fontWeight = FontWeight.SemiBold)
          Text(
            if (prefs.enabled) "الحصة اليومية المجانية: ${diag.requestsUsedToday}/$ANIMEDOC_DAILY_FREE_QUOTA طلب"
            else "متوقف كلياً — صفر طلبات شبكة",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = prefs.enabled,
          onCheckedChange = onToggleEnabled,
          modifier = Modifier.testTag("admin_animedoc_enable_switch"),
        )
      }

      OutlinedTextField(
        value = backendUrlInput,
        onValueChange = { backendUrlInput = it },
        label = { Text("رابط الخادم الوسيط (Edge Function URL)") },
        placeholder = { Text("https://<project>.supabase.co/functions/v1/animedoc-proxy") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("admin_animedoc_backend_url_input"),
      )

      Button(
        onClick = { onSaveBackendUrl(backendUrlInput, allowLocalDevInput) },
        modifier = Modifier.fillMaxWidth().testTag("admin_animedoc_save_url_button"),
      ) {
        Text("حفظ رابط الوسيط")
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("السماح بوسيط محلي للتطوير (HTTP / LAN)", modifier = Modifier.weight(1f))
        Switch(
          checked = allowLocalDevInput,
          onCheckedChange = { checked ->
            allowLocalDevInput = checked
            onToggleLocalDev(checked)
          },
          modifier = Modifier.testTag("admin_animedoc_local_dev_switch"),
        )
      }

      Text(
        "مدة حفظ روابط media-sources المؤقتة: ${prefs.mediaSourcesCacheTtlMinutes} دقيقة",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
      )
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf(5L, 10L, 15L, 30L), key = { "doc_ttl_$it" }) { mins ->
          FilterChip(
            selected = prefs.mediaSourcesCacheTtlMinutes == mins,
            onClick = { onSetMediaCacheTtl(mins) },
            label = { Text("${mins}د") },
            modifier = Modifier.testTag("admin_animedoc_ttl_$mins"),
          )
        }
      }

      snapshot.backendValidationMessageAr?.let { msg ->
        Text(
          text = msg,
          style = MaterialTheme.typography.bodySmall,
          color = if (snapshot.isBackendUrlValid) AmberGold else CrimsonError,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

      Text(
        "مستويات التحقق الخمسة (لا يُعد HTTP 200 تشغيلاً فعلياً)",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
      )
      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().testTag("admin_animedoc_success_levels"),
      ) {
        val levels =
          listOf(
            AnimeDocSuccessLevel.API_REQUEST_SUCCEEDED,
            AnimeDocSuccessLevel.RESPONSE_PARSED_SUCCEEDED,
            AnimeDocSuccessLevel.CANDIDATE_URL_FOUND,
            AnimeDocSuccessLevel.CANDIDATE_URL_REACHABLE,
            AnimeDocSuccessLevel.ACTUAL_PLAYBACK_SUCCEEDED,
          )
        levels.forEach { lvl ->
          val passed =
            if (lvl == AnimeDocSuccessLevel.ACTUAL_PLAYBACK_SUCCEEDED) {
              diag.devicePlaybackSucceeded
            } else {
              diag.highestSuccessLevel.stepOrder >= lvl.stepOrder
            }
          val tint = if (passed) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
              contentDescription = null,
              tint = tint,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = lvl.labelAr,
              style = MaterialTheme.typography.bodySmall,
              color = tint,
              fontWeight = if (passed) FontWeight.SemiBold else FontWeight.Normal,
            )
          }
        }
        Text(
          text =
            if (diag.devicePlaybackTested) {
              "اختبار التشغيل الفعلي على الجهاز: ${if (diag.devicePlaybackSucceeded) "نجح" else "فشل"}"
            } else {
              "اختبار التشغيل الفعلي على الجهاز: غير مختبر بعد (يتطلب جهازاً فعلياً أو محاكياً)"
            },
          style = MaterialTheme.typography.labelSmall,
          color = if (diag.devicePlaybackSucceeded) EmeraldSuccess else AmberGold,
          modifier = Modifier.testTag("admin_animedoc_device_playback_status"),
        )
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("admin_animedoc_metrics_box"),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          val boolText: (Boolean?) -> String = {
            when (it) {
              true -> "نعم"
              false -> "لا"
              null -> "غير مفحوص"
            }
          }
          Text(
            "الوسيط متصل: ${boolText(diag.backendReachable)} • سر ANIMEDOC_API_KEY على الخادم: ${boolText(diag.backendKeyConfigured)}",
            style = MaterialTheme.typography.labelSmall,
          )
          Text(
            "حالة API: ${diag.apiResponseStatus.labelAr} • البحث: ${diag.searchStatus.labelAr}",
            style = MaterialTheme.typography.labelSmall,
          )
          Text(
            "التفاصيل: ${diag.detailStatus.labelAr} • المصادر: ${diag.mediaSourcesStatus.labelAr}",
            style = MaterialTheme.typography.labelSmall,
          )
          Text(
            "HTTP: ${diag.lastHttpStatus ?: "-"} • التأخير: ${diag.lastLatencyMs}ms • الحصة: ${diag.requestsUsedToday}/$ANIMEDOC_DAILY_FREE_QUOTA",
            style = MaterialTheme.typography.labelSmall,
          )
          Text(
            "المصادر الكلي: ${diag.returnedSourcesCount} • المباشر: ${diag.directPlayableCount} • المستبعد: ${diag.excludedCandidatesCount} • القابلة للوصول: ${diag.reachableUrlsCount}",
            style = MaterialTheme.typography.labelSmall,
          )
          Text(
            "الترجمات المعادة: ${if (diag.subtitlesReturned) "نعم" else "لا"} • الربط المحفوظ: ${mappings.size}",
            style = MaterialTheme.typography.labelSmall,
          )
          if (diag.lastSubjectId != null || diag.lastDetailPathRedacted != null || diag.lastAnimeId != null) {
            Text(
              "السياق: anime=${diag.lastAnimeId ?: "-"} • subject=${diag.lastSubjectId ?: "-"} • path=${diag.lastDetailPathRedacted ?: "-"} • S${diag.lastSeason ?: "-"}E${diag.lastEpisode ?: "-"}",
              style = MaterialTheme.typography.labelSmall,
            )
          }
          if (diag.exclusionCounts.isNotEmpty()) {
            val exclSummary =
              diag.exclusionCounts.entries.joinToString(" • ") { (reason, count) ->
                "${reason.labelAr}: $count"
              }
            Text(
              "أسباب الاستبعاد: $exclSummary",
              style = MaterialTheme.typography.labelSmall,
              color = AmberGold,
            )
          }
          diag.reachabilityNote?.let { note ->
            Text(
              "ملاحظة الفحص: $note",
              style = MaterialTheme.typography.labelSmall,
              color = ElectricBlue,
            )
          }
          diag.lastError?.let { err ->
            val ts = if (diag.lastErrorAtMs > 0L) " (${fmt.format(Date(diag.lastErrorAtMs))})" else ""
            Text(
              "آخر خطأ$ts: $err",
              style = MaterialTheme.typography.labelSmall,
              color = CrimsonError,
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("admin_animedoc_playback_diag_box"),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            "تشخيص المشغل الفعلي (ExoPlayer)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            "حالة المشغل: ${diag.playerState} • المصدر النشط: ${diag.activePlaybackSource ?: "-"}",
            style = MaterialTheme.typography.labelSmall,
          )
          val bufText = diag.bufferingStartedAtMs?.let { fmt.format(Date(it)) } ?: "-"
          val readyText = diag.playerReadyAtMs?.let { fmt.format(Date(it)) } ?: "-"
          Text(
            "بداية التخزين المؤقت: $bufText • جاهزية التشغيل: $readyText",
            style = MaterialTheme.typography.labelSmall,
          )
          if (diag.exoPlayerErrorCode != null || diag.exoPlayerErrorMessage != null) {
            Text(
              "رمز خطأ ExoPlayer: ${diag.exoPlayerErrorCode ?: "-"} — ${diag.exoPlayerErrorMessage.orEmpty()}",
              style = MaterialTheme.typography.labelSmall,
              color = CrimsonError,
            )
          }
          if (diag.candidateDetails.isNotEmpty()) {
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 3.dp),
              color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
            )
            diag.candidateDetails.take(6).forEachIndexed { idx, cand ->
              val reachLabel =
                when (cand.isReachable) {
                  true -> "متاح (${cand.reachabilityHttpStatus ?: 200})"
                  false -> "فشل الفحص (${cand.reachabilityHttpStatus ?: "-"})"
                  null -> if (cand.isPlayableDirect) "مباشر (غير مفحوص)" else "مستبعد"
                }
              val detailSuffix =
                cand.exclusionReason?.labelAr
                  ?: cand.reachabilityNote
                  ?: ""
              Text(
                "#${idx + 1} [${cand.detectedType}] ${cand.qualityLabel} (${cand.hostPreview}) → $reachLabel${if (detailSuffix.isNotBlank()) " • $detailSuffix" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color =
                  when {
                    cand.exclusionReason != null -> AmberGold
                    cand.isReachable == true -> EmeraldSuccess
                    cand.isReachable == false -> CrimsonError
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  },
              )
            }
          }
        }
      }

      OutlinedButton(
        onClick = onTestBackendStatus,
        enabled = !isTesting,
        modifier = Modifier.fillMaxWidth().testTag("admin_animedoc_status_button"),
      ) {
        if (isTesting) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        } else {
          Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text("فحص حالة الوسيط ووجود السر (0 حصة)")
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = searchKeywordInput,
          onValueChange = { searchKeywordInput = it },
          label = { Text("كلمة البحث") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("admin_animedoc_search_input"),
        )
        OutlinedButton(
          onClick = { onTestSearch(searchKeywordInput) },
          enabled = !isTesting && searchKeywordInput.isNotBlank(),
          modifier = Modifier.align(Alignment.CenterVertically).testTag("admin_animedoc_test_search_button"),
        ) {
          Text("اختبار البحث")
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = detailPathInput,
          onValueChange = { detailPathInput = it },
          label = { Text("detailPath") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("admin_animedoc_detail_path_input"),
        )
        OutlinedButton(
          onClick = { onTestDetail(detailPathInput) },
          enabled = !isTesting && detailPathInput.isNotBlank(),
          modifier = Modifier.align(Alignment.CenterVertically).testTag("admin_animedoc_test_detail_button"),
        ) {
          Text("اختبار التفاصيل")
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = subjectIdInput,
          onValueChange = { subjectIdInput = it },
          label = { Text("subjectId") },
          singleLine = true,
          modifier = Modifier.weight(1.2f).testTag("admin_animedoc_subject_id_input"),
        )
        OutlinedTextField(
          value = seasonInput,
          onValueChange = { seasonInput = it.filter(Char::isDigit) },
          label = { Text("موسم") },
          singleLine = true,
          modifier = Modifier.weight(0.6f),
        )
        OutlinedTextField(
          value = episodeInput,
          onValueChange = { episodeInput = it.filter(Char::isDigit) },
          label = { Text("حلقة") },
          singleLine = true,
          modifier = Modifier.weight(0.6f),
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = {
            onTestMediaSources(
              detailPathInput,
              subjectIdInput,
              seasonInput.toIntOrNull()?.coerceAtLeast(1) ?: 1,
              episodeInput.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            )
          },
          enabled = !isTesting && detailPathInput.isNotBlank() && subjectIdInput.isNotBlank(),
          modifier = Modifier.weight(1f).testTag("admin_animedoc_test_media_button"),
        ) {
          Text("اختبار media-sources")
        }
        OutlinedButton(
          onClick = onClearCaches,
          modifier = Modifier.testTag("admin_animedoc_clear_cache_button"),
        ) {
          Text("تفريغ الكاش")
        }
      }

      lastTestMessage?.let { msg ->
        Text(
          text = msg,
          style = MaterialTheme.typography.bodySmall,
          color = ElectricBlue,
          modifier = Modifier.testTag("admin_animedoc_last_test_result"),
        )
      }

      lastMediaResult?.let { media ->
        Text(
          text =
            "تفاصيل المصادر: كلي=${media.candidates.size} • مباشر=${media.playableDirectCandidates.size} • VIP=${media.isVipLocked} • ترجمة=${media.subtitles.size}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (mappings.isNotEmpty()) {
        Text(
          "روابط AniList -> AnimeDoc المحفوظة (${mappings.size}):",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
        )
        mappings.take(5).forEach { map ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "#${map.anilistId} → ${map.matchedTitle} (id=${map.subjectId})",
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onRemoveMapping(map.anilistId) }, modifier = Modifier.size(30.dp)) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الربط", modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      OutlinedButton(
        onClick = {
          val summary =
            diagnosticSummaryProvider?.invoke()
              ?: "AnimeDoc Enabled=${prefs.enabled} • Quota=${diag.requestsUsedToday}/$ANIMEDOC_DAILY_FREE_QUOTA"
          clipboardManager.setText(AnnotatedString(summary))
          copiedSummary = true
        },
        modifier = Modifier.fillMaxWidth().testTag("admin_animedoc_copy_summary_button"),
      ) {
        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (copiedSummary) "تم نسخ ملخص تشخيص AnimeDoc" else "نسخ ملخص تشخيص AnimeDoc")
      }
    }
  }
}
