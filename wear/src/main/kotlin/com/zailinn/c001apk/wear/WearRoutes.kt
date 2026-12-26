package com.zailinn.c001apk.wear

import android.net.Uri
import kotlinx.serialization.Serializable

/** String-safe navigation routes for SwipeDismissableNavHost on Wear OS. */
object WearRoutes {
    const val HOME = "home"
    const val MINE = "mine"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val ACCOUNTS = "accounts"
    const val LOGIN = "login"
    const val COLLECTIONS = "collections"

    fun feed(id: String, toReplies: Boolean = false) =
        "feed/${Uri.encode(id)}?replies=${if (toReplies) 1 else 0}"

    fun subReply(originId: String, cacheKey: String) =
        "subreply/${Uri.encode(originId)}/${Uri.encode(cacheKey)}"

    fun user(uid: String) = "user/${Uri.encode(uid)}"

    fun topic(tag: String?, id: String?) =
        "topic?tag=${Uri.encode(tag.orEmpty())}&id=${Uri.encode(id.orEmpty())}"

    fun app(id: String) = "app/${Uri.encode(id)}"

    fun notifications(type: String) = "notifications/${Uri.encode(type)}"

    fun chat(ukey: String, uid: String, username: String) =
        "chat/${Uri.encode(ukey)}/${Uri.encode(uid)}/${Uri.encode(username)}"

    fun composer(targetType: String, targetId: String = "", hint: String = "") =
        "composer/${Uri.encode(targetType)}?id=${Uri.encode(targetId)}&hint=${Uri.encode(hint)}"

    fun gallery(cacheKey: String, index: Int) =
        "gallery/${Uri.encode(cacheKey)}/$index"

    fun localList(kind: String) = "local/${Uri.encode(kind)}"

    fun searchResult(keyword: String) = "search_result/${Uri.encode(keyword)}"

    fun deviceIdentity() = "device_identity"
}

@Serializable
data class GalleryPayload(val urls: List<String>, val titles: List<String> = emptyList())

/** Lightweight in-memory handoff cache for large objects (gallery URLs, reply origin Datum) between routes. */
object WearNavCache {
    private val galleries = LinkedHashMap<String, List<String>>()
    private val replies = LinkedHashMap<String, com.zailinn.c001apk.core.model.Datum>()
    private var seq = 0

    fun putGallery(urls: List<String>): String {
        val key = "g_${++seq}"
        if (galleries.size > 20) galleries.remove(galleries.keys.first())
        galleries[key] = urls
        return key
    }

    fun getGallery(key: String): List<String> = galleries[key].orEmpty()

    fun putReply(datum: com.zailinn.c001apk.core.model.Datum): String {
        val key = "r_${++seq}"
        if (replies.size > 30) replies.remove(replies.keys.first())
        replies[key] = datum
        return key
    }

    fun getReply(key: String): com.zailinn.c001apk.core.model.Datum? = replies[key]
}
