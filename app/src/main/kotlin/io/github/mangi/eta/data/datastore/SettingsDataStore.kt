package io.github.mangi.eta.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.mangi.eta.data.model.AppearanceAccentColor
import io.github.mangi.eta.data.model.AppearancePaletteStyle
import io.github.mangi.eta.data.model.AppearanceSettings
import io.github.mangi.eta.data.model.AppearanceThemeMode
import io.github.mangi.eta.data.model.ChatBackgroundSettings
import io.github.mangi.eta.data.model.ChatChromeStyle
import io.github.mangi.eta.data.model.CustomQuickPrompt
import io.github.mangi.eta.data.model.DEFAULT_INTERFACE_SCALE
import io.github.mangi.eta.data.model.EmptyStateSuggestionMode
import io.github.mangi.eta.data.model.StartupConversationMode
import io.github.mangi.eta.data.model.AssistantOverlaySettings
import io.github.mangi.eta.data.model.ConversationTitleSettings
import io.github.mangi.eta.data.model.DEFAULT_APPEARANCE_DENSITY_SCALE
import io.github.mangi.eta.data.model.ImageGenSettings
import io.github.mangi.eta.data.model.SpeechSettings
import io.github.mangi.eta.data.model.SubagentSettings
import io.github.mangi.eta.data.model.WebToolsSettings
import io.github.mangi.eta.data.model.normalizeAppearanceDensityScale
import kotlinx.serialization.json.Json
import io.github.mangi.eta.data.model.Settings
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

internal object SettingsDataStore {
    private val SPEECH_SETTINGS = stringPreferencesKey("speech_settings_v1")
    private val WEB_TOOLS_SETTINGS = stringPreferencesKey("web_tools_settings_v1")
    private val IMAGE_GEN_SETTINGS = stringPreferencesKey("image_gen_settings_v1")
    private val SUBAGENT_SETTINGS = stringPreferencesKey("subagent_settings_v1")
    private val CONVERSATION_TITLE_SETTINGS = stringPreferencesKey("conversation_title_settings_v1")
    private val ASSISTANT_OVERLAY_SETTINGS = stringPreferencesKey("assistant_overlay_settings_v1")
    private val speechJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    fun speechSettingsFlow(): Flow<SpeechSettings> {
        ensureInitialized()
        return dataStore.data.map { prefs ->
            prefs[SPEECH_SETTINGS]?.let { speechJson.decodeFromString<SpeechSettings>(it) }
                ?: SpeechSettings()
        }
    }

    suspend fun speechSettings() = speechSettingsFlow().first()

    suspend fun setSpeechSettings(settings: SpeechSettings) {
        ensureInitialized()
        dataStore.edit { it[SPEECH_SETTINGS] = speechJson.encodeToString(settings) }
    }

    fun webToolsSettingsFlow(): Flow<WebToolsSettings> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) emit(emptyPreferences()) else throw cause
            }
            .map { prefs ->
                prefs[WEB_TOOLS_SETTINGS]?.let { raw ->
                    runCatching { speechJson.decodeFromString<WebToolsSettings>(raw) }.getOrNull()
                } ?: WebToolsSettings()
            }
    }

    suspend fun webToolsSettings(): WebToolsSettings = webToolsSettingsFlow().first()

    suspend fun setWebToolsSettings(settings: WebToolsSettings) {
        ensureInitialized()
        dataStore.edit { it[WEB_TOOLS_SETTINGS] = speechJson.encodeToString(settings) }
    }

    fun imageGenSettingsFlow(): Flow<ImageGenSettings> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) emit(emptyPreferences()) else throw cause
            }
            .map { prefs ->
                prefs[IMAGE_GEN_SETTINGS]?.let { raw ->
                    runCatching { speechJson.decodeFromString<ImageGenSettings>(raw) }.getOrNull()
                } ?: ImageGenSettings()
            }
    }

    suspend fun imageGenSettings(): ImageGenSettings = imageGenSettingsFlow().first()

    suspend fun setImageGenSettings(settings: ImageGenSettings) {
        ensureInitialized()
        dataStore.edit { it[IMAGE_GEN_SETTINGS] = speechJson.encodeToString(settings) }
    }

    fun subagentSettingsFlow(): Flow<SubagentSettings> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) emit(emptyPreferences()) else throw cause
            }
            .map { prefs ->
                prefs[SUBAGENT_SETTINGS]?.let { raw ->
                    runCatching { speechJson.decodeFromString<SubagentSettings>(raw) }.getOrNull()
                } ?: SubagentSettings()
            }
    }

    suspend fun subagentSettings(): SubagentSettings = subagentSettingsFlow().first()

    suspend fun setSubagentSettings(settings: SubagentSettings) {
        ensureInitialized()
        dataStore.edit { it[SUBAGENT_SETTINGS] = speechJson.encodeToString(settings) }
    }

    fun conversationTitleSettingsFlow(): Flow<ConversationTitleSettings> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) emit(emptyPreferences()) else throw cause
            }
            .map { prefs ->
                prefs[CONVERSATION_TITLE_SETTINGS]?.let { raw ->
                    runCatching { speechJson.decodeFromString<ConversationTitleSettings>(raw) }.getOrNull()
                } ?: ConversationTitleSettings()
            }
    }

    suspend fun conversationTitleSettings(): ConversationTitleSettings = conversationTitleSettingsFlow().first()

    suspend fun setConversationTitleSettings(settings: ConversationTitleSettings) {
        ensureInitialized()
        dataStore.edit { it[CONVERSATION_TITLE_SETTINGS] = speechJson.encodeToString(settings) }
    }

    fun assistantOverlaySettingsFlow(): Flow<AssistantOverlaySettings> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) emit(emptyPreferences()) else throw cause
            }
            .map { prefs ->
                prefs[ASSISTANT_OVERLAY_SETTINGS]?.let { raw ->
                    runCatching { speechJson.decodeFromString<AssistantOverlaySettings>(raw) }.getOrNull()
                } ?: AssistantOverlaySettings()
            }
    }

    suspend fun assistantOverlaySettings(): AssistantOverlaySettings = assistantOverlaySettingsFlow().first()

    suspend fun setAssistantOverlaySettings(settings: AssistantOverlaySettings) {
        ensureInitialized()
        dataStore.edit { it[ASSISTANT_OVERLAY_SETTINGS] = speechJson.encodeToString(settings) }
    }

    private const val STORE_NAME = "eta_settings"

    private val SELECTED_PROVIDER_ID = stringPreferencesKey("selected_provider_id")
    private val SELECTED_MODEL_ID = stringPreferencesKey("selected_model_id")
    private val OFFICIAL_MODEL_CATALOG_REVISION = intPreferencesKey("official_model_catalog_revision")
    private val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
    private val STARTUP_CONVERSATION_MODE = stringPreferencesKey("startup_conversation_mode")
    private val LINUX_DISTRIBUTION = stringPreferencesKey("linux_distribution")
    private val APPEARANCE_THEME_MODE = stringPreferencesKey("appearance_theme_mode")
    private val APPEARANCE_MONET_ENABLED = booleanPreferencesKey("appearance_monet_enabled")
    private val APPEARANCE_PALETTE_STYLE = stringPreferencesKey("appearance_palette_style")
    private val APPEARANCE_ACCENT_COLOR = stringPreferencesKey("appearance_accent_color")
    private val APPEARANCE_PURE_BLACK_ENABLED = booleanPreferencesKey("appearance_pure_black_enabled")
    private val APPEARANCE_PROGRESSIVE_BLUR_ENABLED =
        booleanPreferencesKey("appearance_progressive_blur_enabled")
    private val APPEARANCE_SWIPE_DISMISS_ENABLED =
        booleanPreferencesKey("appearance_swipe_dismiss_enabled")
    private val APPEARANCE_PREDICTIVE_BACK_ENABLED =
        booleanPreferencesKey("appearance_predictive_back_enabled")
    private val APPEARANCE_DENSITY_SCALE =
        floatPreferencesKey("appearance_density_scale")
    private val APPEARANCE_SHOW_MESSAGE_TIMESTAMP =
        booleanPreferencesKey("appearance_show_message_timestamp")
    private val APPEARANCE_ENTER_TO_SEND_ENABLED =
        booleanPreferencesKey("appearance_enter_to_send_enabled")
    private val APPEARANCE_INTERFACE_SCALE =
        floatPreferencesKey("appearance_interface_scale")
    private val APPEARANCE_CHAT_CHROME_STYLE =
        stringPreferencesKey("appearance_chat_chrome_style")
    private val APPEARANCE_CHAT_BACKGROUND_JSON =
        stringPreferencesKey("appearance_chat_background_json")
    private val APPEARANCE_STARTUP_CONVERSATION_MODE =
        stringPreferencesKey("appearance_startup_conversation_mode")
    private val APPEARANCE_EMPTY_SUGGESTION_MODE =
        stringPreferencesKey("appearance_empty_suggestion_mode")
    private val APPEARANCE_HIDE_EMPTY_GREETING =
        booleanPreferencesKey("appearance_hide_empty_greeting")
    private val APPEARANCE_CUSTOM_QUICK_PROMPTS_JSON =
        stringPreferencesKey("appearance_custom_quick_prompts_json")
    private val APPEARANCE_APP_ICON_ID =
        stringPreferencesKey("appearance_app_icon_id")
    private val APPEARANCE_DAILY_TOKEN_BUDGET =
        longPreferencesKey("appearance_daily_token_budget")
    private const val SELECTED_MODEL_BY_PROVIDER_PREFIX = "selected_model_id_by_provider."

    private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = STORE_NAME)

    @Volatile
    private lateinit var dataStore: DataStore<Preferences>

    @Volatile
    private var cachedSettings: Settings? = null

    fun init(context: Context) {
        if (!::dataStore.isInitialized) {
            dataStore = context.applicationContext.dataStore
        }
    }

    fun cachedSettingsOrNull(): Settings? = cachedSettings

    fun settingsFlow(): Flow<Settings> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw cause
                }
            }
            .map { preferences -> preferences.toSettings().also { cachedSettings = it } }
    }

    suspend fun settings(): Settings = settingsFlow().first()

    fun startupConversationModeOrDefault(): StartupConversationMode {
        cachedSettings?.let { return it.startupConversationMode }
        if (!::dataStore.isInitialized) return StartupConversationMode.NEW_CONVERSATION
        return runBlocking(Dispatchers.IO) {
            runCatching { settings().startupConversationMode }
                .getOrDefault(StartupConversationMode.NEW_CONVERSATION)
        }
    }

    suspend fun officialModelCatalogRevision(): Int {
        ensureInitialized()
        return dataStore.data.first()[OFFICIAL_MODEL_CATALOG_REVISION] ?: 0
    }

    suspend fun setOfficialModelCatalogRevision(revision: Int) {
        ensureInitialized()
        dataStore.edit { preferences ->
            preferences[OFFICIAL_MODEL_CATALOG_REVISION] = revision
        }
    }

    suspend fun updateSettings(transform: (Settings) -> Settings) {
        ensureInitialized()
        dataStore.edit { prefs ->
            val current = prefs.toSettings()
            val transformed = transform(current)
            // 启动会话策略以上游 Settings.startupConversationMode 为权威；Flat 外观页只改
            // appearance 镜像字段时，以该次修改为准并回写权威字段，避免两个入口互相覆盖。
            val startupMode = if (
                transformed.startupConversationMode == current.startupConversationMode &&
                transformed.appearance.startupConversationMode != current.appearance.startupConversationMode
            ) {
                transformed.appearance.startupConversationMode
            } else {
                transformed.startupConversationMode
            }
            val updated = transformed.copy(
                startupConversationMode = startupMode,
                appearance = transformed.appearance.copy(startupConversationMode = startupMode),
            )
            prefs.putOrRemove(SELECTED_PROVIDER_ID, updated.selectedProviderId)
            prefs.putOrRemove(SELECTED_MODEL_ID, updated.selectedModelId)
            prefs[MEMORY_ENABLED] = updated.memoryEnabled
            prefs[STARTUP_CONVERSATION_MODE] = updated.startupConversationMode.persistedValue
            prefs.putAppearance(updated.appearance)
        }
    }

    fun selectedProviderIdFlow(): Flow<String?> =
        settingsFlow().map { it.selectedProviderId }

    fun selectedModelIdFlow(): Flow<String?> =
        settingsFlow().map { it.selectedModelId }

    suspend fun selectedModelIdForProvider(providerId: String): String? {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw cause
                }
            }
            .map { prefs -> prefs[selectedModelByProviderKey(providerId)] }
            .first()
    }

    fun memoryEnabledFlow(): Flow<Boolean> =
        settingsFlow().map { it.memoryEnabled }

    fun startupConversationModeFlow(): Flow<StartupConversationMode> =
        settingsFlow().map { it.startupConversationMode }

    fun linuxDistributionFlow(): Flow<String?> {
        ensureInitialized()
        return dataStore.data
            .catch { cause ->
                if (cause is IOException) emit(emptyPreferences()) else throw cause
            }
            .map { preferences -> preferences[LINUX_DISTRIBUTION] }
    }

    fun linuxBackendFlow(distribution: String): Flow<String?> {
        ensureInitialized()
        return dataStore.data.catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }.map { it[stringPreferencesKey("linux_backend.$distribution")] }
    }

    suspend fun setLinuxBackend(distribution: String, backend: String?) {
        ensureInitialized()
        dataStore.edit { preferences ->
            val key = stringPreferencesKey("linux_backend.$distribution")
            if (backend == null) preferences.remove(key) else preferences[key] = backend
        }
    }

    fun appearanceSettingsFlow(): Flow<AppearanceSettings> =
        settingsFlow().map { it.appearance }

    suspend fun setSelectedProviderId(id: String?) {
        updateSettings { it.copy(selectedProviderId = id) }
    }

    suspend fun setSelectedModelId(id: String?) {
        updateSettings { it.copy(selectedModelId = id) }
    }

    suspend fun setSelection(providerId: String?, modelId: String?) {
        ensureInitialized()
        dataStore.edit { prefs ->
            val previousProviderId = prefs[SELECTED_PROVIDER_ID]
            val previousModelId = prefs[SELECTED_MODEL_ID]
            if (previousProviderId != null && previousModelId != null) {
                prefs[selectedModelByProviderKey(previousProviderId)] = previousModelId
            }

            prefs.putOrRemove(SELECTED_PROVIDER_ID, providerId)
            prefs.putOrRemove(SELECTED_MODEL_ID, modelId)
            if (providerId != null && modelId != null) {
                prefs[selectedModelByProviderKey(providerId)] = modelId
            }
        }
    }

    suspend fun clearSelectedModelIdForProvider(providerId: String) {
        ensureInitialized()
        dataStore.edit { prefs ->
            prefs.remove(selectedModelByProviderKey(providerId))
        }
    }

    suspend fun setMemoryEnabled(enabled: Boolean) {
        updateSettings { it.copy(memoryEnabled = enabled) }
    }

    suspend fun setStartupConversationMode(mode: StartupConversationMode) {
        updateSettings { it.copy(startupConversationMode = mode) }
    }

    suspend fun setLinuxDistribution(value: String?) {
        ensureInitialized()
        dataStore.edit { preferences -> preferences.putOrRemove(LINUX_DISTRIBUTION, value) }
    }

    suspend fun setAppearanceSettings(settings: AppearanceSettings) {
        updateSettings { it.copy(appearance = settings.normalized()) }
    }

    suspend fun updateAppearanceSettings(transform: (AppearanceSettings) -> AppearanceSettings) {
        updateSettings { settings ->
            settings.copy(appearance = transform(settings.appearance).normalized())
        }
    }

    private fun ensureInitialized() {
        check(::dataStore.isInitialized) {
            "SettingsDataStore.init(context) must be called in Application.onCreate()"
        }
    }

    private fun selectedModelByProviderKey(providerId: String): Preferences.Key<String> =
        stringPreferencesKey("$SELECTED_MODEL_BY_PROVIDER_PREFIX$providerId")

    private fun MutablePreferences.putOrRemove(key: Preferences.Key<String>, value: String?) {
        if (value.isNullOrBlank()) {
            remove(key)
        } else {
            this[key] = value
        }
    }

    private fun Preferences.toSettings(): Settings {
        // 权威键缺失时回落 Flat 旧外观键：其 "last_conversation" 等价上游 RESUME_LAST。
        val startupMode = this[STARTUP_CONVERSATION_MODE]?.let {
            StartupConversationMode.fromPersistedValue(it)
        } ?: when (this[APPEARANCE_STARTUP_CONVERSATION_MODE]) {
            "last_conversation", StartupConversationMode.RESUME_LAST.persistedValue ->
                StartupConversationMode.RESUME_LAST
            "new_conversation" -> StartupConversationMode.NEW_CONVERSATION
            else -> StartupConversationMode.NEW_CONVERSATION
        }
        return Settings(
            selectedProviderId = this[SELECTED_PROVIDER_ID],
            selectedModelId = this[SELECTED_MODEL_ID],
            memoryEnabled = this[MEMORY_ENABLED] ?: true,
            startupConversationMode = startupMode,
            appearance = AppearanceSettings(
                themeMode = AppearanceThemeMode.fromPersistedValue(this[APPEARANCE_THEME_MODE]),
                monetEnabled = this[APPEARANCE_MONET_ENABLED] ?: false,
                paletteStyle = AppearancePaletteStyle.fromPersistedValue(this[APPEARANCE_PALETTE_STYLE]),
                accentColor = AppearanceAccentColor.fromPersistedValue(this[APPEARANCE_ACCENT_COLOR]),
                pureBlackEnabled = this[APPEARANCE_PURE_BLACK_ENABLED] ?: false,
                progressiveBlurEnabled = this[APPEARANCE_PROGRESSIVE_BLUR_ENABLED] ?: true,
                swipeDismissEnabled = this[APPEARANCE_SWIPE_DISMISS_ENABLED] ?: true,
                predictiveBackEnabled = this[APPEARANCE_PREDICTIVE_BACK_ENABLED] ?: true,
                densityScale = normalizeAppearanceDensityScale(
                    this[APPEARANCE_DENSITY_SCALE] ?: DEFAULT_APPEARANCE_DENSITY_SCALE,
                ),
                showMessageTimestamp = this[APPEARANCE_SHOW_MESSAGE_TIMESTAMP] ?: false,
                enterToSendEnabled = this[APPEARANCE_ENTER_TO_SEND_ENABLED] ?: false,
                interfaceScale = this[APPEARANCE_INTERFACE_SCALE] ?: DEFAULT_INTERFACE_SCALE,
                chatChromeStyle = ChatChromeStyle.fromPersistedValue(this[APPEARANCE_CHAT_CHROME_STYLE]),
                chatBackground = this[APPEARANCE_CHAT_BACKGROUND_JSON]?.let { raw ->
                    runCatching { speechJson.decodeFromString<ChatBackgroundSettings>(raw) }.getOrNull()
                } ?: ChatBackgroundSettings(),
                startupConversationMode = startupMode,
                emptyStateSuggestionMode = EmptyStateSuggestionMode.fromPersistedValue(
                    this[APPEARANCE_EMPTY_SUGGESTION_MODE],
                ),
                hideEmptyStateGreeting = this[APPEARANCE_HIDE_EMPTY_GREETING] ?: false,
                customQuickPrompts = this[APPEARANCE_CUSTOM_QUICK_PROMPTS_JSON]?.let { raw ->
                    runCatching { speechJson.decodeFromString<List<CustomQuickPrompt>>(raw) }.getOrNull()
                } ?: emptyList(),
                appIconId = this[APPEARANCE_APP_ICON_ID]?.takeIf { it.isNotBlank() } ?: "default",
                dailyTokenBudget = (this[APPEARANCE_DAILY_TOKEN_BUDGET] ?: 0L).coerceAtLeast(0L),
            ).normalized(),
        )
    }

    private fun MutablePreferences.putAppearance(settings: AppearanceSettings) {
        val normalized = settings.normalized()
        this[APPEARANCE_THEME_MODE] = normalized.themeMode.persistedValue
        this[APPEARANCE_MONET_ENABLED] = normalized.monetEnabled
        this[APPEARANCE_PALETTE_STYLE] = normalized.paletteStyle.persistedValue
        this[APPEARANCE_ACCENT_COLOR] = normalized.accentColor.persistedValue
        this[APPEARANCE_PURE_BLACK_ENABLED] = normalized.pureBlackEnabled
        this[APPEARANCE_PROGRESSIVE_BLUR_ENABLED] = normalized.progressiveBlurEnabled
        this[APPEARANCE_SWIPE_DISMISS_ENABLED] = normalized.swipeDismissEnabled
        this[APPEARANCE_PREDICTIVE_BACK_ENABLED] = normalized.predictiveBackEnabled
        this[APPEARANCE_DENSITY_SCALE] = normalizeAppearanceDensityScale(normalized.densityScale)
        this[APPEARANCE_SHOW_MESSAGE_TIMESTAMP] = normalized.showMessageTimestamp
        this[APPEARANCE_ENTER_TO_SEND_ENABLED] = normalized.enterToSendEnabled
        this[APPEARANCE_INTERFACE_SCALE] = normalized.interfaceScale
        this[APPEARANCE_CHAT_CHROME_STYLE] = normalized.chatChromeStyle.persistedValue
        this[APPEARANCE_CHAT_BACKGROUND_JSON] = speechJson.encodeToString(normalized.chatBackground)
        this[APPEARANCE_STARTUP_CONVERSATION_MODE] = normalized.startupConversationMode.persistedValue
        this[APPEARANCE_EMPTY_SUGGESTION_MODE] = normalized.emptyStateSuggestionMode.persistedValue
        this[APPEARANCE_HIDE_EMPTY_GREETING] = normalized.hideEmptyStateGreeting
        this[APPEARANCE_CUSTOM_QUICK_PROMPTS_JSON] = speechJson.encodeToString(normalized.customQuickPrompts)
        this[APPEARANCE_APP_ICON_ID] = normalized.appIconId
        this[APPEARANCE_DAILY_TOKEN_BUDGET] = normalized.dailyTokenBudget
    }
}
