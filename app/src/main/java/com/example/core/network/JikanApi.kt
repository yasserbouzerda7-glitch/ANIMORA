package com.example.core.network

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class JikanEpisodesResponse(
  val data: List<JikanEpisodeDto> = emptyList(),
  val pagination: JikanPagination? = null,
)

@JsonClass(generateAdapter = true)
data class JikanPagination(
  val last_visible_page: Int? = null,
  val has_next_page: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class JikanEpisodeDto(
  val mal_id: Int,
  val title: String? = null,
  val title_japanese: String? = null,
  val title_romanji: String? = null,
  val aired: String? = null,
  val filler: Boolean? = null,
  val recap: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class JikanEpisodeVideosResponse(
  val data: List<JikanEpisodeVideoDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class JikanEpisodeVideoDto(
  val mal_id: Int? = null,
  val title: String? = null,
  val episode: String? = null,
  val images: JikanImages? = null,
)

@JsonClass(generateAdapter = true)
data class JikanImages(
  val jpg: JikanJpgImage? = null,
)

@JsonClass(generateAdapter = true)
data class JikanJpgImage(
  val image_url: String? = null,
)

interface JikanApi {
  @GET("anime/{malId}/episodes")
  suspend fun getAnimeEpisodes(
    @Path("malId") malId: Long,
    @Query("page") page: Int = 1,
  ): JikanEpisodesResponse

  @GET("anime/{malId}/videos/episodes")
  suspend fun getEpisodeThumbnails(
    @Path("malId") malId: Long,
    @Query("page") page: Int = 1,
  ): JikanEpisodeVideosResponse
}
