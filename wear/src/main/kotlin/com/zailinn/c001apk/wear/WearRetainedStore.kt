package com.zailinn.c001apk.wear

import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import com.zailinn.c001apk.core.model.Datum
import com.zailinn.c001apk.core.model.LoadResult
import kotlinx.coroutines.CoroutineScope

/**
 * Retains paged list data, category chips, and ScalingLazyListState scroll positions across
 * Wear Compose SwipeDismissableNavHost forward/back navigation so returning from a post,
 * image viewer, user profile, or search result never reloads or loses scroll position.
 */
class WearRetainedStore(private val scope: CoroutineScope) {
    private val pagedLists = object : LinkedHashMap<String, WearPagedState>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WearPagedState>?) = size > 48
    }
    private val scrollStates = object : LinkedHashMap<String, ScalingLazyListState>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ScalingLazyListState>?) = size > 48
    }
    private val categoryCache = HashMap<String, List<Datum>>()
    private val detailCache = object : LinkedHashMap<String, Datum>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Datum>?) = size > 32
    }

    var selectedHomeTab: String? = null
    var selectedTopicIndex: Int = 0
    var selectedProductIndex: Int = 0
    var selectedCoolpicMode: Int = 0
    var installedAppsCache: List<Any> = emptyList()
    var appUpdatesCache: LoadResult<List<Datum>>? = null

    fun paged(key: String, loader: suspend (com.zailinn.c001apk.core.net.Page) -> LoadResult<List<Datum>>): WearPagedState =
        synchronized(pagedLists) {
            pagedLists.getOrPut(key) { WearPagedState(scope, loader) }
        }

    fun existingPaged(key: String): WearPagedState? = synchronized(pagedLists) { pagedLists[key] }

    fun listState(key: String): ScalingLazyListState =
        synchronized(scrollStates) {
            scrollStates.getOrPut(key) { ScalingLazyListState(initialCenterItemIndex = 0) }
        }

    fun getCategories(key: String): List<Datum> = synchronized(categoryCache) { categoryCache[key].orEmpty() }

    fun putCategories(key: String, items: List<Datum>) {
        synchronized(categoryCache) { categoryCache[key] = items }
    }

    fun getDetail(key: String): Datum? = synchronized(detailCache) { detailCache[key] }

    fun putDetail(key: String, datum: Datum) {
        synchronized(detailCache) { detailCache[key] = datum }
    }

    fun clearSessionScoped() {
        synchronized(pagedLists) { pagedLists.clear() }
        synchronized(scrollStates) { scrollStates.clear() }
        synchronized(categoryCache) { categoryCache.clear() }
        synchronized(detailCache) { detailCache.clear() }
        selectedTopicIndex = 0
        selectedProductIndex = 0
        appUpdatesCache = null
    }
}
