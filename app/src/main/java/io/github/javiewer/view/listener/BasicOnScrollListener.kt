package io.github.javiewer.view.listener

import android.os.Bundle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 基于协程的 RecyclerView 滚动分页监听器基类。
 *
 * 实现了完整的分页生命周期：加载中、加载完成、到底结束、取消。
 * 使用 token 机制防止过期请求覆盖新数据。
 *
 * 子类需实现 [getLayoutManager]、[getRefreshLayout]、[getItems]、[getAdapter]、[loadData] 五个抽象方法。
 *
 * @param I 列表项数据类型
 * @param scope 协程作用域，通常为 Fragment 的 `viewLifecycleOwner.lifecycleScope`
 */
abstract class BasicOnScrollListener<I>(
    private val scope: CoroutineScope
) : RecyclerView.OnScrollListener() {

    private var loading = false
    private var loadThreshold = 5
    private var currentPage = 0
    private var token = 0L
    private var end = false
    private var loadJob: Job? = null

    /** 视图是否已销毁；销毁后不再触发任何加载或 UI 更新 */
    private var cancelled = false

    /** 数据源已耗尽（loadData 返回 null 或空页），不再继续请求 */
    private var exhausted = false

    /** 视图销毁时调用，取消进行中的网络请求 */
    fun onViewDestroyed() {
        cancelled = true
        loadJob?.cancel()
    }

    /** 重置分页状态，清空列表数据 */
    fun reset() {
        loading = false
        loadThreshold = 5
        currentPage = 0
        end = false
        exhausted = false
        loadJob?.cancel()
        val oldSize = getItems().size
        if (oldSize > 0) {
            getItems().clear()
            getAdapter()?.notifyItemRangeRemoved(0, oldSize)
        }
    }

    /** 保存当前页码到 Bundle */
    fun saveState(): Bundle = Bundle().apply { putInt("CurrentPage", currentPage) }

    /** 从 Bundle 恢复页码 */
    fun restoreState(bundle: Bundle) {
        currentPage = bundle.getInt("CurrentPage")
    }

    /** 获取 RecyclerView 的 LayoutManager */
    abstract fun getLayoutManager(): RecyclerView.LayoutManager

    /** 获取 SwipeRefreshLayout 实例 */
    abstract fun getRefreshLayout(): SwipeRefreshLayout

    /** 获取列表数据源 */
    abstract fun getItems(): MutableList<I>

    /** 获取 RecyclerView 的 Adapter */
    abstract fun getAdapter(): RecyclerView.Adapter<*>?

    /**
     * 加载指定页数据（挂起函数）。
     *
     * @param page 要加载的页码
     * @return 当前页的数据项，不支持该页时返回 null
     */
    abstract suspend fun loadData(page: Int): List<I>?

    /**
     * 触发刷新，重置状态并加载第一页。
     *
     * 注意顺序：必须先 [reset] 再置位 loading。
     * [reset] 内部会把 loading 复位为 false，若先置位则会被其覆盖，
     * 导致刷新请求尚未返回时滚动又能触发一次并发加载。
     */
    fun refresh() {
        reset()
        setLoading(true)
        onLoad(System.currentTimeMillis().also { token = it })
    }

    /** 执行分页加载 */
    private fun onLoad(requestToken: Long) {
        val page = currentPage
        // 取消上一个未完成的请求，避免请求堆积与连接浪费
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                val items = loadData(page + 1)
                if (cancelled) return@launch
                if (requestToken == token && page == currentPage) {
                    if (items != null) {
                        // 空页代表数据已取尽：继续请求只会得到同样的空结果
                        if (items.isEmpty()) {
                            exhausted = true
                        } else {
                            onResult(items)
                        }
                        currentPage++
                    } else {
                        // 返回 null 表示该页不受支持（如部分站点仅提供第一页）。
                        // 必须停止继续加载，否则每次滚动都会重复请求同一页。
                        // 注意：不能只依赖 isEnd()，因为 EndlessOnScrollListener
                        // 会将其覆盖为恒 false，故使用独立的 exhausted 标志。
                        exhausted = true
                    }
                    setLoading(false)
                    if (!cancelled) getRefreshLayout().isRefreshing = false
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 协程取消属于正常控制流，必须重新抛出，
                // 否则会破坏结构化并发并可能更新已失效的 UI 状态。
                throw e
            } catch (e: Throwable) {
                if (cancelled) return@launch
                if (requestToken == token && page == currentPage) {
                    setLoading(false)
                    if (!cancelled) getRefreshLayout().isRefreshing = false
                    onExceptionCaught(e)
                }
            }
        }
    }

    /** 加载异常回调，子类可覆盖 */
    open fun onExceptionCaught(t: Throwable) {}

    /**
     * 加载结果回调，默认把本页数据追加到列表。
     *
     * 仅在 [items] 非空时调用；空页由基类判定为数据已取尽。
     * 子类可覆盖以自定义追加逻辑（如去重、插入动画）。
     *
     * @param items 本页数据
     */
    open fun onResult(items: List<I>) {
        if (items.isEmpty()) return
        val position = getItems().size
        getItems().addAll(items)
        getAdapter()?.notifyItemRangeInserted(position, items.size)
    }

    override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
        super.onScrolled(recyclerView, dx, dy)
        if (cancelled || exhausted) return
        if (!isLoading && !isEnd() && canLoadMore(recyclerView)) {
            isLoading = true
            onLoad(System.currentTimeMillis().also { token = it })
        }
    }

    /**
     * 判断是否可以加载更多数据。
     *
     * 触发条件：剩余未显示项数量不超过 [loadThreshold]（即已滚动到接近底部）。
     * 等价于 `lastVisible >= totalCount - loadThreshold - 1`。
     */
    fun canLoadMore(recyclerView: RecyclerView): Boolean {
        val lm = getLayoutManager()
        val totalCount = lm.itemCount
        if (totalCount == 0) return false
        val visibleCount = recyclerView.childCount
        val firstVisible = when (lm) {
            is StaggeredGridLayoutManager -> {
                // 取各列首个可见位置的最小值，代表列表最靠前的可见项。
                // 空列会返回 NO_POSITION，必须先过滤掉，否则 min() 恒为 -1。
                val positions = lm.findFirstVisibleItemPositions(null)
                    .filter { it != RecyclerView.NO_POSITION }
                if (positions.isEmpty()) return false
                positions.min()
            }
            is GridLayoutManager -> lm.findFirstVisibleItemPosition()
            is LinearLayoutManager -> lm.findFirstVisibleItemPosition()
            else -> 0
        }
        if (firstVisible == RecyclerView.NO_POSITION) return false
        // 布局尚未完成时 childCount 可能为 0，此时不触发加载
        if (visibleCount == 0) return false
        return (totalCount - visibleCount) <= (firstVisible + loadThreshold)
    }

    /** 是否正在加载 */
    var isLoading: Boolean
        get() = loading
        set(value) { loading = value }

    /** 设置加载状态 */
    @JvmName("setLoadingFlag")
    fun setLoading(value: Boolean) { loading = value }

    /** 是否已到底（无更多数据） */
    open fun isEnd(): Boolean = end

    /** 设置到底状态 */
    fun setEnd(value: Boolean) { end = value }
}
