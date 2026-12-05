package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminCatalogTab(
  cachedAnime: List<AnimeSummary>,
  managedSeasons: List<ManagedSeasonEntity>,
  allEpisodes: List<EpisodeEntity>,
  allSources: List<VideoSourceEntity>,
  onAddManualAnime: () -> Unit,
  onOpenAniListImport: () -> Unit,
  onEditAnime: (AnimeSummary) -> Unit,
  onManageSeasonsAndEpisodes: (Long) -> Unit,
  onManageSources: (Long) -> Unit,
  onToggleFeatured: (Long, Boolean) -> Unit,
  onDeleteAnime: (Long) -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  var selectedFormat by remember { mutableStateOf<String?>(null) }
  var selectedStatus by remember { mutableStateOf<String?>(null) }
  var featuredOnly by remember { mutableStateOf(false) }
  var visibleCount by remember { mutableIntStateOf(40) }
  var confirmDeleteTarget by remember { mutableStateOf<AnimeSummary?>(null) }

  val seasonCountByAnime =
    remember(managedSeasons) { managedSeasons.groupingBy { it.animeId }.eachCount() }
  val episodeCountByAnime =
    remember(allEpisodes) { allEpisodes.groupingBy { it.animeId }.eachCount() }
  val sourceCountByAnime =
    remember(allSources) { allSources.groupingBy { it.animeId }.eachCount() }

  val filteredAnime =
    remember(cachedAnime, searchQuery, selectedFormat, selectedStatus, featuredOnly) {
      val q = searchQuery.trim().lowercase()
      cachedAnime.filter { anime ->
        val matchesQuery =
          q.isBlank() ||
            anime.title.lowercase().contains(q) ||
            (anime.titleNative?.lowercase()?.contains(q) == true) ||
            anime.id.toString().contains(q) ||
            (anime.malId?.toString()?.contains(q) == true)
        val matchesFormat =
          selectedFormat == null || anime.format.equals(selectedFormat, ignoreCase = true)
        val matchesStatus =
          selectedStatus == null || anime.status.equals(selectedStatus, ignoreCase = true)
        val matchesFeatured = !featuredOnly || anime.isFeatured
        matchesQuery && matchesFormat && matchesStatus && matchesFeatured
      }
    }

  val displayedAnime =
    remember(filteredAnime, visibleCount) { filteredAnime.take(visibleCount) }

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(onClick = onAddManualAnime, modifier = Modifier.weight(1f)) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("إضافة أنمي")
      }
      OutlinedButton(onClick = onOpenAniListImport, modifier = Modifier.weight(1f)) {
        Icon(
          Icons.Rounded.CloudDownload,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("استيراد من AniList")
      }
    }

    OutlinedTextField(
      value = searchQuery,
      onValueChange = {
        searchQuery = it
        visibleCount = 40
      },
      label = { Text("ابحث بالاسم أو المعرّف أو MAL ID") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      item {
        FilterChip(
          selected = featuredOnly,
          onClick = { featuredOnly = !featuredOnly },
          label = { Text("المميزة فقط") },
        )
      }
      listOf(null to "كل الصيغ", "TV" to "مسلسل TV", "MOVIE" to "فيلم", "OVA" to "OVA", "ONA" to "ONA")
        .forEach { (value, label) ->
          item {
            FilterChip(
              selected = selectedFormat == value,
              onClick = { selectedFormat = if (selectedFormat == value) null else value },
              label = { Text(label) },
            )
          }
        }
      listOf("RELEASING" to "يعرض حالياً", "FINISHED" to "مكتمل").forEach { (st, label) ->
        item {
          FilterChip(
            selected = selectedStatus == st,
            onClick = { selectedStatus = if (selectedStatus == st) null else st },
            label = { Text(label) },
          )
        }
      }
    }

    Text(
      "النتائج: ${filteredAnime.size} عمل",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (filteredAnime.isEmpty()) {
      EmptyStateCard(
        if (cachedAnime.isEmpty()) "لا توجد أعمال في الكتالوج المحلي. أضف أنمي جديداً أو استورد من AniList."
        else "لا توجد نتائج مطابقة لعوامل التصفية المحددة."
      )
    } else {
      LazyColumn(
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(displayedAnime, key = { it.id }) { anime ->
          val seasonsCount = seasonCountByAnime[anime.id] ?: 0
          val episodesCount = episodeCountByAnime[anime.id] ?: 0
          val sourcesCount = sourceCountByAnime[anime.id] ?: 0

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border =
              BorderStroke(
                1.dp,
                if (anime.isFeatured) AmberGold.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outline,
              ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
              ) {
                AsyncImage(
                  model =
                    ImageRequest.Builder(LocalContext.current)
                      .data(anime.coverImageUrl)
                      .size(160, 224)
                      .crossfade(true)
                      .build(),
                  contentDescription = anime.title,
                  contentScale = ContentScale.Crop,
                  modifier =
                    Modifier.size(width = 62.dp, height = 88.dp).clip(RoundedCornerShape(10.dp)),
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    anime.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (!anime.titleNative.isNullOrBlank()) {
                    Text(
                      anime.titleNative,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Text(
                    buildString {
                      append("ID: #${anime.id}")
                      if (anime.malId != null) append(" • MAL: #${anime.malId}")
                      append(" • ${translateFormatAr(anime.format)}")
                      if (anime.seasonYear != null) append(" • ${anime.seasonYear}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    AdminBadgeChip(
                      text = translateAnimeStatusAr(anime.status),
                      color =
                        if (anime.status == "RELEASING") EmeraldSuccess
                        else MaterialTheme.colorScheme.primary,
                    )
                    AdminBadgeChip(
                      text = "$seasonsCount موسم • $episodesCount حلقة • $sourcesCount مصدر",
                      color = MaterialTheme.colorScheme.secondary,
                    )
                  }
                }
              }

              FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                OutlinedButton(onClick = { onManageSeasonsAndEpisodes(anime.id) }) {
                  Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("المواسم والحلقات")
                }
                OutlinedButton(onClick = { onManageSources(anime.id) }) {
                  Icon(Icons.Rounded.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("المصادر")
                }
                IconButton(onClick = { onEditAnime(anime) }) {
                  Icon(Icons.Rounded.Edit, contentDescription = "تعديل الأنمي")
                }
                IconButton(onClick = { onToggleFeatured(anime.id, !anime.isFeatured) }) {
                  Icon(
                    imageVector = if (anime.isFeatured) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (anime.isFeatured) "إلغاء التمييز" else "تمييز",
                    tint = if (anime.isFeatured) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(onClick = { confirmDeleteTarget = anime }) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف الأنمي",
                    tint = CrimsonError,
                  )
                }
              }
            }
          }
        }

        if (filteredAnime.size > visibleCount) {
          item {
            OutlinedButton(
              onClick = { visibleCount += 40 },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("عرض المزيد (${filteredAnime.size - visibleCount} متبقي)")
            }
          }
        }
      }
    }
  }

  confirmDeleteTarget?.let { target ->
    ConfirmActionDialog(
      title = "حذف الأنمي نهائياً",
      message =
        "هل أنت متأكد من حذف «${target.title}» (#${target.id})؟ سيتم حذف المواسم والحلقات ومصادر الفيديو المرتبطة به.",
      confirmLabel = "حذف نهائي",
      isDestructive = true,
      onConfirm = {
        onDeleteAnime(target.id)
        confirmDeleteTarget = null
      },
      onDismiss = { confirmDeleteTarget = null },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimeEditorDialog(
  initial: AnimeSummary?,
  isNewDraft: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    id: Long,
    title: String,
    englishTitle: String,
    nativeTitle: String,
    synopsis: String,
    format: String,
    genresCsv: String,
    season: String?,
    year: Int?,
    status: String,
    episodesCount: Int?,
    studio: String?,
    malId: Long?,
    isFeatured: Boolean,
    coverUrl: String?,
    bannerUrl: String?,
    allowOverwrite: Boolean,
  ) -> Unit,
) {
  var idText by remember(initial) {
    mutableStateOf((initial?.id ?: (System.currentTimeMillis() % 1_000_000L + 900_000L)).toString())
  }
  var malIdText by remember(initial) { mutableStateOf(initial?.malId?.toString() ?: "") }
  var titleText by remember(initial) { mutableStateOf(initial?.title ?: "") }
  var englishTitleText by remember(initial) { mutableStateOf(initial?.title ?: "") }
  var nativeText by remember(initial) { mutableStateOf(initial?.titleNative ?: "") }
  var formatText by remember(initial) { mutableStateOf(initial?.format ?: "TV") }
  var statusText by remember(initial) { mutableStateOf(initial?.status ?: "FINISHED") }
  var seasonText by remember(initial) { mutableStateOf(initial?.season ?: "") }
  var yearText by remember(initial) { mutableStateOf(initial?.seasonYear?.toString() ?: "2026") }
  var episodesCountText by remember(initial) {
    mutableStateOf(initial?.episodesCount?.toString() ?: "")
  }
  var genresText by remember(initial) {
    mutableStateOf(initial?.genres?.joinToString(", ") ?: "Action, Fantasy")
  }
  var studioText by remember(initial) { mutableStateOf(initial?.studio ?: "") }
  var coverText by remember(initial) { mutableStateOf(initial?.coverImageUrl ?: "") }
  var bannerText by remember(initial) { mutableStateOf(initial?.bannerImageUrl ?: "") }
  var synopsisText by remember(initial) { mutableStateOf(initial?.synopsis ?: "") }
  var isFeatured by remember(initial) { mutableStateOf(initial?.isFeatured ?: false) }
  var validationError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isNewDraft) "إضافة أنمي إلى الكتالوج" else "تعديل بيانات الأنمي") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (!validationError.isNullOrBlank()) {
          Text(
            validationError!!,
            style = MaterialTheme.typography.bodySmall,
            color = CrimsonError,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = idText,
            onValueChange = { idText = it.filter(Char::isDigit) },
            enabled = isNewDraft,
            label = { Text("معرّف الأنمي *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = malIdText,
            onValueChange = { malIdText = it.filter(Char::isDigit) },
            label = { Text("MAL ID") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(
          value = titleText,
          onValueChange = { titleText = it },
          label = { Text("العنوان الرئيسي / العربي *") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = englishTitleText,
          onValueChange = { englishTitleText = it },
          label = { Text("العنوان الإنجليزي") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = nativeText,
          onValueChange = { nativeText = it },
          label = { Text("العنوان الياباني / الأصلي") },
          modifier = Modifier.fillMaxWidth(),
        )

        Text("الصيغة", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("TV", "MOVIE", "OVA", "ONA", "SPECIAL").forEach { fmt ->
            FilterChip(
              selected = formatText == fmt,
              onClick = { formatText = fmt },
              label = { Text(translateFormatAr(fmt)) },
            )
          }
        }

        Text("حالة العرض", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("RELEASING", "FINISHED", "NOT_YET_RELEASED", "HIATUS").forEach { st ->
            FilterChip(
              selected = statusText == st,
              onClick = { statusText = st },
              label = { Text(translateAnimeStatusAr(st)) },
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = yearText,
            onValueChange = { yearText = it.filter(Char::isDigit) },
            label = { Text("سنة الإصدار") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = seasonText,
            onValueChange = { seasonText = it },
            label = { Text("الموسم (WINTER..)") },
            modifier = Modifier.weight(1f),
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = episodesCountText,
            onValueChange = { episodesCountText = it.filter(Char::isDigit) },
            label = { Text("عدد الحلقات") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = studioText,
            onValueChange = { studioText = it },
            label = { Text("الاستوديو") },
            modifier = Modifier.weight(1f),
          )
        }

        OutlinedTextField(
          value = genresText,
          onValueChange = { genresText = it },
          label = { Text("التصنيفات (مفصولة بفاصلة)") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = coverText,
          onValueChange = { coverText = it },
          label = { Text("رابط صورة الغلاف (HTTPS)") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = bannerText,
          onValueChange = { bannerText = it },
          label = { Text("رابط صورة البانر (HTTPS)") },
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = synopsisText,
          onValueChange = { synopsisText = it },
          label = { Text("القصة / النبذة") },
          maxLines = 4,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = isFeatured, onCheckedChange = { isFeatured = it })
          Text("تمييز الأنمي في الواجهة الرئيسية")
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val parsedId = idText.toLongOrNull()
          val cleanTitle = titleText.trim()
          if (parsedId == null || parsedId <= 0L) {
            validationError = "أدخل معرّف أنمي رقمي صحيح"
            return@Button
          }
          if (cleanTitle.isBlank()) {
            validationError = "العنوان الرئيسي مطلوب"
            return@Button
          }
          if (coverText.isNotBlank() && !UrlSafetyValidator.isSafeHttpsUrl(coverText)) {
            validationError = "رابط الغلاف يجب أن يكون HTTPS صحيح"
            return@Button
          }
          if (bannerText.isNotBlank() && !UrlSafetyValidator.isSafeHttpsUrl(bannerText)) {
            validationError = "رابط البانر يجب أن يكون HTTPS صحيح"
            return@Button
          }
          validationError = null
          onSave(
            parsedId,
            cleanTitle,
            englishTitleText.ifBlank { cleanTitle },
            nativeText,
            synopsisText,
            formatText,
            genresText,
            seasonText.takeIf { it.isNotBlank() },
            yearText.toIntOrNull(),
            statusText,
            episodesCountText.toIntOrNull(),
            studioText.takeIf { it.isNotBlank() },
            malIdText.toLongOrNull(),
            isFeatured,
            coverText.takeIf { it.isNotBlank() },
            bannerText.takeIf { it.isNotBlank() },
            !isNewDraft,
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
fun AniListImportDialog(
  existingAnimeIds: Set<Long>,
  results: List<AnimeSummary>,
  isSearching: Boolean,
  searchError: String?,
  onSearch: (String) -> Unit,
  onEditBeforeImport: (AnimeSummary) -> Unit,
  onDirectImport: (AnimeSummary) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("البحث والاستيراد من AniList") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("اسم الأنمي للبحث") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = { onSearch(query) },
            enabled = query.trim().length >= 2 && !isSearching,
          ) {
            Text("بحث")
          }
        }

        if (isSearching) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text("جاري البحث في AniList...")
          }
        } else if (!searchError.isNullOrBlank()) {
          Text(searchError, color = CrimsonError, style = MaterialTheme.typography.bodySmall)
        } else if (results.isEmpty()) {
          Text(
            "أدخل اسم الأنمي ثم اضغط «بحث» لمعاينة النتائج واستيرادها للكتالوج.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(results, key = { it.id }) { item ->
              val alreadyExists = item.id in existingAnimeIds
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border =
                  BorderStroke(
                    1.dp,
                    if (alreadyExists) AmberGold.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline,
                  ),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    AsyncImage(
                      model =
                        ImageRequest.Builder(LocalContext.current)
                          .data(item.coverImageUrl)
                          .size(100, 140)
                          .crossfade(true)
                          .build(),
                      contentDescription = item.title,
                      contentScale = ContentScale.Crop,
                      modifier =
                        Modifier.size(width = 48.dp, height = 68.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        "#${item.id} • ${translateFormatAr(item.format)} • ${item.seasonYear ?: "—"} • ${item.episodesCount ?: "?"} حلقة",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      if (alreadyExists) {
                        AdminBadgeChip(text = "موجود مسبقاً في الكتالوج", color = AmberGold)
                      }
                    }
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                      onClick = { onDirectImport(item) },
                      modifier = Modifier.weight(1f),
                    ) {
                      Text(if (alreadyExists) "تحديث / استيراد" else "استيراد مباشر")
                    }
                    OutlinedButton(
                      onClick = { onEditBeforeImport(item) },
                      modifier = Modifier.weight(1f),
                    ) {
                      Text("تعديل قبل الحفظ")
                    }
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
