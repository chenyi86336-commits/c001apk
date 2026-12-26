package com.zailinn.c001apk.wear

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zailinn.c001apk.core.model.Datum
import com.zailinn.c001apk.core.model.DatumPage
import com.zailinn.c001apk.core.model.LoadResult
import com.zailinn.c001apk.core.net.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Reusable pagination controller for Wear OS list screens. */
class WearPagedState(
    private val scope: CoroutineScope,
    private val loader: suspend (Page) -> LoadResult<List<Datum>>,
) {
    var items by mutableStateOf<List<Datum>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var ended by mutableStateOf(false)
        private set
    var isPublic by mutableStateOf(false)
        private set

    private var page = 1
    private var firstItem: String? = null
    private var lastItem: String? = null
    private var job: Job? = null
    private var started = false

    fun ensureStarted() {
        if (!started) {
            started = true
            refresh()
        }
    }

    fun refresh() {
        job?.cancel()
        started = true
        page = 1
        firstItem = null
        lastItem = null
        ended = false
        error = null
        loading = true
        loadingMore = false
        job = scope.launch {
            try {
                when (val result = loader(Page(1))) {
                    is LoadResult.Success -> applyFirstPage(result.value, result.isPublic)
                    LoadResult.Empty -> {
                        items = emptyList()
                        ended = true
                    }
                    is LoadResult.Error -> {
                        error = result.message
                    }
                    LoadResult.Loading -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "加载失败"
            } finally {
                loading = false
            }
        }
    }

    /** Atomically replaces page 1 (e.g. after unlocking replies via CAPTCHA) and advances cursor to page 2. */
    fun replaceFirstPage(rows: List<Datum>, isPublic: Boolean = false) {
        job?.cancel()
        started = true
        loading = false
        loadingMore = false
        error = null
        applyFirstPage(rows, isPublic)
    }

    private fun applyFirstPage(rows: List<Datum>, isPublicFlag: Boolean) {
        val datumPage = rows as? DatumPage
        items = rows
        isPublic = isPublicFlag
        firstItem = datumPage?.rawFirstId ?: rows.firstOrNull()?.id
        lastItem = datumPage?.rawLastId ?: rows.lastOrNull()?.id
        ended = rows.isEmpty()
        page = 2
    }

    fun loadMore() {
        if (loading || loadingMore || ended) return
        loadingMore = true
        error = null
        val prevLast = lastItem
        val requested = Page(page, firstItem, lastItem)
        job = scope.launch {
            try {
                when (val result = loader(requested)) {
                    is LoadResult.Success -> {
                        val rows = result.value
                        val datumPage = rows as? DatumPage
                        if (rows.isEmpty()) {
                            ended = true
                        } else {
                            val seen = items.mapNotNull { it.id ?: it.entityId }.toHashSet()
                            val added = rows.filter { row ->
                                val key = row.id ?: row.entityId
                                key == null || seen.add(key)
                            }
                            items = items + added
                            if (firstItem.isNullOrEmpty()) firstItem = datumPage?.rawFirstId ?: rows.firstOrNull()?.id
                            val nextLast = datumPage?.rawLastId ?: rows.lastOrNull()?.id
                            lastItem = nextLast
                            // Guard against servers returning the identical last page repeatedly.
                            ended = added.isEmpty() && (nextLast == null || nextLast == prevLast)
                            page++
                        }
                    }
                    LoadResult.Empty -> ended = true
                    is LoadResult.Error -> error = result.message
                    LoadResult.Loading -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "加载更多失败"
            } finally {
                loadingMore = false
            }
        }
    }

    fun replaceById(id: String?, transform: (Datum) -> Datum) {
        if (id == null) return
        items = items.map { if (it.id == id) transform(it) else it }
    }

    fun removeById(id: String?) {
        if (id == null) return
        items = items.filterNot { it.id == id }
    }

    fun prepend(item: Datum) {
        items = listOf(item) + items.filterNot { it.id != null && it.id == item.id }
    }

    fun updateAll(transform: (List<Datum>) -> List<Datum>) {
        items = transform(items)
    }
}
