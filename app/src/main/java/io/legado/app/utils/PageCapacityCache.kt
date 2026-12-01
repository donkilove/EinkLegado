package io.legado.app.utils

/**
 * 等高列表每页容量缓存。
 *
 * 按 `(cacheKey, width, fullHeight, columns)` 缓存实测的「无翻页栏容量」与「有翻页栏容量」。
 * 切换书架分组、切回目录或页面重建时命中缓存，首帧即用精准条数渲染，0 拦截、0 重测。
 * 屏幕旋转、字号变化导致容器尺寸改变时自然按新键重测。
 */
object PageCapacityCache {

    data class Key(
        val cacheKey: String,
        val width: Int,
        val fullHeight: Int,
        val columns: Int
    )

    data class Entry(
        val capacityWithoutPageBar: Int,
        val capacityWithPageBar: Int,
        val itemStep: Int = 0
    ) {
        fun perPageFor(totalItems: Int): Int =
            if (totalItems > capacityWithoutPageBar) capacityWithPageBar else capacityWithoutPageBar

        fun needsPageBar(totalItems: Int): Boolean =
            totalItems > capacityWithoutPageBar
    }

    private const val MAX_ENTRIES = 64
    private val map = LinkedHashMap<Key, Entry>(16, 0.75f, true)

    @Synchronized
    fun get(cacheKey: String, width: Int, fullHeight: Int, columns: Int): Entry? {
        if (width <= 0 || fullHeight <= 0) return null
        return map[Key(cacheKey, width, fullHeight, columns)]
    }

    @Synchronized
    fun put(cacheKey: String, width: Int, fullHeight: Int, columns: Int, entry: Entry) {
        if (width <= 0 || fullHeight <= 0) return
        val key = Key(cacheKey, width, fullHeight, columns)
        map[key] = entry
        if (map.size > MAX_ENTRIES) {
            val oldest = map.keys.firstOrNull()
            if (oldest != null) map.remove(oldest)
        }
    }

    @Synchronized
    fun invalidate(cacheKey: String, width: Int, fullHeight: Int, columns: Int) {
        map.remove(Key(cacheKey, width, fullHeight, columns))
    }

    @Synchronized
    fun clear() {
        map.clear()
    }
}
