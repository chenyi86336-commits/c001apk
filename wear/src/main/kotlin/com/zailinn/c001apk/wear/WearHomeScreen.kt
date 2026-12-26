package com.zailinn.c001apk.wear

import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import com.zailinn.c001apk.core.model.Datum
import com.zailinn.c001apk.core.model.LoadResult
import com.zailinn.c001apk.core.protocol.TokenUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class WearHomeTab(val label: String) {
    Feed("动态"),
    Hot("热门"),
    Topic("话题"),
    Product("数码"),
    Coolpic("酷图"),
    Apps("应用");

    companion object {
        fun visible(names: List<String>): List<WearHomeTab> =
            names.mapNotNull { n -> entries.firstOrNull { it.name == n } }.distinct().ifEmpty { entries }

        fun start(tabs: List<WearHomeTab>, name: String): WearHomeTab =
            tabs.firstOrNull { it.name == name } ?: tabs.firstOrNull { it == Feed } ?: tabs.first()
    }
}

private val coolpicModes = listOf(
    "发现" to "discovery",
    "精选" to "recommend",
    "热门" to "hot",
    "最新" to "newest",
)

private data class WearInstalledApp(
    val name: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val updated: Long,
    val icon: ImageBitmap?,
)

@Composable
fun WearHomeScreen(
    container: WearContainer,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenLink: (String, String?) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMine: () -> Unit,
    onOpenCompose: () -> Unit,
) {
    val context = LocalContext.current
    val settings by container.settings.collectAsState()
    val generation by container.sessionGeneration.collectAsState()
    val unread by container.unreadTotal.collectAsState()
    val activeAccount by container.activeAccount.collectAsState()
    val scope = rememberCoroutineScope()

    val visibleTabs = remember(settings.homeTabs) { WearHomeTab.visible(settings.homeTabs) }
    var selectedTab by remember(visibleTabs) {
        val retainedName = container.retained.selectedHomeTab
        val resolved = retainedName?.let { n -> visibleTabs.firstOrNull { it.name == n } }
            ?: WearHomeTab.start(visibleTabs, settings.startTab)
        mutableStateOf(resolved)
    }

    var coolpicModeIdx by remember { mutableIntStateOf(container.retained.selectedCoolpicMode.coerceIn(coolpicModes.indices)) }
    val coolpicMode = coolpicModes[coolpicModeIdx].second

    // Retained topic & product categories across navigation.
    var topicCategories by remember(generation) { mutableStateOf(container.retained.getCategories("topic")) }
    var topicCatLoading by remember(generation) { mutableStateOf(false) }
    var topicCatError by remember(generation) { mutableStateOf<String?>(null) }
    var selectedTopicIdx by remember(generation) { mutableIntStateOf(container.retained.selectedTopicIndex) }

    var productCategories by remember(generation) { mutableStateOf(container.retained.getCategories("product")) }
    var productCatLoading by remember(generation) { mutableStateOf(false) }
    var productCatError by remember(generation) { mutableStateOf<String?>(null) }
    var selectedProductIdx by remember(generation) { mutableIntStateOf(container.retained.selectedProductIndex) }

    @Suppress("UNCHECKED_CAST")
    var installedApps by remember { mutableStateOf(container.retained.installedAppsCache as? List<WearInstalledApp> ?: emptyList()) }
    var appsLoading by remember { mutableStateOf(false) }
    var appUpdates by remember { mutableStateOf(container.retained.appUpdatesCache) }

    val activeTopicCat = topicCategories.getOrNull(selectedTopicIdx.coerceIn(0, (topicCategories.size - 1).coerceAtLeast(0)))
    val activeProductCat = productCategories.getOrNull(selectedProductIdx.coerceIn(0, (productCategories.size - 1).coerceAtLeast(0)))

    // Retained WearPagedState per tab/category/generation so returning from a post NEVER reloads!
    val feedState = remember(generation) {
        container.retained.paged("home_Feed_$generation") { page ->
            container.repository.homeFeed(page, firstLaunch = 1, installTime = container.installTime)
        }
    }
    val hotState = remember(generation) {
        container.retained.paged("home_Hot_$generation") { page ->
            container.repository.dataList("/page?url=V9_HOME_TAB_RANKING", "热榜", page, hideFolded = true)
        }
    }
    val coolpicState = remember(generation, coolpicMode) {
        container.retained.paged("home_Coolpic_${coolpicMode}_$generation") { page ->
            if (coolpicMode == "discovery") {
                val res = container.repository.dataList("/page?url=V11_FIND_COOLPIC", "酷图", page, hideFolded = true)
                // If Coolapk discovery template is empty or unsupported, fall back seamlessly to picture/list.
                if (page.page == 1 && (res is LoadResult.Empty || (res is LoadResult.Success && res.value.isEmpty()))) {
                    container.repository.coolPic("全部", "recommend", page)
                } else res
            } else {
                container.repository.coolPic("全部", coolpicMode, page)
            }
        }
    }
    val topicFeedState = remember(generation, activeTopicCat?.url) {
        val u = activeTopicCat?.url.orEmpty()
        val t = activeTopicCat?.title.orEmpty()
        container.retained.paged("home_Topic_${u}_$generation") { page ->
            if (u.isBlank()) LoadResult.Empty else container.repository.dataList(u, t, page, includeConfigCard = true)
        }
    }
    val productFeedState = remember(generation, activeProductCat?.url) {
        val u = activeProductCat?.url.orEmpty()
        val t = activeProductCat?.title.orEmpty()
        container.retained.paged("home_Product_${u}_$generation") { page ->
            if (u.isBlank()) LoadResult.Empty else container.repository.dataList(u, t, page, includeConfigCard = true)
        }
    }

    val activePaged = when (selectedTab) {
        WearHomeTab.Feed -> feedState
        WearHomeTab.Hot -> hotState
        WearHomeTab.Coolpic -> coolpicState
        WearHomeTab.Topic -> topicFeedState
        WearHomeTab.Product -> productFeedState
        WearHomeTab.Apps -> null
    }

    // Separate retained scroll state per tab/category so exact position is restored on back navigation!
    val listStateKey = when (selectedTab) {
        WearHomeTab.Coolpic -> "scroll_home_Coolpic_$coolpicMode"
        WearHomeTab.Topic -> "scroll_home_Topic_${activeTopicCat?.url.orEmpty()}"
        WearHomeTab.Product -> "scroll_home_Product_${activeProductCat?.url.orEmpty()}"
        else -> "scroll_home_${selectedTab.name}"
    }
    val listState = remember(listStateKey) { container.retained.listState(listStateKey) }

    suspend fun loadTopicCategories() {
        topicCatLoading = true
        topicCatError = null
        when (val res = container.repository.dataListFromUrl("/v6/page/dataList", listOf("url" to "V11_VERTICAL_TOPIC", "title" to "话题", "page" to "1"))) {
            is LoadResult.Success -> {
                val cats = res.value.firstOrNull()?.entities.orEmpty().ifEmpty { res.value.filter { !it.url.isNullOrBlank() } }
                topicCategories = cats
                container.retained.putCategories("topic", cats)
                if (cats.size > 1 && selectedTopicIdx == 0) {
                    selectedTopicIdx = 1
                    container.retained.selectedTopicIndex = 1
                }
            }
            is LoadResult.Error -> topicCatError = res.message
            LoadResult.Empty -> topicCategories = emptyList()
            LoadResult.Loading -> Unit
        }
        topicCatLoading = false
    }

    suspend fun loadProductCategories() {
        productCatLoading = true
        productCatError = null
        when (val res = container.repository.dataListFromUrl("/v6/product/categoryList")) {
            is LoadResult.Success -> {
                val cats = res.value.filter { !it.url.isNullOrBlank() || !it.title.isNullOrBlank() }
                productCategories = cats
                container.retained.putCategories("product", cats)
            }
            is LoadResult.Error -> productCatError = res.message
            LoadResult.Empty -> productCategories = emptyList()
            LoadResult.Loading -> Unit
        }
        productCatLoading = false
    }

    @Suppress("DEPRECATION")
    suspend fun loadInstalledApps() {
        appsLoading = true
        val loaded = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.getInstalledApplications(0)
                .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
                .mapNotNull { info ->
                    val pkg = runCatching { pm.getPackageInfo(info.packageName, 0) }.getOrNull() ?: return@mapNotNull null
                    val code = if (Build.VERSION.SDK_INT >= 28) pkg.longVersionCode else pkg.versionCode.toLong()
                    WearInstalledApp(
                        name = pm.getApplicationLabel(info).toString(),
                        packageName = info.packageName,
                        versionName = pkg.versionName.orEmpty(),
                        versionCode = code,
                        updated = pkg.lastUpdateTime,
                        icon = runCatching { info.loadIcon(pm).toBitmap(72, 72).asImageBitmap() }.getOrNull(),
                    )
                }
                .sortedByDescending { it.updated }
        }
        installedApps = loaded
        container.retained.installedAppsCache = loaded
        appsLoading = false
    }

    LaunchedEffect(selectedTab, generation, coolpicMode) {
        container.retained.selectedHomeTab = selectedTab.name
        when (selectedTab) {
            WearHomeTab.Feed -> feedState.ensureStarted()
            WearHomeTab.Hot -> hotState.ensureStarted()
            WearHomeTab.Coolpic -> coolpicState.ensureStarted()
            WearHomeTab.Topic -> if (topicCategories.isEmpty() && !topicCatLoading) loadTopicCategories()
            WearHomeTab.Product -> if (productCategories.isEmpty() && !productCatLoading) loadProductCategories()
            WearHomeTab.Apps -> if (installedApps.isEmpty() && !appsLoading) loadInstalledApps()
        }
    }
    LaunchedEffect(selectedTab, activeTopicCat?.url) {
        if (selectedTab == WearHomeTab.Topic && activeTopicCat?.url?.isNotBlank() == true) topicFeedState.ensureStarted()
    }
    LaunchedEffect(selectedTab, activeProductCat?.url) {
        if (selectedTab == WearHomeTab.Product && activeProductCat?.url?.isNotBlank() == true) productFeedState.ensureStarted()
    }

    WearAutoLoadMore(
        listState = listState,
        itemCount = activePaged?.items?.size ?: 0,
        canLoadMore = activePaged != null && !activePaged.loading && !activePaged.loadingMore && !activePaged.ended,
    ) {
        activePaged?.loadMore()
    }

    suspend fun toggleLike(targetState: WearPagedState, item: Datum) {
        val id = item.id ?: return
        if (!container.session.isLogin) {
            container.toast("请先登录后点赞")
            return
        }
        val liked = item.isLiked
        val url = if (liked) "/v6/feed/unlike" else "/v6/feed/like"
        val optimisticCount = item.int("likenum")?.let { (it + if (liked) -1 else 1).coerceAtLeast(0) }
        targetState.replaceById(id) {
            it.with("likenum", optimisticCount?.toString() ?: it.string("likenum"))
                .with("userAction", JsonObject(mapOf("like" to JsonPrimitive(if (liked) 0 else 1))))
        }
        runCatching {
            val res = container.repository.postAction(url, id = id)
            val realCount = (res.dataObject?.get("count") as? JsonPrimitive)?.content
            if (realCount != null) targetState.replaceById(id) { it.with("likenum", realCount) }
        }.onFailure { err ->
            targetState.replaceById(id) { item }
            container.toast(err.message ?: "点赞失败")
        }
    }

    WearListScaffold(state = listState, topPadding = 34.dp) {
        // Prominent full-width search pill matching upstream SearchPill so search is always unmistakable on round watches.
        item(key = "header-search") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    "搜索动态、应用、话题…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        item(key = "header-actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (activeAccount != null) {
                    WearCircleAction(
                        Icons.Rounded.Add,
                        "发动态",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onOpenCompose,
                    )
                }
                WearCircleAction(Icons.Rounded.Person, "我的", badgeCount = unread, onClick = onOpenMine)
                WearCircleAction(Icons.Rounded.Refresh, "刷新") {
                    when (selectedTab) {
                        WearHomeTab.Apps -> scope.launch { loadInstalledApps(); appUpdates = null; container.retained.appUpdatesCache = null }
                        WearHomeTab.Topic -> if (topicCategories.isEmpty()) scope.launch { loadTopicCategories() } else topicFeedState.refresh()
                        WearHomeTab.Product -> if (productCategories.isEmpty()) scope.launch { loadProductCategories() } else productFeedState.refresh()
                        else -> activePaged?.refresh()
                    }
                    scope.launch { listState.scrollToItem(0) }
                }
            }
        }

        item(key = "header-tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                visibleTabs.forEach { tab ->
                    WearPillChip(label = tab.label, selected = selectedTab == tab) {
                        if (selectedTab == tab) {
                            activePaged?.refresh()
                            scope.launch { listState.scrollToItem(0) }
                        } else {
                            selectedTab = tab
                            container.retained.selectedHomeTab = tab.name
                        }
                    }
                }
            }
        }

        when (selectedTab) {
            WearHomeTab.Apps -> {
                item(key = "apps-check") {
                    FilledTonalButton(
                        onClick = {
                            if (installedApps.isEmpty()) return@FilledTonalButton
                            appUpdates = LoadResult.Loading
                            scope.launch {
                                val map = JsonObject(installedApps.associate { it.packageName to JsonPrimitive("0,${it.versionCode},0") })
                                val res = container.repository.appsUpdate(TokenUtils.base64NoPadding(map.toString()))
                                appUpdates = res
                                container.retained.appUpdatesCache = res
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                    ) {
                        Text("检查手表应用更新", style = MaterialTheme.typography.labelSmall)
                    }
                }
                when (val upd = appUpdates) {
                    LoadResult.Loading -> item(key = "upd-load") { WearLoadingRow("正在检查更新…") }
                    is LoadResult.Error -> item(key = "upd-err") { WearErrorCard(upd.message) { appUpdates = null } }
                    LoadResult.Empty -> item(key = "upd-empty") { WearEmptyCard("所有应用已是最新") }
                    is LoadResult.Success -> {
                        item(key = "upd-head") { WearSectionLabel("可更新 (${upd.value.size})") }
                        itemsIndexed(
                            items = upd.value,
                            key = { idx, it -> "au_${idx}_${it.id ?: it.entityId ?: ""}" },
                        ) { _, appItem ->
                            WearEntityRow(appItem, settings.loadImages, { onOpenFeed(it, false) }, { onOpenFeed(it, true) }, {}, onOpenUser, onOpenTopic, onOpenApp, onOpenLink, onOpenImage)
                        }
                    }
                    null -> Unit
                }
                item(key = "inst-head") { WearSectionLabel("已安装 (${installedApps.size})") }
                if (appsLoading) {
                    item(key = "apps-load") { WearLoadingRow("读取应用列表…") }
                } else {
                    itemsIndexed(
                        items = installedApps,
                        key = { idx, it -> "inst_${idx}_${it.packageName}" },
                    ) { _, app ->
                        WearCard {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (app.icon != null) {
                                    Image(app.icon, null, modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)))
                                } else {
                                    Icon(Icons.Rounded.Apps, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(app.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("v${app.versionName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                if (selectedTab == WearHomeTab.Coolpic) {
                    item(key = "cp-modes") {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            coolpicModes.forEachIndexed { idx, (label, _) ->
                                WearPillChip(label, selected = coolpicModeIdx == idx) {
                                    coolpicModeIdx = idx
                                    container.retained.selectedCoolpicMode = idx
                                }
                            }
                        }
                    }
                }
                if (selectedTab == WearHomeTab.Topic) {
                    if (topicCatLoading && topicCategories.isEmpty()) item(key = "tc-load") { WearLoadingRow("加载话题分类…") }
                    topicCatError?.let { err -> item(key = "tc-err") { WearErrorCard(err) { scope.launch { loadTopicCategories() } } } }
                    if (topicCategories.isNotEmpty()) {
                        item(key = "tc-chips") {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                topicCategories.forEachIndexed { idx, cat ->
                                    WearPillChip(cat.title.orEmpty().ifBlank { "分类" }, selected = idx == selectedTopicIdx) {
                                        selectedTopicIdx = idx
                                        container.retained.selectedTopicIndex = idx
                                    }
                                }
                            }
                        }
                    }
                }
                if (selectedTab == WearHomeTab.Product) {
                    if (productCatLoading && productCategories.isEmpty()) item(key = "pc-load") { WearLoadingRow("加载数码分类…") }
                    productCatError?.let { err -> item(key = "pc-err") { WearErrorCard(err) { scope.launch { loadProductCategories() } } } }
                    if (productCategories.isNotEmpty()) {
                        item(key = "pc-chips") {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                productCategories.forEachIndexed { idx, cat ->
                                    WearPillChip(cat.title.orEmpty().ifBlank { "分类" }, selected = idx == selectedProductIdx) {
                                        selectedProductIdx = idx
                                        container.retained.selectedProductIndex = idx
                                    }
                                }
                            }
                        }
                    }
                }
                val state = activePaged!!
                if (state.loading && state.items.isEmpty()) {
                    item(key = "loading") { WearLoadingRow("正在获取${selectedTab.label}…") }
                }
                val err = state.error
                if (err != null && state.items.isEmpty()) {
                    item(key = "error") { WearErrorCard(err) { state.refresh() } }
                }
                itemsIndexed(
                    items = state.items,
                    key = { idx, it -> "${selectedTab.name}_${idx}_${it.entityType}_${it.entityTemplate}_${it.id ?: it.entityId ?: ""}" },
                ) { _, item ->
                    WearEntityRow(
                        item = item,
                        loadImages = settings.loadImages,
                        onOpenFeed = { id -> onOpenFeed(id, false) },
                        onOpenReplies = { id -> onOpenFeed(id, true) },
                        onLike = { scope.launch { toggleLike(state, item) } },
                        onOpenUser = onOpenUser,
                        onOpenTopic = onOpenTopic,
                        onOpenApp = onOpenApp,
                        onOpenLink = onOpenLink,
                        onOpenImage = onOpenImage,
                    )
                }
                if (!state.loading && state.error == null && state.items.isEmpty() && !topicCatLoading && !productCatLoading) {
                    item(key = "empty") { WearEmptyCard("暂无${selectedTab.label}内容") }
                }
                item(key = "footer") {
                    WearLoadMoreButton(state.loadingMore, state.ended, state.items.isNotEmpty()) { state.loadMore() }
                }
            }
        }
    }
}

/** Handles every upstream Coolapk entity type and card template cleanly on round Wear OS screens. */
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
    onOpenLink: (String, String?) -> Unit,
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
        "picture" -> {
            val pic = normalizeImageUrl(item.pic ?: item.string("url"))
            val fid = item.string("feed_id") ?: extractCoolapkId(item.url, "/feed/")
            WearCard(onClick = {
                when {
                    fid != null -> onOpenFeed(fid)
                    pic != null -> onOpenImage(listOf(pic), 0)
                }
            }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (pic != null && loadImages) {
                        AsyncImage(
                            model = pic,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenImage(listOf(pic), 0) },
                        )
                    } else {
                        Icon(Icons.Rounded.Image, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    item.title?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        "feed_reply" -> {
            val feedId = item.string("feed_id") ?: extractCoolapkId(item.url, "/feed/")
            WearCard(onClick = { feedId?.let(onOpenFeed) }) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WearAvatar(item.userInfo?.userAvatar ?: item.userAvatar, size = 18.dp)
                        Text(item.displayName.ifBlank { "回复" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(wearRelativeTime(item.dateline), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    Text(wearPlainText(item.message.orEmpty()), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        "user", "contacts" -> {
            val u = item.userInfo ?: item.obj("fUserInfo") ?: item
            val uid = u.uid ?: item.uid ?: item.id ?: return
            WearCompactEntityCard(
                title = u.username ?: item.displayName.ifBlank { "用户" },
                subtitle = u.string("bio")?.takeIf { it.isNotBlank() } ?: "粉丝 ${u.int("fans") ?: 0}",
                imageUrl = u.userAvatar,
                fallbackIcon = Icons.Rounded.Person,
                onClick = { onOpenUser(uid) },
            )
        }
        "topic" -> {
            val tag = item.title?.takeIf { it.isNotBlank() } ?: return
            WearCompactEntityCard(
                title = tag,
                subtitle = item.string("hot_num_txt")?.let { "${it}热度" } ?: item.description.orEmpty().ifBlank { "话题" },
                imageUrl = item.logo ?: item.pic,
                fallbackIcon = Icons.Rounded.Tag,
                onClick = { if (!item.url.isNullOrBlank()) onOpenLink(item.url!!, tag) else onOpenTopic(tag, item.id) },
            )
        }
        "product", "productBrand" -> {
            val title = item.title?.takeIf { it.isNotBlank() } ?: return
            WearCompactEntityCard(
                title = title,
                subtitle = item.string("hot_num_txt")?.let { "${it}热度" } ?: item.description.orEmpty().ifBlank { "数码" },
                imageUrl = item.logo ?: item.pic,
                fallbackIcon = Icons.Rounded.Devices,
                onClick = {
                    val u = item.url.orEmpty()
                    if (u.isNotBlank()) onOpenLink(u, title) else onOpenTopic(if (item.entityType == "product") null else title, item.id)
                },
            )
        }
        "apk", "game" -> {
            val id = item.id ?: return
            WearCompactEntityCard(
                title = item.title ?: "应用",
                subtitle = listOfNotNull(item.string("score")?.let { "$it 分" }, item.string("apksize"), item.string("versionName")).joinToString(" · "),
                imageUrl = item.logo ?: item.pic,
                fallbackIcon = Icons.Rounded.Apps,
                onClick = { onOpenApp(id) },
            )
        }
        "collection" -> {
            val cid = item.id ?: return
            WearCompactEntityCard(
                title = item.title ?: "收藏夹",
                subtitle = "${item.int("item_num") ?: 0} 个内容 · ${item.int("follow_num") ?: 0} 关注",
                imageUrl = item.string("cover_pic"),
                fallbackIcon = Icons.Rounded.CollectionsBookmark,
                onClick = { onOpenLink("/collection/$cid", item.title) },
            )
        }
        "recentHistory" -> {
            val u = item.url.orEmpty()
            WearCompactEntityCard(
                title = item.title.orEmpty().ifBlank { "历史" },
                subtitle = item.string("target_type_title").orEmpty(),
                imageUrl = item.logo ?: item.pic,
                fallbackIcon = Icons.Rounded.Tag,
                onClick = { if (u.isNotBlank()) onOpenLink(u, item.title) },
            )
        }
        "card" -> when (item.entityTemplate) {
            "titleCard" -> {
                val title = item.title?.takeIf { it.isNotBlank() } ?: return
                val u = item.url.orEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = u.isNotBlank()) { onOpenLink(u, title) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                    if (u.isNotBlank()) Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
                }
            }
            "iconLinkGridCard", "iconMiniScrollCard", "iconMiniGridCard", "iconScrollCard", "imageSquareScrollCard", "imageTextScrollCard" -> {
                val children = item.entities
                if (children.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        item.title?.takeIf { it.isNotBlank() }?.let { WearSectionLabel(it) }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            children.forEach { child ->
                                val t = child.title ?: child.username.orEmpty()
                                val u = child.url.orEmpty()
                                if (t.isNotBlank()) {
                                    WearPillChip(t, selected = false) {
                                        if (u.isNotBlank()) onOpenLink(u, t)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "imageCarouselCard_1" -> {
                val first = item.entities.firstOrNull() ?: return
                val pic = normalizeImageUrl(first.pic) ?: return
                if (loadImages) {
                    AsyncImage(
                        model = pic,
                        contentDescription = first.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { first.url?.takeIf(String::isNotBlank)?.let { onOpenLink(it, first.title) } },
                    )
                }
            }
            "textCard", "messageCard", "refreshCard", "noMoreDataCard" -> {
                val t = wearPlainText(item.description ?: item.title.orEmpty())
                if (t.isNotBlank()) WearEmptyCard(t)
            }
            "imageScaleCard" -> {
                val pic = normalizeImageUrl(item.pic) ?: return
                if (loadImages) {
                    AsyncImage(
                        model = pic,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenImage(listOf(pic), 0) },
                    )
                }
            }
            "productConfigList" -> {
                val title = item.title?.takeIf { it.isNotBlank() } ?: "参数配置"
                WearCard {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        item.description?.takeIf { it.isNotBlank() }?.let {
                            Text(wearPlainText(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            else -> {
                val fallbackText = wearPlainText(item.title ?: item.description.orEmpty())
                if (fallbackText.isNotBlank()) {
                    WearCompactEntityCard(
                        title = fallbackText,
                        subtitle = item.string("subTitle").orEmpty(),
                        imageUrl = item.pic ?: item.logo,
                        fallbackIcon = Icons.Rounded.Tag,
                        onClick = { item.url?.takeIf { it.isNotBlank() }?.let { onOpenLink(it, fallbackText) } },
                    )
                }
            }
        }
        else -> {
            if (item.entityTemplate == "noMoreDataCard") {
                WearEmptyCard(item.title.orEmpty().ifBlank { "没有更多了" })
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
                Icon(fallbackIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
