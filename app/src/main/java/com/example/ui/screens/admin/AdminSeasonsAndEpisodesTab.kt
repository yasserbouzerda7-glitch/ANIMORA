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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PlaylistAdd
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
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.EpisodeEntity
import com.example.data.local.ManagedSeasonEntity
import com.example.data.local.VideoSourceEntity
import com.example.data.model.AnimeSummary
import com.example.data.repository.BulkConflictPolicy
import com.example.data.repository.BulkEpisodeResult
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSeasonsAndEpisodesTab(
  cachedAnime: List<AnimeSummary>,
  selectedAnimeId: Long?,
  selectedSeasonNumber: Int,
  managedSeasons: List<ManagedSeasonEntity>,
  allEpisodes: List<EpisodeEntity>,
  allSources: List<VideoSourceEntity>,
  bulkResult: BulkEpisodeResult?,
  onSelectAnime: (Long) -> Unit,
  onSelectSeason: (Int) -> Unit,
  onOpenAddSeason: (Long) -> Unit,
  onEditSeason: (ManagedSeasonEntity) -> Unit,
  onDeleteSeason: (Long, Int, Boolean) -> Unit,
  onOpenAddEpisode: (Long, Int) -> Unit,
  onEditEpisode: (EpisodeEntity) -> Unit,
  onDeleteEpisode: (String) -> Unit,
  onOpenBulkCreator: (Long, Int) -> Unit,
  onOpenSourcesForEpisode: (Long, Int, Int) -> Unit,
  onDismissBulkResult: () -> Unit,
) {
  val selectedAnime =
    remember(cachedAnime, selectedAnimeId) {
      cachedAnime.firstOrNull { it.id == selectedAnimeId } ?: cachedAnime.firstOrNull()
    }
  val activeAnimeId = selectedAnime?.id

  val animeSeasons =
    remember(managedSeasons, allEpisodes, activeAnimeId) {
      if (activeAnimeId == null) emptyList()
      else {
        val explicit = managedSeasons.filter { it.animeId == activeAnimeId }
        val episodeSeasonNums =
          allEpisodes.filter { it.animeId == activeAnimeId }.map { it.seasonNumber }.distinct()
        val missingVirtual =
          episodeSeasonNums
            .filter { num -> explicit.none { it.seasonNumber == num } }
            .map { num ->
              ManagedSeasonEntity(
                id = "${activeAnimeId}_$num",
                animeId = activeAnimeId,
                seasonNumber = num,
                title = "الموسم $num",
              )
            }
        (explicit + missingVirtual).sortedBy { it.seasonNumber }
      }
    }

  val episodeCountsBySeason =
    remember(allEpisodes, activeAnimeId) {
      if (activeAnimeId == null) emptyMap()
      else allEpisodes.filter { it.animeId == activeAnimeId }.groupingBy { it.seasonNumber }.eachCount()
    }

  val sourceCountsByEpisode =
    remember(allSources, activeAnimeId, selectedSeasonNumber) {
      if (activeAnimeId == null) emptyMap()
      else
        allSources
          .filter { it.animeId == activeAnimeId && it.seasonNumber == selectedSeasonNumber }
          .groupingBy { it.episodeNumber }
          .eachCount()
    }

  var episodeFilterQuery by remember { mutableStateOf("") }
  val seasonEpisodes =
    remember(allEpisodes, activeAnimeId, selectedSeasonNumber, episodeFilterQuery) {
      if (activeAnimeId == null) emptyList()
      else {
        val q = episodeFilterQuery.trim().lowercase()
        allEpisodes
          .filter { it.animeId == activeAnimeId && it.seasonNumber == selectedSeasonNumber }
          .filter { ep ->
            q.isBlank() ||
              ep.episodeNumber.toString().contains(q) ||
              (ep.title?.lowercase()?.contains(q) == true)
          }
          .sortedBy { it.episodeNumber }
      }
    }

  var confirmDeleteSeason by remember { mutableStateOf<ManagedSeasonEntity?>(null) }
  var deleteSeasonCascade by remember { mutableStateOf(true) }
  var confirmDeleteEpisode by remember { mutableStateOf<EpisodeEntity?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      AdminAnimeSelectorCard(
        selectedAnime = selectedAnime,
        cachedAnime = cachedAnime,
        placeholder = "اختر الأنمي لإدارة مواسمه وحلقاته",
        onSelectAnime = { onSelectAnime(it.id) },
      )
    }

    if (selectedAnime == null || activeAnimeId == null) {
      item {
        EmptyStateCard("الكتالوج فارغ حالياً — أضف أو استورد أنمي من تبويب الكتالوج لتتمكن من إدارة مواسمه وحلقاته.")
      }
    } else {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            "مواسم العمل (${animeSeasons.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
          )
          OutlinedButton(onClick = { onOpenAddSeason(activeAnimeId) }) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("إضافة موسم")
          }
        }
      }

      if (animeSeasons.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                "لم يتم تسجيل مواسم بعد لهذا الأنمي.",
                style = MaterialTheme.typography.bodyMedium,
              )
              Text(
                "يمكنك إنشاء الموسم 1 أو أي موسم إضافي، أو البدء بإضافة الحلقات وسيُنشأ الموسم تلقائياً.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(animeSeasons, key = { it.id }) { season ->
              val isSelected = season.seasonNumber == selectedSeasonNumber
              val epCount = episodeCountsBySeason[season.seasonNumber] ?: 0
              Surface(
                shape = RoundedCornerShape(14.dp),
                color =
                  if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                  else MaterialTheme.colorScheme.surfaceVariant,
                border =
                  BorderStroke(
                    1.5.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                  ),
                modifier = Modifier.clickable { onSelectSeason(season.seasonNumber) },
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                      Icons.Rounded.Layers,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                      tint =
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      season.title.ifBlank { "الموسم ${season.seasonNumber}" },
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                  Text(
                    "موسم ${season.seasonNumber} • $epCount حلقة${season.releaseYear?.let { " • $it" }.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                      onClick = { onEditSeason(season) },
                      contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                      Text("تعديل", style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(
                      onClick = {
                        deleteSeasonCascade = true
                        confirmDeleteSeason = season
                      },
                      contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                      Text("حذف", style = MaterialTheme.typography.labelSmall, color = CrimsonError)
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Context header & episode actions for the selected season
      item {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              "حلقات: ${selectedAnime.title} — الموسم $selectedSeasonNumber",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = { onOpenAddEpisode(activeAnimeId, selectedSeasonNumber) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("إضافة حلقة")
              }
              OutlinedButton(
                onClick = { onOpenBulkCreator(activeAnimeId, selectedSeasonNumber) },
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("إنشاء دفعة حلقات")
              }
            }
            OutlinedTextField(
              value = episodeFilterQuery,
              onValueChange = { episodeFilterQuery = it },
              label = { Text("تصفية الحلقات بالرقم أو العنوان") },
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      if (bulkResult != null) {
        item {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = EmeraldSuccess.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldSuccess)
                Column {
                  Text(
                    "نتيجة الإنشاء الجماعي (الموسم ${bulkResult.seasonNumber})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldSuccess,
                  )
                  Text(
                    "المطلوب: ${bulkResult.requestedCount} • جديدة: ${bulkResult.createdCount} • محدّثة: ${bulkResult.updatedCount} • متخطاة: ${bulkResult.skippedCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
              TextButton(onClick = onDismissBulkResult) { Text("إخفاء") }
            }
          }
        }
      }

      if (seasonEpisodes.isEmpty()) {
        item {
          EmptyStateCard(
            "لا توجد حلقات مسجلة في الموسم $selectedSeasonNumber حالياً. استخدم «إضافة حلقة» أو «إنشاء دفعة حلقات» لإضافتها بسرعة."
          )
        }
      } else {
        items(seasonEpisodes, key = { it.id }) { ep ->
          val srcCount = sourceCountsByEpisode[ep.episodeNumber] ?: 0
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (!ep.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                  model =
                    ImageRequest.Builder(LocalContext.current)
                      .data(ep.thumbnailUrl)
                      .size(220, 132)
                      .crossfade(true)
                      .build(),
                  contentDescription = ep.title ?: "الحلقة ${ep.episodeNumber}",
                  contentScale = ContentScale.Crop,
                  modifier =
                    Modifier.size(width = 76.dp, height = 46.dp).clip(RoundedCornerShape(8.dp)),
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                  "الحلقة ${ep.episodeNumber}${ep.title?.let { " — $it" }.orEmpty()}",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  buildString {
                    append("${(ep.durationSeconds / 60).coerceAtLeast(1)} دقيقة")
                    if (!ep.airDate.isNullOrBlank()) append(" • ${ep.airDate}")
                    append(" • $srcCount مصادر")
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(
                onClick = { onOpenSourcesForEpisode(activeAnimeId, ep.seasonNumber, ep.episodeNumber) }
              ) {
                Icon(
                  Icons.Rounded.PlayCircle,
                  contentDescription = "مصادر الحلقة",
                  tint =
                    if (srcCount > 0) EmeraldSuccess else MaterialTheme.colorScheme.secondary,
                )
              }
              IconButton(onClick = { onEditEpisode(ep) }) {
                Icon(Icons.Rounded.Edit, contentDescription = "تعديل الحلقة")
              }
              IconButton(onClick = { confirmDeleteEpisode = ep }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الحلقة", tint = CrimsonError)
              }
            }
          }
        }
      }
    }
  }

  confirmDeleteSeason?.let { target ->
    AlertDialog(
      onDismissRequest = { confirmDeleteSeason = null },
      title = { Text("حذف ${target.title}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("هل تريد حذف الموسم رقم ${target.seasonNumber} من هذا الأنمي؟")
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = deleteSeasonCascade, onCheckedChange = { deleteSeasonCascade = it })
            Text("حذف الحلقات ومصادر الفيديو التابعة لهذا الموسم أيضاً")
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteSeason(target.animeId, target.seasonNumber, deleteSeasonCascade)
            confirmDeleteSeason = null
          }
        ) {
          Text("تأكيد الحذف")
        }
      },
      dismissButton = { TextButton(onClick = { confirmDeleteSeason = null }) { Text("إلغاء") } },
    )
  }

  confirmDeleteEpisode?.let { target ->
    ConfirmActionDialog(
      title = "حذف الحلقة ${target.episodeNumber}",
      message = "هل أنت متأكد من حذف الحلقة ${target.episodeNumber} من الموسم ${target.seasonNumber}؟",
      confirmLabel = "حذف",
      isDestructive = true,
      onConfirm = {
        onDeleteEpisode(target.id)
        confirmDeleteEpisode = null
      },
      onDismiss = { confirmDeleteEpisode = null },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeasonEditorDialog(
  cachedAnime: List<AnimeSummary>,
  initialAnimeId: Long,
  initialSeason: ManagedSeasonEntity?,
  suggestedSeasonNumber: Int,
  onDismiss: () -> Unit,
  onSave: (
    animeId: Long,
    seasonNumber: Int,
    title: String,
    year: Int?,
    synopsis: String,
    coverUrl: String?,
    status: String,
    episodeCountHint: Int?,
    isEdit: Boolean,
  ) -> Unit,
) {
  var selectedAnimeId by remember(initialSeason, initialAnimeId) {
    mutableStateOf(initialSeason?.animeId ?: initialAnimeId)
  }
  val selectedAnime = cachedAnime.firstOrNull { it.id == selectedAnimeId }
  var seasonNumText by remember(initialSeason) {
    mutableStateOf((initialSeason?.seasonNumber ?: suggestedSeasonNumber).toString())
  }
  var titleText by remember(initialSeason) {
    mutableStateOf(initialSeason?.title ?: "الموسم $suggestedSeasonNumber")
  }
  var yearText by remember(initialSeason) { mutableStateOf(initialSeason?.releaseYear?.toString() ?: "") }
  var epHintText by remember(initialSeason) {
    mutableStateOf(initialSeason?.episodeCountHint?.toString() ?: "")
  }
  var statusText by remember(initialSeason) { mutableStateOf(initialSeason?.status ?: "FINISHED") }
  var coverText by remember(initialSeason) { mutableStateOf(initialSeason?.coverImageUrl ?: "") }
  var synopsisText by remember(initialSeason) { mutableStateOf(initialSeason?.synopsis ?: "") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initialSeason == null) "إضافة موسم جديد" else "تعديل بيانات الموسم") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (!error.isNullOrBlank()) {
          Text(error!!, color = CrimsonError, style = MaterialTheme.typography.bodySmall)
        }
        if (initialSeason == null) {
          AdminAnimeSelectorCard(
            selectedAnime = selectedAnime,
            cachedAnime = cachedAnime,
            onSelectAnime = { selectedAnimeId = it.id },
          )
        } else {
          Text(
            "الأنمي: ${selectedAnime?.title ?: "#$selectedAnimeId"}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = seasonNumText,
            onValueChange = { seasonNumText = it.filter(Char::isDigit) },
            enabled = initialSeason == null,
            label = { Text("رقم الموسم *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = yearText,
            onValueChange = { yearText = it.filter(Char::isDigit) },
            label = { Text("السنة") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = titleText,
          onValueChange = { titleText = it },
          label = { Text("اسم الموسم *") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = epHintText,
          onValueChange = { epHintText = it.filter(Char::isDigit) },
          label = { Text("عدد الحلقات المتوقع") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("RELEASING", "FINISHED", "NOT_YET_RELEASED").forEach { st ->
            FilterChip(
              selected = statusText == st,
              onClick = { statusText = st },
              label = { Text(translateAnimeStatusAr(st)) },
            )
          }
        }
        OutlinedTextField(
          value = coverText,
          onValueChange = { coverText = it },
          label = { Text("رابط غلاف الموسم (HTTPS)") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = synopsisText,
          onValueChange = { synopsisText = it },
          label = { Text("نبذة عن الموسم") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val num = seasonNumText.toIntOrNull()
          if (num == null || num < 1) {
            error = "رقم الموسم يجب أن يكون 1 أو أكبر"
            return@Button
          }
          if (titleText.isBlank()) {
            error = "اسم الموسم مطلوب"
            return@Button
          }
          if (coverText.isNotBlank() && !UrlSafetyValidator.isSafeHttpsUrl(coverText)) {
            error = "رابط الغلاف يجب أن يكون HTTPS صحيح"
            return@Button
          }
          error = null
          onSave(
            selectedAnimeId,
            num,
            titleText.trim(),
            yearText.toIntOrNull(),
            synopsisText,
            coverText.takeIf { it.isNotBlank() },
            statusText,
            epHintText.toIntOrNull(),
            initialSeason != null,
          )
        }
      ) {
        Text("حفظ")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
fun EpisodeEditorDialog(
  cachedAnime: List<AnimeSummary>,
  initialAnimeId: Long,
  initialSeasonNumber: Int,
  initialEpisode: EpisodeEntity?,
  suggestedEpisodeNumber: Int,
  onDismiss: () -> Unit,
  onSave: (
    animeId: Long,
    seasonNumber: Int,
    episodeNumber: Int,
    title: String,
    thumbnailUrl: String?,
    airDate: String?,
    synopsis: String?,
    durationMinutes: Int,
    isEdit: Boolean,
  ) -> Unit,
) {
  var selectedAnimeId by remember(initialEpisode, initialAnimeId) {
    mutableStateOf(initialEpisode?.animeId ?: initialAnimeId)
  }
  val selectedAnime = cachedAnime.firstOrNull { it.id == selectedAnimeId }
  var seasonText by remember(initialEpisode, initialSeasonNumber) {
    mutableStateOf((initialEpisode?.seasonNumber ?: initialSeasonNumber).toString())
  }
  var episodeText by remember(initialEpisode, suggestedEpisodeNumber) {
    mutableStateOf((initialEpisode?.episodeNumber ?: suggestedEpisodeNumber).toString())
  }
  var titleText by remember(initialEpisode) {
    mutableStateOf(initialEpisode?.title ?: "الحلقة ${initialEpisode?.episodeNumber ?: suggestedEpisodeNumber}")
  }
  var durationMinText by remember(initialEpisode) {
    mutableStateOf(((initialEpisode?.durationSeconds ?: 1440) / 60).coerceAtLeast(1).toString())
  }
  var airDateText by remember(initialEpisode) { mutableStateOf(initialEpisode?.airDate ?: "") }
  var thumbText by remember(initialEpisode) { mutableStateOf(initialEpisode?.thumbnailUrl ?: "") }
  var synopsisText by remember(initialEpisode) { mutableStateOf(initialEpisode?.synopsis ?: "") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initialEpisode == null) "إضافة حلقة جديدة" else "تعديل بيانات الحلقة") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (!error.isNullOrBlank()) {
          Text(error!!, color = CrimsonError, style = MaterialTheme.typography.bodySmall)
        }
        if (initialEpisode == null) {
          AdminAnimeSelectorCard(
            selectedAnime = selectedAnime,
            cachedAnime = cachedAnime,
            onSelectAnime = { selectedAnimeId = it.id },
          )
        } else {
          Text(
            "الأنمي: ${selectedAnime?.title ?: "#$selectedAnimeId"}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = seasonText,
            onValueChange = { seasonText = it.filter(Char::isDigit) },
            enabled = initialEpisode == null,
            label = { Text("الموسم *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = episodeText,
            onValueChange = { episodeText = it.filter(Char::isDigit) },
            enabled = initialEpisode == null,
            label = { Text("رقم الحلقة *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = durationMinText,
            onValueChange = { durationMinText = it.filter(Char::isDigit) },
            label = { Text("المدة (د)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = titleText,
          onValueChange = { titleText = it },
          label = { Text("عنوان الحلقة") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = airDateText,
          onValueChange = { airDateText = it },
          label = { Text("تاريخ العرض (YYYY-MM-DD)") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = thumbText,
          onValueChange = { thumbText = it },
          label = { Text("رابط صورة الحلقة (HTTPS)") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = synopsisText,
          onValueChange = { synopsisText = it },
          label = { Text("ملخص الحلقة (اختياري)") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val sNum = seasonText.toIntOrNull()
          val eNum = episodeText.toIntOrNull()
          if (sNum == null || sNum < 1 || eNum == null || eNum < 1) {
            error = "رقم الموسم ورقم الحلقة يجب أن يكونا 1 أو أكبر"
            return@Button
          }
          if (thumbText.isNotBlank() && !UrlSafetyValidator.isSafeHttpsUrl(thumbText)) {
            error = "رابط الصورة المصغرة يجب أن يكون HTTPS صحيح"
            return@Button
          }
          error = null
          onSave(
            selectedAnimeId,
            sNum,
            eNum,
            titleText,
            thumbText.takeIf { it.isNotBlank() },
            airDateText.takeIf { it.isNotBlank() },
            synopsisText.takeIf { it.isNotBlank() },
            durationMinText.toIntOrNull()?.coerceIn(1, 300) ?: 24,
            initialEpisode != null,
          )
        }
      ) {
        Text("حفظ")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )
}

@Composable
fun BulkEpisodeCreatorDialog(
  cachedAnime: List<AnimeSummary>,
  allEpisodes: List<EpisodeEntity>,
  initialAnimeId: Long,
  initialSeasonNumber: Int,
  onDismiss: () -> Unit,
  onExecute: (
    animeId: Long,
    seasonNumber: Int,
    startEpisode: Int,
    endEpisode: Int,
    titlePattern: String,
    durationMinutes: Int,
    thumbnailUrl: String?,
    airDate: String?,
    policy: BulkConflictPolicy,
  ) -> Unit,
) {
  var selectedAnimeId by remember(initialAnimeId) { mutableStateOf(initialAnimeId) }
  val selectedAnime = cachedAnime.firstOrNull { it.id == selectedAnimeId }
  var seasonText by remember(initialSeasonNumber) { mutableStateOf(initialSeasonNumber.toString()) }

  val seasonNum = seasonText.toIntOrNull()?.coerceAtLeast(1) ?: 1
  val existingNumbers =
    remember(allEpisodes, selectedAnimeId, seasonNum) {
      allEpisodes
        .filter { it.animeId == selectedAnimeId && it.seasonNumber == seasonNum }
        .map { it.episodeNumber }
        .toSet()
    }
  val defaultStart = remember(existingNumbers) { (existingNumbers.maxOrNull() ?: 0) + 1 }

  var startText by remember(defaultStart) { mutableStateOf(defaultStart.toString()) }
  var endText by remember(defaultStart) { mutableStateOf((defaultStart + 11).toString()) }
  var patternText by remember { mutableStateOf("الحلقة {n}") }
  var durationText by remember { mutableStateOf("24") }
  var thumbText by remember { mutableStateOf("") }
  var airDateText by remember { mutableStateOf("") }
  var policy by remember { mutableStateOf(BulkConflictPolicy.SKIP_DUPLICATES) }
  var showFinalConfirm by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }

  val startNum = startText.toIntOrNull()
  val endNum = endText.toIntOrNull()
  val isValidRange =
    startNum != null && endNum != null && startNum >= 1 && endNum >= startNum && (endNum - startNum + 1) <= 500
  val requestedCount = if (isValidRange) (endNum!! - startNum!! + 1) else 0
  val overlapCount =
    remember(isValidRange, startNum, endNum, existingNumbers) {
      if (!isValidRange) 0 else (startNum!!..endNum!!).count { it in existingNumbers }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("إنشاء حلقات دفعة واحدة") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (!error.isNullOrBlank()) {
          Text(error!!, color = CrimsonError, style = MaterialTheme.typography.bodySmall)
        }
        AdminAnimeSelectorCard(
          selectedAnime = selectedAnime,
          cachedAnime = cachedAnime,
          onSelectAnime = { selectedAnimeId = it.id },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = seasonText,
            onValueChange = { seasonText = it.filter(Char::isDigit) },
            label = { Text("الموسم *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = startText,
            onValueChange = { startText = it.filter(Char::isDigit) },
            label = { Text("من الحلقة *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = endText,
            onValueChange = { endText = it.filter(Char::isDigit) },
            label = { Text("إلى الحلقة *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = patternText,
          onValueChange = { patternText = it },
          label = { Text("نمط التسمية (استخدم {n} لرقم الحلقة)") },
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = durationText,
            onValueChange = { durationText = it.filter(Char::isDigit) },
            label = { Text("المدة (دقيقة)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = airDateText,
            onValueChange = { airDateText = it },
            label = { Text("تاريخ العرض") },
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = thumbText,
          onValueChange = { thumbText = it },
          label = { Text("صورة مصغرة موحدة (HTTPS اختياري)") },
          modifier = Modifier.fillMaxWidth(),
        )

        Text("عند وجود أرقام حلقات مسجلة مسبقاً ($overlapCount متطابقة):", style = MaterialTheme.typography.labelLarge)
        Column {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { policy = BulkConflictPolicy.SKIP_DUPLICATES },
          ) {
            RadioButton(
              selected = policy == BulkConflictPolicy.SKIP_DUPLICATES,
              onClick = { policy = BulkConflictPolicy.SKIP_DUPLICATES },
            )
            Text("تخطي الحلقات الموجودة (آمن — لا تعديل على الموجود)", style = MaterialTheme.typography.bodySmall)
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { policy = BulkConflictPolicy.UPDATE_EXISTING },
          ) {
            RadioButton(
              selected = policy == BulkConflictPolicy.UPDATE_EXISTING,
              onClick = { policy = BulkConflictPolicy.UPDATE_EXISTING },
            )
            Text("تحديث الحلقات الموجودة بالبيانات الجديدة", style = MaterialTheme.typography.bodySmall)
          }
        }

        if (isValidRange) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(
                "معاينة الدفعة: $requestedCount حلقة (الموسم $seasonNum)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
              )
              val previewNums =
                (startNum!!..endNum!!).take(4) +
                  if (requestedCount > 4) listOf(endNum) else emptyList()
              previewNums.forEach { num ->
                val cleanPat = patternText.trim().ifBlank { "الحلقة {n}" }
                val titlePreview =
                  if (cleanPat.contains("{n}")) cleanPat.replace("{n}", num.toString()) else "$cleanPat $num"
                val tag =
                  if (num in existingNumbers) {
                    if (policy == BulkConflictPolicy.SKIP_DUPLICATES) "سيُتخطى" else "سيُحدّث"
                  } else "جديد"
                Text(
                  "• ح$num: $titlePreview [$tag]",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (!isValidRange) {
            error = "تحقق من أرقام البداية والنهاية (الحد الأقصى 500 حلقة في الدفعة)"
            return@Button
          }
          if (thumbText.isNotBlank() && !UrlSafetyValidator.isSafeHttpsUrl(thumbText)) {
            error = "رابط الصورة المصغرة يجب أن يكون HTTPS صحيح"
            return@Button
          }
          error = null
          showFinalConfirm = true
        }
      ) {
        Text("متابعة للمعاينة والتأكيد")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
  )

  if (showFinalConfirm && isValidRange) {
    val actionSummary =
      if (policy == BulkConflictPolicy.SKIP_DUPLICATES) {
        "سيتم إنشاء ${requestedCount - overlapCount} حلقة جديدة وتخطي $overlapCount حلقة موجودة."
      } else {
        "سيتم إنشاء ${requestedCount - overlapCount} حلقة جديدة وتحديث $overlapCount حلقة موجودة."
      }
    ConfirmActionDialog(
      title = "تأكيد تنفيذ الدفعة",
      message =
        "الأنمي: ${selectedAnime?.title ?: "#$selectedAnimeId"} — الموسم $seasonNum\nالنطاق: من الحلقة $startNum إلى $endNum\n$actionSummary",
      confirmLabel = "إنشاء الدفعة الآن",
      isDestructive = policy == BulkConflictPolicy.UPDATE_EXISTING && overlapCount > 0,
      onConfirm = {
        showFinalConfirm = false
        onExecute(
          selectedAnimeId,
          seasonNum,
          startNum!!,
          endNum!!,
          patternText,
          durationText.toIntOrNull()?.coerceIn(1, 300) ?: 24,
          thumbText.takeIf { it.isNotBlank() },
          airDateText.takeIf { it.isNotBlank() },
          policy,
        )
      },
      onDismiss = { showFinalConfirm = false },
    )
  }
}
