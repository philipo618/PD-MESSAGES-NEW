package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.ui.graphics.luminance
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ContactAvatarRepository
import com.example.data.local.PdDatabase
import com.example.domain.AvatarTarget
import com.example.domain.AvatarTypeValues
import com.example.domain.BuiltInAvatarCatalog
import com.example.domain.Categorizer
import com.example.domain.ContactAvatarResolver
import com.example.domain.CustomAvatarRecord
import com.example.domain.ResolvedAvatar
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.AvatarPaletteDark
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContactAvatarAuditTest {

  private lateinit var context: Context
  private lateinit var inMemoryDb: PdDatabase
  private lateinit var repo: ContactAvatarRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    inMemoryDb =
      Room.inMemoryDatabaseBuilder(context, PdDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    repo = ContactAvatarRepository(context, inMemoryDb.contactAvatarDao())
    File(context.filesDir, "contact_avatars").deleteRecursively()
  }

  @After
  fun tearDown() {
    inMemoryDb.close()
    File(context.filesDir, "contact_avatars").deleteRecursively()
  }

  @Test
  fun unsavedPhoneNumbersAlwaysUseDefaultPersonAvatarUnlessCustomized() {
    val unsavedPhone =
      ContactAvatarResolver.resolve(
        address = "+255712345678",
        displayName = "+255712345678",
        isSavedContact = false,
      )
    assertTrue(unsavedPhone is ResolvedAvatar.DefaultPerson)

    val shortcode =
      ContactAvatarResolver.resolve(
        address = "15000",
        displayName = "15000",
        isSavedContact = false,
      )
    assertTrue(shortcode is ResolvedAvatar.DefaultPerson)

    // Even alphanumeric sender ID that isn't saved in device contacts must NOT invent random initial letters
    val unsavedAlphaSender =
      ContactAvatarResolver.resolve(
        address = "VODACOM",
        displayName = "VODACOM",
        isSavedContact = false,
      )
    assertTrue(unsavedAlphaSender is ResolvedAvatar.DefaultPerson)
  }

  @Test
  fun savedContactsGenerateCenteredUppercaseFirstLetterInitialsOrFallbackToDefault() {
    assertEquals("F", ContactAvatarResolver.extractMeaningfulInitial("Filipo", "+255700111222", true))
    assertEquals("A", ContactAvatarResolver.extractMeaningfulInitial("Angel", "+255700111223", true))
    assertEquals("J", ContactAvatarResolver.extractMeaningfulInitial("John", "+255700111224", true))
    assertEquals("M", ContactAvatarResolver.extractMeaningfulInitial("Mary", "+255700111225", true))
    assertEquals("D", ContactAvatarResolver.extractMeaningfulInitial("  dr. john doe", "+255700111226", true))
    assertEquals("M", ContactAvatarResolver.extractMeaningfulInitial("(Mary) Work", "+255700111227", true))
    assertEquals("A", ContactAvatarResolver.extractMeaningfulInitial("angelina", "+255700111228", true))

    // Saved contact with blank or phone-only/numeric display name must fall back to DefaultPerson
    assertNull(ContactAvatarResolver.extractMeaningfulInitial("", "+255700111229", true))
    assertNull(ContactAvatarResolver.extractMeaningfulInitial("   ", "+255700111230", true))
    assertNull(ContactAvatarResolver.extractMeaningfulInitial("0700111231", "+255700111231", true))
    assertNull(ContactAvatarResolver.extractMeaningfulInitial("+1-555-0199", "+15550199", true))

    val resolvedBlankName =
      ContactAvatarResolver.resolve(
        address = "+255700111231",
        displayName = "0700111231",
        isSavedContact = true,
        contactId = 99L,
        contactLookupKey = "0r99-NUMERIC",
      )
    assertTrue(resolvedBlankName is ResolvedAvatar.DefaultPerson)
  }

  @Test
  fun deterministicColorIndexStableAcrossRestartsAndNameChangesWithAccessibleContrast() {
    val seed = "0r101-FILIPO"
    val idxFirst = ContactAvatarResolver.computeColorIndex(seed, AvatarPalette.size)
    val idxSecond = ContactAvatarResolver.computeColorIndex(seed, AvatarPalette.size)
    assertEquals(idxFirst, idxSecond)

    // Renaming contact while keeping lookupKey produces the exact same background color
    val johnBefore =
      ContactAvatarResolver.resolve(
        address = "+255711111111",
        displayName = "John",
        isSavedContact = true,
        contactId = 101L,
        contactLookupKey = seed,
        paletteSize = AvatarPalette.size,
      ) as ResolvedAvatar.InitialLetter
    val johnRenamed =
      ContactAvatarResolver.resolve(
        address = "+255711111111",
        displayName = "Jonathan Smith",
        isSavedContact = true,
        contactId = 101L,
        contactLookupKey = seed,
        paletteSize = AvatarPalette.size,
      ) as ResolvedAvatar.InitialLetter
    assertEquals(johnBefore.colorIndex, johnRenamed.colorIndex)

    // Diverse contacts span multiple distinct colors
    val indices =
      (1..20).map { i ->
        ContactAvatarResolver.computeColorIndex("0r$i-CONTACT-$i", AvatarPalette.size)
      }.toSet()
    assertTrue("Expected distinct colors across contacts, got $indices", indices.size >= 5)

    // White foreground letter on every color in light & dark palettes has clear readable contrast (>= 3.0 for large bold text)
    val whiteLum = androidx.compose.ui.graphics.Color.White.luminance()
    (AvatarPalette + AvatarPaletteDark).forEach { bg ->
      val bgLum = bg.luminance()
      val contrast = (max(whiteLum, bgLum) + 0.05f) / (min(whiteLum, bgLum) + 0.05f)
      assertTrue("Insufficient contrast ($contrast) for color $bg", contrast >= 3.0f)
    }
  }

  @Test
  fun builtInAvatarGalleryHasAtLeastTenValidBundledDrawablesAndDiverseStyles() {
    assertTrue("Expected at least 10 built-in avatars", BuiltInAvatarCatalog.ALL.size >= 10)
    assertEquals(BuiltInAvatarCatalog.ALL.size, BuiltInAvatarCatalog.ALL.map { it.id }.toSet().size)

    val styles = BuiltInAvatarCatalog.ALL.map { it.style }.toSet()
    assertTrue(styles.containsAll(listOf("Professional", "Friendly", "Abstract", "Illustrated")))

    BuiltInAvatarCatalog.ALL.forEach { spec ->
      assertNotNull("Catalog lookup failed for ${spec.id}", BuiltInAvatarCatalog.findById(spec.id))
      val drawable = ContextCompat.getDrawable(context, spec.drawableRes)
      assertNotNull("Bundled drawable failed to load for ${spec.id}", drawable)
    }
  }

  @Test
  fun strictPriorityOrderEnforcesGalleryOverBuiltInOverDevicePhotoOverInitialOverDefault() {
    val validFile =
      File(context.cacheDir, "priority_test.jpg").apply {
        writeBytes(byteArrayOf(1, 2, 3, 4))
      }

    // 1. Custom gallery photo beats built-in, device photo, and initial
    val galleryRecord =
      CustomAvatarRecord(
        identityKey = "lookup:0r1-A",
        normalizedPhoneKey = "712345678",
        contactLookupKey = "0r1-A",
        contactId = 1L,
        avatarType = AvatarTypeValues.GALLERY,
        builtinAvatarId = "builtin_01",
        customImagePath = validFile.absolutePath,
      )
    val res1 =
      ContactAvatarResolver.resolve(
        address = "+255712345678",
        displayName = "Angel",
        isSavedContact = true,
        contactId = 1L,
        contactLookupKey = "0r1-A",
        devicePhotoUri = "content://com.android.contacts/photo/1",
        customRecord = galleryRecord,
      )
    assertTrue(res1 is ResolvedAvatar.CustomPhoto)

    // 2. If custom file is missing/corrupt on disk, gracefully falls back without crashing
    val missingGalleryRecord = galleryRecord.copy(customImagePath = File(context.cacheDir, "missing.jpg").absolutePath)
    val resFallbackFromMissing =
      ContactAvatarResolver.resolve(
        address = "+255712345678",
        displayName = "Angel",
        isSavedContact = true,
        contactId = 1L,
        contactLookupKey = "0r1-A",
        devicePhotoUri = "content://com.android.contacts/photo/1",
        customRecord = missingGalleryRecord,
      )
    assertTrue(resFallbackFromMissing is ResolvedAvatar.ContactPhotoUri)

    // 3. Built-in beats device contact photo and initial
    val builtInRecord =
      CustomAvatarRecord(
        identityKey = "lookup:0r1-A",
        normalizedPhoneKey = "712345678",
        contactLookupKey = "0r1-A",
        contactId = 1L,
        avatarType = AvatarTypeValues.BUILTIN,
        builtinAvatarId = "builtin_05",
      )
    val res2 =
      ContactAvatarResolver.resolve(
        address = "+255712345678",
        displayName = "Angel",
        isSavedContact = true,
        contactId = 1L,
        contactLookupKey = "0r1-A",
        devicePhotoUri = "content://com.android.contacts/photo/1",
        customRecord = builtInRecord,
      )
    assertTrue(res2 is ResolvedAvatar.BuiltIn)
    assertEquals("builtin_05", (res2 as ResolvedAvatar.BuiltIn).spec.id)

    // 4. AUTO_INITIAL explicitly overrides existing device contact photo back to InitialLetter
    val autoInitialRecord =
      CustomAvatarRecord(
        identityKey = "lookup:0r1-A",
        normalizedPhoneKey = "712345678",
        contactLookupKey = "0r1-A",
        contactId = 1L,
        avatarType = AvatarTypeValues.AUTO_INITIAL,
      )
    val resAutoInitial =
      ContactAvatarResolver.resolve(
        address = "+255712345678",
        displayName = "Angel",
        isSavedContact = true,
        contactId = 1L,
        contactLookupKey = "0r1-A",
        devicePhotoUri = "content://com.android.contacts/photo/1",
        customRecord = autoInitialRecord,
      )
    assertTrue(resAutoInitial is ResolvedAvatar.InitialLetter)
    assertEquals("A", (resAutoInitial as ResolvedAvatar.InitialLetter).initial)

    validFile.delete()
  }

  @Test
  fun builtInAndCroppedGalleryAvatarsPersistAndCleanUpAcrossMultiNumberContact(): Unit = runBlocking {
    val targetPrimary =
      AvatarTarget(
        address = "+255 712 000 111",
        displayName = "Filipo",
        isSavedContact = true,
        contactId = 42L,
        contactLookupKey = "0r42-FILIPO",
      )
    val targetSecondaryNumber =
      AvatarTarget(
        address = "0754-999-888",
        displayName = "Filipo",
        isSavedContact = true,
        contactId = 42L,
        contactLookupKey = "0r42-FILIPO",
      )

    // Simulate pre-existing phone-keyed record before number was saved as a contact
    repo.saveBuiltInAvatar(
      AvatarTarget(address = "+255 712 000 111", displayName = "+255 712 000 111", isSavedContact = false),
      "builtin_01",
    )
    assertEquals(1, repo.customAvatarsFlow.first().size)

    // Now save built-in avatar under full contact identity -> must replace duplicate phone record
    repo.saveBuiltInAvatar(targetPrimary, "builtin_08")
    val recordsAfterBuiltIn = repo.customAvatarsFlow.first()
    assertEquals(1, recordsAfterBuiltIn.size)
    assertEquals("lookup:0r42-FILIPO", recordsAfterBuiltIn[0].identityKey)
    assertEquals("builtin_08", recordsAfterBuiltIn[0].builtinAvatarId)

    // Multi-number resolution: secondary number for same contact resolves the exact same record
    val mapById = recordsAfterBuiltIn.associateBy { it.identityKey }
    val mapByPhone = recordsAfterBuiltIn.filter { it.normalizedPhoneKey.isNotBlank() }.associateBy { it.normalizedPhoneKey }
    val secondaryKey =
      ContactAvatarResolver.buildIdentityKey(
        targetSecondaryNumber.contactId,
        targetSecondaryNumber.contactLookupKey,
        targetSecondaryNumber.address,
      )
    val matchedSecondary =
      ContactAvatarResolver.findMatchingRecord(mapById, mapByPhone, secondaryKey, targetSecondaryNumber.address)
    assertNotNull(matchedSecondary)
    assertEquals("builtin_08", matchedSecondary?.builtinAvatarId)

    // Create a real local bitmap and persist cropped gallery avatar with zoom + pan
    val sourceFile = File(context.cacheDir, "sample_pick.png")
    val srcBitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
    srcBitmap.eraseColor(AndroidColor.rgb(24, 118, 210))
    FileOutputStream(sourceFile).use { fos ->
      srcBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
    }
    srcBitmap.recycle()

    val saved =
      repo.saveCroppedGalleryAvatar(
        target = targetPrimary,
        sourceUri = Uri.fromFile(sourceFile),
        scale = 1.75f,
        offsetXFraction = 0.3f,
        offsetYFraction = -0.25f,
      )
    assertTrue(saved)

    val galleryRecord = repo.customAvatarsFlow.first().single()
    assertEquals(AvatarTypeValues.GALLERY, galleryRecord.avatarType)
    val savedImagePath = galleryRecord.customImagePath!!
    val savedFile = File(savedImagePath)
    assertTrue(savedFile.exists() && savedFile.length() > 0L)
    assertEquals("contact_avatars", savedFile.parentFile?.name)

    val decodedCropped = BitmapFactory.decodeFile(savedImagePath)
    assertNotNull(decodedCropped)
    assertEquals(512, decodedCropped.width)
    assertEquals(512, decodedCropped.height)
    decodedCropped.recycle()

    // Contact name edits do not lose avatar assignment
    val resolvedAfterRename =
      ContactAvatarResolver.resolve(
        address = targetPrimary.address,
        displayName = "Filipo M.",
        isSavedContact = true,
        contactId = targetPrimary.contactId,
        contactLookupKey = targetPrimary.contactLookupKey,
        customRecord = galleryRecord,
      )
    assertTrue(resolvedAfterRename is ResolvedAvatar.CustomPhoto)

    // Switching back to built-in cleans up superseded gallery file from app storage
    repo.saveBuiltInAvatar(targetPrimary, "builtin_11")
    assertFalse("Superseded gallery image should be deleted", savedFile.exists())

    // Removing custom avatar restores automatic InitialLetter for saved contact
    repo.removeCustomAvatar(targetPrimary)
    assertTrue(repo.customAvatarsFlow.first().isEmpty())
    val restored =
      ContactAvatarResolver.resolve(
        address = targetPrimary.address,
        displayName = targetPrimary.displayName,
        isSavedContact = true,
        contactId = targetPrimary.contactId,
        contactLookupKey = targetPrimary.contactLookupKey,
        customRecord = null,
      )
    assertTrue(restored is ResolvedAvatar.InitialLetter)
    assertEquals("F", (restored as ResolvedAvatar.InitialLetter).initial)

    // Unsaved number removeCustomAvatar restores DefaultPerson
    val unsavedTarget = AvatarTarget(address = "+255788000999", displayName = "+255788000999", isSavedContact = false)
    repo.saveBuiltInAvatar(unsavedTarget, "builtin_03")
    assertNotEquals(0, repo.customAvatarsFlow.first().size)
    repo.removeCustomAvatar(unsavedTarget)
    val unsavedRestored =
      ContactAvatarResolver.resolve(
        address = unsavedTarget.address,
        displayName = unsavedTarget.displayName,
        isSavedContact = false,
        customRecord = null,
      )
    assertTrue(unsavedRestored is ResolvedAvatar.DefaultPerson)

    sourceFile.delete()
  }.let { }

  @Test
  fun roomMigration2To3CreatesContactAvatarsTableAndPreservesV2Data(): Unit = runBlocking {
    val dbName = "test_migration_2_3.db"
    context.deleteDatabase(dbName)

    val v2Callback =
      object : SupportSQLiteOpenHelper.Callback(2) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS thread_preferences (
              addressKey TEXT NOT NULL PRIMARY KEY,
              threadId INTEGER NOT NULL,
              isPinned INTEGER NOT NULL,
              isMuted INTEGER NOT NULL,
              isArchived INTEGER NOT NULL,
              customNotificationSoundUri TEXT
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS message_reply_meta (
              messageKey TEXT NOT NULL PRIMARY KEY,
              threadId INTEGER NOT NULL,
              replyToMessageId INTEGER NOT NULL,
              replyToSender TEXT NOT NULL,
              replyToSnippet TEXT NOT NULL,
              isPdProtocolReply INTEGER NOT NULL,
              createdAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS local_message_status (
              trackingKey TEXT NOT NULL PRIMARY KEY,
              smsProviderId INTEGER NOT NULL,
              threadId INTEGER NOT NULL,
              address TEXT NOT NULL,
              displayBody TEXT NOT NULL,
              wireBody TEXT NOT NULL,
              timestamp INTEGER NOT NULL,
              isOutgoing INTEGER NOT NULL,
              status TEXT NOT NULL,
              subscriptionId INTEGER NOT NULL,
              errorDetail TEXT,
              deliveryTimestamp INTEGER,
              attachmentUri TEXT,
              attachmentMimeType TEXT,
              isMms INTEGER NOT NULL,
              totalParts INTEGER NOT NULL DEFAULT 1,
              sentPartsMask INTEGER NOT NULL DEFAULT 0,
              deliveredPartsMask INTEGER NOT NULL DEFAULT 0,
              isEmulatorSimulated INTEGER NOT NULL DEFAULT 0,
              simSlotIndex INTEGER NOT NULL DEFAULT -1,
              simDisplayLabel TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blocked_numbers (
              normalizedKey TEXT NOT NULL PRIMARY KEY,
              displayNumber TEXT NOT NULL,
              label TEXT NOT NULL,
              addedAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS filtered_messages (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              senderAddress TEXT NOT NULL,
              normalizedKey TEXT NOT NULL,
              body TEXT NOT NULL,
              timestamp INTEGER NOT NULL,
              reason TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS scheduled_sms (
              id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              recipientNumber TEXT NOT NULL,
              recipientName TEXT NOT NULL,
              body TEXT NOT NULL,
              scheduledAtMillis INTEGER NOT NULL,
              subscriptionId INTEGER NOT NULL,
              status TEXT NOT NULL,
              errorMessage TEXT,
              createdAt INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            INSERT INTO thread_preferences VALUES ('${Categorizer.matchKey("+255712345678")}', 44, 1, 0, 0, NULL)
            """.trimIndent()
          )
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
      }

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(v2Callback)
            .build()
        )
    helper.writableDatabase.close()
    helper.close()

    val migratedDb =
      Room.databaseBuilder(context, PdDatabase::class.java, dbName)
        .addMigrations(PdDatabase.MIGRATION_1_2, PdDatabase.MIGRATION_2_3, PdDatabase.MIGRATION_3_4, PdDatabase.MIGRATION_4_5, PdDatabase.MIGRATION_5_6, PdDatabase.MIGRATION_6_7, PdDatabase.MIGRATION_7_8, PdDatabase.MIGRATION_8_9, PdDatabase.MIGRATION_9_10)
        .allowMainThreadQueries()
        .build()

    val v2RowCursor =
      migratedDb.openHelper.writableDatabase.query("SELECT isPinned FROM thread_preferences WHERE threadId = 44")
    assertTrue(v2RowCursor.moveToFirst())
    assertEquals(1, v2RowCursor.getInt(0))
    v2RowCursor.close()

    val migratedRepo = ContactAvatarRepository(context, migratedDb.contactAvatarDao())
    migratedRepo.saveBuiltInAvatar(
      AvatarTarget(address = "+255712345678", displayName = "Mary", isSavedContact = true, contactId = 88L, contactLookupKey = "0r88-MARY"),
      "builtin_02",
    )
    val savedAvatars = migratedRepo.customAvatarsFlow.first()
    assertEquals(1, savedAvatars.size)
    assertEquals("builtin_02", savedAvatars[0].builtinAvatarId)

    migratedDb.close()
    context.deleteDatabase(dbName)
  }.let { }
}
