package com.example.data.download

import android.content.Context
import android.os.StatFs
import com.example.core.network.ConnectivityObserver
import com.example.core.notifications.AnimoraNotificationHelper
import com.example.core.security.UrlSafetyValidator
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.data.local.SessionPreferences
import com.example.data.local.SourceType
import com.example.data.local.VideoSourceEntity
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

data class DownloadStorageStats(
  val usedByDownloadsBytes: Long,
  val availableDeviceBytes: Long,
  val completedCount: Int,
)

class AnimeDownloadManager(
  private val context: Context,
  private val okHttpClient: OkHttpClient,
  private val downloadDao: DownloadDao,
  private val sessionPreferences: SessionPreferences,
  private val connectivityObserver: ConnectivityObserver? = null,
  private val notificationHelper: AnimoraNotificationHelper? = null,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = ConcurrentHashMap<String, Job>()

  private val downloadsRootDir: File
    get() = File(context.filesDir, "animora_downloads").apply { mkdirs() }

  fun observeDownloads(): Flow<List<DownloadEntity>> = downloadDao.observeAllDownloads()

  fun observeDownloadsForAnime(animeId: Long): Flow<List<DownloadEntity>> =
    downloadDao.observeDownloadsForAnime(animeId)

  suspend fun reconcileInterruptedDownloads() {
    val all = downloadDao.getAllDownloadsOnce()
    all.filter {
      it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.QUEUED.name
    }.forEach { item ->
      downloadDao.updateProgress(
        id = item.id,
        status = DownloadStatus.PAUSED.name,
        downloadedBytes = item.downloadedBytes,
        totalBytes = item.totalBytes,
        speedBps = 0L,
        etaSec = 0L,
        errorMessage = null,
      )
    }
  }

  suspend fun enqueueDownload(
    animeId: Long,
    animeTitle: String,
    animeCoverUrl: String?,
    seasonNumber: Int,
    episodeNumber: Int,
    episodeTitle: String?,
    source: VideoSourceEntity,
  ): Result<DownloadEntity> =
    runCatching {
      require(source.sourceType == SourceType.DIRECT_MP4.name) {
        "Offline download supports Direct MP4 streams only (${source.sourceType} is stream-only)."
      }
      require(UrlSafetyValidator.isSafeHttpsUrl(source.url)) {
        "Unsafe or invalid HTTPS download URL"
      }
      if (sessionPreferences.wifiOnlyDownloads.first() &&
        connectivityObserver?.isUnmeteredWifi?.value == false &&
        connectivityObserver.isOnline.value
      ) {
        error("Wi-Fi-only downloads enabled in Settings. Connect to Wi-Fi or adjust Settings.")
      }

      val id = "${animeId}_${seasonNumber}_$episodeNumber"
      val destFile = File(downloadsRootDir, "ep_${animeId}_s${seasonNumber}_e${episodeNumber}.mp4")
      val existing = downloadDao.getDownloadById(id)
      if (existing != null &&
        existing.status == DownloadStatus.COMPLETED.name &&
        destFile.exists() &&
        destFile.length() > 0L
      ) {
        return@runCatching existing
      }

      val partFile = File(destFile.absolutePath + ".part")
      val downloadedSoFar = if (partFile.exists()) partFile.length() else 0L
      val entity =
        DownloadEntity(
          id = id,
          animeId = animeId,
          animeTitle = animeTitle,
          animeCoverUrl = animeCoverUrl,
          seasonNumber = seasonNumber,
          episodeNumber = episodeNumber,
          episodeTitle = episodeTitle,
          sourceId = source.id,
          sourceUrl = source.url,
          localFilePath = destFile.absolutePath,
          totalBytes = existing?.totalBytes ?: 0L,
          downloadedBytes = downloadedSoFar,
          status = DownloadStatus.QUEUED.name,
          errorMessage = null,
        )
      downloadDao.upsertDownload(entity)
      startJob(entity)
      entity
    }

  fun pauseDownload(downloadId: String) {
    activeJobs.remove(downloadId)?.cancel()
    scope.launch {
      val current = downloadDao.getDownloadById(downloadId) ?: return@launch
      if (current.status == DownloadStatus.DOWNLOADING.name ||
        current.status == DownloadStatus.QUEUED.name
      ) {
        downloadDao.updateProgress(
          id = downloadId,
          status = DownloadStatus.PAUSED.name,
          downloadedBytes = current.downloadedBytes,
          totalBytes = current.totalBytes,
          speedBps = 0L,
          etaSec = 0L,
          errorMessage = null,
        )
      }
    }
  }

  fun resumeDownload(downloadId: String) {
    scope.launch {
      val entity = downloadDao.getDownloadById(downloadId) ?: return@launch
      if (entity.status == DownloadStatus.COMPLETED.name) return@launch
      startJob(entity.copy(status = DownloadStatus.QUEUED.name, errorMessage = null))
    }
  }

  fun cancelAndDelete(downloadId: String) {
    activeJobs.remove(downloadId)?.cancel()
    scope.launch {
      val entity = downloadDao.getDownloadById(downloadId)
      if (entity != null) {
        runCatching { File(entity.localFilePath).delete() }
        runCatching { File(entity.localFilePath + ".part").delete() }
      }
      downloadDao.deleteDownload(downloadId)
    }
  }

  fun clearCompletedRecordsAndFiles() {
    scope.launch {
      val all = downloadDao.getAllDownloadsOnce()
      all.filter { it.status == DownloadStatus.COMPLETED.name }.forEach { entity ->
        runCatching { File(entity.localFilePath).delete() }
      }
      downloadDao.deleteCompleted()
    }
  }

  fun clearAllDownloads() {
    activeJobs.values.forEach { it.cancel() }
    activeJobs.clear()
    scope.launch {
      downloadsRootDir.listFiles()?.forEach { runCatching { it.delete() } }
      downloadDao.deleteAll()
    }
  }

  suspend fun getStorageStats(): DownloadStorageStats {
    val all = downloadDao.getAllDownloadsOnce()
    val usedBytes =
      downloadsRootDir.listFiles()?.sumOf { it.length() } ?: 0L
    val freeBytes =
      runCatching {
        val stat = StatFs(downloadsRootDir.absolutePath)
        stat.availableBlocksLong * stat.blockSizeLong
      }.getOrDefault(0L)
    return DownloadStorageStats(
      usedByDownloadsBytes = usedBytes,
      availableDeviceBytes = freeBytes,
      completedCount = all.count { it.status == DownloadStatus.COMPLETED.name },
    )
  }

  private fun startJob(entity: DownloadEntity) {
    if (activeJobs[entity.id]?.isActive == true) return
    val job =
      scope.launch {
        val destFile = File(entity.localFilePath)
        destFile.parentFile?.mkdirs()
        val partFile = File(destFile.absolutePath + ".part")
        var downloaded = if (partFile.exists()) partFile.length() else 0L
        var totalBytes = entity.totalBytes

        try {
          val reqBuilder = Request.Builder().url(entity.sourceUrl)
          if (downloaded > 0L) {
            reqBuilder.addHeader("Range", "bytes=$downloaded-")
          }
          okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
              throw IllegalStateException("HTTP ${response.code} while downloading episode")
            }
            val body = response.body ?: throw IllegalStateException("Empty download response")
            val isPartial = response.code == 206
            if (!isPartial && downloaded > 0L) {
              // Server ignored Range header; restart clean
              downloaded = 0L
            }
            val contentLength = body.contentLength()
            totalBytes =
              if (contentLength > 0L) {
                if (isPartial) downloaded + contentLength else contentLength
              } else totalBytes

            downloadDao.updateProgress(
              id = entity.id,
              status = DownloadStatus.DOWNLOADING.name,
              downloadedBytes = downloaded,
              totalBytes = totalBytes,
              speedBps = 0L,
              etaSec = 0L,
              errorMessage = null,
            )

            FileOutputStream(partFile, isPartial && downloaded > 0L).use { output ->
              body.byteStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                var lastReportMs = System.currentTimeMillis()
                var bytesSinceLastReport = 0L
                while (true) {
                  val read = input.read(buffer)
                  if (read == -1) break
                  output.write(buffer, 0, read)
                  downloaded += read
                  bytesSinceLastReport += read

                  val now = System.currentTimeMillis()
                  val elapsed = now - lastReportMs
                  if (elapsed >= 450L) {
                    val speedBps = (bytesSinceLastReport * 1000L) / elapsed.coerceAtLeast(1L)
                    val remaining = (totalBytes - downloaded).coerceAtLeast(0L)
                    val eta = if (speedBps > 0L && totalBytes > 0L) remaining / speedBps else 0L
                    downloadDao.updateProgress(
                      id = entity.id,
                      status = DownloadStatus.DOWNLOADING.name,
                      downloadedBytes = downloaded,
                      totalBytes = totalBytes,
                      speedBps = speedBps,
                      etaSec = eta,
                      errorMessage = null,
                    )
                    lastReportMs = now
                    bytesSinceLastReport = 0L
                  }
                }
                output.flush()
              }
            }
          }

          if (destFile.exists()) destFile.delete()
          if (!partFile.renameTo(destFile)) {
            partFile.copyTo(destFile, overwrite = true)
            partFile.delete()
          }
          val finalSize = destFile.length()
          downloadDao.updateProgress(
            id = entity.id,
            status = DownloadStatus.COMPLETED.name,
            downloadedBytes = finalSize,
            totalBytes = finalSize.coerceAtLeast(totalBytes),
            speedBps = 0L,
            etaSec = 0L,
            errorMessage = null,
          )
          notificationHelper?.notifyDownloadComplete(
            notificationId = entity.id.hashCode(),
            title = entity.animeTitle,
            body = "Episode ${entity.episodeNumber} downloaded for offline viewing",
          )
        } catch (ce: CancellationException) {
          throw ce
        } catch (err: Throwable) {
          downloadDao.updateProgress(
            id = entity.id,
            status = DownloadStatus.FAILED.name,
            downloadedBytes = downloaded,
            totalBytes = totalBytes,
            speedBps = 0L,
            etaSec = 0L,
            errorMessage = err.localizedMessage ?: "Download failed",
          )
        } finally {
          activeJobs.remove(entity.id)
        }
      }
    activeJobs[entity.id] = job
  }
}
