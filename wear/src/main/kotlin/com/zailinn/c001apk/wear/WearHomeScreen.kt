package com.zailinn.c001apk.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import com.zailinn.c001apk.core.model.Datum
import com.zailinn.c001apk.core.model.LoadResult
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class WearHomeTab(val label: String) {
    Feed("动态"),
    Hot("热榜"),
    Coolpic("酷图"),
    Topic("话题"),
    Product("数码"),
    Apps("应用"),
}

@Composable
fun WearHomeScreen(
    container: WearContainer,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMine: () -> Unit,
    onOpenCompose: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val generation by container.sessionGeneration.collectAsState()
    val unread by container.unreadTotal.collectAsState()
    val activeAccount by container.activeAccount.collectAsState()
    val scope = rememberCoroutineScope()

    val initialTab = remember {
        WearHomeTab.entries.firstOrNull { it.name == settings.startTab } ?: WearHomeTab.Feed
    }
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)

    val feedStates = remember(generation) {
        WearHomeTab.entries.associateWith { tab ->
            WearPagedState(scope) { page ->
                when (tab) {
                    WearHomeTab.Feed -> container.repository.homeFeed(page, firstLaunch = 1, installTime = "")
                    WearHomeTab.Hot -> container.repository.dataList("/page?url=V9_HOME_TAB_RANKING", "热榜", page, hideFolded = true)
                    WearHomeTab.Coolpic -> container.repository.dataList("/page?url=V11_FIND_COOLPIC", "酷图", page, hideFolded = true)
                    WearHomeTab.Topic -> container.repository.dataListFromUrl(
                        "/v6/page/dataList",
                        listOf("url" to "V11_VERTICAL_TOPIC", "title" to "话题", "page" to page.page.toString()),
                    )
                    WearHomeTab.Product -> container.repository.dataListFromUrl("/v6/product/categoryList")
                    WearHomeTab.Apps -> container.repository.dataList("/page?url=V9_HOME_TAB_APP", "应用", page)
                }
            }
        }
    }

    val currentState = feedStates.getValue(selectedTab)
    LaunchedEffect(selectedTab, generation) {
        currentState.ensureStarted()
    }

    suspend fun toggleLike(item: Datum) {
        val id = item.id ?: return
        if (!container.session.isLogin) {
            container.toast("请先登录后点赞")
            return
        }
        val liked = item.isLiked
        val url = if (liked) "/v6/feed/unlike" else "/v6/feed/like"
        val optimisticCount = item.int("likenum")?.let { (it + if (liked) -1 else 1).coerceAtLeast(0) }
        currentState.replaceById(id) {
            it.with("likenum", optimisticCount?.toString() ?: it.string("likenum"))
                .with("userAction", JsonObject(mapOf("like" to JsonPrimitive(if (liked) 0 else 1))))
        }
        runCatching {
            val res = container.repository.postAction(url, id = id)
            val realCount = (res.dataObject?.get("count") as? JsonPrimitive)?.content
            if (realCount != null) {
                currentState.replaceById(id) { it.with("likenum", realCount) }
            }
        }.onFailure { err ->
            currentState.replaceById(id) { item }
            container.toast(err.message ?: "点赞失败")
        }
    }

    WearListScaffold(state = listState, topPadding = 30.dp) {
        // Quick action bar tuned for one-thumb watch reach.
        item(key = "header-actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WearCircleAction(Icons.Rounded.Search, "搜索", onClick = onOpenSearch)
                if (activeAccount != null) {
                    WearCircleAction(
                        Icons.Rounded.Add,
                        "发动态",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onOpenCompose,
                    )
                }
                WearCircleAction(
                    Icons.Rounded.Person,
                    "我的",
                    badgeCount = unread,
                    onClick = onOpenMine,
                )
                WearCircleAction(
                    Icons.Rounded.Refresh,
                    "刷新",
                    onClick = {
                        currentState.refresh()
                        scope.launch { listState.scrollToItem(0) }
                    },
                )
            }
        }

        // Scrollable pill tabs.
        item(key = "header-tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WearHomeTab.entries.forEach { tab ->
                    WearPillChip(
                        label = tab.label,
                        selected = selectedTab == tab,
                        onClick = {
                            if (selectedTab == tab) {
                                currentState.refresh()
                            } else {
                                selectedTab = tab
                            }
                        },
                    )
                }
            }
        }

        if (currentState.loading && currentState.items.isEmpty()) {
            item(key = "loading") { WearLoadingRow("正在获取${selectedTab.label}…") }
        }
        val err = currentState.error
        if (err != null && currentState.items.isEmpty()) {
            item(key = "error") { WearErrorCard(err) { currentState.refresh() } }
        }

        items(
            items = currentState.items.filterNot { it.entityType == "card" && it.entityTemplate in setOf("imageCarouselCard_1", "iconMiniScrollCard", "iconLinkGridCard") },
            key = { "${selectedTab.name}_${it.entityType}_${it.id ?: it.entityId ?: it.hashCode()}" },
        ) { item ->
            WearEntityRow(
                item = item,
                loadImages = settings.loadImages,
                onOpenFeed = { id -> onOpenFeed(id, false) },
                onOpenReplies = { id -> onOpenFeed(id, true) },
                onLike = { scope.launch { toggleLike(item) } },
                onOpenUser = onOpenUser,
                onOpenTopic = onOpenTopic,
                onOpenApp = onOpenApp,
                onOpenImage = onOpenImage,
            )
        }

        if (!currentState.loading && currentState.error == null && currentState.items.isEmpty()) {
            item(key = "empty") { WearEmptyCard("暂无${selectedTab.label}内容") }
        }

        item(key = "footer") {
            WearLoadMoreButton(
                loadingMore = currentState.loadingMore,
                ended = currentState.ended || selectedTab == WearHomeTab.Product,
                hasItems = currentState.items.isNotEmpty(),
                onLoadMore = { currentState.loadMore() },
            )
        }
    }
}

@Composable
fun WearEntityRow(
    item: Datum,
    loadImages: Boolean,
    onOpenFeed: (String) -> Unit,
    onOpenReplies: (String) -> Unit,
    onLike: () -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
) {
    when (item.entityType) {
        "feed" -> {
            val id = item.id ?: return
            WearFeedCard(
                item = item,
                loadImages = loadImages,
                onOpen = { onOpenFeed(id) },
                onOpenReplies = { onOpenReplies(id) },
                onLike = onLike,
                onOpenUser = { item.uid?.let(onOpenUser) },
                onOpenImage = onOpenImage,
            )
        }
        "user" -> {
            val uid = item.uid ?: item.id ?: return
            WearCompactEntityCard(
                title = item.username ?: item.displayName.ifBlank { "用户" },
                subtitle = item.string("bio")?.takeIf { it.isNotBlank() } ?: "粉丝 ${item.int("fans") ?: 0}",
                imageUrl = item.userAvatar,
                fallbackIcon = Icons.Rounded.Person,
                onClick = { onOpenUser(uid) },
            )
        }
        "topic" -> {
            val tag = item.title?.takeIf { it.isNotBlank() } ?: return
            WearCompactEntityCard(
                title = tag,
                subtitle = item.string("hot_num_txt") ?: item.description.orEmpty().ifBlank { "话题" },
                imageUrl = item.logo ?: item.pic,
                fallbackIcon = Icons.Rounded.Tag,
                onClick = { onOpenTopic(tag, item.id) },
            )
        }
        "product", "productBrand" -> {
            val title = item.title?.takeIf { it.isNotBlank() } ?: return
            WearCompactEntityCard(
                title = title,
                subtitle = item.string("hot_num_txt") ?: item.description.orEmpty().ifBlank { "数码" },
                imageUrl = item.logo ?: item.pic,
                fallbackIcon = Icons.Rounded.Devices,
                onClick = { onOpenTopic(if (item.entityType == "product") null else title, item.id) },
            )
        }
        "apk" -> {
            val id = item.id ?: return
            WearCompactEntityCard(
                title = item.title ?: "应用",
                subtitle = listOfNotNull(item.string("score")?.let { "$it 分" }, item.string("apksize")).joinToString(" · "),
                imageUrl = item.logo ?: item.pic,
                fallbackIcon = Icons.Rounded.Apps,
                onClick = { onOpenApp(id) },
            )
        }
        "card" -> {
            val title = item.title?.takeIf { it.isNotBlank() }
            if (title != null && item.entityTemplate == "titleCard") {
                WearSectionLabel(title)
            }
        }
    }
}

@Composable
private fun WearCompactEntityCard(
    title: String,
    subtitle: String,
    imageUrl: String?,
    fallbackIcon: ImageVector,
    onClick: () -> Unit,
) {
    WearCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val safe = normalizeImageUrl(imageUrl)
            if (safe != null) {
                AsyncImage(
                    model = safe,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
            } else {
                Icon(
                    fallbackIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
