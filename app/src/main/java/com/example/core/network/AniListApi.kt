package com.example.core.network

import retrofit2.http.Body
import retrofit2.http.POST

interface AniListApi {
  @POST("/")
  suspend fun queryPage(@Body request: GraphQlRequest): AniListPageResponse

  @POST("/")
  suspend fun queryDetail(@Body request: GraphQlRequest): AniListDetailResponse
}

object AniListQueries {
  const val CATALOG_PAGE_QUERY = """
    query (
      ${'$'}page: Int,
      ${'$'}perPage: Int,
      ${'$'}search: String,
      ${'$'}genre: String,
      ${'$'}season: MediaSeason,
      ${'$'}seasonYear: Int,
      ${'$'}format: MediaFormat,
      ${'$'}status: MediaStatus,
      ${'$'}averageScoreGreater: Int,
      ${'$'}episodesGreater: Int,
      ${'$'}episodesLesser: Int,
      ${'$'}sort: [MediaSort]
    ) {
      Page(page: ${'$'}page, perPage: ${'$'}perPage) {
        pageInfo {
          total
          currentPage
          lastPage
          hasNextPage
        }
        media(
          type: ANIME,
          isAdult: false,
          search: ${'$'}search,
          genre: ${'$'}genre,
          season: ${'$'}season,
          seasonYear: ${'$'}seasonYear,
          format: ${'$'}format,
          status: ${'$'}status,
          averageScore_greater: ${'$'}averageScoreGreater,
          episodes_greater: ${'$'}episodesGreater,
          episodes_lesser: ${'$'}episodesLesser,
          sort: ${'$'}sort
        ) {
          id
          idMal
          title { romaji english native }
          coverImage { extraLarge large medium }
          bannerImage
          description(asHtml: false)
          format
          genres
          season
          seasonYear
          episodes
          duration
          status
          averageScore
          popularity
          studios(isMain: true) { nodes { name } }
        }
      }
    }
  """

  const val ANIME_DETAIL_QUERY = """
    query (${'$'}id: Int) {
      Media(id: ${'$'}id, type: ANIME) {
        id
        idMal
        title { romaji english native }
        coverImage { extraLarge large medium }
        bannerImage
        description(asHtml: false)
        format
        genres
        season
        seasonYear
        episodes
        duration
        status
        averageScore
        popularity
        studios(isMain: true) { nodes { name } }
        trailer { id site thumbnail }
        characters(sort: [ROLE, RELEVANCE], page: 1, perPage: 12) {
          edges {
            role
            node {
              id
              name { full native }
              image { large medium }
            }
          }
        }
        relations {
          edges {
            relationType
            node {
              id
              idMal
              title { romaji english native }
              coverImage { large medium }
              format
              seasonYear
              episodes
              status
              averageScore
            }
          }
        }
        recommendations(sort: RATING_DESC, page: 1, perPage: 10) {
          nodes {
            mediaRecommendation {
              id
              idMal
              title { romaji english native }
              coverImage { extraLarge large }
              bannerImage
              format
              genres
              seasonYear
              episodes
              status
              averageScore
              popularity
            }
          }
        }
        streamingEpisodes {
          title
          thumbnail
          url
          site
        }
      }
    }
  """

  const val AIRING_SCHEDULE_QUERY = """
    query (${'$'}page: Int, ${'$'}perPage: Int, ${'$'}airingAtGreater: Int, ${'$'}airingAtLesser: Int) {
      Page(page: ${'$'}page, perPage: ${'$'}perPage) {
        pageInfo {
          currentPage
          hasNextPage
        }
        airingSchedules(
          airingAt_greater: ${'$'}airingAtGreater,
          airingAt_lesser: ${'$'}airingAtLesser,
          sort: TIME
        ) {
          id
          airingAt
          episode
          media {
            id
            idMal
            title { romaji english native }
            coverImage { extraLarge large medium }
            bannerImage
            format
            genres
            season
            seasonYear
            episodes
            status
            averageScore
            popularity
            studios(isMain: true) { nodes { name } }
          }
        }
      }
    }
  """
}
