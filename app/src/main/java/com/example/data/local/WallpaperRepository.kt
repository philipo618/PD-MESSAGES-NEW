package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import com.example.domain.Categorizer
import com.example.domain.ResolvedWallpaper
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Manages Global Default and Individual Per-Conversation Chat Wallpapers.
 *
 * Individual conversation overrides are persisted in Room `thread_preferences` keyed by stable
 * normalized conversation key (`Categorizer.matchKey(address)`). Custom cropped image files are
 * stored in internal app storage (`filesDir/wallpapers/`) so deleting/moving external gallery files
 * never breaks active wallpapers, and other conversations' wallpapers are never deleted when
 * updating or resetting a single target.
 */
class WallpaperRepository(
  private val context: Context,
  private val preferencesRepository: PreferencesRepository,
  private val threadPrefDao: ThreadPreferenceDao,
) {

  companion object {
    const val FIT_CROP = "CROP"
    const val FIT_CONTAIN = "FIT"

    fun resolveEffectiveWallpaper(
      globalPrefs: UserPreferences,
      threadPref: ThreadPreferenceEntity?,
    ): ResolvedWallpaper {
      return if (threadPref != null && !threadPref.wallpaperId.isNullOrBlank()) {
        val wpId = threadPref.wallpaperId
        val customPath = threadPref.customWallpaperPath.orEmpty()
        val dimAlpha = threadPref.wallpaperDimAlpha ?: globalPrefs.wallpaperDimAlpha
        val fitMode = threadPref.wallpaperFitMode ?: globalPrefs.wallpaperFitMode
        ResolvedWallpaper(
          wallpaperId = wpId,
          customWallpaperPath = customPath,
          dimAlpha = dimAlpha.coerceIn(0f, 0.7f),
          fitMode = fitMode,
          isIndividualOverride = true,
        )
      } else {
        ResolvedWallpaper(
          wallpaperId = globalPrefs.wallpaperId,
          customWallpaperPath = globalPrefs.customWallpaperPath,
          dimAlpha = globalPrefs.wallpaperDimAlpha.coerceIn(0f, 0.7f),
          fitMode = globalPrefs.wallpaperFitMode,
          isIndividualOverride = false,
        )
      }
    }
  }

  fun observeThreadPreference(address: String): Flow<ThreadPreferenceEntity?> =
    threadPrefDao.observeByKey(Categorizer.matchKey(address))

  suspend fun setGlobalBuiltInWallpaper(wallpaperId: String, fitMode: String = FIT_CROP) =
    withContext(Dispatchers.IO) {
      val currentCustom = preferencesRepository.preferencesFlow.first().customWallpaperPath
      deleteFileSafely(currentCustom)
      preferencesRepository.updateWallpaper(wallpaperId = wallpaperId, customPath = "", fitMode = fitMode)
    }

  suspend fun updateGlobalWallpaperFitMode(fitMode: String) =
    withContext(Dispatchers.IO) {
      preferencesRepository.updateWallpaperFitMode(fitMode)
    }

  suspend fun saveGlobalCroppedWallpaper(
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    dimAlpha: Float? = null,
    fitMode: String = FIT_CROP,
  ): String? =
    withContext(Dispatchers.IO) {
      val currentCustom = preferencesRepository.preferencesFlow.first().customWallpaperPath
      val fileName = "global_wallpaper_${System.currentTimeMillis()}.jpg"
      val savedPath =
        processAndSaveWallpaperImage(
          sourceUri = sourceUri,
          fileName = fileName,
          scale = scale,
          offsetXFraction = offsetXFraction,
          offsetYFraction = offsetYFraction,
          fitMode = fitMode,
        ) ?: return@withContext null

      deleteFileSafely(currentCustom, preserve = savedPath)
      preferencesRepository.updateWallpaper(wallpaperId = "custom", customPath = savedPath, fitMode = fitMode)
      if (dimAlpha != null) {
        preferencesRepository.updateWallpaperDim(dimAlpha)
      }
      savedPath
    }

  suspend fun setConversationBuiltInWallpaper(
    address: String,
    threadId: Long,
    wallpaperId: String,
    dimAlpha: Float = 0.25f,
    fitMode: String = FIT_CROP,
  ) =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(address)
      if (key.isBlank()) return@withContext
      val existing = threadPrefDao.getByKey(key)
      deleteFileSafely(existing?.customWallpaperPath)
      threadPrefDao.upsert(
        (existing ?: ThreadPreferenceEntity(addressKey = key, threadId = threadId)).copy(
          wallpaperId = wallpaperId,
          customWallpaperPath = null,
          wallpaperDimAlpha = dimAlpha.coerceIn(0f, 0.7f),
          wallpaperFitMode = fitMode,
        )
      )
    }

  suspend fun saveConversationCroppedWallpaper(
    address: String,
    threadId: Long,
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    dimAlpha: Float = 0.25f,
    fitMode: String = FIT_CROP,
  ): String? =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(address)
      if (key.isBlank()) return@withContext null
      val safeKey = key.replace(Regex("[^A-Za-z0-9_-]"), "_").take(36)
      val fileName = "conv_${safeKey}_${System.currentTimeMillis()}.jpg"
      val savedPath =
        processAndSaveWallpaperImage(
          sourceUri = sourceUri,
          fileName = fileName,
          scale = scale,
          offsetXFraction = offsetXFraction,
          offsetYFraction = offsetYFraction,
          fitMode = fitMode,
        ) ?: return@withContext null

      val existing = threadPrefDao.getByKey(key)
      deleteFileSafely(existing?.customWallpaperPath, preserve = savedPath)
      threadPrefDao.upsert(
        (existing ?: ThreadPreferenceEntity(addressKey = key, threadId = threadId)).copy(
          wallpaperId = "custom",
          customWallpaperPath = savedPath,
          wallpaperDimAlpha = dimAlpha.coerceIn(0f, 0.7f),
          wallpaperFitMode = fitMode,
        )
      )
      savedPath
    }

  suspend fun updateConversationWallpaperDimAndFit(
    address: String,
    dimAlpha: Float,
    fitMode: String,
  ) =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(address)
      if (key.isBlank()) return@withContext
      val existing = threadPrefDao.getByKey(key) ?: return@withContext
      if (existing.wallpaperId != null) {
        threadPrefDao.upsert(
          existing.copy(
            wallpaperDimAlpha = dimAlpha.coerceIn(0f, 0.7f),
            wallpaperFitMode = if (fitMode == FIT_CONTAIN) FIT_CONTAIN else FIT_CROP,
          )
        )
      }
    }

  suspend fun resetConversationWallpaperToGlobal(address: String) =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(address)
      if (key.isBlank()) return@withContext
      val existing = threadPrefDao.getByKey(key)
      deleteFileSafely(existing?.customWallpaperPath)
      threadPrefDao.clearWallpaperForKey(key)
    }

  suspend fun resetAllConversationWallpapersToGlobal() =
    withContext(Dispatchers.IO) {
      val paths = threadPrefDao.getAllCustomWallpaperPaths()
      threadPrefDao.clearAllIndividualWallpapers()
      paths.forEach { path -> deleteFileSafely(path) }
    }

  internal fun deleteFileSafely(path: String?, preserve: String? = null) {
    if (path.isNullOrBlank() || path == preserve) return
    runCatching {
      val file = File(path)
      if (file.exists()) file.delete()
    }
  }

  internal fun processAndSaveWallpaperImage(
    sourceUri: Uri,
    fileName: String,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    fitMode: String,
  ): String? {
    return runCatching {
      val original = decodeDownsampledBitmap(sourceUri, maxDim = 1920) ?: return@runCatching null
      val targetW = 1080
      val targetH = 1920
      val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(output)
      canvas.drawColor(android.graphics.Color.rgb(18, 22, 32))

      val baseScale =
        if (fitMode == FIT_CONTAIN) {
          minOf(targetW.toFloat() / original.width, targetH.toFloat() / original.height)
        } else {
          maxOf(targetW.toFloat() / original.width, targetH.toFloat() / original.height)
        }
      val finalScale = baseScale * scale.coerceIn(0.7f, 3.0f)
      val scaledW = original.width * finalScale
      val scaledH = original.height * finalScale
      val maxDx = (kotlin.math.abs(scaledW - targetW) / 2f).coerceAtLeast(24f)
      val maxDy = (kotlin.math.abs(scaledH - targetH) / 2f).coerceAtLeast(24f)

      val dx = (targetW - scaledW) / 2f + (offsetXFraction.coerceIn(-1f, 1f) * maxDx)
      val dy = (targetH - scaledH) / 2f + (offsetYFraction.coerceIn(-1f, 1f) * maxDy)

      val matrix =
        Matrix().apply {
          postScale(finalScale, finalScale)
          postTranslate(dx, dy)
        }
      canvas.drawBitmap(original, matrix, null)
      if (!original.isRecycled) original.recycle()

      val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
      val file = File(dir, fileName)
      FileOutputStream(file).use { fos ->
        output.compress(Bitmap.CompressFormat.JPEG, 90, fos)
      }
      if (!output.isRecycled) output.recycle()
      file.absolutePath
    }.getOrNull()
  }

  private fun decodeDownsampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val decodedWithImageDecoder =
        runCatching {
          val source = ImageDecoder.createSource(context.contentResolver, uri)
          ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val maxSide = maxOf(w, h)
            if (maxSide > maxDim) {
              val ratio = maxDim.toFloat() / maxSide.toFloat()
              decoder.setTargetSize(
                (w * ratio).toInt().coerceAtLeast(1),
                (h * ratio).toInt().coerceAtLeast(1),
              )
            }
          }
        }.getOrNull()
      if (decodedWithImageDecoder != null) {
        return decodedWithImageDecoder
      }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    var sampleSize = 1
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
      while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
        sampleSize *= 2
      }
    }
    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    return context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, opts)
    }
  }
}
