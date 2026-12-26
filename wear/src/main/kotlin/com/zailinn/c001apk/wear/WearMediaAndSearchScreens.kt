package com.zailinn.c001apk.wear

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs

/** Edge-swipe back detector running in Initial pass so HorizontalPager cannot trap the user. */
private fun Modifier.watchEdgeBack(onBack: () -> Unit): Modifier = pointerInput(onBack) {
    val edgeWidthPx = 38.dp.toPx()
    val triggerDistancePx = 54.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val fromLeft = down.position.x <= edgeWidthPx
        val fromRight = down.position.x >= size.width - edgeWidthPx
        if (!fromLeft && !fromRight) return@awaitEachGesture
        var prevX = down.position.x
        var prevY = down.position.y
        var totalX = 0f
        var totalY = 0f
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            totalX += change.position.x - prevX
            totalY += change.position.y - prevY
            prevX = change.position.x
            prevY = change.position.y
            if (!change.pressed) break
            val inward = if (fromLeft) totalX else -totalX
            if (inward >= triggerDistancePx && inward > abs(totalY) * 1.2f) {
                change.consume()
                onBack()
                break
            }
        }
    }
}

@Composable
fun WearImageViewerScreen(
    container: WearContainer,
    urls: List<String>,
    initialIndex: Int,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeUrls = remember(urls) { urls.mapNotNull(::normalizeImageUrl) }
    val start = initialIndex.coerceIn(0, (safeUrls.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = start) { safeUrls.size.coerceAtLeast(1) }
    var saving by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .watchEdgeBack(onBack),
    ) {
        if (safeUrls.isEmpty()) {
            Text(
                "没有可预览的图片",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                var scale by remember(page) { mutableFloatStateOf(1f) }
                var offsetX by remember(page) { mutableFloatStateOf(0f) }
                var offsetY by remember(page) { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(page) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.1f) {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        scale = 2.2f
                                    }
                                },
                            )
                        }
                        .pointerInput(page, scale > 1.05f) {
                            if (scale > 1.05f) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    scale = (scale * zoom).coerceIn(1f, 4f)
                                    if (scale <= 1.05f) {
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = safeUrls[page],
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offsetX
                                translationY = offsetY
                            },
                    )
                }
            }
        }

        // Top floating counter + close
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (safeUrls.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xBB18201C))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        "${pagerState.currentPage + 1}/${safeUrls.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
            WearCircleAction(
                icon = Icons.Rounded.Close,
                contentDescription = "返回",
                size = 32.dp,
                containerColor = Color(0xCC222624),
                tint = Color.White,
                onClick = onBack,
            )
        }

        // Bottom save action
        if (safeUrls.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp),
            ) {
                WearCircleAction(
                    icon = Icons.Rounded.Download,
                    contentDescription = "保存图片",
                    size = 36.dp,
                    containerColor = Color(0xCC0F3826),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        if (saving) return@WearCircleAction
                        val url = safeUrls.getOrNull(pagerState.currentPage) ?: return@WearCircleAction
                        saving = true
                        scope.launch {
                            val res = WearImageSaver.save(context, container.imageHttp, url)
                            saving = false
                            container.toast(if (res.isSuccess) "已保存到相册" else (res.exceptionOrNull()?.message ?: "保存失败"))
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WearSearchScreen(
    container: WearContainer,
    onSearch: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val history by container.searchHistory.collectAsState()
    var text by rememberSaveable { mutableStateOf("") }

    fun submit(value: String) {
        val clean = value.trim()
        if (clean.isEmpty()) {
            container.toast("请输入关键词")
            return
        }
        scope.launch { container.addSearchHistory(clean) }
        onSearch(clean)
    }

    WearListScaffold(topPadding = 34.dp) {
        item(key = "title") { WearSectionLabel("搜索酷安") }
        item(key = "input") {
            WearCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit(text) }),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (text.isEmpty()) {
                                Text("输入关键词…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                            }
                            inner()
                        },
                    )
                }
            }
        }
        item(key = "btn") {
            Button(
                onClick = { submit(text) },
                modifier = Modifier.fillMaxWidth().height(38.dp),
                label = { Text("搜索", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
        if (history.isNotEmpty()) {
            item(key = "hist-head") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("搜索历史 (${history.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "清空",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { scope.launch { container.clearSearchHistory() } },
                    )
                }
            }
            item(key = "hist-chips") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    history.forEach { kw ->
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { submit(kw) }
                                .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(kw, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "删除历史",
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier
                                    .size(13.dp)
                                    .clickable { scope.launch { container.removeSearchHistory(kw) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

private val searchTypes = listOf(
    "综合" to "all",
    "数码" to "product",
    "动态" to "feed",
    "话题" to "feedTopic",
    "用户" to "user",
    "应用" to "apk",
    "游戏" to "game",
)
private val searchFeedTypes = listOf(
    "全部" to "all",
    "动态" to "feed",
    "文章" to "feedArticle",
    "酷图" to "picture",
    "评论" to "comment",
    "评分" to "rating",
    "回答" to "answer",
    "问答" to "question",
    "投票" to "vote",
)
private val searchSorts = listOf(
    "默认" to ("default" to 0),
    "最新" to ("dateline" to 0),
    "热门" to ("hot" to 0),
    "评论" to ("reply" to 0),
    "精确" to ("" to 1),
)

@Composable
fun WearSearchResultScreen(
    container: WearContainer,
    keyword: String,
    onOpenFeed: (String, Boolean) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenTopic: (String?, String?) -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenLink: (String, String?) -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by container.settings.collectAsState()
    var activeKeyword by rememberSaveable(keyword) { mutableStateOf(keyword) }
    var editText by rememberSaveable(keyword) { mutableStateOf(keyword) }
    var typeIndex by rememberSaveable(activeKeyword) { mutableStateOf(0) }
    var feedTypeIndex by rememberSaveable(activeKeyword) { mutableStateOf(0) }
    var sortIndex by rememberSaveable(activeKeyword) { mutableStateOf(0) }

    val type = searchTypes[typeIndex].second
    val feedType = searchFeedTypes[feedTypeIndex].second
    val (sortValue, isStrict) = searchSorts[sortIndex].second
    val isOverview = type == "all"
    val effectiveType = if (isOverview) "feed" else type

    val cacheKey = "search_${activeKeyword}_${type}_${feedType}_${sortValue}_$isStrict"
    val listState = remember(cacheKey) { container.retained.listState("scroll_$cacheKey") }
    val state = remember(cacheKey) {
        container.retained.paged(cacheKey) { page ->
            container.repository.search(effectiveType, feedType, sortValue, activeKeyword, isStrict, null, null, page)
        }
    }

    var overviewProducts by remember(activeKeyword) { mutableStateOf(container.retained.getCategories("sr_ov_prod_$activeKeyword")) }
    var overviewTopics by remember(activeKeyword) { mutableStateOf(container.retained.getCategories("sr_ov_topic_$activeKeyword")) }

    LaunchedEffect(activeKeyword, isOverview) {
        if (isOverview && overviewProducts.isEmpty() && overviewTopics.isEmpty()) {
            val pRes = container.repository.search("product", "all", "default", activeKeyword, 0, null, null, com.zailinn.c001apk.core.net.Page(1))
            val tRes = container.repository.search("feedTopic", "all", "default", activeKeyword, 0, null, null, com.zailinn.c001apk.core.net.Page(1))
            val pItems = (pRes as? com.zailinn.c001apk.core.model.LoadResult.Success)?.value.orEmpty().filter { it.entityType == "product" }.take(3)
            val tItems = (tRes as? com.zailinn.c001apk.core.model.LoadResult.Success)?.value.orEmpty().filter { it.entityType == "topic" }.take(3)
            overviewProducts = pItems
            overviewTopics = tItems
            container.retained.putCategories("sr_ov_prod_$activeKeyword", pItems)
            container.retained.putCategories("sr_ov_topic_$activeKeyword", tItems)
        }
    }
    LaunchedEffect(cacheKey) { state.ensureStarted() }

    fun submitNewKeyword() {
        val clean = editText.trim()
        if (clean.isEmpty()) return
        scope.launch { container.addSearchHistory(clean) }
        activeKeyword = clean
        typeIndex = 0
    }

    WearAutoLoadMore(
        listState = listState,
        itemCount = state.items.size,
        canLoadMore = !state.loading && !state.loadingMore && !state.ended && state.items.isNotEmpty(),
        onLoadMore = { state.loadMore() },
    )

    WearListScaffold(state = listState, topPadding = 34.dp) {
        item(key = "sr-input") {
            WearCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BasicTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitNewKeyword() }),
                        modifier = Modifier.weight(1f),
                    )
                    if (editText.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "清除",
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(16.dp).clickable { editText = "" },
                        )
                    }
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = "搜索",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp).clickable { submitNewKeyword() },
                    )
                }
            }
        }
        item(key = "sr-types") {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                searchTypes.forEachIndexed { idx, (label, _) ->
                    WearPillChip(label, selected = typeIndex == idx) { typeIndex = idx }
                }
            }
        }
        if (isOverview || type == "feed") {
            item(key = "sr-sorts") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    searchSorts.forEachIndexed { idx, (label, _) ->
                        WearPillChip(label, selected = sortIndex == idx) { sortIndex = idx }
                    }
                }
            }
            item(key = "sr-feed-types") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    searchFeedTypes.forEachIndexed { idx, (label, _) ->
                        WearPillChip(label, selected = feedTypeIndex == idx) { feedTypeIndex = idx }
                    }
                }
            }
        }
        if (isOverview && overviewProducts.isNotEmpty()) {
            item(key = "sr-ov-p-head") { WearSectionLabel("相关数码") }
            itemsIndexed(items = overviewProducts, key = { idx, it -> "ovp_${idx}_${it.id ?: ""}" }) { _, p ->
                WearEntityRow(p, settings.loadImages, { onOpenFeed(it, false) }, { onOpenFeed(it, true) }, {}, onOpenUser, onOpenTopic, onOpenApp, onOpenLink, onOpenImage)
            }
            item(key = "sr-ov-p-more") {
                WearPillChip("查看更多数码", selected = false) { typeIndex = searchTypes.indexOfFirst { it.second == "product" } }
            }
        }
        if (isOverview && overviewTopics.isNotEmpty()) {
            item(key = "sr-ov-t-head") { WearSectionLabel("相关话题") }
            itemsIndexed(items = overviewTopics, key = { idx, it -> "ovt_${idx}_${it.id ?: ""}" }) { _, t ->
                WearEntityRow(t, settings.loadImages, { onOpenFeed(it, false) }, { onOpenFeed(it, true) }, {}, onOpenUser, onOpenTopic, onOpenApp, onOpenLink, onOpenImage)
            }
            item(key = "sr-ov-t-more") {
                WearPillChip("查看更多话题", selected = false) { typeIndex = searchTypes.indexOfFirst { it.second == "feedTopic" } }
            }
        }
        if (isOverview) item(key = "sr-ov-f-head") { WearSectionLabel("动态") }
        if (state.loading && state.items.isEmpty()) {
            item { WearLoadingRow("搜索中…") }
        }
        state.error?.takeIf { state.items.isEmpty() }?.let { err ->
            item { WearErrorCard(err) { state.refresh() } }
        }
        itemsIndexed(
            items = state.items,
            key = { idx, it -> "sr_${idx}_${type}_${it.entityType}_${it.id ?: it.entityId ?: ""}" },
        ) { _, item ->
            WearEntityRow(
                item = item,
                loadImages = settings.loadImages,
                onOpenFeed = { id -> onOpenFeed(id, false) },
                onOpenReplies = { id -> onOpenFeed(id, true) },
                onLike = {
                    val id = item.id ?: return@WearEntityRow
                    if (!container.session.isLogin) {
                        container.toast("请先登录后点赞")
                        return@WearEntityRow
                    }
                    scope.launch {
                        val liked = item.isLiked
                        val url = if (liked) "/v6/feed/unlike" else "/v6/feed/like"
                        val optimisticCount = item.int("likenum")?.let { (it + if (liked) -1 else 1).coerceAtLeast(0) }
                        state.replaceById(id) {
                            it.with("likenum", optimisticCount?.toString() ?: it.string("likenum"))
                                .with("userAction", JsonObject(mapOf("like" to JsonPrimitive(if (liked) 0 else 1))))
                        }
                        runCatching {
                            val res = container.repository.postAction(url, id = id)
                            val realCount = (res.dataObject?.get("count") as? JsonPrimitive)?.content
                            if (realCount != null) state.replaceById(id) { it.with("likenum", realCount) }
                        }.onFailure { err ->
                            state.replaceById(id) { item }
                            container.toast(err.message ?: "点赞失败")
                        }
                    }
                },
                onOpenUser = onOpenUser,
                onOpenTopic = onOpenTopic,
                onOpenApp = onOpenApp,
                onOpenLink = onOpenLink,
                onOpenImage = onOpenImage,
            )
        }
        if (!state.loading && state.error == null && state.items.isEmpty()) {
            item { WearEmptyCard("没有找到相关结果") }
        }
        item {
            WearLoadMoreButton(state.loadingMore, state.ended, state.items.isNotEmpty()) { state.loadMore() }
        }
    }
}
