package com.example.updater.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response as OkHttpResponse
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.io.IOException
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
  @Json(name = "id") val id: Long,
  @Json(name = "tag_name") val tagName: String,
  @Json(name = "name") val name: String? = null,
  @Json(name = "body") val body: String? = null,
  @Json(name = "draft") val draft: Boolean = false,
  @Json(name = "prerelease") val prerelease: Boolean = false,
  @Json(name = "published_at") val publishedAt: String? = null,
  @Json(name = "html_url") val htmlUrl: String? = null,
  @Json(name = "assets") val assets: List<GitHubAssetDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GitHubAssetDto(
  @Json(name = "name") val name: String,
  @Json(name = "browser_download_url") val browserDownloadUrl: String,
  @Json(name = "size") val size: Long = 0L,
  @Json(name = "content_type") val contentType: String? = null,
)

interface GitHubReleasesApi {
  @GET("repos/{owner}/{repo}/releases")
  suspend fun getReleases(
    @Path("owner") owner: String,
    @Path("repo") repo: String,
    @Query("per_page") perPage: Int = 20,
  ): Response<List<GitHubReleaseDto>>

  @GET
  suspend fun fetchTextAsset(@Url url: String): Response<String>
}

/**
 * Enforces HTTPS-only requests and rejects any non-HTTPS redirect chain.
 */
class HttpsOnlyInterceptor : Interceptor {
  override fun intercept(chain: Interceptor.Chain): OkHttpResponse {
    val request = chain.request()
    if (!request.url.isHttps) {
      throw IOException("Blocked insecure non-HTTPS request to ${request.url}")
    }
    val response = chain.proceed(request)
    if (!response.request.url.isHttps) {
      response.close()
      throw IOException("Blocked redirect to insecure non-HTTPS URL: ${response.request.url}")
    }
    return response
  }
}

object GitHubApiFactory {
  private const val BASE_URL = "https://api.github.com/"

  fun createOkHttpClient(enableDebugLogging: Boolean = false): OkHttpClient {
    val builder =
      OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor(HttpsOnlyInterceptor())
        .addInterceptor { chain ->
          val req =
            chain
              .request()
              .newBuilder()
              .header("Accept", "application/vnd.github+json")
              .header("X-GitHub-Api-Version", "2022-11-28")
              .header("User-Agent", "RelayHub-Android-Updater")
              .build()
          chain.proceed(req)
        }

    if (enableDebugLogging) {
      val logger = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
      builder.addInterceptor(logger)
    }

    return builder.build()
  }

  fun createApi(client: OkHttpClient): GitHubReleasesApi {
    val textScalarConverter =
      object : retrofit2.Converter.Factory() {
        override fun responseBodyConverter(
          type: java.lang.reflect.Type,
          annotations: Array<out Annotation>,
          retrofit: Retrofit,
        ): retrofit2.Converter<okhttp3.ResponseBody, *>? {
          return if (type == String::class.java) {
            retrofit2.Converter<okhttp3.ResponseBody, String> { body -> body.string() }
          } else {
            null
          }
        }
      }

    return Retrofit.Builder()
      .baseUrl(BASE_URL)
      .client(client)
      .addConverterFactory(textScalarConverter)
      .addConverterFactory(MoshiConverterFactory.create())
      .build()
      .create(GitHubReleasesApi::class.java)
  }
}
