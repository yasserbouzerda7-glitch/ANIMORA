package com.example.core.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LocalProfileMediaStore {
  private const val MEDIA_DIR_NAME = "profile_media"
  private const val MAX_AVATAR_DIM = 720
  private const val MAX_COVER_DIM = 1440

  fun isLocalManagedMediaUri(uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    return uri.startsWith("file://") || uri.contains("/$MEDIA_DIR_NAME/")
  }

  suspend fun savePickedImageToInternalStorage(
    context: Context,
    userId: String,
    kind: String, // "avatar" or "cover"
    sourceUri: Uri,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val rawBytes =
          context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: error("Unable to read selected image")
        require(rawBytes.isNotEmpty()) { "Selected image file is empty" }

        val dir = File(context.filesDir, MEDIA_DIR_NAME).apply { mkdirs() }
        val safeUserId = userId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48).ifBlank { "user" }
        val prefix = "${safeUserId}_${kind}_"

        dir.listFiles()?.forEach { old ->
          if (old.name.startsWith(prefix)) {
            old.delete()
          }
        }

        val maxDim = if (kind == "cover") MAX_COVER_DIM else MAX_AVATAR_DIM
        val bytesToWrite = normalizeImageBytes(rawBytes, maxDim)
        val outFile = File(dir, "${prefix}${System.currentTimeMillis()}.jpg")
        outFile.writeBytes(bytesToWrite)
        Uri.fromFile(outFile).toString()
      }
    }

  private fun normalizeImageBytes(rawBytes: ByteArray, maxDim: Int): ByteArray {
    return runCatching {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        return rawBytes
      }
      var sampleSize = 1
      val largest = maxOf(bounds.outWidth, bounds.outHeight)
      while (largest / sampleSize > maxDim * 2) {
        sampleSize *= 2
      }
      val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
      val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
        ?: return rawBytes
      val scaled =
        if (maxOf(decoded.width, decoded.height) > maxDim) {
          val ratio = maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
          val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
          val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
          Bitmap.createScaledBitmap(decoded, w, h, true).also {
            if (it !== decoded) decoded.recycle()
          }
        } else {
          decoded
        }
      val out = ByteArrayOutputStream()
      scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
      scaled.recycle()
      out.toByteArray()
    }.getOrElse { rawBytes }
  }
}
