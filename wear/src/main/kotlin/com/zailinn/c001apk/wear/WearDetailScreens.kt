package com.zailinn.c001apk.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import com.zailinn.c001apk.core.model.Datum
import com.zailinn.c001apk.core.model.FeedArticle
import com.zailinn.c001apk.core.model.LoadResult
import com.zailinn.c001apk.core.net.ApiFailureKind
import com.zailinn.c001apk.core.net.Page
import com.zailinn.c001apk.core.net.ReplySource
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class WearReplySort(val label: String, val listType: String, val fromAuthor: Int) {
    HotNoCaptcha("热评", "popular", 0),
    Default("全部", "lastupdate_desc", 0),
    Latest("最新", "dateline_desc", 0),
    Author("楼主", "", 1),
}

@Composable
fun WearFeedDetailScreen(
    container: WearContainer,
    feedId: String,
    scrollToReplies: Boolean,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
    onOpenLink: (String, String?) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
    onOpenSubReply: (Datum) -> Unit,
    onOpenComposer: (targetType: String, targetId: String, hint: String) -> Unit,
    onOpenCollections: (feedId: String) -> Unit,
    onDeleted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    val favorites by container.favorites.collectAsState()
    val activeAccount by container.activeAccount.collectAsState()
    val listState = remember(feedId) { container.retained.listState("scroll_feed_$feedId") }

    var feedResult by remember(feedId) {
        val cached = container.retained.getDetail("feed_$feedId")
        mutableStateOf<LoadResult<Datum>>(if (cached != null) LoadResult.Success(cached) else LoadResult.Loading)
    }
    var articles by remember(feedId) {
        val cached = container.retained.getDetail("feed_$feedId")
        mutableStateOf(cached?.let { runCatching { FeedArticle.parse(it) }.getOrDefault(emptyList()) }.orEmpty())
    }
    var detailNotice by remember(feedId) { mutableStateOf("") }
    var topReply by remember(feedId) {
        mutableStateOf(container.retained.getDetail("feed_$feedId")?.list("topReplyRows")?.firstOrNull())
    }
    var replyMe by remember(feedId) {
        mutableStateOf(container.retained.getDetail("feed_$feedId")?.list("replyMeRows")?.firstOrNull())
    }
    var scrolledToReplies by remember(feedId) { mutableStateOf(false) }

    var replySort by remember(feedId) { mutableStateOf(WearReplySort.HotNoCaptcha) }
    var replySource by remember(feedId) { mutableStateOf(ReplySource.Hot) }
    var repliesNotice by remember(feedId) { mutableStateOf("") }
    var verifying by remember(feedId) { mutableStateOf(false) }

    // IMPORTANT: Keep ONE retained WearPagedState per feedId so flipping replySort after unlocking
    // CAPTCHA or returning from an image/user/subreply NEVER discards loaded replies or scroll!
    val replyState = remember(feedId) {
        container.retained.paged("replies_$feedId") { page ->
            val currentSort = replySort
            if (currentSort == WearReplySort.HotNoCaptcha) {
                val res = container.repository.hotReplies(feedId, page)
                if (page.page == 1) {
                    if (res is LoadResult.Error) {
                        val web = container.repository.webReplies(feedId)
                        if (web is LoadResult.Success) {
                            replySource = ReplySource.Web
                            return@paged web
                        }
                    }
                    replySource = ReplySource.Hot
                }
                res
            } else {
                val (res, source) = container.repository.feedRepliesWithoutPrompt(
                    feedId, currentSort.listType, page, currentSort.fromAuthor,
                )
                replySource = source
                if (page.page == 1 && source != ReplySource.Api) {
                    repliesNotice = when (source) {
                        ReplySource.Hot -> "「${currentSort.label}」需要人机验证，当前显示免验证热评"
                        ReplySource.Web -> "评论接口需要验证，当前显示网页版热评"
                        ReplySource.Api -> ""
                    }
                } else if (source == ReplySource.Api) {
                    repliesNotice = ""
                }
                res
            }
        }
    }

    fun loadDetail() {
        feedResult = LoadResult.Loading
        scope.launch {
            val res = container.repository.feedDetail(feedId, verify = false, allowListCopy = true)
            feedResult = res
            if (res is LoadResult.Success) {
                container.retained.putDetail("feed_$feedId", res.value)
                articles = runCatching { FeedArticle.parse(res.value) }.getOrDefault(emptyList())
                topReply = res.value.list("topReplyRows").firstOrNull()
                replyMe = res.value.list("replyMeRows").firstOrNull()
                detailNotice = when {
                    !res.isPublic -> ""
                    res.value.string("issummary") == "1" -> "当前为列表摘要，登录后查看全文"
                    else -> "游客模式阅读"
                }
                container.recordHistory(res.value)
            }
        }
    }

    fun mergePinned(rows: List<Datum>, sort: WearReplySort): List<Datum> {
        if (sort != WearReplySort.Default && sort != WearReplySort.HotNoCaptcha) return rows
        val pinned = listOfNotNull(topReply, replyMe)
        val pinnedIds = pinned.mapNotNull { it.id }.toSet()
        return pinned + rows.filter { it.id == null || it.id !in pinnedIds }
    }

    /** Launches the full-screen GeckoView Yidun CAPTCHA using upstream 2.2.1 forceCaptcha=true. */
    fun unlockAllReplies(targetSort: WearReplySort = if (replySort == WearReplySort.HotNoCaptcha) WearReplySort.Default else replySort) {
        if (verifying) return
        verifying = true
        repliesNotice = "正在准备人机验证…"
        scope.launch {
            try {
                val res = container.repository.feedReplies(
                    id = feedId,
                    listType = targetSort.listType,
                    page = Page(1),
                    fromFeedAuthor = targetSort.fromAuthor,
                    forceCaptcha = true,
                )
                when (res) {
                    is LoadResult.Success -> {
                        replySort = targetSort
                        replySource = ReplySource.Api
                        repliesNotice = ""
                        replyState.replaceFirstPage(mergePinned(res.value, targetSort), isPublic = false)
                        container.toast("已解锁全部评论")
                    }
                    LoadResult.Empty -> {
                        replySort = targetSort
                        replySource = ReplySource.Api
                        repliesNotice = ""
                        replyState.replaceFirstPage(mergePinned(emptyList(), targetSort), isPublic = false)
                    }
                    is LoadResult.Error -> {
                        repliesNotice = if (res.kind == ApiFailureKind.Captcha) {
                            "未完成验证，可随时再点「解锁全部评论」重试"
                        } else {
                            res.message
                        }
                        container.toast(repliesNotice)
                    }
                    LoadResult.Loading -> Unit
                }
            } finally {
                verifying = false
            }
        }
    }

    LaunchedEffect(feedId) {
        if (feedResult !is LoadResult.Success) loadDetail()
        replyState.ensureStarted()
    }
    LaunchedEffect(feedResult, scrollToReplies) {
        if (scrollToReplies && !scrolledToReplies && feedResult is LoadResult.Success) {
            scrolledToReplies = true
            listState.scrollToItem(1)
        }
    }

    WearAutoLoadMore(
        listState = listState,
        itemCount = replyState.items.size,
        canLoadMore = !replyState.loading && !replyState.loadingMore && !replyState.ended && replySource != ReplySource.Web,
    ) {
        replyState.loadMore()
    }

    val isFav = favorites.any { it.id == feedId }
    val myUid = activeAccount?.uid

    WearListScaffold(state = listState, topPadding = 34.dp) {
        when (val detail = feedResult) {
            LoadResult.Loading -> item(key = "detail-loading") { WearLoadingRow("加载动态详情…") }
            is LoadResult.Error -> item(key = "detail-error") { WearErrorCard(detail.message) { loadDetail() } }
            LoadResult.Empty -> item(key = "detail-empty") { WearEmptyCard("动态不存在或已删除") }
            is LoadResult.Success -> {
                val data = detail.value
                val mediaUrls = data.mediaImages.map { it.sourceUrl }.ifEmpty { data.picArr }.mapNotNull(::normalizeImageUrl)
                val isMine = myUid != null && myUid == data.uid
                item(key = "detail-body") {
                    WearCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !data.isAnonymous) { data.uid?.let(onOpenUser) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                WearAvatar(data.userInfo?.userAvatar ?: data.userAvatar, size = 30.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        data.displayName.ifBlank { "酷友" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = listOfNotNull(
                                        wearRelativeTime(data.dateline).takeIf { it.isNotBlank() },
                                        data.string("device_title")?.takeIf { it.isNotBlank() },
                                        data.string("ip_location")?.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            if (detailNotice.isNotBlank()) {
                                Text(detailNotice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            }

                            if (articles.isNotEmpty()) {
                                articles.forEach { block ->
                                    when (block.type) {
                                        "title" -> block.title?.let {
                                            Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        }
                                        "text" -> block.message?.let { wearPlainText(it) }?.takeIf { it.isNotBlank() }?.let {
                                            Text(it, style = MaterialTheme.typography.bodySmall)
                                        }
                                        "image" -> normalizeImageUrl(block.url)?.let { url ->
                                            if (settings.loadImages) {
                                                AsyncImage(
                                                    model = url,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(110.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            val all = articles.mapNotNull { normalizeImageUrl(it.url) }.ifEmpty { listOf(url) }
                                                            onOpenImage(all, all.indexOf(url).coerceAtLeast(0))
                                                        },
                                                )
                                            }
                                        }
                                        "shareUrl" -> block.url?.takeIf { it.isNotBlank() }?.let { u ->
                                            WearCard(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                onClick = { onOpenLink(u, block.title) },
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Rounded.Link, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                    Text(block.title ?: u, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                data.title?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                                val body = wearPlainText(data.message.orEmpty())
                                if (body.isNotBlank()) {
                                    Text(body, style = MaterialTheme.typography.bodySmall)
                                }
                                if (settings.loadImages && mediaUrls.isNotEmpty()) {
                                    mediaUrls.take(6).forEachIndexed { idx, url ->
                                        AsyncImage(
                                            model = url,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(104.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { onOpenImage(mediaUrls, idx) },
                                        )
                                    }
                                    if (mediaUrls.size > 6) {
                                        Text(
                                            "共 ${mediaUrls.size} 张图片，点此滑动浏览",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable { onOpenImage(mediaUrls, 0) },
                                        )
                                    }
                                }
                            }

                            // Quoted / forwarded feed
                            if (!data.string("forwardSourceType").isNullOrEmpty()) {
                                val src = data.obj("forwardSourceFeed")
                                WearCard(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                                    onClick = { src?.id?.let { onOpenFeed(it, false) } },
                                ) {
                                    if (src == null) {
                                        Text("原动态已被删除", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("@${src.username.orEmpty()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                            Text(wearPlainText(src.messageTitle ?: src.message.orEmpty()), style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }

                            // Extra link card
                            data.string("extra_url")?.takeIf { it.isNotBlank() }?.let { u ->
                                WearCard(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    onClick = { onOpenLink(u, data.string("extra_title")) },
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.Link, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        Text(data.string("extra_title").orEmpty().ifBlank { u }, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            // Relation rows (topics / products / apps)
                            val relations = listOfNotNull(data.targetRow) + data.relationRows
                            if (relations.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    relations.forEach { rel ->
                                        val title = rel.title.orEmpty()
                                        val url = rel.url.orEmpty()
                                        if (title.isNotBlank()) {
                                            WearPillChip(title, selected = false) {
                                                if (url.isNotBlank()) onOpenLink(url, title) else onOpenTopic(title, rel.id)
                                            }
                                        }
                                    }
                                }
                            }

                            // Action bar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val liked = data.isLiked
                                WearCircleAction(
                                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "点赞",
                                    size = 34.dp,
                                    tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    onClick = {
                                        if (!container.session.isLogin) {
                                            container.toast("请先登录")
                                            return@WearCircleAction
                                        }
                                        scope.launch {
                                            val url = if (liked) "/v6/feed/unlike" else "/v6/feed/like"
                                            runCatching {
                                                val res = container.repository.postAction(url, id = feedId)
                                                val count = (res.dataObject?.get("count") as? JsonPrimitive)?.content
                                                feedResult = LoadResult.Success(
                                                    data.with("likenum", count ?: data.string("likenum"))
                                                        .with("userAction", JsonObject(mapOf("like" to JsonPrimitive(if (liked) 0 else 1)))),
                                                    isPublic = detail.isPublic,
                                                )
                                            }.onFailure { container.toast(it.message ?: "操作失败") }
                                        }
                                    },
                                )
                                WearCircleAction(
                                    icon = if (isFav) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = "本地收藏",
                                    size = 34.dp,
                                    tint = if (isFav) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                                    onClick = {
                                        scope.launch {
                                            val added = container.toggleFavorite(data)
                                            container.toast(if (added) "已本地收藏" else "已取消收藏")
                                        }
                                    },
                                )
                                if (activeAccount != null) {
                                    WearCircleAction(
                                        icon = Icons.Rounded.CollectionsBookmark,
                                        contentDescription = "云端收藏夹",
                                        size = 34.dp,
                                        onClick = { onOpenCollections(feedId) },
                                    )
                                }
                                WearCircleAction(
                                    icon = Icons.AutoMirrored.Rounded.Chat,
                                    contentDescription = "写评论",
                                    size = 34.dp,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    onClick = {
                                        if (activeAccount == null) container.toast("请先登录后评论")
                                        else onOpenComposer("feed_reply", feedId, "写下你的评论…")
                                    },
                                )
                                if (isMine) {
                                    WearCircleAction(
                                        icon = Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除动态",
                                        size = 34.dp,
                                        tint = MaterialTheme.colorScheme.error,
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    container.repository.postAction("/v6/feed/deleteFeed", id = feedId)
                                                    container.toast("已删除动态")
                                                    onDeleted()
                                                }.onFailure { container.toast(it.message ?: "删除失败") }
                                            }
                                        },
                                    )
                                } else {
                                    WearCircleAction(
                                        icon = Icons.Rounded.Block,
                                        contentDescription = "屏蔽作者",
                                        size = 34.dp,
                                        onClick = {
                                            val uid = data.uid ?: return@WearCircleAction
                                            scope.launch {
                                                val blocked = container.toggleBlockUser(uid)
                                                container.toast(if (blocked) "已屏蔽该作者" else "已解除屏蔽")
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

        // Comment section header + CAPTCHA unlock CTA
        item(key = "reply-header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = when {
                            replySort == WearReplySort.HotNoCaptcha -> "热门评论 · 免验证"
                            replySource == ReplySource.Api -> "全部评论 · 已解锁"
                            replySource == ReplySource.Web -> "网页版热评兜底"
                            else -> "热门评论"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    WearCircleAction(Icons.Rounded.Refresh, "刷新评论", size = 28.dp) { replyState.refresh() }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WearReplySort.entries.forEach { sort ->
                        WearPillChip(
                            label = sort.label,
                            selected = replySort == sort,
                            onClick = {
                                if (replySort != sort) {
                                    replySort = sort
                                    repliesNotice = ""
                                    replyState.refresh()
                                }
                            },
                        )
                    }
                }

                if (replySource != ReplySource.Api) {
                    Button(
                        onClick = { unlockAllReplies() },
                        enabled = !verifying,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        label = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (verifying) Icons.Rounded.VerifiedUser else Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (verifying) "正在验证…" else "解锁全部评论",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        },
                    )
                }

                if (repliesNotice.isNotBlank()) {
                    Text(
                        repliesNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }

        if (replyState.loading && replyState.items.isEmpty()) {
            item(key = "reply-loading") { WearLoadingRow("加载评论…") }
        }
        val replyErr = replyState.error
        if (replyErr != null && replyState.items.isEmpty()) {
            item(key = "reply-err") { WearErrorCard(replyErr) { replyState.refresh() } }
        }

        itemsIndexed(items = replyState.items, key = { idx, it -> "r_${idx}_${it.id ?: ""}" }) { _, reply ->
            val isReplyMine = myUid != null && myUid == reply.uid
            WearReplyCard(
                reply = reply,
                loadImages = settings.loadImages,
                canDelete = isReplyMine,
                onOpenUser = { reply.uid?.let(onOpenUser) },
                onOpenImage = onOpenImage,
                onOpenThread = { onOpenSubReply(reply) },
                onReply = {
                    val rid = reply.id ?: return@WearReplyCard
                    if (activeAccount == null) container.toast("请先登录")
                    else onOpenComposer("reply", rid, "回复 ${reply.displayName}…")
                },
                onDelete = {
                    val rid = reply.id ?: return@WearReplyCard
                    scope.launch {
                        runCatching {
                            container.repository.postAction("/v6/feed/deleteReply", id = rid)
                            replyState.removeById(rid)
                            container.toast("已删除回复")
                        }.onFailure { container.toast(it.message ?: "删除失败") }
                    }
                },
                onLike = {
                    val rid = reply.id ?: return@WearReplyCard
                    if (!container.session.isLogin) {
                        container.toast("请先登录")
                        return@WearReplyCard
                    }
                    scope.launch {
                        val liked = reply.isLiked
                        val url = if (liked) "/v6/feed/unLikeReply" else "/v6/feed/likeReply"
                        runCatching {
                            val res = container.repository.postAction(url, id = rid)
                            val count = res.dataText ?: reply.string("likenum")
                            replyState.replaceById(rid) {
                                it.with("likenum", count)
                                    .with("userAction", JsonObject(mapOf("like" to JsonPrimitive(if (liked) 0 else 1))))
                            }
                        }.onFailure { container.toast(it.message ?: "操作失败") }
                    }
                },
            )
        }

        if (!replyState.loading && replyState.error == null && replyState.items.isEmpty()) {
            item(key = "reply-empty") { WearEmptyCard("暂无评论") }
        }

        item(key = "reply-footer") {
            WearLoadMoreButton(
                loadingMore = replyState.loadingMore,
                ended = replyState.ended || replySource == ReplySource.Web,
                hasItems = replyState.items.isNotEmpty(),
                onLoadMore = { replyState.loadMore() },
            )
        }
    }
}

@Composable
private fun WearReplyCard(
    reply: Datum,
    loadImages: Boolean,
    canDelete: Boolean = false,
    onOpenUser: () -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
    onOpenThread: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit = {},
    onLike: () -> Unit,
) {
    val subRows = reply.replyRows
    val replyCount = reply.int("replynum") ?: subRows.size
    val pic = normalizeImageUrl(reply.pic)
    val liked = reply.isLiked

    WearCard(onClick = onOpenThread) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                WearAvatar(reply.userInfo?.userAvatar ?: reply.userAvatar, size = 20.dp, onClick = onOpenUser)
                Text(
                    reply.displayName.ifBlank { "酷友" },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(wearRelativeTime(reply.dateline), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(wearPlainText(reply.message.orEmpty()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            if (loadImages && pic != null) {
                AsyncImage(
                    model = pic,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(96.dp)
                        .height(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenImage(reply.picArr.mapNotNull(::normalizeImageUrl).ifEmpty { listOf(pic) }, 0) },
                )
            }
            if (subRows.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    subRows.take(2).forEach { sub ->
                        Text(
                            "${sub.displayName}: ${wearPlainText(sub.message.orEmpty())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (replyCount > 2) {
                        Text(
                            "查看全部 $replyCount 条回复",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onLike).padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "赞",
                        tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        wearCountLabel(reply.int("likenum")).ifBlank { "赞" },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onReply).padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "回复", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                    Text(
                        if (replyCount > 0) "$replyCount 回复" else "回复",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (canDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp).clickable(onClick = onDelete),
                    )
                }
            }
        }
    }
}

@Composable
fun WearSubReplyScreen(
    container: WearContainer,
    origin: Datum,
    onOpenUser: (String) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
    onOpenComposer: (targetType: String, targetId: String, hint: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    val activeAccount by container.activeAccount.collectAsState()
    val myUid = activeAccount?.uid
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val originId = origin.id.orEmpty()

    var source by remember(originId) { mutableStateOf(ReplySource.Web) }
    var notice by remember(originId) { mutableStateOf("") }
    var verifying by remember(originId) { mutableStateOf(false) }

    val state = remember(originId) {
        WearPagedState(scope) { page ->
            val res = container.repository.subReplies(originId, page)
            source = res.source
            if (page.page == 1 && res.result is LoadResult.Error && res.source == ReplySource.Web) {
                notice = "当前展示预览回复，完成验证可加载全部楼中楼"
                LoadResult.Success(origin.replyRows)
            } else {
                res.result
            }
        }
    }

    LaunchedEffect(originId) { state.ensureStarted() }

    WearAutoLoadMore(
        listState = listState,
        itemCount = state.items.size,
        canLoadMore = !state.loading && !state.loadingMore && !state.ended && source == ReplySource.Api,
    ) { state.loadMore() }

    fun unlockAll() {
        if (verifying) return
        verifying = true
        scope.launch {
            try {
                when (val res = container.repository.subRepliesVerified(originId, Page(1), forceCaptcha = true)) {
                    is LoadResult.Success -> {
                        source = ReplySource.Api
                        notice = ""
                        state.replaceFirstPage(res.value, isPublic = false)
                        container.toast("已解锁全部回复")
                    }
                    LoadResult.Empty -> {
                        source = ReplySource.Api
                        notice = ""
                        state.replaceFirstPage(emptyList(), isPublic = false)
                    }
                    is LoadResult.Error -> {
                        notice = res.message
                        container.toast(res.message)
                    }
                    LoadResult.Loading -> Unit
                }
            } finally {
                verifying = false
            }
        }
    }

    WearListScaffold(state = listState, topPadding = 34.dp) {
        item(key = "origin") {
            WearReplyCard(
                reply = origin,
                loadImages = settings.loadImages,
                onOpenUser = { origin.uid?.let(onOpenUser) },
                onOpenImage = onOpenImage,
                onOpenThread = {},
                onReply = {
                    if (activeAccount == null) container.toast("请先登录")
                    else onOpenComposer("reply", originId, "回复 ${origin.displayName}…")
                },
                onLike = {},
            )
        }
        if (source != ReplySource.Api) {
            item(key = "unlock") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = { unlockAll() },
                        enabled = !verifying,
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        label = { Text(if (verifying) "正在验证…" else "解锁全部回复", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    )
                    if (notice.isNotBlank()) {
                        Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                }
            }
        }
        itemsIndexed(items = state.items, key = { idx, it -> "sr_${idx}_${it.id ?: ""}" }) { _, sub ->
            val canDel = myUid != null && myUid == sub.uid
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearAvatar(sub.userInfo?.userAvatar ?: sub.userAvatar, size = 18.dp) { sub.uid?.let(onOpenUser) }
                        Text(sub.displayName.ifBlank { "酷友" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(wearRelativeTime(sub.dateline), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(wearPlainText(sub.message.orEmpty()), style = MaterialTheme.typography.bodySmall)
                    if (canDel && sub.id != null) {
                        Text(
                            "删除",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.clickable {
                                scope.launch {
                                    runCatching {
                                        container.repository.postAction("/v6/feed/deleteReply", id = sub.id)
                                        state.removeById(sub.id)
                                    }.onFailure { container.toast(it.message ?: "删除失败") }
                                }
                            },
                        )
                    }
                }
            }
        }
        item(key = "footer") {
            WearLoadMoreButton(state.loadingMore, state.ended || source != ReplySource.Api, state.items.isNotEmpty()) { state.loadMore() }
        }
    }
}

@Composable
fun WearUserScreen(
    container: WearContainer,
    uid: String,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenUserList: (type: String, uid: String, title: String) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    val blocked by container.blockedUids.collectAsState()
    val follows by container.localFollows.collectAsState()
    val listState = remember(uid) { container.retained.listState("scroll_user_$uid") }
    var space by remember(uid) {
        val cached = container.retained.getDetail("user_$uid")
        mutableStateOf<LoadResult<Datum>>(if (cached != null) LoadResult.Success(cached) else LoadResult.Loading)
    }
    val feeds = remember(uid) { container.retained.paged("user_feeds_$uid") { page -> container.repository.userFeed(uid, page) } }

    LaunchedEffect(uid) {
        if (space !is LoadResult.Success) {
            val res = container.repository.userSpace(uid)
            space = res
            if (res is LoadResult.Success) container.retained.putDetail("user_$uid", res.value)
        }
        feeds.ensureStarted()
    }

    WearAutoLoadMore(listState, feeds.items.size, !feeds.loading && !feeds.loadingMore && !feeds.ended) { feeds.loadMore() }

    WearListScaffold(state = listState, topPadding = 34.dp) {
        when (val s = space) {
            LoadResult.Loading -> item(key = "u-loading") { WearLoadingRow("加载主页…") }
            is LoadResult.Error -> item(key = "u-err") { WearErrorCard(s.message) { scope.launch { space = container.repository.userSpace(uid) } } }
            LoadResult.Empty -> item(key = "u-empty") { WearEmptyCard("未找到该用户") }
            is LoadResult.Success -> {
                val u = s.value
                val realUid = u.uid ?: uid
                val isFollowing = u.int("isFollow") == 1
                val isLocal = follows.any { it.id == realUid && it.type == "user" }
                val isBlocked = realUid in blocked
                item(key = "u-header") {
                    WearCard {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            WearAvatar(u.userAvatar, size = 46.dp)
                            Text(u.username ?: "用户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("LV${u.int("level") ?: 0}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            u.string("bio")?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                WearPillChip("粉丝 ${u.int("fans") ?: 0}", selected = false) { onOpenUserList("FAN", realUid, "粉丝") }
                                WearPillChip("关注 ${u.int("follow") ?: 0}", selected = false) { onOpenUserList("FOLLOW", realUid, "关注") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                WearPillChip("赞过", selected = false) { onOpenUserList("LIKE", realUid, "赞过") }
                                WearPillChip("回复", selected = false) { onOpenUserList("REPLY", realUid, "回复") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch {
                                            if (container.session.isLogin) {
                                                val url = if (isFollowing) "/v6/user/unfollow" else "/v6/user/follow"
                                                runCatching {
                                                    val res = container.repository.postAction(url, uid = realUid)
                                                    val next = res.dataText?.toIntOrNull() ?: if (isFollowing) 0 else 1
                                                    space = LoadResult.Success(u.with("isFollow", next))
                                                    container.toast(if (isFollowing) "已取消关注" else "已关注")
                                                }.onFailure { container.toast(it.message ?: "操作失败") }
                                            } else {
                                                val added = container.toggleLocalFollow(realUid, u.username.orEmpty(), u.userAvatar.orEmpty(), "user")
                                                container.toast(if (added) "已本地关注" else "已取消本地关注")
                                            }
                                        }
                                    },
                                    modifier = Modifier.height(34.dp),
                                ) {
                                    Icon(if (isFollowing || isLocal) Icons.Rounded.PersonRemove else Icons.Rounded.PersonAdd, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isFollowing || isLocal) "已关注" else if (container.session.isLogin) "关注" else "本地关注", style = MaterialTheme.typography.labelSmall)
                                }
                                WearCircleAction(
                                    Icons.Rounded.Block,
                                    "屏蔽",
                                    size = 34.dp,
                                    tint = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                ) {
                                    scope.launch {
                                        val b = container.toggleBlockUser(realUid)
                                        container.toast(if (b) "已屏蔽" else "已解除屏蔽")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "u-label") { WearSectionLabel("Ta 的动态") }
        itemsIndexed(items = feeds.items, key = { idx, it -> "uf_${idx}_${it.id ?: ""}" }) { _, feed ->
            val id = feed.id ?: return@itemsIndexed
            WearFeedCard(feed, settings.loadImages, { onOpenFeed(id, false) }, { onOpenFeed(id, true) }, {}, {}, onOpenImage)
        }
        item(key = "u-footer") { WearLoadMoreButton(feeds.loadingMore, feeds.ended, feeds.items.isNotEmpty()) { feeds.loadMore() } }
    }
}

@Composable
fun WearTopicScreen(
    container: WearContainer,
    tag: String?,
    id: String?,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    var detail by remember(tag, id) { mutableStateOf<LoadResult<Datum>>(LoadResult.Loading) }
    var resolvedId by remember(tag, id) { mutableStateOf(id.orEmpty()) }
    var resolvedTitle by remember(tag, id) { mutableStateOf(tag.orEmpty()) }
    val feeds = remember(resolvedId, resolvedTitle) {
        WearPagedState(scope) { page ->
            if (resolvedId.isNotBlank() && resolvedTitle.isNotBlank()) {
                container.repository.topicFeed(resolvedId, resolvedTitle, page)
            } else LoadResult.Empty
        }
    }

    LaunchedEffect(tag, id) {
        val res = container.repository.topicDetail(tag?.takeIf { it.isNotBlank() }, id?.takeIf { it.isNotBlank() })
        detail = res
        if (res is LoadResult.Success) {
            resolvedId = res.value.id.orEmpty()
            resolvedTitle = res.value.title.orEmpty()
        }
    }
    LaunchedEffect(resolvedId, resolvedTitle) {
        if (resolvedId.isNotBlank() && resolvedTitle.isNotBlank()) feeds.ensureStarted()
    }

    WearListScaffold(topPadding = 34.dp) {
        when (val d = detail) {
            LoadResult.Loading -> item(key = "t-loading") { WearLoadingRow("加载话题…") }
            is LoadResult.Error -> item(key = "t-err") { WearErrorCard(d.message) {} }
            LoadResult.Empty -> item(key = "t-empty") { WearEmptyCard("未找到该话题") }
            is LoadResult.Success -> {
                val t = d.value
                val following = t.userAction?.int("follow") == 1
                item(key = "t-header") {
                    WearCard {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            normalizeImageUrl(t.logo ?: t.pic)?.let { url ->
                                AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
                            }
                            Text(t.title ?: tag ?: "话题", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            t.description?.takeIf { it.isNotBlank() }?.let {
                                Text(wearPlainText(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 3)
                            }
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        if (container.session.isLogin) {
                                            runCatching {
                                                if (t.entityType == "topic") {
                                                    container.repository.getAction(
                                                        if (following) "/v6/feed/unFollowTag" else "/v6/feed/followTag",
                                                        listOf("tag" to t.title.orEmpty()),
                                                    )
                                                } else {
                                                    container.repository.postAction(
                                                        "/v6/product/changeFollowStatus",
                                                        fields = listOf("id" to t.id.orEmpty(), "status" to if (following) "0" else "1"),
                                                    )
                                                }
                                                detail = LoadResult.Success(t.with("userAction", JsonObject(mapOf("follow" to JsonPrimitive(if (following) 0 else 1)))))
                                                container.toast(if (following) "已取消关注" else "已关注")
                                            }.onFailure { container.toast(it.message ?: "操作失败") }
                                        } else {
                                            val added = container.toggleLocalFollow(t.id.orEmpty(), t.title.orEmpty(), t.logo.orEmpty(), "topic")
                                            container.toast(if (added) "已本地关注" else "已取消本地关注")
                                        }
                                    }
                                },
                                modifier = Modifier.height(34.dp),
                            ) {
                                Text(if (following) "已关注" else if (container.session.isLogin) "关注话题" else "本地关注", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        itemsIndexed(items = feeds.items, key = { idx, it -> "tf_${idx}_${it.id ?: ""}" }) { _, feed ->
            val fid = feed.id ?: return@itemsIndexed
            WearFeedCard(feed, settings.loadImages, { onOpenFeed(fid, false) }, { onOpenFeed(fid, true) }, {}, { feed.uid?.let(onOpenUser) }, onOpenImage)
        }
        item(key = "tf-footer") { WearLoadMoreButton(feeds.loadingMore, feeds.ended, feeds.items.isNotEmpty()) { feeds.loadMore() } }
    }
}

@Composable
fun WearAppDetailScreen(container: WearContainer, appId: String) {
    var result by remember(appId) { mutableStateOf<LoadResult<Datum>>(LoadResult.Loading) }
    LaunchedEffect(appId) { result = container.repository.appInfo(appId) }
    WearListScaffold(topPadding = 34.dp) {
        when (val r = result) {
            LoadResult.Loading -> item { WearLoadingRow("加载应用信息…") }
            is LoadResult.Error -> item { WearErrorCard(r.message) {} }
            LoadResult.Empty -> item { WearEmptyCard("未找到该应用") }
            is LoadResult.Success -> {
                val a = r.value
                item {
                    WearCard {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            normalizeImageUrl(a.logo ?: a.pic)?.let { url ->
                                AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
                            }
                            Text(a.title ?: "应用", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text(
                                listOfNotNull(
                                    a.string("apkversionname")?.let { "v$it" },
                                    a.string("apksize"),
                                    a.string("score")?.let { "$it 分" },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(wearPlainText(a.string("introduce") ?: a.description.orEmpty()), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

/** Generic upstream `/v6/page/dataList` screen with sortSelectCard support and retained scroll state. */
@Composable
fun WearDataListScreen(
    container: WearContainer,
    url: String,
    title: String,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenLink: (String, String?) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
) {
    val settings by container.settings.collectAsState()
    var currentUrl by remember(url) { mutableStateOf(url) }
    var sorts by remember(url) { mutableStateOf(container.retained.getCategories("dlsorts_$url")) }
    val listState = remember(currentUrl) { container.retained.listState("scroll_dl_$currentUrl") }

    val state = remember(currentUrl) {
        container.retained.paged("dl_$currentUrl") { page ->
            val res = container.repository.dataList(currentUrl, title, page, includeConfigCard = true)
            if (res is LoadResult.Success && page.page == 1) {
                res.value.firstOrNull { it.entityTemplate == "sortSelectCard" }?.let { card ->
                    val opts = card.entities.filter { !it.title.isNullOrBlank() && !it.url.isNullOrBlank() }
                    if (opts.isNotEmpty()) {
                        sorts = opts
                        container.retained.putCategories("dlsorts_$url", opts)
                    }
                }
                LoadResult.Success(res.value.filterNot { it.entityTemplate == "configCard" || it.entityTemplate == "sortSelectCard" })
            } else {
                res
            }
        }
    }
    LaunchedEffect(currentUrl) { state.ensureStarted() }

    WearAutoLoadMore(listState, state.items.size, !state.loading && !state.loadingMore && !state.ended) { state.loadMore() }

    WearListScaffold(state = listState, topPadding = 34.dp) {
        if (title.isNotBlank()) item(key = "dl-title") { WearSectionLabel(title) }
        if (sorts.isNotEmpty()) {
            item(key = "dl-sorts") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    sorts.forEach { opt ->
                        WearPillChip(opt.title.orEmpty(), selected = currentUrl == opt.url) {
                            opt.url?.takeIf { it.isNotBlank() }?.let { currentUrl = it }
                        }
                    }
                }
            }
        }
        if (state.loading && state.items.isEmpty()) item { WearLoadingRow() }
        state.error?.takeIf { state.items.isEmpty() }?.let { item { WearErrorCard(it) { state.refresh() } } }
        itemsIndexed(items = state.items, key = { idx, it -> "dl_${idx}_${it.entityType}_${it.id ?: it.entityId ?: ""}" }) { _, item ->
            WearEntityRow(item, settings.loadImages, { onOpenFeed(it, false) }, { onOpenFeed(it, true) }, {}, onOpenUser, onOpenTopic, onOpenApp, onOpenLink, onOpenImage)
        }
        if (!state.loading && state.error == null && state.items.isEmpty()) item { WearEmptyCard("暂无内容") }
        item { WearLoadMoreButton(state.loadingMore, state.ended, state.items.isNotEmpty()) { state.loadMore() } }
    }
}

/** Generic upstream user/collection list screen (FOLLOW, FAN, LIKE, REPLY, COLLECTION_ITEM) with retained scroll state. */
@Composable
fun WearUserListScreen(
    container: WearContainer,
    type: String,
    uid: String?,
    id: String?,
    title: String,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenLink: (String, String?) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val url = when (type) {
        "FEED" -> "/v6/user/feedList"
        "FOLLOW", "USER_FOLLOW" -> "/v6/user/followList"
        "APK" -> "/v6/user/apkFollowList"
        "FAN" -> "/v6/user/fansList"
        "LIKE" -> "/v6/user/likeList"
        "REPLY" -> "/v6/user/replyList"
        "REPLYME" -> "/v6/user/replyToMeList"
        else -> "/v6/collection/itemList"
    }
    val cacheKey = "ul_${type}_${uid.orEmpty()}_${id.orEmpty()}"
    val listState = remember(cacheKey) { container.retained.listState("scroll_$cacheKey") }

    val state = remember(cacheKey) {
        container.retained.paged(cacheKey) { page ->
            container.repository.dataListFromUrl(
                url,
                buildList {
                    if (type == "FEED") {
                        add("showAnonymous" to "0")
                        add("isIncludeTop" to "1")
                    }
                    if (type == "COLLECTION_ITEM") id?.takeIf { it.isNotBlank() }?.let { add("id" to it) }
                    else uid?.takeIf { it.isNotBlank() }?.let { add("uid" to it) }
                    addAll(page.query())
                },
            )
        }
    }
    LaunchedEffect(cacheKey) { state.ensureStarted() }

    WearAutoLoadMore(listState, state.items.size, !state.loading && !state.loadingMore && !state.ended) { state.loadMore() }

    WearListScaffold(state = listState, topPadding = 34.dp) {
        if (title.isNotBlank()) item(key = "ul-title") { WearSectionLabel(title) }
        if (state.loading && state.items.isEmpty()) item { WearLoadingRow() }
        state.error?.takeIf { state.items.isEmpty() }?.let { item { WearErrorCard(it) { state.refresh() } } }
        itemsIndexed(items = state.items, key = { idx, it -> "ul_${idx}_${type}_${it.id ?: it.entityId ?: ""}" }) { _, item ->
            WearEntityRow(item, settings.loadImages, { onOpenFeed(it, false) }, { onOpenFeed(it, true) }, {}, onOpenUser, onOpenTopic, onOpenApp, onOpenLink, onOpenImage)
        }
        if (!state.loading && state.error == null && state.items.isEmpty()) item { WearEmptyCard("暂无内容") }
        item { WearLoadMoreButton(state.loadingMore, state.ended, state.items.isNotEmpty()) { state.loadMore() } }
    }
}
