package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.ReceivedToneOption
import com.example.audio.SentToneOption
import com.example.domain.BubbleStyleOption
import com.example.domain.CharacterCounterMode
import com.example.domain.DeliveryDisplayStyle
import com.example.domain.ModernAvatarStyle
import com.example.ui.theme.FontStyleOption
import com.example.ui.theme.FontWeightOption
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.theme.ThemeAppearanceMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.pdDataStore: DataStore<Preferences> by preferencesDataStore(name = "pd_messages_prefs")

data class UserPreferences(
  val themeId: String = PdThemeCatalog.ChristmasMidnight.id,
  val themeAppearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.CUSTOM,
  val themeAnimationsEnabled: Boolean = true,
  val defaultAvatarStyle: ModernAvatarStyle = ModernAvatarStyle.DEFAULT,
  val fontSizeSp: Float = 15f,
  val fontStyle: FontStyleOption = FontStyleOption.SYSTEM_DEFAULT,
  val fontWeight: FontWeightOption = FontWeightOption.REGULAR,
  val bubbleStyle: BubbleStyleOption = BubbleStyleOption.ROUNDED,
  val bubbleCornerRadiusDp: Float = 18f,
  val bubbleSpacingDp: Float = 8f,
  val wallpaperId: String = "default",
  val customWallpaperPath: String = "",
  val wallpaperDimAlpha: Float = 0.15f,
  val wallpaperFitMode: String = "CROP",
  val swipeToReplyEnabled: Boolean = true,
  val confirmReplyBeforeSending: Boolean = false,
  val usePdReplyMetadata: Boolean = false,
  val includePlainTextReplyQuote: Boolean = true,
  val deliveryReportsEnabled: Boolean = true,
  val deliveryDisplayStyle: DeliveryDisplayStyle = DeliveryDisplayStyle.BOTH,
  val deliverySoundAlert: Boolean = false,
  val showDeliveryTimestamp: Boolean = true,
  val notificationsEnabled: Boolean = true,
  val notificationSoundEnabled: Boolean = true,
  val notificationShowPreview: Boolean = true,
  val notificationVibrate: Boolean = true,
  val sentMessageSoundEnabled: Boolean = true,
  val outgoingHapticEnabled: Boolean = true,
  val inChatIncomingSoundEnabled: Boolean = true,
  val messageToneStyle: String = "classic",
  val sentToneId: String = SentToneOption.DEFAULT.id,
  val sentToneCustomUri: String = "",
  val receivedToneId: String = ReceivedToneOption.DEFAULT.id,
  val receivedToneCustomUri: String = "",
  val receivedToneCustomLabel: String = "",
  val inChatReceivedToneId: String = ReceivedToneOption.DEFAULT.id,
  val inChatReceivedToneCustomUri: String = "",
  val inChatReceivedToneCustomLabel: String = "",
  val recentReactionEmojis: String = "❤️,👍,😂,😮,😢,🙏",
  val recentPickerEmojis: String = "😂,😍,🥳,❤️,🎁,🎉,👍,🙏",
  val sendReactionsAsSms: Boolean = true,
  val edgeLightingEnabled: Boolean = true,
  val edgeLightingStyle: String = "theme",
  val edgeLightingPatternId: String = "sweep",
  val edgeLightingDurationSec: Int = 5,
  val edgeLightingSpeed: Float = 1.0f,
  val edgeLightingIntensity: Float = 0.85f,
  val callEdgeLightingEnabled: Boolean = false,
  val pdCallInterfaceEnabled: Boolean = false,
  val callCardStyleId: String = "dark_glass",
  val callBackgroundId: String = "deep_ocean",
  val callCustomBackgroundPath: String = "",
  val phoneCustomFontEnabled: Boolean = false,
  val phoneFontStyle: FontStyleOption = FontStyleOption.SYSTEM_DEFAULT,
  val phoneFontSizeSp: Float = 15f,
  val phoneFontWeight: FontWeightOption = FontWeightOption.REGULAR,
  val phoneTextColorHex: String = "",
  val phoneKeypadDigitColorHex: String = "",
  val phoneSecondaryTextColorHex: String = "",
  val phoneDialInputColorHex: String = "",
  val officialBackendUrl: String = DEFAULT_OFFICIAL_BACKEND_URL,
  val officialSyncEnabled: Boolean = true,
  val officialLastSyncMs: Long = 0L,
  val officialChannelDisplayName: String = "PD MESSAGES OFFICIAL",
  val officialChannelAvatarUrl: String = "",
  val skippedUpdateTag: String = "",
  val lastUpdateCheckMs: Long = 0L,
  val lastNotifiedUpdateTag: String = "",
  val cachedAvailableReleaseJson: String = "",
  val defaultSubscriptionId: Int = -1,
  val autoRetrieveMms: Boolean = true,
  val characterCounterMode: CharacterCounterMode = CharacterCounterMode.AUTO,
  val appLockEnabled: Boolean = false,
  val appLockUseBiometrics: Boolean = true,
  val appLockPinHash: String = "",
  val appLockPinSalt: String = "",
)

const val DEFAULT_OFFICIAL_BACKEND_URL = "https://pd-messages-official.philipodickson96.workers.dev"

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val THEME_ID = stringPreferencesKey("theme_id")
    val THEME_APPEARANCE_MODE = stringPreferencesKey("theme_appearance_mode")
    val THEME_ANIMATIONS_ENABLED = booleanPreferencesKey("theme_animations_enabled")
    val THEME_MIGRATION_V131_COMPLETED = booleanPreferencesKey("theme_migration_v131_completed")
    val DEFAULT_AVATAR_STYLE = stringPreferencesKey("default_avatar_style")
    val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
    val FONT_STYLE = stringPreferencesKey("font_style")
    val FONT_WEIGHT = stringPreferencesKey("font_weight")
    val BUBBLE_STYLE = stringPreferencesKey("bubble_style")
    val BUBBLE_RADIUS_DP = floatPreferencesKey("bubble_radius_dp")
    val BUBBLE_SPACING_DP = floatPreferencesKey("bubble_spacing_dp")
    val WALLPAPER_ID = stringPreferencesKey("wallpaper_id")
    val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
    val WALLPAPER_DIM_ALPHA = floatPreferencesKey("wallpaper_dim_alpha")
    val WALLPAPER_FIT_MODE = stringPreferencesKey("wallpaper_fit_mode")
    val SWIPE_TO_REPLY = booleanPreferencesKey("swipe_to_reply")
    val CONFIRM_REPLY = booleanPreferencesKey("confirm_reply")
    val PD_REPLY_META = booleanPreferencesKey("pd_reply_meta")
    val PLAIN_TEXT_REPLY = booleanPreferencesKey("plain_text_reply")
    val DELIVERY_REPORTS = booleanPreferencesKey("delivery_reports")
    val DELIVERY_DISPLAY_STYLE = stringPreferencesKey("delivery_display_style")
    val DELIVERY_SOUND_ALERT = booleanPreferencesKey("delivery_sound_alert")
    val SHOW_DELIVERY_TIMESTAMP = booleanPreferencesKey("show_delivery_timestamp")
    val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    val NOTIFICATION_SOUND_ENABLED = booleanPreferencesKey("notification_sound_enabled")
    val NOTIFICATION_PREVIEW = booleanPreferencesKey("notification_preview")
    val NOTIFICATION_VIBRATE = booleanPreferencesKey("notification_vibrate")
    val SENT_MESSAGE_SOUND = booleanPreferencesKey("sent_message_sound")
    val OUTGOING_HAPTIC = booleanPreferencesKey("outgoing_haptic_enabled")
    val IN_CHAT_INCOMING_SOUND = booleanPreferencesKey("in_chat_incoming_sound")
    val MESSAGE_TONE_STYLE = stringPreferencesKey("message_tone_style")
    val SENT_TONE_ID = stringPreferencesKey("sent_tone_id")
    val SENT_TONE_CUSTOM_URI = stringPreferencesKey("sent_tone_custom_uri")
    val RECEIVED_TONE_ID = stringPreferencesKey("received_tone_id")
    val RECEIVED_TONE_CUSTOM_URI = stringPreferencesKey("received_tone_custom_uri")
    val RECEIVED_TONE_CUSTOM_LABEL = stringPreferencesKey("received_tone_custom_label")
    val IN_CHAT_RECEIVED_TONE_ID = stringPreferencesKey("in_chat_received_tone_id")
    val IN_CHAT_RECEIVED_TONE_CUSTOM_URI = stringPreferencesKey("in_chat_received_tone_custom_uri")
    val IN_CHAT_RECEIVED_TONE_CUSTOM_LABEL = stringPreferencesKey("in_chat_received_tone_custom_label")
    val RECENT_REACTION_EMOJIS = stringPreferencesKey("recent_reaction_emojis")
    val RECENT_PICKER_EMOJIS = stringPreferencesKey("recent_picker_emojis")
    val SEND_REACTIONS_AS_SMS = booleanPreferencesKey("send_reactions_as_sms")
    val EDGE_LIGHTING_ENABLED = booleanPreferencesKey("edge_lighting_enabled")
    val EDGE_LIGHTING_STYLE = stringPreferencesKey("edge_lighting_style")
    val EDGE_LIGHTING_PATTERN = stringPreferencesKey("edge_lighting_pattern")
    val EDGE_LIGHTING_DURATION_SEC = intPreferencesKey("edge_lighting_duration_sec")
    val EDGE_LIGHTING_SPEED = floatPreferencesKey("edge_lighting_speed")
    val EDGE_LIGHTING_INTENSITY = floatPreferencesKey("edge_lighting_intensity")
    val CALL_EDGE_LIGHTING_ENABLED = booleanPreferencesKey("call_edge_lighting_enabled")
    val PD_CALL_INTERFACE_ENABLED = booleanPreferencesKey("pd_call_interface_enabled")
    val CALL_CARD_STYLE_ID = stringPreferencesKey("call_card_style_id")
    val CALL_BACKGROUND_ID = stringPreferencesKey("call_background_id")
    val CALL_CUSTOM_BG_PATH = stringPreferencesKey("call_custom_bg_path")
    val PHONE_CUSTOM_FONT_ENABLED = booleanPreferencesKey("phone_custom_font_enabled")
    val PHONE_FONT_STYLE = stringPreferencesKey("phone_font_style")
    val PHONE_FONT_SIZE_SP = floatPreferencesKey("phone_font_size_sp")
    val PHONE_FONT_WEIGHT = stringPreferencesKey("phone_font_weight")
    val PHONE_TEXT_COLOR_HEX = stringPreferencesKey("phone_text_color_hex")
    val PHONE_KEYPAD_DIGIT_COLOR_HEX = stringPreferencesKey("phone_keypad_digit_color_hex")
    val PHONE_SECONDARY_TEXT_COLOR_HEX = stringPreferencesKey("phone_secondary_text_color_hex")
    val PHONE_DIAL_INPUT_COLOR_HEX = stringPreferencesKey("phone_dial_input_color_hex")
    val OFFICIAL_BACKEND_URL = stringPreferencesKey("official_backend_url")
    val OFFICIAL_SYNC_ENABLED = booleanPreferencesKey("official_sync_enabled")
    val OFFICIAL_LAST_SYNC_MS = longPreferencesKey("official_last_sync_ms")
    val OFFICIAL_CHANNEL_DISPLAY_NAME = stringPreferencesKey("official_channel_display_name")
    val OFFICIAL_CHANNEL_AVATAR_URL = stringPreferencesKey("official_channel_avatar_url")
    val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
    val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
    val LAST_NOTIFIED_UPDATE_TAG = stringPreferencesKey("last_notified_update_tag")
    val CACHED_AVAILABLE_RELEASE_JSON = stringPreferencesKey("cached_available_release_json")
    val DEFAULT_SUB_ID = intPreferencesKey("default_sub_id")
    val AUTO_RETRIEVE_MMS = booleanPreferencesKey("auto_retrieve_mms")
    val CHAR_COUNTER_MODE = stringPreferencesKey("char_counter_mode")
    val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    val APP_LOCK_BIOMETRICS = booleanPreferencesKey("app_lock_biometrics")
    val APP_LOCK_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
    val APP_LOCK_PIN_SALT = stringPreferencesKey("app_lock_pin_salt")
  }

  val preferencesFlow: Flow<UserPreferences> =
    context.pdDataStore.data
      .catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
      }
      .map { p ->
        val legacyTone = (p[Keys.MESSAGE_TONE_STYLE] ?: "classic").takeIf { it in setOf("soft", "classic", "digital") } ?: "classic"
        val rawThemeId = p[Keys.THEME_ID]
        val resolvedThemeId =
          if (rawThemeId.isNullOrBlank()) PdThemeCatalog.ChristmasMidnight.id
          else PdThemeCatalog.findById(rawThemeId).id
          UserPreferences(
            themeId = resolvedThemeId,
            themeAppearanceMode = ThemeAppearanceMode.fromId(p[Keys.THEME_APPEARANCE_MODE]),
            themeAnimationsEnabled = p[Keys.THEME_ANIMATIONS_ENABLED] ?: true,
            defaultAvatarStyle = ModernAvatarStyle.fromId(p[Keys.DEFAULT_AVATAR_STYLE]),
            fontSizeSp = (p[Keys.FONT_SIZE_SP] ?: 15f).coerceIn(12f, 22f),
            fontStyle = FontStyleOption.fromId(p[Keys.FONT_STYLE] ?: FontStyleOption.SYSTEM_DEFAULT.id),
            fontWeight = FontWeightOption.fromId(p[Keys.FONT_WEIGHT] ?: FontWeightOption.REGULAR.id),
            bubbleStyle = BubbleStyleOption.fromId(p[Keys.BUBBLE_STYLE] ?: "rounded"),
            bubbleCornerRadiusDp = (p[Keys.BUBBLE_RADIUS_DP] ?: 18f).coerceIn(8f, 26f),
            bubbleSpacingDp = (p[Keys.BUBBLE_SPACING_DP] ?: 8f).coerceIn(4f, 16f),
            wallpaperId = p[Keys.WALLPAPER_ID] ?: "default",
            customWallpaperPath = p[Keys.CUSTOM_WALLPAPER_PATH] ?: "",
            wallpaperDimAlpha = (p[Keys.WALLPAPER_DIM_ALPHA] ?: 0.15f).coerceIn(0f, 0.7f),
            wallpaperFitMode = p[Keys.WALLPAPER_FIT_MODE] ?: "CROP",
            swipeToReplyEnabled = p[Keys.SWIPE_TO_REPLY] ?: true,
            confirmReplyBeforeSending = p[Keys.CONFIRM_REPLY] ?: false,
            usePdReplyMetadata = false, // Retired: outgoing replies never expose internal [[PD:R:...]] headers
            includePlainTextReplyQuote = p[Keys.PLAIN_TEXT_REPLY] ?: true,
            deliveryReportsEnabled = p[Keys.DELIVERY_REPORTS] ?: true,
            deliveryDisplayStyle =
              DeliveryDisplayStyle.fromId(p[Keys.DELIVERY_DISPLAY_STYLE] ?: "both"),
            deliverySoundAlert = p[Keys.DELIVERY_SOUND_ALERT] ?: false,
            showDeliveryTimestamp = p[Keys.SHOW_DELIVERY_TIMESTAMP] ?: true,
            notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notificationSoundEnabled = p[Keys.NOTIFICATION_SOUND_ENABLED] ?: true,
            notificationShowPreview = p[Keys.NOTIFICATION_PREVIEW] ?: true,
            notificationVibrate = p[Keys.NOTIFICATION_VIBRATE] ?: true,
            sentMessageSoundEnabled = p[Keys.SENT_MESSAGE_SOUND] ?: true,
            outgoingHapticEnabled = p[Keys.OUTGOING_HAPTIC] ?: true,
            inChatIncomingSoundEnabled = p[Keys.IN_CHAT_INCOMING_SOUND] ?: true,
            messageToneStyle = legacyTone,
            sentToneId =
              p[Keys.SENT_TONE_ID]?.let { SentToneOption.fromId(it).id }
                ?: p[Keys.MESSAGE_TONE_STYLE]?.let { SentToneOption.fromId(it).id }
                ?: SentToneOption.DEFAULT.id,
            sentToneCustomUri = "",
            receivedToneId =
              p[Keys.RECEIVED_TONE_ID]?.let { raw ->
                if (ReceivedToneOption.isCustomStorage(raw)) ReceivedToneOption.CUSTOM_STORAGE_ID
                else ReceivedToneOption.fromId(raw).id
              }
                ?: p[Keys.MESSAGE_TONE_STYLE]?.let { ReceivedToneOption.fromId(it).id }
                ?: ReceivedToneOption.DEFAULT.id,
            receivedToneCustomUri = p[Keys.RECEIVED_TONE_CUSTOM_URI] ?: "",
            receivedToneCustomLabel = p[Keys.RECEIVED_TONE_CUSTOM_LABEL] ?: "",
            inChatReceivedToneId =
              p[Keys.IN_CHAT_RECEIVED_TONE_ID]?.let { raw ->
                if (ReceivedToneOption.isCustomStorage(raw)) ReceivedToneOption.CUSTOM_STORAGE_ID
                else ReceivedToneOption.fromId(raw).id
              }
                ?: ReceivedToneOption.DEFAULT.id,
            inChatReceivedToneCustomUri = p[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_URI] ?: "",
            inChatReceivedToneCustomLabel = p[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_LABEL] ?: "",
            recentReactionEmojis = p[Keys.RECENT_REACTION_EMOJIS] ?: "❤️,👍,😂,😮,😢,🙏",
            recentPickerEmojis = p[Keys.RECENT_PICKER_EMOJIS] ?: "😂,😍,🥳,❤️,🎁,🎉,👍,🙏",
            sendReactionsAsSms = p[Keys.SEND_REACTIONS_AS_SMS] ?: true,
            edgeLightingEnabled = p[Keys.EDGE_LIGHTING_ENABLED] ?: true,
            edgeLightingStyle = p[Keys.EDGE_LIGHTING_STYLE] ?: "theme",
            edgeLightingPatternId = p[Keys.EDGE_LIGHTING_PATTERN] ?: "sweep",
            edgeLightingDurationSec = (p[Keys.EDGE_LIGHTING_DURATION_SEC] ?: 5).coerceIn(2, 15),
            edgeLightingSpeed = (p[Keys.EDGE_LIGHTING_SPEED] ?: 1.0f).coerceIn(0.6f, 1.8f),
            edgeLightingIntensity = (p[Keys.EDGE_LIGHTING_INTENSITY] ?: 0.85f).coerceIn(0.35f, 1.0f),
            callEdgeLightingEnabled = p[Keys.CALL_EDGE_LIGHTING_ENABLED] ?: false,
            pdCallInterfaceEnabled = p[Keys.PD_CALL_INTERFACE_ENABLED] ?: false,
            callCardStyleId = p[Keys.CALL_CARD_STYLE_ID] ?: "dark_glass",
            callBackgroundId = p[Keys.CALL_BACKGROUND_ID] ?: "deep_ocean",
            callCustomBackgroundPath = p[Keys.CALL_CUSTOM_BG_PATH] ?: "",
            phoneCustomFontEnabled = p[Keys.PHONE_CUSTOM_FONT_ENABLED] ?: false,
            phoneFontStyle = FontStyleOption.fromId(p[Keys.PHONE_FONT_STYLE] ?: FontStyleOption.SYSTEM_DEFAULT.id),
            phoneFontSizeSp = (p[Keys.PHONE_FONT_SIZE_SP] ?: 15f).coerceIn(12f, 20f),
            phoneFontWeight = FontWeightOption.fromId(p[Keys.PHONE_FONT_WEIGHT] ?: FontWeightOption.REGULAR.id),
            phoneTextColorHex = p[Keys.PHONE_TEXT_COLOR_HEX] ?: "",
            phoneKeypadDigitColorHex = p[Keys.PHONE_KEYPAD_DIGIT_COLOR_HEX] ?: "",
            phoneSecondaryTextColorHex = p[Keys.PHONE_SECONDARY_TEXT_COLOR_HEX] ?: "",
            phoneDialInputColorHex = p[Keys.PHONE_DIAL_INPUT_COLOR_HEX] ?: "",
            officialBackendUrl =
              p[Keys.OFFICIAL_BACKEND_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_OFFICIAL_BACKEND_URL,
            officialSyncEnabled = p[Keys.OFFICIAL_SYNC_ENABLED] ?: true,
            officialLastSyncMs = p[Keys.OFFICIAL_LAST_SYNC_MS] ?: 0L,
            officialChannelDisplayName =
              p[Keys.OFFICIAL_CHANNEL_DISPLAY_NAME]?.takeIf { it.isNotBlank() }
                ?: "PD MESSAGES OFFICIAL",
            officialChannelAvatarUrl = p[Keys.OFFICIAL_CHANNEL_AVATAR_URL] ?: "",
            skippedUpdateTag = p[Keys.SKIPPED_UPDATE_TAG] ?: "",
            lastUpdateCheckMs = p[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
            lastNotifiedUpdateTag = p[Keys.LAST_NOTIFIED_UPDATE_TAG] ?: "",
            cachedAvailableReleaseJson = p[Keys.CACHED_AVAILABLE_RELEASE_JSON] ?: "",
            defaultSubscriptionId = p[Keys.DEFAULT_SUB_ID] ?: -1,
            autoRetrieveMms = p[Keys.AUTO_RETRIEVE_MMS] ?: true,
            characterCounterMode =
              CharacterCounterMode.fromId(p[Keys.CHAR_COUNTER_MODE] ?: "auto"),
            appLockEnabled = p[Keys.APP_LOCK_ENABLED] ?: false,
            appLockUseBiometrics = p[Keys.APP_LOCK_BIOMETRICS] ?: true,
            appLockPinHash = p[Keys.APP_LOCK_PIN_HASH] ?: "",
            appLockPinSalt = p[Keys.APP_LOCK_PIN_SALT] ?: "",
          )
        }

  suspend fun updateTheme(themeId: String) {
    context.pdDataStore.edit {
      it[Keys.THEME_ID] = PdThemeCatalog.findById(themeId).id
      it[Keys.THEME_APPEARANCE_MODE] = ThemeAppearanceMode.CUSTOM.id
      it[Keys.THEME_MIGRATION_V131_COMPLETED] = true
    }
  }

  suspend fun updateThemeAppearanceMode(mode: ThemeAppearanceMode) {
    context.pdDataStore.edit {
      it[Keys.THEME_APPEARANCE_MODE] = mode.id
      it[Keys.THEME_MIGRATION_V131_COMPLETED] = true
    }
  }

  suspend fun updateThemeAnimationsEnabled(enabled: Boolean) {
    context.pdDataStore.edit {
      it[Keys.THEME_ANIMATIONS_ENABLED] = enabled
    }
  }

  /**
   * One-time v1.3.1 default theme migration:
   * - Upgrades existing v1.3.0 installs once to Christmas Midnight (`CUSTOM` mode) so every user
   *   immediately experiences the new festive default regardless of prior theme.
   * - Never touches any other preference, App Lock PIN, notification, SIM, or Official setting.
   * - Sets `theme_migration_v131_completed = true` so subsequent user theme changes are preserved.
   */
  suspend fun runOneTimeThemeMigrationV131(): Boolean {
    var migrated = false
    context.pdDataStore.edit { prefs ->
      val alreadyDone = prefs[Keys.THEME_MIGRATION_V131_COMPLETED] == true
      if (!alreadyDone) {
        prefs[Keys.THEME_ID] = PdThemeCatalog.ChristmasMidnight.id
        prefs[Keys.THEME_APPEARANCE_MODE] = ThemeAppearanceMode.CUSTOM.id
        prefs[Keys.THEME_MIGRATION_V131_COMPLETED] = true
        migrated = true
      }
    }
    return migrated
  }

  suspend fun recordRecentPickerEmoji(emoji: String) {
    val clean = emoji.trim()
    if (clean.isEmpty()) return
    context.pdDataStore.edit { prefs ->
      val existing = com.example.emoji.AnimatedEmojiCatalog.parseRecentCsv(prefs[Keys.RECENT_PICKER_EMOJIS])
      val updated = (listOf(clean) + existing.filterNot { it == clean }).take(24)
      prefs[Keys.RECENT_PICKER_EMOJIS] = updated.joinToString(",")
    }
  }

  suspend fun updateDefaultAvatarStyle(style: ModernAvatarStyle) {
    context.pdDataStore.edit { it[Keys.DEFAULT_AVATAR_STYLE] = style.id }
  }

  suspend fun updateFontSize(sizeSp: Float) {
    context.pdDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(12f, 22f) }
  }

  suspend fun updateFontStyle(style: FontStyleOption) {
    context.pdDataStore.edit { it[Keys.FONT_STYLE] = style.id }
  }

  suspend fun updateFontWeight(weight: FontWeightOption) {
    context.pdDataStore.edit { it[Keys.FONT_WEIGHT] = weight.id }
  }

  suspend fun updateTypography(
    style: FontStyleOption,
    weight: FontWeightOption,
    sizeSp: Float,
  ) {
    context.pdDataStore.edit {
      it[Keys.FONT_STYLE] = style.id
      it[Keys.FONT_WEIGHT] = weight.id
      it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(12f, 22f)
    }
  }

  suspend fun updateBubbleStyle(style: BubbleStyleOption) {
    context.pdDataStore.edit { it[Keys.BUBBLE_STYLE] = style.id }
  }

  suspend fun updateBubbleCornerRadius(radiusDp: Float) {
    context.pdDataStore.edit { it[Keys.BUBBLE_RADIUS_DP] = radiusDp.coerceIn(8f, 26f) }
  }

  suspend fun updateBubbleSpacing(spacingDp: Float) {
    context.pdDataStore.edit { it[Keys.BUBBLE_SPACING_DP] = spacingDp.coerceIn(4f, 16f) }
  }

  suspend fun updateWallpaper(
    wallpaperId: String,
    customPath: String? = null,
    fitMode: String? = null,
  ) {
    context.pdDataStore.edit {
      it[Keys.WALLPAPER_ID] = wallpaperId
      if (customPath != null) {
        it[Keys.CUSTOM_WALLPAPER_PATH] = customPath
      } else if (wallpaperId != "custom") {
        it[Keys.CUSTOM_WALLPAPER_PATH] = ""
      }
      if (fitMode != null) {
        it[Keys.WALLPAPER_FIT_MODE] = fitMode
      }
    }
  }

  suspend fun updateWallpaperDim(alpha: Float) {
    context.pdDataStore.edit { it[Keys.WALLPAPER_DIM_ALPHA] = alpha.coerceIn(0f, 0.7f) }
  }

  suspend fun updateWallpaperFitMode(fitMode: String) {
    val normalized = if (fitMode == "FIT") "FIT" else "CROP"
    context.pdDataStore.edit { it[Keys.WALLPAPER_FIT_MODE] = normalized }
  }

  suspend fun updateSwipeToReply(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.SWIPE_TO_REPLY] = enabled }
  }

  suspend fun updateConfirmReplyBeforeSending(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.CONFIRM_REPLY] = enabled }
  }

  suspend fun updateUsePdReplyMetadata(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.PD_REPLY_META] = false }
  }

  suspend fun updateIncludePlainTextReplyQuote(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.PLAIN_TEXT_REPLY] = enabled }
  }

  suspend fun updateDeliveryReportsEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.DELIVERY_REPORTS] = enabled }
  }

  suspend fun updateDeliveryDisplayStyle(style: DeliveryDisplayStyle) {
    context.pdDataStore.edit { it[Keys.DELIVERY_DISPLAY_STYLE] = style.id }
  }

  suspend fun updateDeliverySoundAlert(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.DELIVERY_SOUND_ALERT] = enabled }
  }

  suspend fun updateShowDeliveryTimestamp(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.SHOW_DELIVERY_TIMESTAMP] = enabled }
  }

  suspend fun updateNotificationsEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
  }

  suspend fun updateNotificationSoundEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.NOTIFICATION_SOUND_ENABLED] = enabled }
  }

  suspend fun updateNotificationPreview(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.NOTIFICATION_PREVIEW] = enabled }
  }

  suspend fun updateNotificationVibrate(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.NOTIFICATION_VIBRATE] = enabled }
  }

  suspend fun updateSentMessageSound(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.SENT_MESSAGE_SOUND] = enabled }
  }

  suspend fun updateOutgoingHapticEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.OUTGOING_HAPTIC] = enabled }
  }

  suspend fun updateInChatIncomingSound(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.IN_CHAT_INCOMING_SOUND] = enabled }
  }
 
  suspend fun updateMessageToneStyle(style: String) {
    val safeStyle = style.takeIf { it in setOf("soft", "classic", "digital") } ?: "classic"
    context.pdDataStore.edit {
      it[Keys.MESSAGE_TONE_STYLE] = safeStyle
      it[Keys.SENT_TONE_ID] = SentToneOption.fromId(safeStyle).id
      it[Keys.RECEIVED_TONE_ID] = ReceivedToneOption.fromId(safeStyle).id
    }
  }

  suspend fun updateSentTone(toneId: String, customUri: String? = null) {
    val safe = SentToneOption.fromId(toneId)
    context.pdDataStore.edit {
      it[Keys.SENT_TONE_ID] = safe.id
      it[Keys.SENT_TONE_CUSTOM_URI] = ""
    }
  }

  suspend fun restoreDefaultSentTone() {
    context.pdDataStore.edit {
      it[Keys.SENT_TONE_ID] = SentToneOption.DEFAULT.id
      it[Keys.SENT_TONE_CUSTOM_URI] = ""
    }
  }

  suspend fun updateReceivedTone(
    toneId: String,
    customUri: String? = null,
    customLabel: String? = null,
  ) {
    val isCustom = ReceivedToneOption.isCustomStorage(toneId)
    val safeId =
      if (isCustom) ReceivedToneOption.CUSTOM_STORAGE_ID
      else ReceivedToneOption.fromId(toneId).id
    context.pdDataStore.edit {
      it[Keys.RECEIVED_TONE_ID] = safeId
      if (isCustom) {
        if (customUri != null) {
          it[Keys.RECEIVED_TONE_CUSTOM_URI] = customUri
        }
        if (customLabel != null) {
          it[Keys.RECEIVED_TONE_CUSTOM_LABEL] = customLabel
        }
      } else {
        it[Keys.RECEIVED_TONE_CUSTOM_URI] = ""
        it[Keys.RECEIVED_TONE_CUSTOM_LABEL] = ""
      }
    }
  }

  suspend fun updateCustomIncomingSound(uri: String, label: String) {
    context.pdDataStore.edit {
      it[Keys.RECEIVED_TONE_ID] = ReceivedToneOption.CUSTOM_STORAGE_ID
      it[Keys.RECEIVED_TONE_CUSTOM_URI] = uri
      it[Keys.RECEIVED_TONE_CUSTOM_LABEL] = label.trim().ifBlank { "Custom Audio" }
    }
  }

  suspend fun restoreDefaultReceivedTone() {
    context.pdDataStore.edit {
      it[Keys.RECEIVED_TONE_ID] = ReceivedToneOption.DEFAULT.id
      it[Keys.RECEIVED_TONE_CUSTOM_URI] = ""
      it[Keys.RECEIVED_TONE_CUSTOM_LABEL] = ""
    }
  }

  suspend fun updateInChatReceivedTone(
    toneId: String,
    customUri: String? = null,
    customLabel: String? = null,
  ) {
    val isCustom = ReceivedToneOption.isCustomStorage(toneId)
    val safeId =
      if (isCustom) ReceivedToneOption.CUSTOM_STORAGE_ID
      else ReceivedToneOption.fromId(toneId).id
    context.pdDataStore.edit {
      it[Keys.IN_CHAT_RECEIVED_TONE_ID] = safeId
      if (isCustom) {
        if (customUri != null) {
          it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_URI] = customUri
        }
        if (customLabel != null) {
          it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_LABEL] = customLabel
        }
      } else {
        it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_URI] = ""
        it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_LABEL] = ""
      }
    }
  }

  suspend fun updateCustomInChatIncomingSound(uri: String, label: String) {
    context.pdDataStore.edit {
      it[Keys.IN_CHAT_RECEIVED_TONE_ID] = ReceivedToneOption.CUSTOM_STORAGE_ID
      it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_URI] = uri
      it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_LABEL] = label.trim().ifBlank { "Custom Audio" }
    }
  }

  suspend fun restoreDefaultInChatReceivedTone() {
    context.pdDataStore.edit {
      it[Keys.IN_CHAT_RECEIVED_TONE_ID] = ReceivedToneOption.DEFAULT.id
      it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_URI] = ""
      it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_LABEL] = ""
    }
  }

  suspend fun recordRecentReactionEmoji(emoji: String) {
    val clean = emoji.trim()
    if (!com.example.domain.ReactionProtocol.isValidReactionEmoji(clean)) return
    context.pdDataStore.edit { prefs ->
      val existing =
        com.example.domain.ReactionProtocol.parseRecentEmojisCsv(prefs[Keys.RECENT_REACTION_EMOJIS])
      val updated = (listOf(clean) + existing.filterNot { it == clean }).take(12)
      prefs[Keys.RECENT_REACTION_EMOJIS] = updated.joinToString(",")
    }
  }

  suspend fun updateSendReactionsAsSms(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.SEND_REACTIONS_AS_SMS] = enabled }
  }

  suspend fun updateEdgeLightingEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.EDGE_LIGHTING_ENABLED] = enabled }
  }

  suspend fun updateEdgeLightingStyle(style: String) {
    context.pdDataStore.edit { it[Keys.EDGE_LIGHTING_STYLE] = style }
  }

  suspend fun updateEdgeLightingPattern(patternId: String) {
    context.pdDataStore.edit { it[Keys.EDGE_LIGHTING_PATTERN] = patternId }
  }

  suspend fun updateEdgeLightingDuration(durationSec: Int) {
    context.pdDataStore.edit { it[Keys.EDGE_LIGHTING_DURATION_SEC] = durationSec.coerceIn(2, 15) }
  }

  suspend fun updateEdgeLightingSpeed(speed: Float) {
    context.pdDataStore.edit { it[Keys.EDGE_LIGHTING_SPEED] = speed.coerceIn(0.6f, 1.8f) }
  }

  suspend fun updateEdgeLightingIntensity(intensity: Float) {
    context.pdDataStore.edit { it[Keys.EDGE_LIGHTING_INTENSITY] = intensity.coerceIn(0.35f, 1.0f) }
  }

  suspend fun updateCallEdgeLightingEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.CALL_EDGE_LIGHTING_ENABLED] = enabled }
  }

  suspend fun updatePdCallInterfaceEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.PD_CALL_INTERFACE_ENABLED] = enabled }
  }

  suspend fun updateCallCardStyle(styleId: String) {
    context.pdDataStore.edit { it[Keys.CALL_CARD_STYLE_ID] = styleId }
  }

  suspend fun updateCallBackground(backgroundId: String, customPath: String? = null) {
    context.pdDataStore.edit {
      it[Keys.CALL_BACKGROUND_ID] = backgroundId
      if (customPath != null) {
        it[Keys.CALL_CUSTOM_BG_PATH] = customPath
      } else if (backgroundId != "custom") {
        it[Keys.CALL_CUSTOM_BG_PATH] = ""
      }
    }
  }

  suspend fun updatePhoneCustomFontEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.PHONE_CUSTOM_FONT_ENABLED] = enabled }
  }

  suspend fun updatePhoneFontStyle(style: FontStyleOption) {
    context.pdDataStore.edit { it[Keys.PHONE_FONT_STYLE] = style.id }
  }

  suspend fun updatePhoneFontSize(sizeSp: Float) {
    context.pdDataStore.edit { it[Keys.PHONE_FONT_SIZE_SP] = sizeSp.coerceIn(12f, 20f) }
  }

  suspend fun updatePhoneFontWeight(weight: FontWeightOption) {
    context.pdDataStore.edit { it[Keys.PHONE_FONT_WEIGHT] = weight.id }
  }

  suspend fun updatePhoneColors(
    textHex: String? = null,
    keypadDigitHex: String? = null,
    secondaryHex: String? = null,
    dialInputHex: String? = null,
  ) {
    context.pdDataStore.edit {
      if (textHex != null) it[Keys.PHONE_TEXT_COLOR_HEX] = textHex.trim()
      if (keypadDigitHex != null) it[Keys.PHONE_KEYPAD_DIGIT_COLOR_HEX] = keypadDigitHex.trim()
      if (secondaryHex != null) it[Keys.PHONE_SECONDARY_TEXT_COLOR_HEX] = secondaryHex.trim()
      if (dialInputHex != null) it[Keys.PHONE_DIAL_INPUT_COLOR_HEX] = dialInputHex.trim()
    }
  }

  suspend fun resetPhoneTypography() {
    context.pdDataStore.edit {
      it[Keys.PHONE_CUSTOM_FONT_ENABLED] = false
      it[Keys.PHONE_FONT_STYLE] = FontStyleOption.SYSTEM_DEFAULT.id
      it[Keys.PHONE_FONT_SIZE_SP] = 15f
      it[Keys.PHONE_FONT_WEIGHT] = FontWeightOption.REGULAR.id
      it[Keys.PHONE_TEXT_COLOR_HEX] = ""
      it[Keys.PHONE_KEYPAD_DIGIT_COLOR_HEX] = ""
      it[Keys.PHONE_SECONDARY_TEXT_COLOR_HEX] = ""
      it[Keys.PHONE_DIAL_INPUT_COLOR_HEX] = ""
    }
  }

  suspend fun updateOfficialBackendUrl(url: String) {
    context.pdDataStore.edit { it[Keys.OFFICIAL_BACKEND_URL] = url.trim().trimEnd('/') }
  }

  suspend fun updateOfficialSyncEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.OFFICIAL_SYNC_ENABLED] = enabled }
  }

  suspend fun updateOfficialLastSyncMs(timestampMs: Long) {
    context.pdDataStore.edit { it[Keys.OFFICIAL_LAST_SYNC_MS] = timestampMs }
  }

  suspend fun updateOfficialChannelProfile(displayName: String, avatarUrl: String) {
    context.pdDataStore.edit {
      it[Keys.OFFICIAL_CHANNEL_DISPLAY_NAME] =
        displayName.trim().ifBlank { "PD MESSAGES OFFICIAL" }
      it[Keys.OFFICIAL_CHANNEL_AVATAR_URL] = avatarUrl.trim()
    }
  }

  suspend fun updateSkippedUpdateTag(tag: String) {
    context.pdDataStore.edit { it[Keys.SKIPPED_UPDATE_TAG] = tag }
  }

  suspend fun updateLastUpdateCheckMs(timestampMs: Long) {
    context.pdDataStore.edit { it[Keys.LAST_UPDATE_CHECK_MS] = timestampMs }
  }

  suspend fun updateLastNotifiedUpdateTag(tag: String) {
    context.pdDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_TAG] = tag }
  }

  suspend fun updateCachedAvailableReleaseJson(jsonPayload: String) {
    context.pdDataStore.edit { it[Keys.CACHED_AVAILABLE_RELEASE_JSON] = jsonPayload }
  }

  suspend fun updateDefaultSubscriptionId(subId: Int) {
    context.pdDataStore.edit { it[Keys.DEFAULT_SUB_ID] = subId }
  }

  suspend fun updateAutoRetrieveMms(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.AUTO_RETRIEVE_MMS] = enabled }
  }

  suspend fun updateCharacterCounterMode(mode: CharacterCounterMode) {
    context.pdDataStore.edit { it[Keys.CHAR_COUNTER_MODE] = mode.id }
  }

  suspend fun setAppLockPin(pinHash: String, pinSalt: String, enabled: Boolean) {
    context.pdDataStore.edit {
      it[Keys.APP_LOCK_PIN_HASH] = pinHash
      it[Keys.APP_LOCK_PIN_SALT] = pinSalt
      it[Keys.APP_LOCK_ENABLED] = enabled
    }
  }

  suspend fun updateAppLockEnabled(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
  }

  suspend fun updateAppLockBiometrics(enabled: Boolean) {
    context.pdDataStore.edit { it[Keys.APP_LOCK_BIOMETRICS] = enabled }
  }

  suspend fun applyRestoredSettings(restored: UserPreferences) {
    context.pdDataStore.edit {
      it[Keys.THEME_ID] = restored.themeId
      it[Keys.DEFAULT_AVATAR_STYLE] = restored.defaultAvatarStyle.id
      it[Keys.FONT_SIZE_SP] = restored.fontSizeSp
      it[Keys.FONT_STYLE] = restored.fontStyle.id
      it[Keys.FONT_WEIGHT] = restored.fontWeight.id
      it[Keys.BUBBLE_STYLE] = restored.bubbleStyle.id
      it[Keys.BUBBLE_RADIUS_DP] = restored.bubbleCornerRadiusDp
      it[Keys.BUBBLE_SPACING_DP] = restored.bubbleSpacingDp
      it[Keys.WALLPAPER_ID] = restored.wallpaperId
      it[Keys.WALLPAPER_DIM_ALPHA] = restored.wallpaperDimAlpha
      it[Keys.WALLPAPER_FIT_MODE] = restored.wallpaperFitMode
      it[Keys.SWIPE_TO_REPLY] = restored.swipeToReplyEnabled
      it[Keys.CONFIRM_REPLY] = restored.confirmReplyBeforeSending
      it[Keys.PD_REPLY_META] = false
      it[Keys.PLAIN_TEXT_REPLY] = restored.includePlainTextReplyQuote
      it[Keys.DELIVERY_REPORTS] = restored.deliveryReportsEnabled
      it[Keys.DELIVERY_DISPLAY_STYLE] = restored.deliveryDisplayStyle.id
      it[Keys.DELIVERY_SOUND_ALERT] = restored.deliverySoundAlert
      it[Keys.SHOW_DELIVERY_TIMESTAMP] = restored.showDeliveryTimestamp
      it[Keys.NOTIFICATIONS_ENABLED] = restored.notificationsEnabled
      it[Keys.NOTIFICATION_SOUND_ENABLED] = restored.notificationSoundEnabled
      it[Keys.NOTIFICATION_PREVIEW] = restored.notificationShowPreview
      it[Keys.NOTIFICATION_VIBRATE] = restored.notificationVibrate
      it[Keys.SENT_MESSAGE_SOUND] = restored.sentMessageSoundEnabled
      it[Keys.OUTGOING_HAPTIC] = restored.outgoingHapticEnabled
      it[Keys.IN_CHAT_INCOMING_SOUND] = restored.inChatIncomingSoundEnabled
      it[Keys.MESSAGE_TONE_STYLE] = restored.messageToneStyle
      it[Keys.SENT_TONE_ID] = SentToneOption.fromId(restored.sentToneId).id
      it[Keys.SENT_TONE_CUSTOM_URI] = ""
      it[Keys.RECEIVED_TONE_ID] =
        if (ReceivedToneOption.isCustomStorage(restored.receivedToneId)) {
          ReceivedToneOption.CUSTOM_STORAGE_ID
        } else {
          ReceivedToneOption.fromId(restored.receivedToneId).id
        }
      it[Keys.RECEIVED_TONE_CUSTOM_URI] = restored.receivedToneCustomUri
      it[Keys.RECEIVED_TONE_CUSTOM_LABEL] = restored.receivedToneCustomLabel
      it[Keys.IN_CHAT_RECEIVED_TONE_ID] =
        if (ReceivedToneOption.isCustomStorage(restored.inChatReceivedToneId)) {
          ReceivedToneOption.CUSTOM_STORAGE_ID
        } else {
          ReceivedToneOption.fromId(restored.inChatReceivedToneId).id
        }
      it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_URI] = restored.inChatReceivedToneCustomUri
      it[Keys.IN_CHAT_RECEIVED_TONE_CUSTOM_LABEL] = restored.inChatReceivedToneCustomLabel
      it[Keys.RECENT_REACTION_EMOJIS] = restored.recentReactionEmojis
      it[Keys.SEND_REACTIONS_AS_SMS] = restored.sendReactionsAsSms
      it[Keys.EDGE_LIGHTING_ENABLED] = restored.edgeLightingEnabled
      it[Keys.EDGE_LIGHTING_STYLE] = restored.edgeLightingStyle
      it[Keys.AUTO_RETRIEVE_MMS] = restored.autoRetrieveMms
      it[Keys.CHAR_COUNTER_MODE] = restored.characterCounterMode.id
    }
  }

  @androidx.annotation.VisibleForTesting
  internal suspend fun clearForTest() {
    context.pdDataStore.edit { it.clear() }
  }

  @androidx.annotation.VisibleForTesting
  internal suspend fun seedLegacyThemeWithoutMigrationFlagForTest(
    themeId: String,
    mode: ThemeAppearanceMode,
  ) {
    context.pdDataStore.edit {
      it[Keys.THEME_ID] = themeId
      it[Keys.THEME_APPEARANCE_MODE] = mode.id
      it.remove(Keys.THEME_MIGRATION_V131_COMPLETED)
    }
  }
}
