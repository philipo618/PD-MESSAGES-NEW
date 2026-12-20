package com.example

import android.app.Application
import com.example.audio.MessageTonePlayer
import com.example.data.contacts.ContactsRepository
import com.example.data.local.ContactAvatarRepository
import com.example.data.local.GroupAndBulkRepository
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.WallpaperRepository
import com.example.data.phone.PhoneRepository
import com.example.data.sms.SmsRepository
import com.example.telecom.CallController
import com.example.telecom.CallNotificationHelper
import com.example.telephony.NotificationHelper
import com.example.telephony.SimManager
import com.example.telephony.SmsEngine
import com.example.official.OfficialAnnouncementSyncWorker
import com.example.official.OfficialCommunicationRepository
import com.example.update.UpdateCheckWorker
import com.example.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PdMessagesApp : Application() {

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  lateinit var database: PdDatabase
    private set

  lateinit var preferencesRepository: PreferencesRepository
    private set

  lateinit var contactsRepository: ContactsRepository
    private set

  lateinit var simManager: SimManager
    private set

  lateinit var phoneRepository: PhoneRepository
    private set

  lateinit var smsRepository: SmsRepository
    private set

  lateinit var smsEngine: SmsEngine
    private set

  lateinit var contactAvatarRepository: ContactAvatarRepository
    private set

  lateinit var wallpaperRepository: WallpaperRepository
    private set

  lateinit var groupAndBulkRepository: GroupAndBulkRepository
    private set

  lateinit var updateManager: UpdateManager
    private set

  lateinit var officialCommunicationRepository: OfficialCommunicationRepository
    private set

  override fun onCreate() {
    super.onCreate()
    NotificationHelper.ensureChannels(this)
    CallNotificationHelper.ensureCallChannel(this)
    MessageTonePlayer.warmUp(this)
    database = PdDatabase.getInstance(this)
    preferencesRepository = PreferencesRepository(this)
    contactsRepository = ContactsRepository(this)
    CallController.initialize(this, contactsRepository, database.contactAvatarDao())
    simManager = SimManager(this)
    phoneRepository = PhoneRepository(this, contactsRepository, simManager)
    smsRepository =
      SmsRepository(
        context = this,
        contactsRepo = contactsRepository,
        threadPrefDao = database.threadPreferenceDao(),
        replyMetaDao = database.messageReplyMetaDao(),
        localStatusDao = database.localMessageStatusDao(),
        blockedNumberDao = database.blockedNumberDao(),
        groupConversationDao = database.groupConversationDao(),
        groupMemberDao = database.groupMemberDao(),
        database = database,
      )
    smsEngine =
      SmsEngine(
        context = this,
        simManager = simManager,
        localStatusDao = database.localMessageStatusDao(),
        replyMetaDao = database.messageReplyMetaDao(),
      )
    contactAvatarRepository =
      ContactAvatarRepository(
        context = this,
        dao = database.contactAvatarDao(),
      )
    wallpaperRepository =
      WallpaperRepository(
        context = this,
        preferencesRepository = preferencesRepository,
        threadPrefDao = database.threadPreferenceDao(),
      )
    groupAndBulkRepository =
      GroupAndBulkRepository(
        context = this,
        db = database,
        simManager = simManager,
        smsEngine = smsEngine,
        wallpaperRepository = wallpaperRepository,
      )
    updateManager =
      UpdateManager(
        context = this,
        preferencesRepository = preferencesRepository,
      )
    officialCommunicationRepository =
      OfficialCommunicationRepository(
        context = this,
        dao = database.officialAnnouncementDao(),
        preferencesRepository = preferencesRepository,
      )
    updateManager.start()
    UpdateCheckWorker.schedulePeriodic(this)
    OfficialAnnouncementSyncWorker.schedulePeriodic(this)
    appScope.launch {
      preferencesRepository.runOneTimeThemeMigrationV131()
      com.example.emoji.AnimatedEmojiCatalog.ensureLoaded(this@PdMessagesApp)
      groupAndBulkRepository.reconcileInterruptedQueuesOnStartup()
    }
  }
}
