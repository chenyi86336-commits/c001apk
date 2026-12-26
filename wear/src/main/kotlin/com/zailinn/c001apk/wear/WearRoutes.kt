package com.zailinn.c001apk.wear

import android.net.Uri
import com.zailinn.c001apk.core.model.Datum
import com.zailinn.c001apk.core.protocol.Constants

/** String-safe navigation routes for SwipeDismissableNavHost on Wear OS. */
object WearRoutes {
    const val HOME = "home"
    const val MINE = "mine"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val ACCOUNTS = "accounts"
    const val LOGIN = "login"
    const val COLLECTIONS = "collections"
    const val DEVICE_IDENTITY = "device_identity"
    const val PROTOCOL_PARAMS = "protocol_params"
    const val CAPTCHA_LOG = "captcha_log"

    fun feed(id: String, toReplies: Boolean = false) =
        "feed/${Uri.encode(id)}?replies=${if (toReplies) 1 else 0}"

    fun subReply(originId: String, cacheKey: String) =
        "subreply/${Uri.encode(originId)}/${Uri.encode(cacheKey)}"

    fun user(uid: String) = "user/${Uri.encode(uid)}"

    fun topic(tag: String?, id: String?) =
        "topic?tag=${Uri.encode(tag.orEmpty())}&id=${Uri.encode(id.orEmpty())}"

    fun app(id: String) = "app/${Uri.encode(id)}"

    fun dataList(url: String, title: String = "") =
        "datalist?url=${Uri.encode(url)}&title=${Uri.encode(title)}"

    fun userList(type: String, uid: String = "", id: String = "", title: String = "") =
        "userlist/${Uri.encode(type)}?uid=${Uri.encode(uid)}&id=${Uri.encode(id)}&title=${Uri.encode(title)}"

    fun notifications(type: String) = "notifications/${Uri.encode(type)}"

    fun chat(ukey: String, uid: String, username: String) =
        "chat/${Uri.encode(ukey)}/${Uri.encode(uid)}/${Uri.encode(username)}"

    fun composer(targetType: String, targetId: String = "", hint: String = "") =
        "composer/${Uri.encode(targetType)}?id=${Uri.encode(targetId)}&hint=${Uri.encode(hint)}"

    fun gallery(cacheKey: String, index: Int) =
        "gallery/${Uri.encode(cacheKey)}/$index"

    fun localList(kind: String) = "local/${Uri.encode(kind)}"

    fun searchResult(keyword: String) = "search_result/${Uri.encode(keyword)}"

    fun deviceIdentity() = DEVICE_IDENTITY
}

/**
 * Resolves Coolapk internal paths, `coolmarket://` URIs, and `coolapk.com` links into native Wear routes,
 * mirroring upstream `AppNavigator.openLink`.
 */
fun resolveCoolapkLink(rawUrl: String, title: String? = null): String? {
    val url = rawUrl.trim()
    if (url.isEmpty()) return null
    val path = when {
        url.startsWith(Constants.PREFIX_COOLMARKET) -> url.replaceFirst(Constants.PREFIX_COOLMARKET, "/")
        url.startsWith("http://") || url.startsWith("https://") -> {
            val uri = runCatching { Uri.parse(url) }.getOrNull()
            if (uri?.host?.contains(Constants.CHANNEL) == true) {
                uri.encodedPath.orEmpty() + (uri.encodedQuery?.let { "?$it" } ?: "")
            } else {
                return null
            }
        }
        else -> url
    }
    return when {
        path.startsWith(Constants.PREFIX_FEED) ->
            path.removePrefix(Constants.PREFIX_FEED).takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }?.let { WearRoutes.feed(it) }
        path.startsWith(Constants.PREFIX_USER) -> {
            val uid = Uri.decode(path.removePrefix(Constants.PREFIX_USER).substringBefore('?'))
            uid.takeIf { it.isNotBlank() && it != "0" }?.let { WearRoutes.user(it) }
        }
        path.startsWith(Constants.PREFIX_APP) ->
            path.removePrefix(Constants.PREFIX_APP).substringBefore('?').takeIf { it.isNotBlank() }?.let { WearRoutes.app(it) }
        path.startsWith(Constants.PREFIX_GAME) ->
            path.removePrefix(Constants.PREFIX_GAME).substringBefore('?').takeIf { it.isNotBlank() }?.let { WearRoutes.app(it) }
        path.startsWith(Constants.PREFIX_TOPIC) -> {
            val tag = Uri.decode(path.removePrefix(Constants.PREFIX_TOPIC).replaceFirst(Regex("\\?type=[A-Za-z0-9]+"), "").substringBefore('?'))
            tag.takeIf { it.isNotBlank() }?.let { WearRoutes.topic(it, null) }
        }
        path.startsWith(Constants.PREFIX_PRODUCT) ->
            path.removePrefix(Constants.PREFIX_PRODUCT).substringBefore('?').takeIf { it.isNotBlank() }?.let { WearRoutes.topic(null, it) }
        path.startsWith(Constants.PREFIX_CAROUSEL) ->
            WearRoutes.dataList(path.removePrefix(Constants.PREFIX_CAROUSEL), title.orEmpty())
        path.startsWith(Constants.PREFIX_CAROUSEL1) ->
            WearRoutes.dataList(path.removePrefix("#"), title.orEmpty())
        path.startsWith(Constants.PREFIX_COLLECTION) -> {
            val cid = path.removePrefix(Constants.PREFIX_COLLECTION).takeWhile { it.isDigit() }
            cid.takeIf { it.isNotEmpty() }?.let { WearRoutes.userList("COLLECTION_ITEM", id = it, title = title.orEmpty().ifBlank { "收藏夹" }) }
        }
        path.startsWith(Constants.PREFIX_USER_LIST) ->
            WearRoutes.userList("USER_FOLLOW", title = title.orEmpty().ifBlank { "关注" })
        path.startsWith("/page") -> WearRoutes.dataList(path, title.orEmpty())
        else -> null
    }
}

/** Lightweight in-memory handoff cache for large objects (gallery URLs, reply origin Datum) between routes. */
object WearNavCache {
    private val galleries = LinkedHashMap<String, List<String>>()
    private val replies = LinkedHashMap<String, Datum>()
    private var seq = 0

    fun putGallery(urls: List<String>): String {
        val key = "g_${++seq}"
        if (galleries.size > 20) galleries.remove(galleries.keys.first())
        galleries[key] = urls
        return key
    }

    fun getGallery(key: String): List<String> = galleries[key].orEmpty()

    fun putReply(datum: Datum): String {
        val key = "r_${++seq}"
        if (replies.size > 30) replies.remove(replies.keys.first())
        replies[key] = datum
        return key
    }

    fun getReply(key: String): Datum? = replies[key]
}
