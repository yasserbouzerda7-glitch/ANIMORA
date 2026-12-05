package com.example.core.provider.animedoc

import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Thread-safe persistent mapping store linking ANIMORA's AniList IDs to AnimeDoc's explicit
 * (subjectId, detailPath) identifiers.
 *
 * Strictly enforces: never fabricate or reuse an AniList ID as detailPath or subjectId.
 */
class AnimeDocMappingStore(
  private val storageFile: File? = null,
) {
  private val lock = Any()
  private val mappingsByAnilistId = ConcurrentHashMap<Long, AnimeDocMapping>()
  private val unmappedMarks = ConcurrentHashMap<Long, Pair<String, Long>>()

  private val _mappingsFlow = MutableStateFlow<Map<Long, AnimeDocMapping>>(emptyMap())
  val mappingsFlow: StateFlow<Map<Long, AnimeDocMapping>> = _mappingsFlow.asStateFlow()

  init {
    loadFromDisk()
  }

  fun getMapping(anilistId: Long): AnimeDocMapping? = mappingsByAnilistId[anilistId]

  fun getAllMappings(): List<AnimeDocMapping> =
    mappingsByAnilistId.values.sortedByDescending { it.mappedAtMs }

  fun getUnmappedNote(anilistId: Long): Pair<String, Long>? = unmappedMarks[anilistId]

  fun saveMapping(mapping: AnimeDocMapping): Boolean {
    if (!mapping.isValid()) return false
    // Guard against accidentally passing AniList ID verbatim as detailPath or subjectId
    val aniStr = mapping.anilistId.toString()
    if (mapping.detailPath.trim() == aniStr) return false
    synchronized(lock) {
      mappingsByAnilistId[mapping.anilistId] = mapping
      unmappedMarks.remove(mapping.anilistId)
      _mappingsFlow.value = mappingsByAnilistId.toMap()
      persistToDiskLocked()
    }
    return true
  }

  fun markUnmapped(anilistId: Long, reason: String, atMs: Long = System.currentTimeMillis()) {
    if (anilistId <= 0L) return
    unmappedMarks[anilistId] = reason to atMs
  }

  fun removeMapping(anilistId: Long) {
    synchronized(lock) {
      mappingsByAnilistId.remove(anilistId)
      unmappedMarks.remove(anilistId)
      _mappingsFlow.value = mappingsByAnilistId.toMap()
      persistToDiskLocked()
    }
  }

  fun clearAll() {
    synchronized(lock) {
      mappingsByAnilistId.clear()
      unmappedMarks.clear()
      _mappingsFlow.value = emptyMap()
      persistToDiskLocked()
    }
  }

  private fun loadFromDisk() {
    val file = storageFile ?: return
    if (!file.exists()) return
    synchronized(lock) {
      runCatching {
        val raw = file.readText(Charsets.UTF_8)
        if (raw.isBlank()) return
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val mapping =
            AnimeDocMapping(
              anilistId = obj.optLong("anilistId", 0L),
              animeTitle = obj.optString("animeTitle", ""),
              subjectId = obj.optString("subjectId", ""),
              detailPath = obj.optString("detailPath", ""),
              matchedTitle = obj.optString("matchedTitle", ""),
              confidenceScore = obj.optInt("confidenceScore", 0),
              mappedAtMs = obj.optLong("mappedAtMs", 0L),
              seasonCountHint = obj.optInt("seasonCountHint", -1).takeIf { it > 0 },
              mappingNotes = obj.optString("mappingNotes", "").takeIf { it.isNotBlank() },
            )
          if (mapping.isValid()) {
            mappingsByAnilistId[mapping.anilistId] = mapping
          }
        }
        _mappingsFlow.value = mappingsByAnilistId.toMap()
      }
    }
  }

  private fun persistToDiskLocked() {
    val file = storageFile ?: return
    runCatching {
      file.parentFile?.mkdirs()
      val arr = JSONArray()
      mappingsByAnilistId.values.forEach { m ->
        arr.put(
          JSONObject().apply {
            put("anilistId", m.anilistId)
            put("animeTitle", m.animeTitle)
            put("subjectId", m.subjectId)
            put("detailPath", m.detailPath)
            put("matchedTitle", m.matchedTitle)
            put("confidenceScore", m.confidenceScore)
            put("mappedAtMs", m.mappedAtMs)
            m.seasonCountHint?.let { put("seasonCountHint", it) }
            m.mappingNotes?.let { put("mappingNotes", it) }
          }
        )
      }
      val temp = File(file.parentFile, "${file.name}.tmp")
      temp.writeText(arr.toString(), Charsets.UTF_8)
      if (!temp.renameTo(file)) {
        file.writeText(arr.toString(), Charsets.UTF_8)
        temp.delete()
      }
    }
  }

  companion object {
    private val nonAlnumRegex = Regex("[^a-z0-9\\s]+")
    private val multiSpaceRegex = Regex("\\s+")

    fun normalizeTitle(raw: String): String =
      raw.lowercase(Locale.US)
        .replace(nonAlnumRegex, " ")
        .replace(multiSpaceRegex, " ")
        .trim()

    /**
     * Conservative similarity scoring (0..100) between ANIMORA titles and an AnimeDoc search hit.
     * Requires >= 65 for automatic mapping so wrong anime titles are never silently linked.
     */
    fun scoreCandidateMatch(
      animeTitles: List<String>,
      targetYear: Int?,
      candidate: AnimeDocSubjectSummary,
    ): Int {
      if (candidate.subjectId.isBlank() || candidate.detailPath.isBlank()) return 0
      val candNorm = normalizeTitle(candidate.title)
      if (candNorm.isBlank()) return 0
      val candTokens = candNorm.split(' ').filter { it.length >= 2 }.toSet()

      var best = 0
      for (rawTitle in animeTitles) {
        val targetNorm = normalizeTitle(rawTitle)
        if (targetNorm.isBlank()) continue
        if (targetNorm == candNorm) {
          best = maxOf(best, 95)
          continue
        }
        val targetTokens = targetNorm.split(' ').filter { it.length >= 2 }.toSet()
        if (targetTokens.isEmpty() || candTokens.isEmpty()) continue
        val intersection = targetTokens.intersect(candTokens).size
        val union = targetTokens.union(candTokens).size
        val jaccard = if (union > 0) (intersection * 100) / union else 0
        val containmentBonus =
          if (candNorm.contains(targetNorm) || targetNorm.contains(candNorm)) 15 else 0
        best = maxOf(best, (jaccard + containmentBonus).coerceAtMost(92))
      }

      if (best > 0 && targetYear != null && candidate.releaseYear != null) {
        best =
          when {
            candidate.releaseYear == targetYear -> (best + 5).coerceAtMost(100)
            kotlin.math.abs(candidate.releaseYear - targetYear) <= 1 -> best
            else -> (best - 15).coerceAtLeast(0)
          }
      }
      return best
    }

    const val MIN_AUTO_MAP_CONFIDENCE = 65
  }
}
