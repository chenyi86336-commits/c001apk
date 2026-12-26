package com.zailinn.c001apk.wear

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.zailinn.c001apk.core.model.ContentFilter
import com.zailinn.c001apk.core.model.Datum
import com.zailinn.c001apk.core.net.AccountCredentials
import com.zailinn.c001apk.core.net.ApiFailure
import com.zailinn.c001apk.core.net.ApiFailureEvents
import com.zailinn.c001apk.core.net.CoolapkClient
import com.zailinn.c001apk.core.net.CoolapkHeaders
import com.zailinn.c001apk.core.net.CoolapkRepository
import com.zailinn.c001apk.core.net.HttpsUpgrade
import com.zailinn.c001apk.core.net.SessionState
import com.zailinn.c001apk.core.net.readApiObject
import com.zailinn.c001apk.core.protocol.OfficialDeviceIdentity
import com.zailinn.c001apk.core.protocol.ProtocolParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient

/**
 * Process-wide dependencies for the standalone Wear OS client.
 * Zero android.webkit.* references so Galaxy Watch 7 (no System WebView) never crashes.
 */
class WearContainer(private val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val storage = WearStorage(context)
    val session = SessionState()
    val captcha = WearCaptchaCoordinator()

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _accounts = MutableStateFlow<List<WearAccount>>(emptyList())
    val accounts: StateFlow<List<WearAccount>> = _accounts.asStateFlow()

    private val _activeAccount = MutableStateFlow<WearAccount?>(null)
    val activeAccount: StateFlow<WearAccount?> = _activeAccount.asStateFlow()

    private val _sessionGeneration = MutableStateFlow(0)
    val sessionGeneration: StateFlow<Int> = _sessionGeneration.asStateFlow()

    private val _sessidPresent = MutableStateFlow(false)
    val sessidPresent: StateFlow<Boolean> = _sessidPresent.asStateFlow()

    private val _protocol = MutableStateFlow(ProtocolParams.fromProfile(WearProtocolData.localProfile()))
    val protocol: StateFlow<ProtocolParams> = _protocol.asStateFlow()

    private val _useDeviceProfile = MutableStateFlow(true)
    val useDeviceProfile: StateFlow<Boolean> = _useDeviceProfile.asStateFlow()

    private val _deviceRejected = MutableStateFlow(false)
    val deviceRejected: StateFlow<Boolean> = _deviceRejected.asStateFlow()

    private val _settings = MutableStateFlow(WearSettings())
    val settings: StateFlow<WearSettings> = _settings.asStateFlow()

    private val _favorites = MutableStateFlow<List<WearFeedSnapshot>>(emptyList())
    val favorites: StateFlow<List<WearFeedSnapshot>> = _favorites.asStateFlow()

    private val _history = MutableStateFlow<List<WearFeedSnapshot>>(emptyList())
    val history: StateFlow<List<WearFeedSnapshot>> = _history.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _blockedUids = MutableStateFlow<Set<String>>(emptySet())
    val blockedUids: StateFlow<Set<String>> = _blockedUids.asStateFlow()

    private val _blockedTopics = MutableStateFlow<Set<String>>(emptySet())
    val blockedTopics: StateFlow<Set<String>> = _blockedTopics.asStateFlow()

    private val _localFollows = MutableStateFlow<List<WearFollowItem>>(emptyList())
    val localFollows: StateFlow<List<WearFollowItem>> = _localFollows.asStateFlow()

    val retained = WearRetainedStore(scope)

    private val _captchaLogs = MutableStateFlow<List<WearCaptchaLogEntry>>(emptyList())
    val captchaLogs: StateFlow<List<WearCaptchaLogEntry>> = _captchaLogs.asStateFlow()

    var installedExtVersion: Int = 0
        private set

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _unreadTotal = MutableStateFlow(0)
    val unreadTotal: StateFlow<Int> = _unreadTotal.asStateFlow()

    private val baseHttp = OkHttpClient.Builder()
        .addInterceptor(HttpsUpgrade)
        .followSslRedirects(false)
        .build()

    /** Images receive client UA but never API credentials. */
    val imageHttp: OkHttpClient = baseHttp.newBuilder()
        .addInterceptor(HttpsUpgrade.Redirects)
        .addInterceptor { chain ->
            val ua = _protocol.value.userAgent
            chain.proceed(
                if (ua.isEmpty()) chain.request()
                else chain.request().newBuilder().header("User-Agent", ua).build(),
            )
        }
        .build()

    val client = CoolapkClient(
        session = session,
        headers = CoolapkHeaders(
            session = session,
            protocol = { _protocol.value },
            darkMode = { true },
        ),
        baseClient = baseHttp,
    ).apply {
        captchaVerifier = captcha::verify
    }

    val repository = CoolapkRepository(client) {
        ContentFilter(
            blockedUsers = _blockedUids.value,
            blockedTopics = _blockedTopics.value.map { com.zailinn.c001apk.core.model.TopicRule(it) },
            fold = _settings.value.filterFold,
        )
    }

    private fun sessionOwner(): String =
        "${session.account?.uid.orEmpty()}|${_protocol.value.deviceId.orEmpty()}"

    var installTime: String = ""
        private set

    init {
        val initial = runBlocking { storage.loadAll() }
        installTime = initial.installTime
        installedExtVersion = initial.installedExtVersion
        _captchaLogs.value = initial.captchaLogs
        _accounts.value = initial.accounts
        _protocol.value = initial.protocol
        _useDeviceProfile.value = initial.useDeviceProfile
        _settings.value = initial.settings
        _favorites.value = initial.favorites
        _history.value = initial.history
        _searchHistory.value = initial.searchHistory
        _blockedUids.value = initial.blockedUids
        _blockedTopics.value = initial.blockedTopics
        _localFollows.value = initial.localFollows

        val active = initial.accounts.firstOrNull { it.uid == initial.activeUid }
        if (active != null) {
            _activeAccount.value = active
            session.activate(active.credentials(), notify = false)
        }
        // Restore persisted SESSID so passed Yidun verifications survive process death.
        if (initial.savedSession.owner == sessionOwner() && initial.savedSession.sessid.startsWith("SESSID=")) {
            session.sessid = initial.savedSession.sessid
            _sessidPresent.value = true
        }
        session.onSessidChanged = { value ->
            _sessidPresent.value = value.startsWith("SESSID=")
            val owner = sessionOwner()
            scope.launch {
                storage.saveSession(WearSavedSession(owner = owner, sessid = value))
            }
        }
        client.captchaListener = { event ->
            recordCaptchaLog(
                WearCaptchaLogEntry(
                    time = event.time,
                    path = event.path,
                    outcome = event.outcome,
                    rpm = event.stats?.inLastMinute ?: 0,
                ),
            )
        }
        ApiFailureEvents.onDeviceRejected = {
            if (_protocol.value.szlmId.isNotEmpty()) _deviceRejected.value = true
        }
        _ready.value = true
        if (active != null) scope.launch { refreshUnreadCount() }
    }

    fun toast(message: String) {
        if (message.isBlank()) return
        _toastMessage.value = message
        mainHandler.post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    suspend fun saveLogin(uid: String, username: String, token: String, avatar: String = "") {
        val encodedName = AccountCredentials.parseCookie("uid=$uid; username=$username; token=$token")?.username ?: username
        val existing = _accounts.value.firstOrNull { it.uid == uid }
        val account = WearAccount(
            uid = uid,
            username = encodedName,
            token = token,
            avatar = avatar.ifBlank { existing?.avatar.orEmpty() },
            level = existing?.level ?: 0,
            exp = existing?.exp ?: 0,
            nextExp = existing?.nextExp ?: 0,
        )
        val updated = listOf(account) + _accounts.value.filter { it.uid != uid }
        _accounts.value = updated
        _activeAccount.value = account
        session.activate(account.credentials(), notify = true)
        _sessionGeneration.value = session.generation
        retained.clearSessionScoped()
        storage.saveAccounts(updated, uid)
        storage.saveSession(WearSavedSession())
        _sessidPresent.value = false
        scope.launch { refreshUnreadCount() }
    }

    /** Validates pasted Cookie with Coolapk server before saving it locally. */
    suspend fun loginWithCookie(text: String): String? {
        val parsed = AccountCredentials.parseCookie(text)
            ?: return "Cookie 缺少有效的 uid、username 或 token"
        return try {
            val data = readApiObject(repository.checkLoginInfo(parsed))["data"] as? JsonObject
            if ((data?.get("uid") as? JsonPrimitive)?.content != parsed.uid) {
                "Cookie 已失效或被服务器拒绝"
            } else {
                val token = (data["token"] as? JsonPrimitive)?.content?.takeIf { it.isNotEmpty() } ?: parsed.token
                val avatar = (data["userAvatar"] as? JsonPrimitive)?.content.orEmpty()
                saveLogin(parsed.uid, parsed.username, token, avatar)
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ApiFailure.from(e).message
        }
    }

    suspend fun switchAccount(uid: String) {
        val target = _accounts.value.firstOrNull { it.uid == uid } ?: return
        _activeAccount.value = target
        session.activate(target.credentials(), notify = true)
        _sessionGeneration.value = session.generation
        retained.clearSessionScoped()
        storage.saveAccounts(_accounts.value, uid)
        storage.saveSession(WearSavedSession())
        _sessidPresent.value = false
        refreshUnreadCount()
    }

    suspend fun removeAccount(uid: String) {
        val updated = _accounts.value.filter { it.uid != uid }
        _accounts.value = updated
        if (_activeAccount.value?.uid == uid) {
            val next = updated.firstOrNull()
            _activeAccount.value = next
            session.activate(next?.credentials(), notify = true)
            _sessionGeneration.value = session.generation
            retained.clearSessionScoped()
            storage.saveAccounts(updated, next?.uid.orEmpty())
            storage.saveSession(WearSavedSession())
            _sessidPresent.value = false
            _unreadTotal.value = 0
        } else {
            storage.saveAccounts(updated, _activeAccount.value?.uid.orEmpty())
        }
    }

    suspend fun logout() {
        _activeAccount.value = null
        session.activate(null, notify = true)
        _sessionGeneration.value = session.generation
        retained.clearSessionScoped()
        storage.saveAccounts(_accounts.value, "")
        storage.saveSession(WearSavedSession())
        _sessidPresent.value = false
        _unreadTotal.value = 0
    }

    suspend fun updateAccountProfile(data: Datum) {
        val current = _activeAccount.value ?: return
        if (data.uid != current.uid) return
        val updated = current.copy(
            avatar = data.userAvatar.orEmpty().ifBlank { current.avatar },
            level = data.int("level") ?: current.level,
            exp = data.int("experience") ?: current.exp,
            nextExp = data.int("next_level_experience") ?: current.nextExp,
        )
        _activeAccount.value = updated
        val all = _accounts.value.map { if (it.uid == updated.uid) updated else it }
        _accounts.value = all
        storage.saveAccounts(all, updated.uid)
    }

    suspend fun refreshUnreadCount() {
        if (!session.isLogin) {
            _unreadTotal.value = 0
            return
        }
        val gen = session.generation
        runCatching {
            val data = (readApiObject(repository.checkCount())["data"] as? JsonObject)?.let(::Datum) ?: return
            if (gen != session.generation) return
            val total = listOf("atme", "atcommentme", "feedlike", "contacts_follow", "message")
                .sumOf { (data.int(it) ?: 0).coerceAtLeast(0) }
            _unreadTotal.value = total
        }
    }

    /** Clears stored SESSID and forces fresh captcha verification next time user unlocks replies. */
    suspend fun resetCaptchaSession() {
        session.sessid = ""
        _sessidPresent.value = false
        storage.saveSession(WearSavedSession())
        toast("已重置验证会话")
    }

    suspend fun importSzlmId(raw: String): String? {
        return try {
            val id = OfficialDeviceIdentity.parseInput(raw)
            val updated = _protocol.value.copy(szlmId = id).withProfile(WearProtocolData.localProfile())
            _protocol.value = updated
            _useDeviceProfile.value = true
            _deviceRejected.value = false
            session.sessid = ""
            storage.saveProtocol(updated, true)
            storage.saveSession(WearSavedSession())
            null
        } catch (e: IllegalArgumentException) {
            e.message ?: "无法识别数盟 ID"
        }
    }

    suspend fun clearSzlmId() {
        val updated = _protocol.value.copy(szlmId = "").withDevice(newId = true)
        _protocol.value = updated
        _deviceRejected.value = false
        session.sessid = ""
        storage.saveProtocol(updated, _useDeviceProfile.value)
        storage.saveSession(WearSavedSession())
        toast("已清除数盟 ID")
    }

    suspend fun regenerateProtocolDevice() {
        if (_protocol.value.szlmId.isNotEmpty()) {
            toast("已导入数盟 ID 时不能随机更换机型，请先清除")
            return
        }
        val currentProfile = _protocol.value.profile
        var updated: ProtocolParams
        do {
            updated = ProtocolParams.generate()
        } while (updated.profile == currentProfile)
        _protocol.value = updated
        _useDeviceProfile.value = false
        _deviceRejected.value = false
        session.sessid = ""
        storage.saveProtocol(updated, false)
        storage.saveSession(WearSavedSession())
        toast("已切换为 ${updated.model}")
    }

    suspend fun useLocalDeviceProfile() {
        val updated = ProtocolParams.fromProfile(WearProtocolData.localProfile(), szlmId = _protocol.value.szlmId)
        _protocol.value = updated
        _useDeviceProfile.value = true
        _deviceRejected.value = false
        session.sessid = ""
        storage.saveProtocol(updated, true)
        storage.saveSession(WearSavedSession())
        toast("已恢复本机参数")
    }

    suspend fun updateProtocol(transform: (ProtocolParams) -> ProtocolParams, markGenerated: Boolean = false) {
        val next = transform(_protocol.value).withUserAgent()
        val useDev = if (markGenerated) false else _useDeviceProfile.value
        _protocol.value = next
        _useDeviceProfile.value = useDev
        storage.saveProtocol(next, useDev)
    }

    fun recordCaptchaLog(entry: WearCaptchaLogEntry) {
        val next = (_captchaLogs.value + entry).takeLast(60)
        _captchaLogs.value = next
        scope.launch { storage.saveCaptchaLogs(next) }
    }

    suspend fun clearCaptchaLogs() {
        _captchaLogs.value = emptyList()
        storage.saveCaptchaLogs(emptyList())
        toast("已清空验证记录")
    }

    fun markExtInstalled(versionCode: Int) {
        installedExtVersion = versionCode
        scope.launch { storage.saveInstalledExtVersion(versionCode) }
    }

    suspend fun updateSettings(transform: (WearSettings) -> WearSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        storage.saveSettings(next)
    }

    fun isFavorite(id: String?): Boolean = !id.isNullOrEmpty() && _favorites.value.any { it.id == id }

    suspend fun toggleFavorite(feed: Datum): Boolean {
        val id = feed.id ?: return false
        val current = _favorites.value
        val exists = current.any { it.id == id }
        val next = if (exists) current.filterNot { it.id == id }
        else listOf(snapshotOf(feed)) + current.filterNot { it.id == id }
        _favorites.value = next
        storage.saveFavorites(next)
        return !exists
    }

    suspend fun recordHistory(feed: Datum) {
        if (!_settings.value.recordHistory) return
        val id = feed.id ?: return
        val next = (listOf(snapshotOf(feed)) + _history.value.filterNot { it.id == id }).take(80)
        _history.value = next
        storage.saveHistory(next)
    }

    suspend fun clearHistory() {
        _history.value = emptyList()
        storage.saveHistory(emptyList())
        toast("已清空浏览历史")
    }

    suspend fun addSearchHistory(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + _searchHistory.value.filterNot { it == clean }).take(20)
        _searchHistory.value = next
        storage.saveSearchHistory(next)
    }

    suspend fun removeSearchHistory(keyword: String) {
        val next = _searchHistory.value.filterNot { it == keyword }
        _searchHistory.value = next
        storage.saveSearchHistory(next)
    }

    suspend fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        storage.saveSearchHistory(emptyList())
    }

    fun isUserBlocked(uid: String?): Boolean = !uid.isNullOrEmpty() && uid in _blockedUids.value

    suspend fun toggleBlockUser(uid: String): Boolean {
        val next = if (uid in _blockedUids.value) _blockedUids.value - uid else _blockedUids.value + uid
        _blockedUids.value = next
        storage.saveBlockedUids(next)
        return uid in next
    }

    fun isTopicBlocked(title: String?): Boolean = !title.isNullOrEmpty() && title in _blockedTopics.value

    suspend fun toggleBlockTopic(title: String): Boolean {
        val next = if (title in _blockedTopics.value) _blockedTopics.value - title else _blockedTopics.value + title
        _blockedTopics.value = next
        storage.saveBlockedTopics(next)
        return title in next
    }

    fun isLocalFollow(id: String?, type: String): Boolean =
        !id.isNullOrEmpty() && _localFollows.value.any { it.id == id && it.type == type }

    suspend fun toggleLocalFollow(id: String, title: String, avatar: String, type: String): Boolean {
        val exists = isLocalFollow(id, type)
        val next = if (exists) _localFollows.value.filterNot { it.id == id && it.type == type }
        else listOf(WearFollowItem(id, title, avatar, type)) + _localFollows.value
        _localFollows.value = next
        storage.saveLocalFollows(next)
        return !exists
    }

    fun snapshotOf(feed: Datum): WearFeedSnapshot = WearFeedSnapshot(
        id = feed.id.orEmpty(),
        author = feed.displayName.ifBlank { "酷友" },
        avatar = feed.userInfo?.userAvatar ?: feed.userAvatar.orEmpty(),
        title = feed.title.orEmpty().ifBlank { feed.messageTitle.orEmpty() },
        snippet = wearPlainText(feed.message.orEmpty()).take(120),
        pic = feed.mediaImages.firstOrNull()?.preview ?: feed.picArr.firstOrNull() ?: feed.pic.orEmpty(),
        dateline = feed.dateline ?: 0L,
    )
}
