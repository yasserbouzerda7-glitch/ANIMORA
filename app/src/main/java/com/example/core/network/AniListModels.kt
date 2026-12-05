package com.example.core.network

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class GraphQlRequest(
  val query: String,
  val variables: Map<String, Any?> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class AniListPageResponse(
  val data: AniListPageData? = null,
)

@JsonClass(generateAdapter = true)
data class AniListPageData(
  val Page: AniListPage? = null,
)

@JsonClass(generateAdapter = true)
data class AniListPage(
  val pageInfo: AniListPageInfo? = null,
  val media: List<AniListMedia>? = null,
  val airingSchedules: List<AniListAiringSchedule>? = null,
)

@JsonClass(generateAdapter = true)
data class AniListAiringSchedule(
  val id: Long? = null,
  val airingAt: Long? = null,
  val episode: Int? = null,
  val media: AniListMedia? = null,
)

@JsonClass(generateAdapter = true)
data class AniListPageInfo(
  val total: Int? = null,
  val currentPage: Int? = null,
  val lastPage: Int? = null,
  val hasNextPage: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class AniListDetailResponse(
  val data: AniListDetailData? = null,
)

@JsonClass(generateAdapter = true)
data class AniListDetailData(
  val Media: AniListMedia? = null,
)

@JsonClass(generateAdapter = true)
data class AniListTrailer(
  val id: String? = null,
  val site: String? = null,
  val thumbnail: String? = null,
)

@JsonClass(generateAdapter = true)
data class AniListMedia(
  val id: Long,
  val idMal: Long? = null,
  val title: AniListTitle? = null,
  val coverImage: AniListCoverImage? = null,
  val bannerImage: String? = null,
  val description: String? = null,
  val format: String? = null,
  val genres: List<String>? = null,
  val season: String? = null,
  val seasonYear: Int? = null,
  val episodes: Int? = null,
  val duration: Int? = null,
  val status: String? = null,
  val averageScore: Int? = null,
  val popularity: Int? = null,
  val studios: AniListStudioConnection? = null,
  val trailer: AniListTrailer? = null,
  val characters: AniListCharacterConnection? = null,
  val relations: AniListRelationConnection? = null,
  val recommendations: AniListRecommendationConnection? = null,
  val streamingEpisodes: List<AniListStreamingEpisode>? = null,
)

@JsonClass(generateAdapter = true)
data class AniListTitle(
  val romaji: String? = null,
  val english: String? = null,
  val native: String? = null,
)

@JsonClass(generateAdapter = true)
data class AniListCoverImage(
  val extraLarge: String? = null,
  val large: String? = null,
  val medium: String? = null,
)

@JsonClass(generateAdapter = true)
data class AniListStudioConnection(
  val nodes: List<AniListStudio>? = null,
)

@JsonClass(generateAdapter = true)
data class AniListStudio(
  val name: String? = null,
)

@JsonClass(generateAdapter = true)
data class AniListCharacterConnection(
  val edges: List<AniListCharacterEdge>? = null,
)

@JsonClass(generateAdapter = true)
data class AniListCharacterEdge(
  val role: String? = null,
  val node: AniListCharacterNode? = null,
)

@JsonClass(generateAdapter = true)
data class AniListCharacterNode(
  val id: Long? = null,
  val name: AniListCharacterName? = null,
  val image: AniListImage? = null,
)

@JsonClass(generateAdapter = true)
data class AniListCharacterName(
  val full: String? = null,
  val native: String? = null,
)

@JsonClass(generateAdapter = true)
data class AniListImage(
  val large: String? = null,
  val medium: String? = null,
)

@JsonClass(generateAdapter = true)
data class AniListRelationConnection(
  val edges: List<AniListRelationEdge>? = null,
)

@JsonClass(generateAdapter = true)
data class AniListRelationEdge(
  val relationType: String? = null,
  val node: AniListMedia? = null,
)

@JsonClass(generateAdapter = true)
data class AniListRecommendationConnection(
  val nodes: List<AniListRecommendationNode>? = null,
)

@JsonClass(generateAdapter = true)
data class AniListRecommendationNode(
  val mediaRecommendation: AniListMedia? = null,
)

@JsonClass(generateAdapter = true)
data class AniListStreamingEpisode(
  val title: String? = null,
  val thumbnail: String? = null,
  val url: String? = null,
  val site: String? = null,
)
