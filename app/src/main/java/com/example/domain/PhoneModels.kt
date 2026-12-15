package com.example.domain

enum class PhoneSectionTab(val id: String, val label: String) {
  KEYPAD("keypad", "Keypad"),
  RECENTS("recents", "Recents"),
  CONTACTS("contacts", "Contacts"),
}

enum class CallLogDirection(val label: String) {
  INCOMING("Incoming"),
  OUTGOING("Outgoing"),
  MISSED("Missed"),
  REJECTED("Declined"),
  VOICEMAIL("Voicemail"),
  BLOCKED("Blocked"),
  UNKNOWN("Call"),
}

enum class CallLogFilter(val id: String, val label: String) {
  ALL("all", "All"),
  MISSED("missed", "Missed"),
  INCOMING("incoming", "Incoming"),
  OUTGOING("outgoing", "Outgoing"),
}

data class CallLogEntry(
  val id: Long,
  val number: String,
  val formattedNumber: String,
  val cachedName: String?,
  val resolvedName: String,
  val photoUri: String?,
  val contactId: Long,
  val lookupKey: String,
  val isSavedContact: Boolean,
  val direction: CallLogDirection,
  val timestampMillis: Long,
  val durationSeconds: Long,
  val phoneAccountId: String?,
  val simLabel: String?,
  val numberLabel: String?,
  val isCallable: Boolean,
)

data class ContactPhoneItem(
  val id: Long,
  val phoneNumber: String,
  val formattedNumber: String,
  val normalizedNumber: String,
  val label: String?,
)

data class GroupedContact(
  val contactKey: String,
  val contactId: Long,
  val lookupKey: String,
  val name: String,
  val photoUri: String?,
  val numbers: List<ContactPhoneItem>,
) {
  val primaryNumber: ContactPhoneItem get() = numbers.first()
}

data class DialerContactMatch(
  val contact: ContactInfo,
  val formattedNumber: String,
  val score: Int,
)

sealed interface ContactWriteResult {
  data class Saved(val message: String, val contactId: Long = -1L) : ContactWriteResult

  data class DuplicateFound(val existingContact: ContactInfo) : ContactWriteResult

  data object NeedsWritePermission : ContactWriteResult

  data class Error(val reason: String) : ContactWriteResult
}
