package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.AttachmentItem
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Safely copies and downscales user-selected media/files into app-private storage,
 * keeping memory bounded on 4GB-8GB RAM devices (e.g., Samsung Galaxy M51).
 */
class AttachmentStorage(context: Context) {
  private val appContext = context.applicationContext
  private val attachmentsDir: File by lazy {
    File(appContext.filesDir, "attachments").apply { mkdirs() }
  }

  suspend fun importUri(uri: Uri): AttachmentItem? =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = appContext.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val displayName = queryDisplayName(uri) ?: "attachment_${System.currentTimeMillis()}"
        val isImage = mimeType.startsWith("image/", ignoreCase = true)
        val id = UUID.randomUUID().toString()

        if (isImage) {
          val jpegBytes = decodeAndCompressImageUri(uri) ?: return@runCatching null
          val outFile = File(attachmentsDir, "$id.jpg")
          outFile.writeBytes(jpegBytes)
          AttachmentItem(
            id = id,
            displayName = displayName,
            mimeType = "image/jpeg",
            localFilePath = outFile.absolutePath,
            isImage = true,
            sizeBytes = outFile.length(),
          )
        } else {
          val ext = displayName.substringAfterLast('.', "bin").take(8)
          val outFile = File(attachmentsDir, "$id.$ext")
          resolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output ->
              val buffer = ByteArray(8192)
              var total = 0L
              while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_FILE_BYTES) break
                output.write(buffer, 0, read)
              }
            }
          } ?: return@runCatching null
          AttachmentItem(
            id = id,
            displayName = displayName,
            mimeType = mimeType,
            localFilePath = outFile.absolutePath,
            isImage = false,
            sizeBytes = outFile.length(),
          )
        }
      }.getOrNull()
    }

  suspend fun saveJpegBytes(jpegBytes: ByteArray, prefix: String = "capture"): AttachmentItem? =
    withContext(Dispatchers.IO) {
      runCatching {
        val downscaled = downscaleJpegBytes(jpegBytes)
        val id = UUID.randomUUID().toString()
        val outFile = File(attachmentsDir, "${prefix}_$id.jpg")
        outFile.writeBytes(downscaled)
        AttachmentItem(
          id = id,
          displayName = "${prefix}_${System.currentTimeMillis()}.jpg",
          mimeType = "image/jpeg",
          localFilePath = outFile.absolutePath,
          isImage = true,
          sizeBytes = outFile.length(),
        )
      }.getOrNull()
    }

  fun readAttachmentBytes(item: AttachmentItem, maxBytes: Int = MAX_INLINE_IMAGE_BYTES): ByteArray? {
    val file = File(item.localFilePath)
    if (!file.exists()) return null
    val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
    return if (bytes.size <= maxBytes) bytes else null
  }

  fun readTextPreview(item: AttachmentItem, maxChars: Int = 8000): String? {
    if (item.isImage) return null
    val file = File(item.localFilePath)
    if (!file.exists()) return null
    val isTextLike =
      item.mimeType.startsWith("text/") ||
        item.mimeType.contains("json") ||
        item.mimeType.contains("xml") ||
        item.displayName.endsWith(".txt", true) ||
        item.displayName.endsWith(".md", true) ||
        item.displayName.endsWith(".csv", true) ||
        item.displayName.endsWith(".kt", true) ||
        item.displayName.endsWith(".java", true) ||
        item.displayName.endsWith(".py", true) ||
        item.displayName.endsWith(".json", true)
    if (!isTextLike) return null
    return runCatching {
      file.bufferedReader().use { reader ->
        val buf = CharArray(maxChars)
        val count = reader.read(buf)
        if (count > 0) String(buf, 0, count) else ""
      }
    }.getOrNull()
  }

  private fun queryDisplayName(uri: Uri): String? {
    return runCatching {
      appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx) else null
        } else {
          null
        }
      }
    }.getOrNull()
  }

  private fun decodeAndCompressImageUri(uri: Uri): ByteArray? {
    val resolver = appContext.contentResolver
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
    val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_IMAGE_DIMENSION)

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
      ?: return null
    return compressScaledBitmap(bitmap)
  }

  companion object {
    private const val MAX_IMAGE_DIMENSION = 1024
    private const val JPEG_QUALITY = 84
    private const val MAX_FILE_BYTES = 4 * 1024 * 1024L
    private const val MAX_INLINE_IMAGE_BYTES = 3 * 1024 * 1024

    fun downscaleJpegBytes(rawBytes: ByteArray): ByteArray {
      val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
      if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return rawBytes
      val sample = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_IMAGE_DIMENSION)
      val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
      val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return rawBytes
      return compressScaledBitmap(decoded)
    }

    fun compressBitmap(bitmap: Bitmap): ByteArray = compressScaledBitmap(bitmap)

    private fun compressScaledBitmap(bitmap: Bitmap): ByteArray {
      val scaled =
        if (bitmap.width > MAX_IMAGE_DIMENSION || bitmap.height > MAX_IMAGE_DIMENSION) {
          val scale =
            minOf(
              MAX_IMAGE_DIMENSION.toFloat() / bitmap.width.toFloat(),
              MAX_IMAGE_DIMENSION.toFloat() / bitmap.height.toFloat(),
            )
          val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
          val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
          Bitmap.createScaledBitmap(bitmap, w, h, true).also {
            if (it !== bitmap) bitmap.recycle()
          }
        } else {
          bitmap
        }
      val out = ByteArrayOutputStream()
      scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
      scaled.recycle()
      return out.toByteArray()
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
      var sample = 1
      var w = width
      var h = height
      while (w / 2 >= maxDim || h / 2 >= maxDim) {
        sample *= 2
        w /= 2
        h /= 2
      }
      return sample.coerceAtLeast(1)
    }
  }
}
