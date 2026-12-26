package com.zailinn.c001apk.wear

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.zailinn.c001apk.core.net.AccountCredentials
import com.zailinn.c001apk.core.protocol.Constants
import com.zailinn.c001apk.core.protocol.DeviceProfile
import com.zailinn.c001apk.core.protocol.ProtocolParams
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.wearDataStore: DataStore<Preferences> by preferencesDataStore(name = "c001apk_wear")

@Serializable
data class WearAccount(
    val uid: String,
    val username: String,
    val token: String,
    val avatar: String = "",
    val level: Int = 0,
    val exp: Int = 0,
    val nextExp: Int = 0,
) {
    fun credentials() = AccountCredentials(uid, username, token)

    val displayName: String
        get() = runCatching { java.net.URLDecoder.decode(username, "UTF-8") }.getOrDefault(username)
}

@Serializable
data class WearFeedSnapshot(
    val id: String,
    val author: String,
    val avatar: String = "",
    val title: String = "",
    val snippet: String = "",
    val pic: String = "",
    val dateline: Long = 0L,
    val savedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class WearFollowItem(
    val id: String,
    val title: String,
    val avatar: String = "",
    val type: String = "user", // "user" or "topic"
)

@Serializable
data class WearSettings(
    val fontScale: Float = 1.0f,
    val fontWeightLevel: Int = 0, // 0=标准, 1=中等, 2=加粗
    val accentIndex: Int = 0, // 0=酷安绿, 1=极客蓝, 2=琥珀橙, 3=星云紫
    val roundPaddingLevel: Int = 1, // 0=紧凑, 1=舒适
    val homeTabs: List<String> = emptyList(), // empty = all visible in default order
    val startTab: String = "Feed",
    val loadImages: Boolean = true,
    val showEmoji: Boolean = true,
    val recordHistory: Boolean = true,
    val refreshOnReturn: Boolean = false,
    val hapticFeedback: Boolean = true,
    val secretFollow: Boolean = false,
    val filterFold: Boolean = true,
    val filterStrict: Boolean = false,
    val captchaMode: String = "embed", // "embed" or "popup"
    val captchaEngine: String = "direct", // "direct" (data URI) or "origin" (coolapk.com extension)
)

@Serializable
data class WearCaptchaLogEntry(
    val time: Long,
    val path: String,
    val outcome: String,
    val rpm: Int = 0,
    val note: String = "",
)

@Serializable
data class WearSavedSession(
    val owner: String = "",
    val sessid: String = "",
)

@Serializable
data class WearProtocolData(
    val versionName: String = Constants.VERSION_NAME,
    val versionCode: String = Constants.VERSION_CODE,
    val apiVersion: String = Constants.API_VERSION,
    val manufacturer: String = "",
    val brand: String = "",
    val model: String = "",
    val buildNumber: String = "",
    val sdkInt: String = "",
    val androidVersion: String = "",
    val userAgent: String = "",
    val xAppDevice: String = "",
    val szlmId: String = "",
    val useDeviceProfile: Boolean = true,
) {
    fun toCore(): ProtocolParams = ProtocolParams(
        versionName = versionName,
        versionCode = versionCode,
        apiVersion = apiVersion,
        manufacturer = manufacturer,
        brand = brand,
        model = model,
        buildNumber = buildNumber,
        sdkInt = sdkInt,
        androidVersion = androidVersion,
        userAgent = userAgent,
        xAppDevice = xAppDevice,
        szlmId = szlmId,
    )

    companion object {
        fun fromCore(p: ProtocolParams, useDevice: Boolean) = WearProtocolData(
            versionName = p.versionName,
            versionCode = p.versionCode,
            apiVersion = p.apiVersion,
            manufacturer = p.manufacturer,
            brand = p.brand,
            model = p.model,
            buildNumber = p.buildNumber,
            sdkInt = p.sdkInt,
            androidVersion = p.androidVersion,
            userAgent = p.userAgent,
            xAppDevice = p.xAppDevice,
            szlmId = p.szlmId,
            useDeviceProfile = useDevice,
        )

        fun localProfile() = DeviceProfile(
            manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "samsung" },
            brand = Build.BRAND.orEmpty().ifBlank { "samsung" },
            model = Build.MODEL.orEmpty().ifBlank { "SM-L310" },
            buildNumber = Build.DISPLAY.orEmpty().ifBlank { "UP1A.231005.007" },
            sdkInt = Build.VERSION.SDK_INT.toString(),
            androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "14" },
        )
    }
}

class WearStorage(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val ACCOUNTS = stringPreferencesKey("accounts")
        val ACTIVE_UID = stringPreferencesKey("active_uid")
        val SAVED_SESSION = stringPreferencesKey("saved_session")
        val PROTOCOL = stringPreferencesKey("protocol")
        val SETTINGS = stringPreferencesKey("settings")
        val FAVORITES = stringPreferencesKey("favorites")
        val HISTORY = stringPreferencesKey("history")
        val SEARCH_HISTORY = stringPreferencesKey("search_history")
        val BLOCKED_UIDS = stringPreferencesKey("blocked_uids")
        val BLOCKED_TOPICS = stringPreferencesKey("blocked_topics")
        val LOCAL_FOLLOWS = stringPreferencesKey("local_follows")
        val INSTALL_TIME = stringPreferencesKey("install_time")
        val CAPTCHA_LOG = stringPreferencesKey("captcha_log")
        val EXT_VERSION = stringPreferencesKey("ext_version")
    }

    suspend fun loadAll(): LoadedWearState {
        val prefs = context.wearDataStore.data.first()
        var installTime = prefs[Keys.INSTALL_TIME].orEmpty()
        if (installTime.isBlank()) {
            installTime = System.currentTimeMillis().toString()
            context.wearDataStore.edit { it[Keys.INSTALL_TIME] = installTime }
        }
        val accounts = decodeList<WearAccount>(prefs[Keys.ACCOUNTS])
        val activeUid = prefs[Keys.ACTIVE_UID].orEmpty()
        val savedSession = decodeObj<WearSavedSession>(prefs[Keys.SAVED_SESSION]) ?: WearSavedSession()
        val storedProtocol = decodeObj<WearProtocolData>(prefs[Keys.PROTOCOL])
        val protocol = when {
            storedProtocol == null -> ProtocolParams.fromProfile(WearProtocolData.localProfile())
            storedProtocol.xAppDevice.isBlank() || storedProtocol.userAgent.isBlank() ->
                ProtocolParams.fromProfile(WearProtocolData.localProfile(), storedProtocol.szlmId)
            else -> storedProtocol.toCore().copy(
                versionName = storedProtocol.versionName.ifBlank { Constants.VERSION_NAME },
                versionCode = storedProtocol.versionCode.ifBlank { Constants.VERSION_CODE },
                apiVersion = storedProtocol.apiVersion.ifBlank { Constants.API_VERSION },
            ).withUserAgent()
        }
        val settings = decodeObj<WearSettings>(prefs[Keys.SETTINGS]) ?: WearSettings()
        return LoadedWearState(
            accounts = accounts,
            activeUid = activeUid,
            savedSession = savedSession,
            protocol = protocol,
            useDeviceProfile = storedProtocol?.useDeviceProfile ?: true,
            settings = settings,
            favorites = decodeList(prefs[Keys.FAVORITES]),
            history = decodeList(prefs[Keys.HISTORY]),
            searchHistory = decodeList(prefs[Keys.SEARCH_HISTORY]),
            blockedUids = decodeList<String>(prefs[Keys.BLOCKED_UIDS]).toSet(),
            blockedTopics = decodeList<String>(prefs[Keys.BLOCKED_TOPICS]).toSet(),
            localFollows = decodeList(prefs[Keys.LOCAL_FOLLOWS]),
            installTime = installTime,
            captchaLogs = decodeList(prefs[Keys.CAPTCHA_LOG]),
            installedExtVersion = prefs[Keys.EXT_VERSION]?.toIntOrNull() ?: 0,
        )
    }

    suspend fun saveAccounts(accounts: List<WearAccount>, activeUid: String) {
        context.wearDataStore.edit {
            it[Keys.ACCOUNTS] = json.encodeToString(accounts)
            it[Keys.ACTIVE_UID] = activeUid
        }
    }

    suspend fun saveSession(session: WearSavedSession) {
        context.wearDataStore.edit { it[Keys.SAVED_SESSION] = json.encodeToString(session) }
    }

    suspend fun saveProtocol(params: ProtocolParams, useDevice: Boolean) {
        context.wearDataStore.edit {
            it[Keys.PROTOCOL] = json.encodeToString(WearProtocolData.fromCore(params, useDevice))
        }
    }

    suspend fun saveSettings(settings: WearSettings) {
        context.wearDataStore.edit { it[Keys.SETTINGS] = json.encodeToString(settings) }
    }

    suspend fun saveFavorites(items: List<WearFeedSnapshot>) {
        context.wearDataStore.edit { it[Keys.FAVORITES] = json.encodeToString(items) }
    }

    suspend fun saveHistory(items: List<WearFeedSnapshot>) {
        context.wearDataStore.edit { it[Keys.HISTORY] = json.encodeToString(items) }
    }

    suspend fun saveSearchHistory(items: List<String>) {
        context.wearDataStore.edit { it[Keys.SEARCH_HISTORY] = json.encodeToString(items) }
    }

    suspend fun saveBlockedUids(uids: Set<String>) {
        context.wearDataStore.edit { it[Keys.BLOCKED_UIDS] = json.encodeToString(uids.toList()) }
    }

    suspend fun saveBlockedTopics(topics: Set<String>) {
        context.wearDataStore.edit { it[Keys.BLOCKED_TOPICS] = json.encodeToString(topics.toList()) }
    }

    suspend fun saveLocalFollows(items: List<WearFollowItem>) {
        context.wearDataStore.edit { it[Keys.LOCAL_FOLLOWS] = json.encodeToString(items) }
    }

    suspend fun saveCaptchaLogs(items: List<WearCaptchaLogEntry>) {
        context.wearDataStore.edit { it[Keys.CAPTCHA_LOG] = json.encodeToString(items) }
    }

    suspend fun saveInstalledExtVersion(version: Int) {
        context.wearDataStore.edit { it[Keys.EXT_VERSION] = version.toString() }
    }

    private inline fun <reified T> decodeObj(raw: String?): T? =
        raw?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() }

    private inline fun <reified T> decodeList(raw: String?): List<T> =
        raw?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString<List<T>>(it) }.getOrNull() }.orEmpty()
}

data class LoadedWearState(
    val accounts: List<WearAccount>,
    val activeUid: String,
    val savedSession: WearSavedSession,
    val protocol: ProtocolParams,
    val useDeviceProfile: Boolean,
    val settings: WearSettings,
    val favorites: List<WearFeedSnapshot>,
    val history: List<WearFeedSnapshot>,
    val searchHistory: List<String>,
    val blockedUids: Set<String>,
    val blockedTopics: Set<String>,
    val localFollows: List<WearFollowItem>,
    val installTime: String,
    val captchaLogs: List<WearCaptchaLogEntry>,
    val installedExtVersion: Int,
)
