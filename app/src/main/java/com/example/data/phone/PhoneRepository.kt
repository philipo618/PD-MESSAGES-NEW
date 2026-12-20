package com.example.data.phone

import android.annotation.SuppressLint
import android.content.ContentProviderOperation
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import com.example.data.contacts.ContactsRepository
import com.example.domain.CallLogDirection
import com.example.domain.CallLogEntry
import com.example.domain.Categorizer
import com.example.domain.ContactInfo
import com.example.domain.ContactPhoneItem
import com.example.domain.ContactWriteResult
import com.example.domain.DialerContactMatch
import com.example.domain.GroupedContact
import com.example.domain.SimCardInfo
import com.example.telecom.CallDialerHelper
import com.example.telephony.SimManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Native Phone & Call History repository backed directly by Android's CallLog and ContactsContract
 * providers. Call history is never duplicated or cached in Room.
 */
class PhoneRepository(
  private val context: Context,
  private val contactsRepository: ContactsRepository,
  private val simManager: SimManager,
) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _callLogEntries = MutableStateFlow<List<CallLogEntry>>(emptyList())
  val callLogEntries: StateFlow<List<CallLogEntry>> = _callLogEntries.asStateFlow()

  private val _isLoadingCallLog = MutableStateFlow(false)
  val isLoadingCallLog: StateFlow<Boolean> = _isLoadingCallLog.asStateFlow()

  private val _callLogError = MutableStateFlow<String?>(null)
  val callLogError: StateFlow<String?> = _callLogError.asStateFlow()

  private var observerRegistered = false
  private var observerRefreshJob: Job? = null
  private val callLogObserver =
    object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        super.onChange(selfChange)
        observerRefreshJob?.cancel()
        observerRefreshJob =
          scope.launch {
            delay(300L)
            refreshCallLog()
          }
      }
    }

  fun hasReadCallLogPermission(): Boolean = CallDialerHelper.hasReadCallLogPermission(context)

  fun hasWriteCallLogPermission(): Boolean = CallDialerHelper.hasWriteCallLogPermission(context)

  fun hasWriteContactsPermission(): Boolean = CallDialerHelper.hasWriteContactsPermission(context)

  fun startObserving() {
    if (!observerRegistered && hasReadCallLogPermission()) {
      try {
        context.contentResolver.registerContentObserver(
          CallLog.Calls.CONTENT_URI,
          true,
          callLogObserver,
        )
        observerRegistered = true
      } catch (_: SecurityException) {
        // Permission revoked before registration
      } catch (_: Throwable) {
      }
    }
  }

  fun stopObserving() {
    observerRefreshJob?.cancel()
    observerRefreshJob = null
    if (observerRegistered) {
      try {
        context.contentResolver.unregisterContentObserver(callLogObserver)
      } catch (_: Throwable) {
      }
      observerRegistered = false
    }
  }

  @SuppressLint("MissingPermission")
  suspend fun refreshCallLog() =
    withContext(Dispatchers.IO) {
      if (!hasReadCallLogPermission()) {
        _callLogEntries.value = emptyList()
        _callLogError.value = null
        _isLoadingCallLog.value = false
        return@withContext
      }

      _isLoadingCallLog.value = true
      _callLogError.value = null
      val loaded = mutableListOf<CallLogEntry>()
      val activeSims = simManager.activeSims.value

      val projection =
        arrayOf(
          CallLog.Calls._ID,
          CallLog.Calls.NUMBER,
          CallLog.Calls.CACHED_NAME,
          CallLog.Calls.TYPE,
          CallLog.Calls.DATE,
          CallLog.Calls.DURATION,
          CallLog.Calls.PHONE_ACCOUNT_ID,
          CallLog.Calls.CACHED_NUMBER_TYPE,
          CallLog.Calls.CACHED_NUMBER_LABEL,
        )

      try {
        context.contentResolver
          .query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC",
          )
          ?.use { cursor ->
            val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
            val numberIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
            val durationIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
            val accountIdIdx = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)
            val numTypeIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NUMBER_TYPE)
            val numLabelIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NUMBER_LABEL)

            while (cursor.moveToNext() && loaded.size < MAX_CALL_LOG_ENTRIES) {
              val id = if (idIdx >= 0) cursor.getLong(idIdx) else loaded.size.toLong()
              val rawNum = if (numberIdx >= 0) cursor.getString(numberIdx).orEmpty().trim() else ""
              val cachedName =
                if (nameIdx >= 0) cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() } else null
              val callType = if (typeIdx >= 0) cursor.getInt(typeIdx) else CallLog.Calls.INCOMING_TYPE
              val timestamp = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
              val duration = if (durationIdx >= 0) cursor.getLong(durationIdx).coerceAtLeast(0L) else 0L
              val accountId =
                if (accountIdIdx >= 0) cursor.getString(accountIdIdx)?.trim()?.takeIf { it.isNotEmpty() }
                else null
              val numType = if (numTypeIdx >= 0) cursor.getInt(numTypeIdx) else 0
              val customNumLabel = if (numLabelIdx >= 0) cursor.getString(numLabelIdx) else null

              val isRestrictedNumber =
                rawNum.isBlank() || rawNum == "-1" || rawNum == "-2" || rawNum == "-3"
              val matchedContact =
                if (!isRestrictedNumber) contactsRepository.findContactForAddress(rawNum) else null

              val formatted =
                when {
                  rawNum == "-2" -> "Private Number"
                  rawNum == "-3" -> "Payphone"
                  isRestrictedNumber -> "Unknown Number"
                  else -> CallDialerHelper.formatDisplayNumber(context, rawNum)
                }

              val resolvedName =
                matchedContact?.name?.takeIf { it.isNotBlank() }
                  ?: cachedName
                  ?: formatted

              val numberLabel =
                matchedContact?.label?.takeIf { it.isNotBlank() }
                  ?: if (numType > 0) {
                    ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.resources,
                        numType,
                        customNumLabel,
                      )
                      ?.toString()
                      ?.takeIf { it.isNotBlank() }
                  } else {
                    null
                  }

              val simLabel = resolveSimLabel(accountId, activeSims)
              val callable = !isRestrictedNumber && CallDialerHelper.isDialableNumber(context, rawNum)

              loaded.add(
                CallLogEntry(
                  id = id,
                  number = if (isRestrictedNumber) "" else rawNum,
                  formattedNumber = formatted,
                  cachedName = cachedName,
                  resolvedName = resolvedName,
                  photoUri = matchedContact?.photoUri,
                  contactId = matchedContact?.contactId ?: -1L,
                  lookupKey = matchedContact?.lookupKey.orEmpty(),
                  isSavedContact = matchedContact != null,
                  direction = mapCallDirection(callType),
                  timestampMillis = timestamp,
                  durationSeconds = duration,
                  phoneAccountId = accountId,
                  simLabel = simLabel,
                  numberLabel = numberLabel,
                  isCallable = callable,
                )
              )
            }
          }
      } catch (_: SecurityException) {
        _callLogError.value = "Call log access denied."
      } catch (e: Throwable) {
        _callLogError.value = e.localizedMessage ?: "Unable to read call history."
      } finally {
        _callLogEntries.value = loaded
        _isLoadingCallLog.value = false
      }
    }

  suspend fun deleteCallLogEntry(entryId: Long): Pair<Boolean, String> =
    withContext(Dispatchers.IO) {
      if (!hasWriteCallLogPermission()) {
        return@withContext false to "Grant Call Log write permission to delete entries."
      }
      return@withContext try {
        val deleted =
          context.contentResolver.delete(
            CallLog.Calls.CONTENT_URI,
            "${CallLog.Calls._ID} = ?",
            arrayOf(entryId.toString()),
          )
        refreshCallLog()
        if (deleted > 0) {
          true to "Removed call history entry."
        } else {
          false to "Call entry could not be deleted on this device."
        }
      } catch (_: SecurityException) {
        false to "System denied permission to modify call history."
      } catch (e: Throwable) {
        false to (e.localizedMessage ?: "Failed to remove call history entry.")
      }
    }

  suspend fun clearCallLog(): Pair<Boolean, String> =
    withContext(Dispatchers.IO) {
      if (!hasWriteCallLogPermission()) {
        return@withContext false to "Grant Call Log write permission to clear call history."
      }
      return@withContext try {
        context.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null)
        refreshCallLog()
        true to "Cleared device call history."
      } catch (_: SecurityException) {
        false to "System denied permission to clear call history."
      } catch (e: Throwable) {
        false to (e.localizedMessage ?: "Failed to clear call history.")
      }
    }

  fun checkDuplicateContact(phoneNumber: String): ContactInfo? {
    val clean = CallDialerHelper.sanitizeDialNumber(phoneNumber)
    if (clean.isBlank()) return null
    return contactsRepository.findContactForAddress(clean)
  }

  suspend fun saveNewContact(
    name: String,
    phoneNumber: String,
    phoneType: Int = ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
    allowDuplicate: Boolean = false,
  ): ContactWriteResult =
    withContext(Dispatchers.IO) {
      val cleanName = name.trim()
      val cleanNum = phoneNumber.trim()
      if (cleanName.isBlank()) {
        return@withContext ContactWriteResult.Error("Contact name cannot be empty.")
      }
      if (!CallDialerHelper.isDialableNumber(context, cleanNum)) {
        return@withContext ContactWriteResult.Error("Enter a valid phone number.")
      }
      if (!allowDuplicate) {
        val existing = checkDuplicateContact(cleanNum)
        if (existing != null) {
          return@withContext ContactWriteResult.DuplicateFound(existing)
        }
      }
      if (!hasWriteContactsPermission()) {
        return@withContext ContactWriteResult.NeedsWritePermission
      }

      return@withContext try {
        val ops =
          arrayListOf(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
              .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
              .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
              .build(),
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
              .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
              .withValue(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
              )
              .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, cleanName)
              .build(),
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
              .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
              .withValue(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
              )
              .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanNum)
              .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phoneType)
              .build(),
          )
        context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        contactsRepository.refreshContacts()
        refreshCallLog()
        ContactWriteResult.Saved("Saved $cleanName to Contacts.")
      } catch (_: SecurityException) {
        ContactWriteResult.NeedsWritePermission
      } catch (e: Throwable) {
        ContactWriteResult.Error(e.localizedMessage ?: "Failed to save contact.")
      }
    }

  suspend fun updateExistingContact(
    contactId: Long,
    newName: String,
    originalPhoneNumber: String,
    newPhoneNumber: String,
    phoneType: Int = ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
  ): ContactWriteResult =
    withContext(Dispatchers.IO) {
      val cleanName = newName.trim()
      val cleanNum = newPhoneNumber.trim()
      if (contactId <= 0L) {
        return@withContext ContactWriteResult.Error("Cannot update this contact directly.")
      }
      if (cleanName.isBlank()) {
        return@withContext ContactWriteResult.Error("Contact name cannot be empty.")
      }
      if (!CallDialerHelper.isDialableNumber(context, cleanNum)) {
        return@withContext ContactWriteResult.Error("Enter a valid phone number.")
      }
      if (!hasWriteContactsPermission()) {
        return@withContext ContactWriteResult.NeedsWritePermission
      }

      return@withContext try {
        val rawContactId = findRawContactId(contactId)
        val ops = ArrayList<ContentProviderOperation>()
        ops.add(
          ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
            .withSelection(
              "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
              arrayOf(
                contactId.toString(),
                ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,
              ),
            )
            .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, cleanName)
            .build()
        )
        ops.add(
          ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
            .withSelection(
              "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Phone.NUMBER} = ?",
              arrayOf(
                contactId.toString(),
                ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                originalPhoneNumber,
              ),
            )
            .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanNum)
            .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phoneType)
            .build()
        )
        val results = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        val updatedRows = results.sumOf { it.count ?: 0 }
        if (updatedRows == 0 && rawContactId > 0L) {
          val fallbackOps =
            arrayListOf(
              ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                .withValue(
                  ContactsContract.Data.MIMETYPE,
                  ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE,
                )
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, cleanNum)
                .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phoneType)
                .build()
            )
          context.contentResolver.applyBatch(ContactsContract.AUTHORITY, fallbackOps)
        }
        contactsRepository.refreshContacts()
        refreshCallLog()
        ContactWriteResult.Saved("Updated $cleanName.", contactId = contactId)
      } catch (_: SecurityException) {
        ContactWriteResult.NeedsWritePermission
      } catch (e: Throwable) {
        ContactWriteResult.Error(e.localizedMessage ?: "Could not update contact.")
      }
    }

  private fun findRawContactId(contactId: Long): Long {
    return try {
      context.contentResolver
        .query(
          ContactsContract.RawContacts.CONTENT_URI,
          arrayOf(ContactsContract.RawContacts._ID),
          "${ContactsContract.RawContacts.CONTACT_ID} = ?",
          arrayOf(contactId.toString()),
          null,
        )
        ?.use { cursor ->
          val idx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
          if (idx >= 0 && cursor.moveToFirst()) cursor.getLong(idx) else -1L
        } ?: -1L
    } catch (_: Throwable) {
      -1L
    }
  }

  fun groupContacts(flatContacts: List<ContactInfo>): List<GroupedContact> =
    groupContacts(context, flatContacts)

  fun matchDialerContacts(
    query: String,
    flatContacts: List<ContactInfo>,
    limit: Int = 12,
  ): List<DialerContactMatch> = matchDialerContacts(context, query, flatContacts, limit)

  private fun resolveSimLabel(
    phoneAccountId: String?,
    activeSims: List<SimCardInfo>,
  ): String? {
    val cleanId = phoneAccountId?.trim().orEmpty()
    if (cleanId.isEmpty() || activeSims.isEmpty()) return null
    val match =
      activeSims.firstOrNull { sim ->
        cleanId == sim.subscriptionId.toString() ||
          cleanId.contains(sim.subscriptionId.toString())
      } ?: if (activeSims.size == 1) activeSims.first() else null
    return match?.let { "SIM ${it.slotIndex + 1}" }
  }

  private fun mapCallDirection(type: Int): CallLogDirection =
    when (type) {
      CallLog.Calls.INCOMING_TYPE -> CallLogDirection.INCOMING
      CallLog.Calls.OUTGOING_TYPE -> CallLogDirection.OUTGOING
      CallLog.Calls.MISSED_TYPE -> CallLogDirection.MISSED
      CallLog.Calls.REJECTED_TYPE -> CallLogDirection.REJECTED
      CallLog.Calls.VOICEMAIL_TYPE -> CallLogDirection.VOICEMAIL
      CallLog.Calls.BLOCKED_TYPE -> CallLogDirection.BLOCKED
      else -> CallLogDirection.UNKNOWN
    }

  companion object {
    private const val MAX_CALL_LOG_ENTRIES = 300

    fun groupContacts(
      context: Context,
      flatContacts: List<ContactInfo>,
    ): List<GroupedContact> {
      if (flatContacts.isEmpty()) return emptyList()
      val grouped = LinkedHashMap<String, MutableList<ContactInfo>>()
      for (item in flatContacts) {
        val key =
          if (item.contactId > 0L) "cid_${item.contactId}"
          else "anon_${item.name.lowercase()}_${item.normalizedNumber}"
        grouped.getOrPut(key) { mutableListOf() }.add(item)
      }
      return grouped.entries.map { (key, rows) ->
        val first = rows.first()
        val seenNumbers = HashSet<String>()
        val phoneItems =
          rows.mapNotNull { row ->
            val dedupKey = row.normalizedNumber.ifBlank { row.phoneNumber }
            if (!seenNumbers.add(dedupKey)) null
            else {
              ContactPhoneItem(
                id = row.id,
                phoneNumber = row.phoneNumber,
                formattedNumber = CallDialerHelper.formatDisplayNumber(context, row.phoneNumber),
                normalizedNumber = row.normalizedNumber,
                label = row.label,
              )
            }
          }
        GroupedContact(
          contactKey = key,
          contactId = first.contactId,
          lookupKey = first.lookupKey,
          name = first.name,
          photoUri = rows.firstNotNullOfOrNull { it.photoUri?.takeIf { uri -> uri.isNotBlank() } },
          numbers = phoneItems,
        )
      }
    }

    fun matchDialerContacts(
      context: Context,
      query: String,
      flatContacts: List<ContactInfo>,
      limit: Int = 12,
    ): List<DialerContactMatch> {
      val cleanQuery = query.trim()
      if (cleanQuery.isBlank() || flatContacts.isEmpty()) return emptyList()
      val queryDigits = cleanQuery.filter { it.isDigit() }
      val lowerQuery = cleanQuery.lowercase()

      val matches = ArrayList<DialerContactMatch>()
      for (contact in flatContacts) {
        val numDigits = contact.phoneNumber.filter { it.isDigit() }
        var score = 0

        if (queryDigits.isNotEmpty()) {
          when {
            numDigits == queryDigits || contact.normalizedNumber == cleanQuery -> score = maxOf(score, 100)
            numDigits.startsWith(queryDigits) -> score = maxOf(score, 90)
            numDigits.contains(queryDigits) -> score = maxOf(score, 75)
          }
          val t9Full = toT9Digits(contact.name)
          val t9Words = contact.name.split(Regex("\\s+")).filter { it.isNotBlank() }.map(::toT9Digits)
          val t9Initials =
            t9Words.mapNotNull { it.firstOrNull() }.joinToString("")
          when {
            t9Words.any { it.startsWith(queryDigits) } -> score = maxOf(score, 85)
            t9Initials.startsWith(queryDigits) -> score = maxOf(score, 70)
            t9Full.contains(queryDigits) -> score = maxOf(score, 60)
          }
        } else {
          val lowerName = contact.name.lowercase()
          when {
            lowerName.startsWith(lowerQuery) -> score = maxOf(score, 90)
            lowerName.contains(lowerQuery) -> score = maxOf(score, 70)
            contact.phoneNumber.contains(lowerQuery) -> score = maxOf(score, 65)
          }
        }

        if (score > 0) {
          matches.add(
            DialerContactMatch(
              contact = contact,
              formattedNumber = CallDialerHelper.formatDisplayNumber(context, contact.phoneNumber),
              score = score,
            )
          )
        }
      }

      return matches
        .sortedWith(compareByDescending<DialerContactMatch> { it.score }.thenBy { it.contact.name.lowercase() })
        .take(limit)
    }

    fun toT9Digits(text: String): String {
      if (text.isBlank()) return ""
      val sb = StringBuilder(text.length)
      for (ch in text.lowercase()) {
        when (ch) {
          in '0'..'9' -> sb.append(ch)
          'a', 'b', 'c' -> sb.append('2')
          'd', 'e', 'f' -> sb.append('3')
          'g', 'h', 'i' -> sb.append('4')
          'j', 'k', 'l' -> sb.append('5')
          'm', 'n', 'o' -> sb.append('6')
          'p', 'q', 'r', 's' -> sb.append('7')
          't', 'u', 'v' -> sb.append('8')
          'w', 'x', 'y', 'z' -> sb.append('9')
        }
      }
      return sb.toString()
    }

    fun buildSystemInsertContactIntent(
      phoneNumber: String,
      displayName: String? = null,
    ): Intent =
      Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber)
        if (!displayName.isNullOrBlank()) {
          putExtra(ContactsContract.Intents.Insert.NAME, displayName)
        }
      }

    fun buildSystemEditContactIntent(
      contactId: Long,
      lookupKey: String,
    ): Intent? {
      if (contactId <= 0L) return null
      val lookupUri: Uri =
        if (lookupKey.isNotBlank()) ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
        else Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId.toString())
      return Intent(Intent.ACTION_EDIT).apply {
        setDataAndType(lookupUri, ContactsContract.Contacts.CONTENT_ITEM_TYPE)
        putExtra("finishActivityOnSaveCompleted", true)
      }
    }

    fun buildSystemViewContactIntent(
      contactId: Long,
      lookupKey: String,
    ): Intent? {
      if (contactId <= 0L) return null
      val lookupUri: Uri =
        if (lookupKey.isNotBlank()) ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
        else Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId.toString())
      return Intent(Intent.ACTION_VIEW, lookupUri)
    }
  }
}
