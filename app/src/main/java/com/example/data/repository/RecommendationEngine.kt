package com.example.data.repository

import com.example.data.local.AnimeDao
import com.example.data.local.UserActivityDao
import com.example.data.model.AnimeSummary
import com.example.data.model.toSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Extensible recommendation contract so a future LLM / AI model provider can be plugged in
 * seamlessly without changing UI or ViewModel consumers.
 */
interface RecommendationProvider {
  fun observeRecommendations(userId: String?): Flow<List<AnimeSummary>>
}

class PersonalizedRecommendationEngine(
  private val animeDao: AnimeDao,
  private val userActivityDao: UserActivityDao,
) : RecommendationProvider {

  override fun observeRecommendations(userId: String?): Flow<List<AnimeSummary>> {
    if (userId.isNullOrBlank()) {
      return animeDao.observeAllAnime().combine(kotlinx.coroutines.flow.flowOf(Unit)) { list, _ ->
        list.sortedByDescending { it.averageScore * 2 + (it.popularity / 1000) }.take(15).map {
          it.toSummary()
        }
      }
    }

    return combine(
      animeDao.observeAllAnime(),
      userActivityDao.observeFavorites(userId),
      userActivityDao.observeUserRatings(userId),
      userActivityDao.observeWatchHistory(userId),
    ) { allAnime, favorites, ratings, history ->
      val favIds = favorites.map { it.animeId }.toSet()
      val ratedMap = ratings.associate { it.animeId to it.score }
      val watchedIds = history.map { it.animeId }.toSet()
      val interactedIds = favIds + ratedMap.keys + watchedIds

      val genreWeights = mutableMapOf<String, Int>()
      val studioWeights = mutableMapOf<String, Int>()

      allAnime
        .filter { it.id in interactedIds }
        .forEach { entity ->
          val baseWeight =
            when {
              entity.id in favIds -> 4
              (ratedMap[entity.id] ?: 0) >= 8 -> 4
              (ratedMap[entity.id] ?: 0) >= 6 -> 2
              entity.id in watchedIds -> 2
              else -> 1
            }
          entity.genresCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { genre -> genreWeights[genre] = (genreWeights[genre] ?: 0) + baseWeight }
          entity.studio?.takeIf { it.isNotBlank() }?.let { studio ->
            studioWeights[studio] = (studioWeights[studio] ?: 0) + baseWeight
          }
        }

      allAnime
        .filter { it.id !in watchedIds && it.id !in favIds }
        .sortedByDescending { candidate ->
          val genres = candidate.genresCsv.split(",").map { it.trim() }
          val genreScore = genres.sumOf { genreWeights[it] ?: 0 } * 18.0
          val studioScore = (candidate.studio?.let { studioWeights[it] } ?: 0) * 14.0
          val qualityScore = candidate.averageScore * 0.65
          val popularityScore = (candidate.popularity.coerceAtMost(200_000) / 5000.0)
          genreScore + studioScore + qualityScore + popularityScore
        }
        .take(15)
        .map { it.toSummary() }
    }
  }
}
