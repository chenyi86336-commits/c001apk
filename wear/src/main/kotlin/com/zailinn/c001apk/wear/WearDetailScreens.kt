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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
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
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
    onOpenSubReply: (Datum) -> Unit,
    onOpenComposer: (targetType: String, targetId: String, hint: String) -> Unit,
    onOpenCollections: (feedId: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    val favorites by container.favorites.collectAsState()
    val activeAccount by container.activeAccount.collectAsState()
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)

    var feedResult by remember(feedId) { mutableStateOf<LoadResult<Datum>>(LoadResult.Loading) }
    var articles by remember(feedId) { mutableStateOf<List<FeedArticle>>(emptyList()) }
    var detailNotice by remember(feedId) { mutableStateOf("") }

    var replySort by remember(feedId) { mutableStateOf(WearReplySort.HotNoCaptcha) }
    var replySource by remember(feedId) { mutableStateOf(ReplySource.Hot) }
    var repliesNotice by remember(feedId) { mutableStateOf("") }
    var verifying by remember(feedId) { mutableStateOf(false) }

    val replyState = remember(feedId, replySort) {
        WearPagedState(scope) { page ->
            if (replySort == WearReplySort.HotNoCaptcha) {
                val res = container.repository.hotReplies(feedId, page)
                replySource = ReplySource.Hot
                if (res is LoadResult.Error && page.page == 1) {
                    val web = container.repository.webReplies(feedId)
                    if (web is LoadResult.Success) {
                        replySource = ReplySource.Web
                        return@WearPagedState web
                    }
                }
                res
            } else {
                // First try non-prompting full reply API (works instantly if SESSID is already verified).
                val (res, source) = container.repository.feedRepliesWithoutPrompt(
                    feedId, replySort.listType, page, replySort.fromAuthor,
                )
                replySource = source
                if (page.page == 1 && source != ReplySource.Api) {
                    repliesNotice = when (source) {
                        ReplySource.Hot -> "需要人机验证才能按「${replySort.label}」查看，当前显示免验证热评"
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
                articles = runCatching { FeedArticle.parse(res.value) }.getOrDefault(emptyList())
                detailNotice = when {
                    !res.isPublic -> ""
                    res.value.string("issummary") == "1" -> "当前为摘要，登录后查看全文"
                    else -> "游客模式阅读"
                }
                container.recordHistory(res.value)
            }
        }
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
                        replyState.replaceContents(res.value, isEnded = res.value.isEmpty(), noticeError = null)
                        container.toast("已解锁全部评论")
                    }
                    LoadResult.Empty -> {
                        replySort = targetSort
                        replySource = ReplySource.Api
                        repliesNotice = ""
                        replyState.replaceContents(emptyList(), isEnded = true, noticeError = null)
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
        loadDetail()
        replyState.ensureStarted()
        if (scrollToReplies) {
            listState.scrollToItem(2)
        }
    }
    LaunchedEffect(replySort) {
        replyState.ensureStarted()
    }

    val isFav = favorites.any { it.id == feedId }

    WearListScaffold(state = listState, topPadding = 30.dp) {
        when (val detail = feedResult) {
            LoadResult.Loading -> item(key = "detail-loading") { WearLoadingRow("加载动态详情…") }
            is LoadResult.Error -> item(key = "detail-error") { WearErrorCard(detail.message) { loadDetail() } }
            LoadResult.Empty -> item(key = "detail-empty") { WearEmptyCard("动态不存在或已删除") }
            is LoadResult.Success -> {
                val data = detail.value
                val mediaUrls = data.mediaImages.map { it.sourceUrl }.ifEmpty { data.picArr }.mapNotNull(::normalizeImageUrl)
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
                                Text(
                                    detailNotice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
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
                                            "共 ${mediaUrls.size} 张图片，点任意图片滑动浏览",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable { onOpenImage(mediaUrls, 0) },
                                        )
                                    }
                                }
                            }

                            // Topics / tags row
                            val tags = data.strings("tags")
                            if (tags.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    tags.forEach { tag ->
                                        WearPillChip("#$tag", selected = false) { onOpenTopic(tag, null) }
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
                                        if (activeAccount == null) {
                                            container.toast("请先登录后评论")
                                        } else {
                                            onOpenComposer("feed_reply", feedId, "写下你的评论…")
                                        }
                                    },
                                )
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

                // Sort chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WearReplySort.entries.forEach { sort ->
                        WearPillChip(
                            label = sort.label,
                            selected = replySort == sort,
                            onClick = {
                                replySort = sort
                                repliesNotice = ""
                            },
                        )
                    }
                }

                // Prominent unlock button whenever full API replies are gated or user is on hot-only mode.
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

        items(items = replyState.items, key = { "r_${it.id ?: it.hashCode()}" }) { reply ->
            WearReplyCard(
                reply = reply,
                loadImages = settings.loadImages,
                onOpenUser = { reply.uid?.let(onOpenUser) },
                onOpenImage = onOpenImage,
                onOpenThread = { onOpenSubReply(reply) },
                onReply = {
                    val rid = reply.id ?: return@WearReplyCard
                    if (activeAccount == null) container.toast("请先登录")
                    else onOpenComposer("reply", rid, "回复 ${reply.displayName}…")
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
    onOpenUser: () -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
    onOpenThread: () -> Unit,
    onReply: () -> Unit,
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
                Text(
                    wearRelativeTime(reply.dateline),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                wearPlainText(reply.message.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (loadImages && pic != null) {
                AsyncImage(
                    model = pic,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(96.dp)
                        .height(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenImage(listOf(pic), 0) },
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
                    Icon(
                        Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "回复",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        if (replyCount > 0) "$replyCount 回复" else "回复",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

    fun unlockAll() {
        if (verifying) return
        verifying = true
        scope.launch {
            try {
                when (val res = container.repository.subRepliesVerified(originId, Page(1), forceCaptcha = true)) {
                    is LoadResult.Success -> {
                        source = ReplySource.Api
                        notice = ""
                        state.replaceContents(res.value, isEnded = res.value.isEmpty(), noticeError = null)
                        container.toast("已解锁全部回复")
                    }
                    LoadResult.Empty -> {
                        source = ReplySource.Api
                        notice = ""
                        state.replaceContents(emptyList(), isEnded = true, noticeError = null)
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

    WearListScaffold(state = listState, topPadding = 30.dp) {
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
        items(items = state.items, key = { "sr_${it.id ?: it.hashCode()}" }) { sub ->
            WearCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearAvatar(sub.userInfo?.userAvatar ?: sub.userAvatar, size = 18.dp) { sub.uid?.let(onOpenUser) }
                        Text(sub.displayName.ifBlank { "酷友" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(wearRelativeTime(sub.dateline), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(wearPlainText(sub.message.orEmpty()), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item(key = "footer") {
            WearLoadMoreButton(state.loadingMore, state.ended || source != ReplySource.Api, state.items.isNotEmpty()) {
                state.loadMore()
            }
        }
    }
}

@Composable
fun WearUserScreen(
    container: WearContainer,
    uid: String,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    val blocked by container.blockedUids.collectAsState()
    val follows by container.localFollows.collectAsState()
    var space by remember(uid) { mutableStateOf<LoadResult<Datum>>(LoadResult.Loading) }
    val feeds = remember(uid) { WearPagedState(scope) { page -> container.repository.userFeed(uid, page) } }

    LaunchedEffect(uid) {
        space = container.repository.userSpace(uid)
        feeds.ensureStarted()
    }

    WearListScaffold(topPadding = 30.dp) {
        when (val s = space) {
            LoadResult.Loading -> item(key = "u-loading") { WearLoadingRow("加载主页…") }
            is LoadResult.Error -> item(key = "u-err") { WearErrorCard(s.message) { scope.launch { space = container.repository.userSpace(uid) } } }
            LoadResult.Empty -> item(key = "u-empty") { WearEmptyCard("未找到该用户") }
            is LoadResult.Success -> {
                val u = s.value
                val isFollowing = u.int("isFollow") == 1
                val isLocal = follows.any { it.id == uid && it.type == "user" }
                val isBlocked = uid in blocked
                item(key = "u-header") {
                    WearCard {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            WearAvatar(u.userAvatar, size = 46.dp)
                            Text(u.username ?: "用户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val stats = "LV${u.int("level") ?: 0} · 粉丝 ${u.int("fans") ?: 0} · 关注 ${u.int("follow") ?: 0}"
                            Text(stats, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            u.string("bio")?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch {
                                            if (container.session.isLogin) {
                                                val url = if (isFollowing) "/v6/user/unfollow" else "/v6/user/follow"
                                                runCatching {
                                                    val res = container.repository.postAction(url, uid = uid)
                                                    val next = res.dataText?.toIntOrNull() ?: if (isFollowing) 0 else 1
                                                    space = LoadResult.Success(u.with("isFollow", next))
                                                    container.toast(if (isFollowing) "已取消关注" else "已关注")
                                                }.onFailure { container.toast(it.message ?: "操作失败") }
                                            } else {
                                                val added = container.toggleLocalFollow(uid, u.username.orEmpty(), u.userAvatar.orEmpty(), "user")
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
                                        val b = container.toggleBlockUser(uid)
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
        items(items = feeds.items, key = { "uf_${it.id ?: it.hashCode()}" }) { feed ->
            val id = feed.id ?: return@items
            WearFeedCard(
                item = feed,
                loadImages = settings.loadImages,
                onOpen = { onOpenFeed(id, false) },
                onOpenReplies = { onOpenFeed(id, true) },
                onLike = {},
                onOpenUser = {},
                onOpenImage = onOpenImage,
            )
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

    WearListScaffold(topPadding = 30.dp) {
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
        items(items = feeds.items, key = { "tf_${it.id ?: it.hashCode()}" }) { feed ->
            val fid = feed.id ?: return@items
            WearFeedCard(feed, settings.loadImages, { onOpenFeed(fid, false) }, { onOpenFeed(fid, true) }, {}, { feed.uid?.let(onOpenUser) }, onOpenImage)
        }
        item(key = "tf-footer") { WearLoadMoreButton(feeds.loadingMore, feeds.ended, feeds.items.isNotEmpty()) { feeds.loadMore() } }
    }
}

@Composable
fun WearAppDetailScreen(container: WearContainer, appId: String) {
    var result by remember(appId) { mutableStateOf<LoadResult<Datum>>(LoadResult.Loading) }
    LaunchedEffect(appId) { result = container.repository.appInfo(appId) }
    WearListScaffold(topPadding = 30.dp) {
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
                            Text(
                                wearPlainText(a.string("introduce") ?: a.description.orEmpty()),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}
