package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities =
    [
      ThreadPreferenceEntity::class,
      MessageReplyMetaEntity::class,
      LocalMessageStatusEntity::class,
      BlockedNumberEntity::class,
      FilteredMessageEntity::class,
      ScheduledSmsEntity::class,
      ContactAvatarEntity::class,
      GroupConversationEntity::class,
      GroupMemberEntity::class,
      GroupMessageEntity::class,
      GroupMessageRecipientEntity::class,
      MultipleTextOperationEntity::class,
      MultipleTextRecipientEntity::class,
      MessageReactionEntity::class,
      OfficialAnnouncementEntity::class,
      OfficialAnnouncementTombstoneEntity::class,
    ],
  version = 10,
  exportSchema = false,
)
abstract class PdDatabase : RoomDatabase() {
  abstract fun threadPreferenceDao(): ThreadPreferenceDao

  abstract fun messageReplyMetaDao(): MessageReplyMetaDao

  abstract fun localMessageStatusDao(): LocalMessageStatusDao

  abstract fun blockedNumberDao(): BlockedNumberDao

  abstract fun filteredMessageDao(): FilteredMessageDao

  abstract fun scheduledSmsDao(): ScheduledSmsDao

  abstract fun contactAvatarDao(): ContactAvatarDao

  abstract fun groupConversationDao(): GroupConversationDao

  abstract fun groupMemberDao(): GroupMemberDao

  abstract fun groupMessageDao(): GroupMessageDao

  abstract fun groupMessageRecipientDao(): GroupMessageRecipientDao

  abstract fun multipleTextOperationDao(): MultipleTextOperationDao

  abstract fun multipleTextRecipientDao(): MultipleTextRecipientDao

  abstract fun messageReactionDao(): MessageReactionDao

  abstract fun officialAnnouncementDao(): OfficialAnnouncementDao

  companion object {
    @Volatile private var INSTANCE: PdDatabase? = null

    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE local_message_status ADD COLUMN totalParts INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE local_message_status ADD COLUMN sentPartsMask INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE local_message_status ADD COLUMN deliveredPartsMask INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE local_message_status ADD COLUMN isEmulatorSimulated INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE local_message_status ADD COLUMN simSlotIndex INTEGER NOT NULL DEFAULT -1")
          db.execSQL("ALTER TABLE local_message_status ADD COLUMN simDisplayLabel TEXT NOT NULL DEFAULT ''")
        }
      }

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS contact_avatars (
              identityKey TEXT NOT NULL PRIMARY KEY,
              normalizedPhoneKey TEXT NOT NULL,
              contactLookupKey TEXT NOT NULL DEFAULT '',
              contactId INTEGER NOT NULL DEFAULT -1,
              avatarType TEXT NOT NULL,
              builtinAvatarId TEXT,
              customImagePath TEXT,
              updatedAt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE thread_preferences ADD COLUMN wallpaperId TEXT DEFAULT NULL")
          db.execSQL("ALTER TABLE thread_preferences ADD COLUMN customWallpaperPath TEXT DEFAULT NULL")
          db.execSQL("ALTER TABLE thread_preferences ADD COLUMN wallpaperDimAlpha REAL DEFAULT NULL")
          db.execSQL("ALTER TABLE thread_preferences ADD COLUMN wallpaperFitMode TEXT DEFAULT NULL")
        }
      }

    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "UPDATE local_message_status SET status = 'UNCONFIRMED' WHERE status = 'DELIVERY_UNAVAILABLE'"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_conversations (
              groupId TEXT NOT NULL PRIMARY KEY,
              name TEXT NOT NULL,
              avatarPath TEXT,
              deliveryMode TEXT NOT NULL,
              preferredSubId INTEGER NOT NULL,
              isPinned INTEGER NOT NULL,
              isMuted INTEGER NOT NULL,
              wallpaperId TEXT,
              customWallpaperPath TEXT,
              wallpaperDimAlpha REAL,
              wallpaperFitMode TEXT,
              carrierThreadId INTEGER NOT NULL,
              lastMessagePreview TEXT NOT NULL,
              lastMessageTimestamp INTEGER NOT NULL,
              unreadCount INTEGER NOT NULL,
              createdAt INTEGER NOT NULL,
              updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_members (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              groupId TEXT NOT NULL,
              normalizedPhoneKey TEXT NOT NULL,
              phoneNumber TEXT NOT NULL,
              displayNameSnapshot TEXT NOT NULL,
              contactId INTEGER NOT NULL,
              contactLookupKey TEXT NOT NULL,
              addedAt INTEGER NOT NULL,
              FOREIGN KEY(groupId) REFERENCES group_conversations(groupId) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_group_members_groupId_normalizedPhoneKey ON group_members (groupId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_members_normalizedPhoneKey ON group_members (normalizedPhoneKey)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_messages (
              messageId TEXT NOT NULL PRIMARY KEY,
              groupId TEXT NOT NULL,
              body TEXT NOT NULL,
              deliveryMode TEXT NOT NULL,
              isOutgoing INTEGER NOT NULL,
              senderAddress TEXT NOT NULL,
              senderName TEXT NOT NULL,
              timestamp INTEGER NOT NULL,
              subscriptionId INTEGER NOT NULL,
              simDisplayLabel TEXT NOT NULL,
              attachmentUri TEXT,
              attachmentMimeType TEXT,
              totalRecipients INTEGER NOT NULL,
              overallStatus TEXT NOT NULL,
              note TEXT,
              FOREIGN KEY(groupId) REFERENCES group_conversations(groupId) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_messages_groupId_timestamp ON group_messages (groupId, timestamp)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_message_recipients (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              messageId TEXT NOT NULL,
              groupId TEXT NOT NULL,
              normalizedPhoneKey TEXT NOT NULL,
              recipientNumber TEXT NOT NULL,
              recipientName TEXT NOT NULL,
              trackingKey TEXT NOT NULL,
              status TEXT NOT NULL,
              errorDetail TEXT,
              deliveryTimestamp INTEGER,
              retryCount INTEGER NOT NULL,
              FOREIGN KEY(messageId) REFERENCES group_messages(messageId) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_group_message_recipients_messageId_normalizedPhoneKey ON group_message_recipients (messageId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_message_recipients_trackingKey ON group_message_recipients (trackingKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_group_message_recipients_groupId ON group_message_recipients (groupId)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS multiple_text_operations (
              operationId TEXT NOT NULL PRIMARY KEY,
              body TEXT NOT NULL,
              subscriptionId INTEGER NOT NULL,
              simDisplayLabel TEXT NOT NULL,
              requestDeliveryReport INTEGER NOT NULL,
              createdAt INTEGER NOT NULL,
              totalRecipients INTEGER NOT NULL,
              isCancelled INTEGER NOT NULL,
              isCompleted INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS multiple_text_recipients (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              operationId TEXT NOT NULL,
              normalizedPhoneKey TEXT NOT NULL,
              recipientNumber TEXT NOT NULL,
              recipientName TEXT NOT NULL,
              trackingKey TEXT NOT NULL,
              status TEXT NOT NULL,
              errorDetail TEXT,
              deliveryTimestamp INTEGER,
              retryCount INTEGER NOT NULL,
              FOREIGN KEY(operationId) REFERENCES multiple_text_operations(operationId) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_multiple_text_recipients_operationId_normalizedPhoneKey ON multiple_text_recipients (operationId, normalizedPhoneKey)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_multiple_text_recipients_trackingKey ON multiple_text_recipients (trackingKey)"
          )
        }
      }

    val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS message_reactions (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              eventId TEXT NOT NULL,
              messageTrackingKey TEXT NOT NULL,
              messageProviderId INTEGER NOT NULL DEFAULT -1,
              threadId INTEGER NOT NULL DEFAULT -1,
              addressKey TEXT NOT NULL,
              reactorKey TEXT NOT NULL,
              reactorName TEXT NOT NULL,
              emoji TEXT NOT NULL,
              isFromMe INTEGER NOT NULL,
              targetPreview TEXT NOT NULL DEFAULT '',
              timestamp INTEGER NOT NULL,
              sourceProtocol TEXT NOT NULL DEFAULT 'LOCAL'
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_message_reactions_addressKey_messageTrackingKey ON message_reactions (addressKey, messageTrackingKey)"
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_message_reactions_eventId ON message_reactions (eventId)"
          )
        }
      }

    val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE thread_preferences ADD COLUMN isPdReactionCompatible INTEGER NOT NULL DEFAULT 0"
          )
          db.execSQL(
            "ALTER TABLE message_reactions ADD COLUMN deliveryState TEXT NOT NULL DEFAULT 'LOCAL'"
          )
        }
      }

    val MIGRATION_7_8 =
      object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE thread_preferences ADD COLUMN customNotificationSoundLabel TEXT DEFAULT NULL"
          )
        }
      }

    val MIGRATION_8_9 =
      object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS official_announcements (
              id TEXT NOT NULL PRIMARY KEY,
              title TEXT NOT NULL,
              body TEXT NOT NULL,
              category TEXT NOT NULL DEFAULT 'ANNOUNCEMENT',
              priority TEXT NOT NULL DEFAULT 'NORMAL',
              audience TEXT NOT NULL DEFAULT 'ALL',
              attachmentUrl TEXT NOT NULL DEFAULT '',
              actionUrl TEXT NOT NULL DEFAULT '',
              actionLabel TEXT NOT NULL DEFAULT '',
              publishedAt INTEGER NOT NULL,
              updatedAt INTEGER NOT NULL,
              editedAt INTEGER,
              status TEXT NOT NULL DEFAULT 'PUBLISHED',
              isRead INTEGER NOT NULL DEFAULT 0,
              isPinned INTEGER NOT NULL DEFAULT 0,
              senderLabel TEXT NOT NULL DEFAULT 'PD MESSAGES OFFICIAL'
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_official_announcements_publishedAt ON official_announcements (publishedAt)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_official_announcements_isRead ON official_announcements (isRead)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS official_announcement_tombstones (
              announcementId TEXT NOT NULL PRIMARY KEY,
              deletedAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_9_10 =
      object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE thread_preferences ADD COLUMN customInChatSoundUri TEXT DEFAULT NULL"
          )
          db.execSQL(
            "ALTER TABLE thread_preferences ADD COLUMN customInChatSoundLabel TEXT DEFAULT NULL"
          )
        }
      }

    fun getInstance(context: Context): PdDatabase =
      INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                PdDatabase::class.java,
                "pd_messages_local.db",
              )
              .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
              )
              .build()
              .also { INSTANCE = it }
        }
  }
}
