package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.EpisodeEntity
import com.example.data.local.SourceStatus
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import com.example.data.model.AnimeSummary
import com.example.data.repository.StreamingSourceRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSourcesTab(
  cachedAnime: List<AnimeSummary>,
  allEpisodes: List<EpisodeEntity>,
  allSources: List<VideoSourceEntity>,
  selectedAnimeId: Long?,
  selectedSeasonNumber: Int,
  selectedEpisodeNumber: Int?,
  onSelectAnimeFilter: (Long?) -> Unit,
  onSelectEpisodeFilter: (Int?) -> Unit,
  onEditSource: (VideoSourceEntity) -> Unit,
  onSetPrimary: (VideoSourceEntity) -> Unit,
  onReorderSource: (VideoSourceEntity, Boolean) -> Unit,
  onToggleStatus: (VideoSourceEntity) -> Unit,
  onDeleteSource: (String) -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  var statusFilter by remember { mutableStateOf<String?>(null) }
  var typeFilter by remember { mutableStateOf<String?>(null) }
  var confirmDeleteTarget by remember { mutableStateOf<VideoSourceEntity?>(null) }

  val animeById = remember(cachedAnime) { cachedAnime.associateBy { it.id } }
  val selectedAnime = remember(animeById, selectedAnimeId) { selectedAnimeId?.let { animeById[it] } }

  val episodesForFilter =
    remember(allEpisodes, selectedAnimeId, selectedSeasonNumber) {
      if (selectedAnimeId == null) emptyList()
      else
        allEpisodes
          .filter { it.animeId == selectedAnimeId && it.seasonNumber == selectedSeasonNumber }
          .map { it.episodeNumber }
          .distinct()
          .sorted()
    }

  val filteredSources =
    remember(
      allSources,
      animeById,
      selectedAnimeId,
      selectedSeasonNumber,
      selectedEpisodeNumber,
      searchQuery,
      statusFilter,
      typeFilter,
    ) {
      val q = searchQuery.trim().lowercase()
      allSources
        .filter { src ->
          val matchesAnime = selectedAnimeId == null || src.animeId == selectedAnimeId
          val matchesEpisode =
            selectedEpisodeNumber == null ||
              (src.seasonNumber == selectedSeasonNumber && src.episodeNumber == selectedEpisodeNumber)
          val matchesStatus =
            when (statusFilter) {
              "ACTIVE" -> src.status == SourceStatus.ACTIVE.name || src.status == SourceStatus.AVAILABLE.name
              "INACTIVE" -> src.status != SourceStatus.ACTIVE.name && src.status != SourceStatus.AVAILABLE.name
              else -> true
            }
          val matchesType = typeFilter == null || src.sourceType == typeFilter
          val animeTitle = animeById[src.animeId]?.title?.lowercase().orEmpty()
          val matchesQuery =
            q.isBlank() ||
              src.sourceName.lowercase().contains(q) ||
              src.url.lowercase().contains(q) ||
              animeTitle.contains(q) ||
              src.animeId.toString().contains(q)
          matchesAnime && matchesEpisode && matchesStatus && matchesType && matchesQuery
        }
        .sortedWith(
          compareBy<VideoSourceEntity> { it.animeId }
            .thenBy { it.seasonNumber }
            .thenBy { it.episodeNumber }
            .thenByDescending { it.isPrimary }
            .thenBy { it.priorityOrder }
        )
    }

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    AdminAnimeSelectorCard(
      selectedAnime = selectedAnime,
      cachedAnime = cachedAnime,
      placeholder = "تصفية المصادر حسب الأنمي (اختياري — الكل الآن)",
      onSelectAnime = { onSelectAnimeFilter(it.id) },
    )

    if (selectedAnimeId != null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "تصفية مفعّلة: ${selectedAnime?.title ?: "#$selectedAnimeId"}${selectedEpisodeNumber?.let { " • م$selectedSeasonNumber ح$it" }.orEmpty()}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.weight(1f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = { onSelectAnimeFilter(null) }) { Text("عرض كل الأنميات") }
      }

      if (episodesForFilter.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedEpisodeNumber == null,
              onClick = { onSelectEpisodeFilter(null) },
              label = { Text("كل الحلقات") },
            )
          }
          items(episodesForFilter) { epNum ->
            FilterChip(
              selected = selectedEpisodeNumber == epNum,
              onClick = { onSelectEpisodeFilter(epNum) },
              label = { Text("ح$epNum") },
            )
          }
        }
      }
    }

    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      label = { Text("ابحث باسم المصدر، الرابط، أو اسم الأنمي") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf(null to "كل الحالات", "ACTIVE" to "النشطة فقط", "INACTIVE" to "المعطّلة / التالفة").forEach { (k, label) ->
        item {
          FilterChip(
            selected = statusFilter == k,
            onClick = { statusFilter = if (statusFilter == k) null else k },
            label = { Text(label) },
          )
        }
      }
      SourceType.entries.forEach { st ->
        item {
          FilterChip(
            selected = typeFilter == st.name,
            onClick = { typeFilter = if (typeFilter == st.name) null else st.name },
            label = { Text(translateSourceTypeAr(st.name)) },
          )
        }
      }
    }

    if (filteredSources.isEmpty()) {
      EmptyStateCard(
        "لا توجد مصادر فيديو مطابقة. اضغط على زر (+) لإضافة رابط MP4 أو HLS (.m3u8) أو تضمين رسمي مصرح به."
      )
    } else {
      LazyColumn(
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(filteredSources, key = { it.id }) { src ->
          val isActive =
            src.status == SourceStatus.ACTIVE.name || src.status == SourceStatus.AVAILABLE.name
          val statusClr = sourceStatusColor(src.status)
          val animeName = animeById[src.animeId]?.title ?: "أنمي #${src.animeId}"

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border =
              BorderStroke(
                1.dp,
                when {
                  !isActive -> CrimsonError.copy(alpha = 0.45f)
                  src.isPrimary -> MaterialTheme.colorScheme.secondary
                  else -> MaterialTheme.colorScheme.outline
                },
              ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Text(
                    src.sourceName,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (src.isPrimary) {
                    AdminBadgeChip(text = "أساسي", color = MaterialTheme.colorScheme.secondary)
                  }
                }
                AdminBadgeChip(text = translateSourceStatusAr(src.status), color = statusClr)
              }

              Text(
                "$animeName • الموسم ${src.seasonNumber} الحلقة ${src.episodeNumber}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
              )

              Text(
                "${translateSourceTypeAr(src.sourceType)} • ${src.quality} • صوت ${src.language} / ترجمة ${src.subtitleLanguage} • ترتيب #${src.priorityOrder + 1}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              Text(
                src.url,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )

              if (!src.lastError.isNullOrBlank()) {
                Text(
                  "آخر خطأ: ${src.lastError}",
                  style = MaterialTheme.typography.labelSmall,
                  color = CrimsonError,
                )
              }

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                if (!src.isPrimary) {
                  OutlinedButton(onClick = { onSetPrimary(src) }) {
                    Text("تعيين كأساسي")
                  }
                }
                IconButton(onClick = { onReorderSource(src, true) }) {
                  Icon(Icons.Rounded.ArrowUpward, contentDescription = "رفع الأولوية")
                }
                IconButton(onClick = { onReorderSource(src, false) }) {
                  Icon(Icons.Rounded.ArrowDownward, contentDescription = "خفض الأولوية")
                }
                IconButton(onClick = { onToggleStatus(src) }) {
                  Icon(
                    Icons.Rounded.PowerSettingsNew,
                    contentDescription = if (isActive) "تعطيل المصدر" else "تفعيل المصدر",
                    tint = if (isActive) EmeraldSuccess else AmberGold,
                  )
                }
                IconButton(onClick = { onEditSource(src) }) {
                  Icon(Icons.Rounded.Edit, contentDescription = "تعديل المصدر")
                }
                IconButton(onClick = { confirmDeleteTarget = src }) {
                  Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف المصدر",
                    tint = CrimsonError,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  confirmDeleteTarget?.let { target ->
    ConfirmActionDialog(
      title = "حذف مصدر الفيديو",
      message =
        "هل تريد حذف المصدر «${target.sourceName}» (موسم ${target.seasonNumber} حلقة ${target.episodeNumber})؟",
      confirmLabel = "حذف",
      isDestructive = true,
      onConfirm = {
        onDeleteSource(target.id)
        confirmDeleteTarget = null
      },
      onDismiss = { confirmDeleteTarget = null },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourceEditorDialog(
  initial: VideoSourceEntity?,
  cachedAnime: List<AnimeSummary>,
  allEpisodes: List<EpisodeEntity>,
  defaultAnimeId: Long,
  defaultSeasonNumber: Int,
  defaultEpisodeNumber: Int?,
  onDismiss: () -> Unit,
  onSave: (
    animeId: Long,
    season: Int,
    episode: Int,
    name: String,
    type: SourceType,
    url: String,
    lang: String,
    subLang: String,
    quality: String,
    status: SourceStatus,
    isPrimary: Boolean,
    order: Int,
    introStartMs: Long,
    introEndMs: Long,
    outroStartMs: Long,
    outroEndMs: Long,
  ) -> Unit,
) {
  var selectedAnimeId by remember(initial, defaultAnimeId) {
    mutableStateOf(initial?.animeId ?: defaultAnimeId)
  }
  val selectedAnime = cachedAnime.firstOrNull { it.id == selectedAnimeId }
  var season by remember(initial, defaultSeasonNumber) {
    mutableStateOf((initial?.seasonNumber ?: defaultSeasonNumber).toString())
  }
  var episode by remember(initial, defaultEpisodeNumber) {
    mutableStateOf((initial?.episodeNumber ?: defaultEpisodeNumber ?: 1).toString())
  }
  var name by remember(initial) { mutableStateOf(initial?.sourceName ?: "") }
  var type by remember(initial) {
    mutableStateOf(
      SourceType.entries.firstOrNull { it.name == initial?.sourceType } ?: SourceType.HLS_M3U8
    )
  }
  var url by remember(initial) { mutableStateOf(initial?.url ?: "") }
  var lang by remember(initial) { mutableStateOf(initial?.language ?: "JA") }
  var subLang by remember(initial) { mutableStateOf(initial?.subtitleLanguage ?: "AR") }
  var quality by remember(initial) { mutableStateOf(initial?.quality ?: "1080p") }
  var status by remember(initial) {
    mutableStateOf(
      SourceStatus.entries.firstOrNull { it.name == initial?.status } ?: SourceStatus.ACTIVE
    )
  }
  var isPrimary by remember(initial) { mutableStateOf(initial?.isPrimary ?: true) }
  var priority by remember(initial) { mutableStateOf((initial?.priorityOrder ?: 0).toString()) }
  var introStartSec by remember(initial) { mutableStateOf(((initial?.introStartMs ?: 0L) / 1000L).toString()) }
  var introEndSec by remember(initial) { mutableStateOf(((initial?.introEndMs ?: 0L) / 1000L).toString()) }
  var outroStartSec by remember(initial) { mutableStateOf(((initial?.outroStartMs ?: 0L) / 1000L).toString()) }
  var outroEndSec by remember(initial) { mutableStateOf(((initial?.outroEndMs ?: 0L) / 1000L).toString()) }
  var validationError by remember { mutableStateOf<String?>(null) }

  val seasonInt = season.toIntOrNull() ?: 1
  val availableEpisodesForAnimeSeason =
    remember(allEpisodes, selectedAnimeId, seasonInt) {
      allEpisodes
        .filter { it.animeId == selectedAnimeId && it.seasonNumber == seasonInt }
        .sortedBy { it.episodeNumber }
    }
  val compatibilityWarning =
    remember(type, url) {
      if (url.isBlank()) null else StreamingSourceRepository.validateSourceCompatibility(type, url)
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "إضافة مصدر بث جديد" else "تعديل مصدر البث") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (!validationError.isNullOrBlank()) {
          Text(validationError!!, color = CrimsonError, style = MaterialTheme.typography.bodySmall)
        }
        AdminAnimeSelectorCard(
          selectedAnime = selectedAnime,
          cachedAnime = cachedAnime,
          onSelectAnime = { selectedAnimeId = it.id },
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = season,
            onValueChange = { season = it.filter(Char::isDigit) },
            label = { Text("الموسم *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = episode,
            onValueChange = { episode = it.filter(Char::isDigit) },
            label = { Text("رقم الحلقة *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }

        if (availableEpisodesForAnimeSeason.isNotEmpty()) {
          Text(
            "اختيار سريع للحلقة (الموسم $seasonInt):",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(availableEpisodesForAnimeSeason.take(30), key = { it.id }) { ep ->
              FilterChip(
                selected = episode.toIntOrNull() == ep.episodeNumber,
                onClick = { episode = ep.episodeNumber.toString() },
                label = { Text("ح${ep.episodeNumber}") },
              )
            }
          }
        }

        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("اسم المصدر * (مثال: سيرفر رئيسي FHD)") },
          modifier = Modifier.fillMaxWidth(),
        )

        Text("نوع المصدر", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          SourceType.entries.forEach { t ->
            FilterChip(
              selected = type == t,
              onClick = { type = t },
              label = { Text(translateSourceTypeAr(t.name)) },
            )
          }
        }

        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("رابط البث / التضمين المصرح به (HTTPS) *") },
          modifier = Modifier.fillMaxWidth(),
        )
        if (!compatibilityWarning.isNullOrBlank()) {
          Text(
            compatibilityWarning,
            style = MaterialTheme.typography.labelSmall,
            color =
              if (!UrlSafetyValidator.isSafeHttpsUrl(url)) CrimsonError else AmberGold,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = lang, onValueChange = { lang = it }, label = { Text("الصوت") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = subLang, onValueChange = { subLang = it }, label = { Text("الترجمة") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = quality, onValueChange = { quality = it }, label = { Text("الجودة") }, modifier = Modifier.weight(1f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = introStartSec,
            onValueChange = { introStartSec = it.filter(Char::isDigit) },
            label = { Text("بداية الشارة (ث)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = introEndSec,
            onValueChange = { introEndSec = it.filter(Char::isDigit) },
            label = { Text("نهاية الشارة (ث)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = outroStartSec,
            onValueChange = { outroStartSec = it.filter(Char::isDigit) },
            label = { Text("بداية النهاية (ث)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = outroEndSec,
            onValueChange = { outroEndSec = it.filter(Char::isDigit) },
            label = { Text("نهاية الختام (ث)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }

        Text("حالة المصدر", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(
            SourceStatus.ACTIVE,
            SourceStatus.DISABLED,
            SourceStatus.TEMPORARILY_UNAVAILABLE,
            SourceStatus.BROKEN,
          ).forEach { st ->
            FilterChip(
              selected = status == st,
              onClick = { status = st },
              label = { Text(translateSourceStatusAr(st.name)) },
            )
          }
        }

        OutlinedTextField(
          value = priority,
          onValueChange = { priority = it.filter(Char::isDigit) },
          label = { Text("ترتيب الأولوية (0 = الأعلى)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth().clickable { isPrimary = !isPrimary },
        ) {
          Checkbox(checked = isPrimary, onCheckedChange = { isPrimary = it })
          Text("تعيين كمصدر أساسي افتراضي للحلقة")
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val sNum = season.toIntOrNull()
          val eNum = episode.toIntOrNull()
          if (selectedAnimeId <= 0L) {
            validationError = "يرجى اختيار الأنمي أولاً"
            return@Button
          }
          if (sNum == null || sNum < 1 || eNum == null || eNum < 1) {
            validationError = "رقم الموسم ورقم الحلقة غير صالحين"
            return@Button
          }
          if (name.trim().length !in 2..80) {
            validationError = "اسم المصدر يجب أن يكون بين حرفين و80 حرفاً"
            return@Button
          }
          if (!UrlSafetyValidator.isSafeHttpsUrl(url)) {
            validationError = "الرابط يجب أن يكون بصيغة HTTPS آمنة وصالحة"
            return@Button
          }
          validationError = null
          onSave(
            selectedAnimeId,
            sNum,
            eNum,
            name.trim(),
            type,
            url.trim(),
            lang.trim(),
            subLang.trim(),
            quality.trim(),
            status,
            isPrimary,
            priority.toIntOrNull() ?: 0,
            (introStartSec.toLongOrNull() ?: 0L) * 1000L,
            (introEndSec.toLongOrNull() ?: 0L) * 1000L,
            (outroStartSec.toLongOrNull() ?: 0L) * 1000L,
            (outroEndSec.toLongOrNull() ?: 0L) * 1000L,
          )
        }
      ) {
        Text("حفظ المصدر")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}
