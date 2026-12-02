package com.example.data.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.domain.Categorizer
import com.example.domain.ContactAvatarResolver
import com.example.domain.ContactInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ContactsRepository(private val context: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _contacts = MutableStateFlow<List<ContactInfo>>(emptyList())
  val contacts: StateFlow<List<ContactInfo>> = _contacts.asStateFlow()

  private val _lookupMap = MutableStateFlow<Map<String, ContactInfo>>(emptyMap())
  val lookupMap: StateFlow<Map<String, ContactInfo>> = _lookupMap.asStateFlow()

  private var observerRegistered = false
  private val contactsObserver =
    object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        super.onChange(selfChange)
        scope.launch { refreshContacts() }
      }
    }

  fun hasContactsPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED

  fun startObserving() {
    if (!observerRegistered && hasContactsPermission()) {
      try {
        context.contentResolver.registerContentObserver(
          ContactsContract.Contacts.CONTENT_URI,
          true,
          contactsObserver,
        )
        observerRegistered = true
      } catch (_: SecurityException) {}
    }
  }

  fun stopObserving() {
    if (observerRegistered) {
      try {
        context.contentResolver.unregisterContentObserver(contactsObserver)
      } catch (_: Throwable) {}
      observerRegistered = false
    }
  }

  suspend fun refreshContacts() =
    withContext(Dispatchers.IO) {
      if (!hasContactsPermission()) {
        _contacts.value = emptyList()
        _lookupMap.value = emptyMap()
        return@withContext
      }

      val loaded = mutableListOf<ContactInfo>()
      val map = HashMap<String, ContactInfo>()
      val seenPairs = HashSet<String>()

      val projection =
        arrayOf(
          ContactsContract.CommonDataKinds.Phone._ID,
          ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
          ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
          ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
          ContactsContract.CommonDataKinds.Phone.NUMBER,
          ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
          ContactsContract.CommonDataKinds.Phone.TYPE,
          ContactsContract.CommonDataKinds.Phone.LABEL,
        )

      try {
        context.contentResolver
          .query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC",
          )
          ?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
            val contactIdIdx =
              cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val lookupIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
            val nameIdx =
              cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val photoIdx =
              cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
            val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

            while (cursor.moveToNext()) {
              val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
              val contactId =
                if (contactIdIdx >= 0) cursor.getLong(contactIdIdx).takeIf { it > 0 } ?: id else id
              val lookupKey = if (lookupIdx >= 0) cursor.getString(lookupIdx).orEmpty().trim() else ""
              val rawName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
              val rawNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
              if (rawNum.isBlank()) continue

              val normalized = Categorizer.normalizePhone(rawNum)
              val key = Categorizer.matchKey(rawNum)
              val dedupKey = "$contactId|$rawName|$normalized"
              if (!seenPairs.add(dedupKey)) continue

              val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null
              val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else 0
              val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null
              val label =
                ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                    context.resources,
                    type,
                    customLabel,
                  )
                  ?.toString()

              val usableName =
                ContactAvatarResolver.extractMeaningfulInitial(
                  displayName = rawName,
                  rawAddress = rawNum,
                  isSavedContact = true,
                ) != null

              val info =
                ContactInfo(
                  id = id,
                  name = rawName.ifBlank { rawNum },
                  phoneNumber = rawNum,
                  normalizedNumber = normalized,
                  photoUri = photoUri,
                  label = label,
                  contactId = contactId,
                  lookupKey = lookupKey,
                  hasUsableName = usableName,
                )
              loaded.add(info)
              if (key.isNotBlank() && !map.containsKey(key)) {
                map[key] = info
              }
            }
          }
      } catch (_: SecurityException) {
        // Permission revoked
      } catch (_: Throwable) {}

      _contacts.value = loaded
      _lookupMap.value = map
    }

  fun findContactForAddress(address: String): ContactInfo? {
    val key = Categorizer.matchKey(address)
    return _lookupMap.value[key]
  }
}
