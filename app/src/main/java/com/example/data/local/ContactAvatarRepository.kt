package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import com.example.domain.AvatarTarget
import com.example.domain.AvatarTypeValues
import com.example.domain.Categorizer
import com.example.domain.ContactAvatarResolver
import com.example.domain.CustomAvatarRecord
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class ContactAvatarRepository(
  private val context: Context,
  private val dao: ContactAvatarDao,
) {

  val customAvatarsFlow: Flow<List<CustomAvatarRecord>> =
    dao.observeAll().map { rows ->
      rows.map { entity ->
        CustomAvatarRecord(
          identityKey = entity.identityKey,
          normalizedPhoneKey = entity.normalizedPhoneKey,
          contactLookupKey = entity.contactLookupKey,
          contactId = entity.contactId,
          avatarType = entity.avatarType,
          builtinAvatarId = entity.builtinAvatarId,
          customImagePath = entity.customImagePath,
        )
      }
    }

  suspend fun saveBuiltInAvatar(target: AvatarTarget, builtinAvatarId: String) =
    withContext(Dispatchers.IO) {
      val identityKey =
        ContactAvatarResolver.buildIdentityKey(
          contactId = target.contactId,
          lookupKey = target.contactLookupKey,
          address = target.address,
        )
      val phoneKey = Categorizer.matchKey(target.address)

      cleanupPreviousFiles(identityKey, phoneKey)
      deleteDuplicatePhoneRecordIfContact(identityKey, phoneKey)

      dao.upsert(
        ContactAvatarEntity(
          identityKey = identityKey,
          normalizedPhoneKey = phoneKey,
          contactLookupKey = target.contactLookupKey,
          contactId = target.contactId,
          avatarType = AvatarTypeValues.BUILTIN,
          builtinAvatarId = builtinAvatarId,
          customImagePath = null,
          updatedAt = System.currentTimeMillis(),
        )
      )
    }

  suspend fun saveCroppedGalleryAvatar(
    target: AvatarTarget,
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
  ): Boolean =
    withContext(Dispatchers.IO) {
      val identityKey =
        ContactAvatarResolver.buildIdentityKey(
          contactId = target.contactId,
          lookupKey = target.contactLookupKey,
          address = target.address,
        )
      val phoneKey = Categorizer.matchKey(target.address)

      val savedPath =
        runCatching {
          val decoded = decodeDownsampledBitmap(sourceUri, maxDim = 1024) ?: return@runCatching null
          val sizePx = 512
          val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
          val canvas = Canvas(output)

          val baseScale =
            maxOf(sizePx.toFloat() / decoded.width, sizePx.toFloat() / decoded.height)
          val finalScale = baseScale * scale.coerceIn(1f, 3.5f)
          val scaledW = decoded.width * finalScale
          val scaledH = decoded.height * finalScale
          val maxDx = ((scaledW - sizePx) / 2f).coerceAtLeast(0f)
          val maxDy = ((scaledH - sizePx) / 2f).coerceAtLeast(0f)

          val dx = (sizePx - scaledW) / 2f + (offsetXFraction.coerceIn(-1f, 1f) * maxDx)
          val dy = (sizePx - scaledH) / 2f + (offsetYFraction.coerceIn(-1f, 1f) * maxDy)

          val matrix =
            Matrix().apply {
              postScale(finalScale, finalScale)
              postTranslate(dx, dy)
            }
          canvas.drawBitmap(decoded, matrix, null)
          if (!decoded.isRecycled) decoded.recycle()

          val dir = File(context.filesDir, "contact_avatars").apply { mkdirs() }
          val safeKey = identityKey.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48)
          val outFile = File(dir, "avatar_${safeKey}_${System.currentTimeMillis()}.jpg")

          cleanupPreviousFiles(identityKey, phoneKey, preservePath = outFile.absolutePath)

          FileOutputStream(outFile).use { fos ->
            output.compress(Bitmap.CompressFormat.JPEG, 90, fos)
          }
          if (!output.isRecycled) output.recycle()
          outFile.absolutePath
        }.getOrNull() ?: return@withContext false

      deleteDuplicatePhoneRecordIfContact(identityKey, phoneKey)
      dao.upsert(
        ContactAvatarEntity(
          identityKey = identityKey,
          normalizedPhoneKey = phoneKey,
          contactLookupKey = target.contactLookupKey,
          contactId = target.contactId,
          avatarType = AvatarTypeValues.GALLERY,
          builtinAvatarId = null,
          customImagePath = savedPath,
          updatedAt = System.currentTimeMillis(),
        )
      )
      true
    }

  suspend fun restoreAutomaticInitial(target: AvatarTarget) =
    withContext(Dispatchers.IO) {
      val identityKey =
        ContactAvatarResolver.buildIdentityKey(
          contactId = target.contactId,
          lookupKey = target.contactLookupKey,
          address = target.address,
        )
      val phoneKey = Categorizer.matchKey(target.address)
      cleanupPreviousFiles(identityKey, phoneKey)
      deleteDuplicatePhoneRecordIfContact(identityKey, phoneKey)

      if (target.isSavedContact && !target.devicePhotoUri.isNullOrBlank()) {
        // Explicit override to show PD's automatic initial-letter avatar instead of Android contact photo
        dao.upsert(
          ContactAvatarEntity(
            identityKey = identityKey,
            normalizedPhoneKey = phoneKey,
            contactLookupKey = target.contactLookupKey,
            contactId = target.contactId,
            avatarType = AvatarTypeValues.AUTO_INITIAL,
            builtinAvatarId = null,
            customImagePath = null,
            updatedAt = System.currentTimeMillis(),
          )
        )
      } else {
        dao.deleteByIdentityKey(identityKey)
        if (phoneKey.isNotBlank()) dao.deleteByPhoneKey(phoneKey)
      }
    }

  suspend fun removeCustomAvatar(target: AvatarTarget) =
    withContext(Dispatchers.IO) {
      val identityKey =
        ContactAvatarResolver.buildIdentityKey(
          contactId = target.contactId,
          lookupKey = target.contactLookupKey,
          address = target.address,
        )
      val phoneKey = Categorizer.matchKey(target.address)
      cleanupPreviousFiles(identityKey, phoneKey)
      dao.deleteByIdentityKey(identityKey)
      if (phoneKey.isNotBlank()) {
        dao.deleteByPhoneKey(phoneKey)
      }
    }

  private suspend fun deleteDuplicatePhoneRecordIfContact(identityKey: String, phoneKey: String) {
    if (!identityKey.startsWith("phone:") && phoneKey.isNotBlank()) {
      dao.deleteByIdentityKey("phone:$phoneKey")
    }
  }

  private suspend fun cleanupPreviousFiles(
    identityKey: String,
    phoneKey: String,
    preservePath: String? = null,
  ) {
    val existingById = dao.getByIdentityKey(identityKey)?.customImagePath
    val existingByPhone =
      if (phoneKey.isNotBlank()) dao.getByPhoneKey(phoneKey)?.customImagePath else null
    listOfNotNull(existingById, existingByPhone)
      .distinct()
      .filter { it != preservePath && it.isNotBlank() }
      .forEach { path -> runCatching { File(path).delete() } }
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
    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    return context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, decodeOpts)
    }
  }
}
