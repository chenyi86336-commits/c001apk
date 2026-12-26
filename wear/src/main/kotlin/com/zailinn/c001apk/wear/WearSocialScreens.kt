package com.zailinn.c001apk.wear

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import com.zailinn.c001apk.core.model.Datum
import com.zailinn.c001apk.core.model.LoadResult
import com.zailinn.c001apk.core.net.ApiFailure
import com.zailinn.c001apk.core.net.ConversationAction
import com.zailinn.c001apk.core.net.readApiObject
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup

/** Matches upstream NotificationCard.noticeLink: prefer content links over /u/ sender links. */
private fun extractNoticeLink(note: String): String? {
    val links = runCatching {
        Jsoup.parseBodyFragment(note).select("a[href]").map { it.attr("href").trim() }
            .filter { it.isNotEmpty() && !it.startsWith("javascript:", ignoreCase = true) }
    }.getOrDefault(emptyList())
    fun isUser(link: String) = Regex("^(https?://(www\\.)?coolapk1?s?\\.com)?/u/", RegexOption.IGNORE_CASE).containsMatchIn(link)
    return links.firstOrNull { !isUser(it) } ?: links.firstOrNull()
}

@Composable
fun WearMineScreen(
    container: WearContainer,
    onOpenLogin: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenUserList: (type: String, uid: String, title: String) -> Unit,
    onOpenNotifications: (String) -> Unit,
    onOpenLocalList: (String) -> Unit,
    onOpenCollections: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
) {
    val account by container.activeAccount.collectAsState()
    var counts by remember(account?.uid) { mutableStateOf<List<Int>>(List(5) { 0 }) }

    LaunchedEffect(account?.uid) {
        val current = account ?: return@LaunchedEffect
        runCatching {
            val body = readApiObject(container.repository.profile(current.uid))
            (body["data"] as? JsonObject)?.let(::Datum)?.let { d ->
                val encoded = d.username?.takeIf { it.isNotBlank() }?.let { Uri.encode(it) }
                container.updateAccountProfile(if (encoded != null) d.with("username", encoded) else d)
            }
        }
        runCatching {
            val data = (readApiObject(container.repository.checkCount())["data"] as? JsonObject)?.let(::Datum)
            if (data != null) {
                counts = listOf("atme", "atcommentme", "feedlike", "contacts_follow", "message").map {
                    (data.int(it) ?: 0).coerceAtLeast(0)
                }
            }
        }
        container.refreshUnreadCount()
    }

    WearListScaffold(topPadding = 34.dp) {
        item(key = "account-card") {
            WearCard(onClick = { if (account == null) onOpenLogin() else onOpenAccounts() }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WearAvatar(account?.avatar, size = 38.dp, onClick = account?.let { acc -> { onOpenUser(acc.uid) } })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            account?.displayName ?: "点击登录酷安",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub = account?.let {
                            if (it.nextExp > 0) "LV${it.level} · ${it.exp}/${it.nextExp} · 管理账号" else "LV${it.level} · 点击管理账号"
                        } ?: "支持 Cookie 与密码登录"
                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
                }
            }
        }

        account?.let { acc ->
            item(key = "mine-quick") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    WearPillChip("我的动态", selected = false) { onOpenUser(acc.uid) }
                    WearPillChip("关注", selected = false) { onOpenUserList("FOLLOW", acc.uid, "我的关注") }
                    WearPillChip("粉丝", selected = false) { onOpenUserList("FAN", acc.uid, "我的粉丝") }
                }
            }
            item(key = "notif-head") { WearSectionLabel("消息与通知") }
            val entries = listOf(
                Triple("@我的动态", Icons.Rounded.AlternateEmail, "AT"),
                Triple("@我的评论", Icons.AutoMirrored.Rounded.Message, "COMMENT"),
                Triple("我收到的赞", Icons.Rounded.ThumbUp, "LIKE"),
                Triple("好友关注", Icons.Rounded.PersonAdd, "FOLLOW"),
                Triple("私信会话", Icons.Rounded.MailOutline, "MESSAGE"),
            )
            entries.forEachIndexed { idx, (label, icon, type) ->
                item(key = "n_$type") {
                    WearNavRow(label, icon, badge = counts.getOrElse(idx) { 0 }) {
                        counts = counts.toMutableList().also { it[idx] = 0 }
                        onOpenNotifications(type)
                    }
                }
            }
        }

        item(key = "short-head") { WearSectionLabel("收藏与工具") }
        item(key = "s-search") { WearNavRow("搜索酷安", Icons.Rounded.Search, onClick = onOpenSearch) }
        item(key = "s-fav") { WearNavRow("本地收藏", Icons.Rounded.Bookmark) { onOpenLocalList("fav") } }
        if (account != null) {
            item(key = "s-col") { WearNavRow("云端收藏夹", Icons.Rounded.CollectionsBookmark) { onOpenCollections() } }
            item(key = "s-like") { WearNavRow("我赞过的", Icons.Rounded.ThumbUp) { onOpenUserList("LIKE", account!!.uid, "我赞过的") } }
            item(key = "s-reply") { WearNavRow("我的回复", Icons.AutoMirrored.Rounded.Message) { onOpenUserList("REPLY", account!!.uid, "我的回复") } }
        }
        item(key = "s-hist") { WearNavRow("浏览历史", Icons.Rounded.History) { onOpenLocalList("history") } }
        item(key = "s-follow") { WearNavRow("本地关注", Icons.Rounded.StarOutline) { onOpenLocalList("follow") } }
        item(key = "s-block") { WearNavRow("屏蔽名单", Icons.Rounded.Block) { onOpenLocalList("block") } }
        item(key = "s-set") { WearNavRow("设置", Icons.Rounded.Settings) { onOpenSettings() } }
    }
}

@Composable
fun WearNavRow(
    label: String,
    icon: ImageVector,
    subtitle: String? = null,
    badge: Int = 0,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    WearCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (badge > 0) {
                Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.error).padding(horizontal = 6.dp, vertical = 2.dp)) {
                    Text(if (badge > 99) "99+" else badge.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onError)
                }
            } else {
                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun WearNotificationsScreen(
    container: WearContainer,
    type: String,
    onOpenUser: (String) -> Unit,
    onOpenLink: (String, String?) -> Unit,
    onOpenChat: (ukey: String, uid: String, username: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val listState = remember(type) { container.retained.listState("scroll_notif_$type") }
    val (title, url) = when (type) {
        "AT" -> "@我的动态" to "/v6/notification/atMeList"
        "COMMENT" -> "@我的评论" to "/v6/notification/atCommentMeList"
        "LIKE" -> "我收到的赞" to "/v6/notification/feedLikeList"
        "FOLLOW" -> "好友关注" to "/v6/notification/contactsFollowList"
        else -> "私信会话" to "/v6/message/list"
    }
    val state = remember(type) { container.retained.paged("notif_$type") { page -> container.repository.notifications(url, page) } }
    LaunchedEffect(type) { state.ensureStarted() }
    WearAutoLoadMore(listState, state.items.size, !state.loading && !state.loadingMore && !state.ended) { state.loadMore() }

    WearListScaffold(state = listState, topPadding = 34.dp) {
        item(key = "nt-head") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                WearCircleAction(Icons.Rounded.Refresh, "刷新", size = 28.dp) { state.refresh() }
            }
        }
        if (state.loading && state.items.isEmpty()) item { WearLoadingRow() }
        state.error?.takeIf { state.items.isEmpty() }?.let { item { WearErrorCard(it) { state.refresh() } } }
        itemsIndexed(items = state.items, key = { idx, it -> "nf_${idx}_${type}_${it.id ?: it.string("ukey") ?: ""}" }) { _, item ->
            if (type == "MESSAGE") {
                val ukey = item.string("ukey").orEmpty()
                val uid = item.string("messageUid").orEmpty()
                val name = item.string("messageUsername").orEmpty().ifBlank { "用户" }
                val unread = item.int("unreadNum") ?: 0
                val isTop = item.int("isTop") == 1
                WearCard(onClick = { onOpenChat(ukey, uid, name) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Upstream field name is messageUserAvatar.
                            WearAvatar(item.string("messageUserAvatar") ?: item.userAvatar, size = 26.dp) {
                                if (uid.isNotBlank()) onOpenUser(uid)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (isTop) Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                                }
                                Text(
                                    wearPlainText(item.message.orEmpty()).ifBlank { "[图片/消息]" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (unread > 0) {
                                Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.error).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                    Text(unread.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onError)
                                }
                            }
                        }
                        if (ukey.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WearPillChip(if (isTop) "取消置顶" else "置顶", selected = isTop) {
                                    scope.launch {
                                        val action = if (isTop) ConversationAction.Unpin else ConversationAction.Pin
                                        runCatching { container.repository.conversationAction(action, ukey) }
                                            .onSuccess { state.refresh() }
                                            .onFailure { container.toast(it.message ?: "操作失败") }
                                    }
                                }
                                WearPillChip("删除", selected = false, icon = Icons.Rounded.DeleteOutline) {
                                    scope.launch {
                                        runCatching { container.repository.conversationAction(ConversationAction.Delete, ukey) }
                                            .onSuccess { state.updateAll { list -> list.filterNot { it.string("ukey") == ukey } } }
                                            .onFailure { container.toast(it.message ?: "删除失败") }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val actor = item.string("fromusername") ?: item.displayName.ifBlank { "酷友" }
                val note = item.string("note").orEmpty()
                val fromUid = item.string("fromuid") ?: item.uid
                // Upstream NotificationCard uses fromUserAvatar (camelCase)!
                val avatar = item.string("fromUserAvatar") ?: item.string("fromuseravatar") ?: item.userAvatar
                WearCard(onClick = {
                    when {
                        item.string("type") == "contacts_follow" || type == "FOLLOW" -> fromUid?.let(onOpenUser)
                        !item.url.isNullOrBlank() -> onOpenLink(item.url!!, null)
                        else -> extractNoticeLink(note)?.let { onOpenLink(it, null) }
                    }
                }) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WearAvatar(avatar, size = 24.dp) { fromUid?.let(onOpenUser) }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(actor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            val cleanNote = wearPlainText(note.ifBlank { item.message.orEmpty() })
                            if (cleanNote.isNotBlank()) Text(cleanNote, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(wearRelativeTime(item.dateline), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                if (item.id != null) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除通知",
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(14.dp).clickable {
                                            scope.launch {
                                                runCatching {
                                                    container.repository.postAction("/v6/notification/delete", id = item.id)
                                                    state.removeById(item.id)
                                                }.onFailure { container.toast(it.message ?: "删除失败") }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!state.loading && state.error == null && state.items.isEmpty()) item { WearEmptyCard("暂无内容") }
        item { WearLoadMoreButton(state.loadingMore, state.ended, state.items.isNotEmpty()) { state.loadMore() } }
    }
}

@Composable
fun WearChatScreen(
    container: WearContainer,
    ukey: String,
    uid: String,
    username: String,
    onOpenImage: (List<String>, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val myUid = container.activeAccount.collectAsState().value?.uid.orEmpty()
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    val listState = remember(ukey) { container.retained.listState("scroll_chat_$ukey") }
    val state = remember(ukey) {
        container.retained.paged("chat_$ukey") { page -> container.repository.messageList("/v6/message/chat", ukey = ukey, page = page) }
    }
    LaunchedEffect(ukey) { state.ensureStarted() }

    fun send() {
        val clean = input.trim()
        if (clean.isEmpty() || sending) return
        sending = true
        scope.launch {
            runCatching {
                val res = container.repository.sendMessage(uid, listOf("message" to clean))
                val sent = (res.data as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::Datum) }.orEmpty()
                if (sent.isNotEmpty()) state.updateAll { sent + it }
                input = ""
            }.onFailure { container.toast(it.message ?: "发送失败") }
            sending = false
        }
    }

    WearListScaffold(state = listState, topPadding = 34.dp) {
        item(key = "c-head") { WearSectionLabel("私信 · $username") }
        item(key = "c-input") {
            WearCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (input.isEmpty()) Text("输入私信…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            inner()
                        },
                    )
                    WearCircleAction(
                        Icons.AutoMirrored.Rounded.Send,
                        "发送",
                        size = 30.dp,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = ::send,
                    )
                }
            }
        }
        if (state.loading && state.items.isEmpty()) item { WearLoadingRow("加载消息…") }
        state.error?.takeIf { state.items.isEmpty() }?.let { item { WearErrorCard(it) { state.refresh() } } }
        itemsIndexed(items = state.items.reversed(), key = { idx, it -> "msg_${idx}_${it.id ?: ""}" }) { _, msg ->
            val fromMe = msg.string("fromuid") == myUid
            val pic = normalizeImageUrl(msg.string("message_pic"))
            val text = wearPlainText(msg.message.orEmpty())
            val isImageMsg = msg.string("message_pic") != null || text == "[图片]"
            WearCard(
                containerColor = if (fromMe) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodySmall)
                    if (pic != null) {
                        AsyncImage(
                            model = pic,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(10.dp)).clickable { onOpenImage(listOf(pic), 0) },
                        )
                    } else if (isImageMsg && msg.id != null) {
                        WearPillChip("查看图片", selected = false) {
                            scope.launch {
                                val resolved = runCatching { container.repository.messageImageUrl(msg.id!!) }.getOrNull()
                                if (resolved != null) {
                                    state.replaceById(msg.id) { it.with("message_pic", resolved) }
                                    onOpenImage(listOf(resolved), 0)
                                } else container.toast("无法获取图片")
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(wearRelativeTime(msg.dateline), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (msg.id != null) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "删除消息",
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(14.dp).clickable {
                                    scope.launch {
                                        runCatching {
                                            container.repository.getAction("/v6/message/delete", listOf("ukey" to ukey, "id" to msg.id!!))
                                            state.removeById(msg.id)
                                        }.onFailure { container.toast(it.message ?: "删除失败") }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        item { WearLoadMoreButton(state.loadingMore, state.ended, state.items.isNotEmpty()) { state.loadMore() } }
    }
}

@Composable
fun WearComposerScreen(
    container: WearContainer,
    targetType: String, // "new", "feed_reply", "reply"
    targetId: String,
    hint: String,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var captchaBytes by remember { mutableStateOf<ByteArray?>(null) }
    var captchaCode by remember { mutableStateOf("") }

    fun submit() {
        val clean = text.trim()
        if (clean.isEmpty() || busy) {
            if (clean.isEmpty()) container.toast("内容不能为空")
            return
        }
        busy = true
        scope.launch {
            try {
                val result = when (targetType) {
                    "new" -> container.repository.createFeed(
                        listOf("type" to "feed", "message" to clean, "status" to if (checked) "-1" else "1", "pic" to ""),
                    )
                    "feed_reply" -> container.repository.reply(
                        targetId, "feed", listOf("message" to clean, "replyAndForward" to if (checked) "1" else "0", "pic" to ""),
                    )
                    else -> container.repository.reply(
                        targetId, "reply", listOf("message" to clean, "replyAndForward" to if (checked) "1" else "0", "pic" to ""),
                    )
                }
                when {
                    result.needsImageCaptcha -> {
                        captchaBytes = container.repository.captchaImage()
                        container.toast("请输入图形验证码")
                    }
                    result.message != null -> container.toast(result.message!!)
                    else -> {
                        container.toast(if (targetType == "new") "发布成功" else "回复成功")
                        onDone()
                    }
                }
            } catch (e: Exception) {
                container.toast(ApiFailure.from(e).message)
            } finally {
                busy = false
            }
        }
    }

    WearListScaffold(topPadding = 34.dp) {
        item { WearSectionLabel(if (targetType == "new") "发布动态" else "发表回复") }
        item {
            WearCard {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                    decorationBox = { inner ->
                        if (text.isEmpty()) Text(hint.ifBlank { "输入内容…" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        inner()
                    },
                )
            }
        }
        item {
            SwitchButton(
                checked = checked,
                onCheckedChange = { checked = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (targetType == "new") "仅自己可见" else "同时转发", style = MaterialTheme.typography.bodySmall) },
            )
        }
        if (captchaBytes != null) {
            item {
                WearCard {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        val bmp = remember(captchaBytes) {
                            captchaBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                        }
                        if (bmp != null) {
                            Image(bmp, "图形验证码", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(48.dp).clickable {
                                scope.launch { runCatching { captchaBytes = container.repository.captchaImage() } }
                            })
                        }
                        BasicTextField(
                            value = captchaCode,
                            onValueChange = { captchaCode = it.filter(Char::isLetterOrDigit).take(4) },
                            singleLine = true,
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp),
                            decorationBox = { inner ->
                                if (captchaCode.isEmpty()) Text("输入4位验证码", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                inner()
                            },
                        )
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        val vr = container.repository.requestValidate(captchaCode.trim())
                                        // Matches upstream ComposerSheet.kt:305 exact success condition.
                                        when {
                                            vr.dataText == "验证通过" -> {
                                                captchaBytes = null
                                                captchaCode = ""
                                                submit()
                                            }
                                            vr.message != null -> {
                                                container.toast(vr.message!!)
                                                if (vr.message == "请输入正确的图形验证码") {
                                                    captchaBytes = container.repository.captchaImage()
                                                }
                                            }
                                            else -> container.toast("验证未通过，请重试")
                                        }
                                    }.onFailure { container.toast(it.message ?: "验证失败") }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(34.dp),
                        ) { Text("验证并提交", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }
        item {
            Button(
                onClick = ::submit,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(40.dp),
                label = { Text(if (busy) "提交中…" else if (targetType == "new") "发布" else "发送", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
    }
}

@Composable
fun WearCollectionsScreen(
    container: WearContainer,
    feedId: String?,
    onOpenCollectionItems: (id: String, title: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var result by remember(feedId) { mutableStateOf<LoadResult<List<Datum>>>(LoadResult.Loading) }
    var newTitle by remember { mutableStateOf("") }

    fun reload() {
        result = LoadResult.Loading
        scope.launch { result = container.repository.collections(feedId) }
    }
    LaunchedEffect(feedId) { reload() }

    WearListScaffold(topPadding = 34.dp) {
        item { WearSectionLabel(if (feedId != null) "收藏到云端" else "云端收藏夹") }
        when (val r = result) {
            LoadResult.Loading -> item { WearLoadingRow() }
            is LoadResult.Error -> item { WearErrorCard(r.message) { reload() } }
            LoadResult.Empty -> item { WearEmptyCard("暂无收藏夹") }
            is LoadResult.Success -> {
                itemsIndexed(items = r.value, key = { idx, it -> "col_${idx}_${it.id ?: ""}" }) { _, col ->
                    val cid = col.id ?: return@itemsIndexed
                    val cTitle = col.title ?: "收藏夹"
                    val collected = col.int("isBeCollected") == 1
                    WearCard(onClick = {
                        if (feedId != null) {
                            scope.launch {
                                runCatching {
                                    container.repository.setCollected(cid, feedId, !collected)
                                    container.toast(if (collected) "已移出" else "已收藏")
                                    reload()
                                }.onFailure { container.toast(it.message ?: "操作失败") }
                            }
                        } else {
                            onOpenCollectionItems(cid, cTitle)
                        }
                    }) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    Icons.Rounded.CollectionsBookmark,
                                    null,
                                    tint = if (collected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text("${col.int("item_num") ?: 0} 条", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (feedId != null) {
                                    Text(if (collected) "已收" else "加入", style = MaterialTheme.typography.labelSmall, color = if (collected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
                                }
                            }
                            if (feedId == null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    WearPillChip("清理失效", selected = false, icon = Icons.Rounded.CleaningServices) {
                                        scope.launch {
                                            runCatching {
                                                val res = container.repository.clearInvalidCollectionItems(cid)
                                                container.toast(res.dataText ?: "已提交清理")
                                            }.onFailure { container.toast(it.message ?: "清理失败") }
                                        }
                                    }
                                    if (col.int("is_default") != 1) {
                                        WearPillChip("删除", selected = false, icon = Icons.Rounded.DeleteOutline) {
                                            scope.launch {
                                                runCatching {
                                                    container.repository.deleteCollection(cid)
                                                    container.toast("已删除收藏夹")
                                                    reload()
                                                }.onFailure { container.toast(it.message ?: "删除失败") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            WearCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BasicTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (newTitle.isEmpty()) Text("新建收藏夹名…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                            inner()
                        },
                    )
                    WearPillChip("创建", selected = true) {
                        val title = newTitle.trim()
                        if (title.isNotEmpty()) {
                            scope.launch {
                                runCatching {
                                    val res = container.repository.createCollection(title, "", open = false)
                                    val createdId = (res.dataObject?.get("id") as? JsonPrimitive)?.content
                                    if (feedId != null && !createdId.isNullOrBlank()) {
                                        container.repository.setCollected(createdId, feedId, true)
                                    }
                                    newTitle = ""
                                    reload()
                                }.onFailure { container.toast(it.message ?: "创建失败") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WearLocalListScreen(
    container: WearContainer,
    kind: String, // "fav", "history", "follow", "block"
    onOpenFeed: (String) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val favorites by container.favorites.collectAsState()
    val history by container.history.collectAsState()
    val follows by container.localFollows.collectAsState()
    val blockedUids by container.blockedUids.collectAsState()
    val blockedTopics by container.blockedTopics.collectAsState()

    WearListScaffold(topPadding = 34.dp) {
        when (kind) {
            "fav" -> {
                item { WearSectionLabel("本地收藏 (${favorites.size})") }
                if (favorites.isEmpty()) item { WearEmptyCard("还没有本地收藏") }
                items(items = favorites, key = { "lf_${it.id}" }) { snap ->
                    WearCard(onClick = { onOpenFeed(snap.id) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(snap.title.ifBlank { snap.author }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (snap.snippet.isNotBlank()) Text(snap.snippet, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                }
            }
            "history" -> {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("浏览历史 (${history.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        if (history.isNotEmpty()) WearPillChip("清空", selected = false) { scope.launch { container.clearHistory() } }
                    }
                }
                if (history.isEmpty()) item { WearEmptyCard("暂无浏览历史") }
                items(items = history, key = { "lh_${it.id}" }) { snap ->
                    WearCard(onClick = { onOpenFeed(snap.id) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(snap.title.ifBlank { snap.author }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (snap.snippet.isNotBlank()) Text(snap.snippet, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                }
            }
            "follow" -> {
                item { WearSectionLabel("本地关注 (${follows.size})") }
                if (follows.isEmpty()) item { WearEmptyCard("暂无本地关注") }
                items(items = follows, key = { "lo_${it.type}_${it.id}" }) { f ->
                    WearCard(onClick = { if (f.type == "user") onOpenUser(f.id) else onOpenTopic(f.title, f.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WearAvatar(f.avatar, size = 24.dp)
                            Text(f.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(if (f.type == "user") "用户" else "话题", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            else -> {
                item { WearSectionLabel("已屏蔽用户 (${blockedUids.size})") }
                if (blockedUids.isEmpty() && blockedTopics.isEmpty()) item { WearEmptyCard("屏蔽名单为空") }
                items(items = blockedUids.toList(), key = { "bu_$it" }) { uid ->
                    WearCard(onClick = { scope.launch { container.toggleBlockUser(uid) } }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("UID $uid", style = MaterialTheme.typography.bodySmall)
                            Text("解除", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (blockedTopics.isNotEmpty()) {
                    item { WearSectionLabel("已屏蔽话题 (${blockedTopics.size})") }
                    items(items = blockedTopics.toList(), key = { "bt_$it" }) { t ->
                        WearCard(onClick = { scope.launch { container.toggleBlockTopic(t) } }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("#$t", style = MaterialTheme.typography.bodySmall)
                                Text("解除", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
