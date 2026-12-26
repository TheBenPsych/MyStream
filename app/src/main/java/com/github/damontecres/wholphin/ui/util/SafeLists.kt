package com.github.damontecres.wholphin.ui.util

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import com.github.damontecres.wholphin.util.BlockingList
import timber.log.Timber

/*
 * Glowfin (stability, Ben 2026-12-26): the same thing twice in one row or list closed the whole app ("Key ... was
 * already used"). It has happened with a playlist holding a song twice and with rows put together from two lists, and
 * every one of the 100-odd lists depended on its data never repeating. These stand in for Compose's own items() and
 * itemsIndexed(): when a key comes up again, the repeat gets a key of its own and is simply drawn twice.
 *
 * Use these everywhere instead of androidx.compose.foundation.lazy.items (SafeListsTest checks it).
 */

inline fun <T> LazyListScope.items(
    items: List<T>,
    noinline key: ((item: T) -> Any)? = null,
    noinline contentType: (item: T) -> Any? = { null },
    crossinline itemContent: @Composable LazyItemScope.(item: T) -> Unit,
) = items(
    count = items.size,
    key = key?.let { uniqueKeys(items) { _, item -> it(item) } },
    contentType = { index -> contentType(items[index]) },
) { index -> itemContent(items[index]) }

inline fun <T> LazyListScope.itemsIndexed(
    items: List<T>,
    noinline key: ((index: Int, item: T) -> Any)? = null,
    crossinline contentType: (index: Int, item: T) -> Any? = { _, _ -> null },
    crossinline itemContent: @Composable LazyItemScope.(index: Int, item: T) -> Unit,
) = items(
    count = items.size,
    key = key?.let { uniqueKeys(items, it) },
    contentType = { index -> contentType(index, items[index]) },
) { index -> itemContent(index, items[index]) }

inline fun <T> LazyGridScope.items(
    items: List<T>,
    noinline key: ((item: T) -> Any)? = null,
    noinline span: (LazyGridItemSpanScope.(item: T) -> GridItemSpan)? = null,
    noinline contentType: (item: T) -> Any? = { null },
    crossinline itemContent: @Composable LazyGridItemScope.(item: T) -> Unit,
) = items(
    count = items.size,
    key = key?.let { uniqueKeys(items) { _, item -> it(item) } },
    span = span?.let { { index -> it(items[index]) } },
    contentType = { index -> contentType(items[index]) },
) { index -> itemContent(items[index]) }

inline fun <T> LazyGridScope.itemsIndexed(
    items: List<T>,
    noinline key: ((index: Int, item: T) -> Any)? = null,
    noinline span: (LazyGridItemSpanScope.(index: Int, item: T) -> GridItemSpan)? = null,
    crossinline contentType: (index: Int, item: T) -> Any? = { _, _ -> null },
    crossinline itemContent: @Composable LazyGridItemScope.(index: Int, item: T) -> Unit,
) = items(
    count = items.size,
    key = key?.let { uniqueKeys(items, it) },
    span = span?.let { { index -> it(index, items[index]) } },
    contentType = { index -> contentType(index, items[index]) },
) { index -> itemContent(index, items[index]) }

/**
 * [key] for every place in [items], with a key of its own for each repeat. The first one keeps its normal key, so
 * nothing changes for a list without repeats. The list is looked through once, when the first key is asked for.
 */
fun <T> uniqueKeys(
    items: List<T>,
    key: (index: Int, item: T) -> Any,
): (index: Int) -> Any {
    // (a list that loads itself from Tower page by page would load everything if it was looked through)
    if (items is BlockingList<*>) return { index -> key(index, items[index]) }
    val repeats by lazy(LazyThreadSafetyMode.NONE) { repeatedKeys(items, key) }
    return { index -> repeats[index] ?: key(index, items[index]) }
}

private fun <T> repeatedKeys(
    items: List<T>,
    key: (index: Int, item: T) -> Any,
): Map<Int, Any> {
    val seen = HashSet<Any>(items.size * 2)
    var repeats: HashMap<Int, Any>? = null
    items.forEachIndexed { index, item ->
        val k = key(index, item)
        if (!seen.add(k)) {
            (repeats ?: HashMap<Int, Any>().also { repeats = it })[index] = "$k#again-$index"
        }
    }
    repeats?.let { Timber.w("A list of %s has %s repeats, like %s", items.size, it.size, it.values.first()) }
    return repeats.orEmpty()
}
