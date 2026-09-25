package io.github.javiewer.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import io.github.javiewer.JAViewer
import io.github.javiewer.R
import io.github.javiewer.databinding.FragmentRecyclerBinding
import io.github.javiewer.view.ViewUtil
import io.github.javiewer.view.listener.BasicOnScrollListener

/**
 * 带下拉刷新和分页加载的 RecyclerView Fragment 基类。
 *
 * 封装了 SwipeRefreshLayout + RecyclerView 的初始化、状态保存/恢复、
 * 滚动监听器管理等通用逻辑。子类只需配置 LayoutManager、Adapter 和数据加载逻辑。
 *
 * @param I 列表项数据类型
 * @param LM LayoutManager 类型
 */
abstract class RecyclerFragment<I, LM : RecyclerView.LayoutManager> : Fragment() {

    private var _binding: FragmentRecyclerBinding? = null
    protected val binding get() = _binding!!
    protected val mRecyclerView get() = binding.recyclerView
    protected val mRefreshLayout get() = binding.refreshLayout

    private var mRefreshListener: SwipeRefreshLayout.OnRefreshListener? = null
    private var mScrollListener: BasicOnScrollListener<I>? = null
    private val items = ArrayList<I>()

    /**
     * 待恢复的 LayoutManager 状态。
     *
     * 子类在 `super.onViewCreated()` 之后才调用 [setLayoutManager]，
     * 因此这里先暂存状态，待 LayoutManager 就绪后再应用，
     * 避免直接访问尚未初始化的 `mRecyclerView.layoutManager` 导致 NPE。
     */
    private var pendingLayoutManagerState: android.os.Parcelable? = null

    /**
     * 待恢复的分页状态。理由同上：滚动监听器由子类在
     * `super.onViewCreated()` 之后创建，需延迟到那时再恢复。
     */
    private var pendingScrollListenerState: Bundle? = null

    /**
     * 视图销毁时暂存的分页状态。
     *
     * [items] 是 Fragment 级字段，跨 `onDestroyView`/`onCreateView` 保留，
     * 但 [mScrollListener]（含 `currentPage`）由子类在每次 `onViewCreated`
     * 时重新创建并从 0 开始。若不在视图销毁时保留页码，
     * 视图重建后会出现「列表已有 N 页数据、页码却为 0」的不一致，
     * 用户滚动到底部时会把第 1 页数据重复追加进来。
     */
    private var retainedScrollState: Bundle? = null

    /**
     * 设置 RecyclerView 的内边距。
     *
     * @param dp dp 值
     */
    protected fun setRecyclerViewPadding(dp: Int) {
        val px = ViewUtil.dpToPx(dp)
        mRecyclerView.setPadding(px, px, px, px)
    }

    /** 获取当前 LayoutManager */
    @Suppress("UNCHECKED_CAST")
    fun getLayoutManager(): LM = mRecyclerView.layoutManager as LM

    /**
     * 设置 LayoutManager。
     *
     * 若存在待恢复的滚动位置（进程重建场景），在此处应用。
     * 子类总是在 `super.onViewCreated()` 之后才调用本方法，
     * 而 [onViewCreated] 中无法安全恢复（此时 LayoutManager 仍为 null）。
     */
    fun setLayoutManager(manager: LM) {
        mRecyclerView.layoutManager = manager
        pendingLayoutManagerState?.let { state ->
            manager.onRestoreInstanceState(state)
            pendingLayoutManagerState = null
        }
    }

    /** 获取当前 Adapter */
    fun getAdapter(): RecyclerView.Adapter<*>? = mRecyclerView.adapter

    /** 设置 Adapter */
    fun setAdapter(adapter: RecyclerView.Adapter<*>) {
        mRecyclerView.adapter = adapter
    }

    /** 获取列表数据源 */
    fun getItems(): ArrayList<I> = items

    /**
     * 替换列表数据并通知刷新。
     *
     * @param newItems 新的数据列表
     */
    fun setItems(newItems: ArrayList<I>) {
        items.clear()
        items.addAll(newItems)
        getAdapter()?.notifyDataSetChanged()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRecyclerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        mRefreshLayout.setColorSchemeColors(
            ContextCompat.getColor(requireContext(), R.color.googleBlue),
            ContextCompat.getColor(requireContext(), R.color.googleGreen),
            ContextCompat.getColor(requireContext(), R.color.googleRed),
            ContextCompat.getColor(requireContext(), R.color.googleYellow)
        )
        if (savedInstanceState != null) {
            // 暂存 LayoutManager 状态，待子类调用 setLayoutManager() 后应用
            pendingLayoutManagerState = androidx.core.os.BundleCompat.getParcelable(
                savedInstanceState,
                "LayoutManagerState",
                android.os.Parcelable::class.java
            )

            // 数据源代次校验：若保存列表时与当前的数据源不同（用户切换了数据源），
            // 保存的 items 属于旧站点，必须丢弃而不是恢复，否则用户切换数据源后
            // 看到的仍是旧站点内容。
            val savedGeneration = savedInstanceState.getLong(KEY_DATA_SOURCE_GENERATION, -1L)
            val generationMatches = savedGeneration == JAViewer.dataSourceGeneration.get()

            if (generationMatches) {
                @Suppress("UNCHECKED_CAST")
                val restored = androidx.core.os.BundleCompat.getParcelableArrayList(
                    savedInstanceState,
                    "Items",
                    android.os.Parcelable::class.java
                ) as? ArrayList<I>
                if (restored != null) setItems(restored)
                // 滚动监听器尚未创建（子类在 super.onViewCreated 之后才 add），
                // 这里先暂存分页状态，待 addOnScrollListener 时再恢复。
                pendingScrollListenerState = savedInstanceState.getBundle("ScrollListenerState")
            } else {
                // 旧数据源的缓存：连同其分页状态一并丢弃，让子类重新加载
                pendingScrollListenerState = null
            }
        } else if (items.isNotEmpty()) {
            // 非配置变更的视图重建（如返回栈）：savedInstanceState 为 null，
            // 但列表数据仍在，需用 onDestroyView 时保留的页码恢复分页状态。
            pendingScrollListenerState = retainedScrollState
        }
    }

    /**
     * 添加滚动分页监听器。
     *
     * 若存在待恢复的分页状态（进程重建场景），在此处应用。
     * 因为子类总是在 `super.onViewCreated()` 之后才调用本方法，
     * 此时 [mScrollListener] 仍为 null，无法在 [onViewCreated] 中恢复。
     *
     * @param listener 分页监听器实例
     */
    fun addOnScrollListener(listener: BasicOnScrollListener<I>) {
        mRecyclerView.addOnScrollListener(listener)
        mScrollListener = listener
        pendingScrollListenerState?.let { state ->
            listener.restoreState(state)
            pendingScrollListenerState = null
        }
    }

    /** 判断列表当前是否为空（供子类决定是否需要重新加载） */
    fun isItemsEmpty(): Boolean = items.isEmpty()

    /** 获取当前滚动监听器 */
    fun getOnScrollListener(): BasicOnScrollListener<I>? = mScrollListener

    /** 获取当前刷新监听器 */
    fun getOnRefreshListener(): SwipeRefreshLayout.OnRefreshListener? = mRefreshListener

    /**
     * 设置下拉刷新监听器。
     *
     * @param listener 刷新监听器
     */
    fun setOnRefreshListener(listener: SwipeRefreshLayout.OnRefreshListener) {
        mRefreshLayout.setOnRefreshListener(listener)
        mRefreshListener = listener
    }

    override fun onSaveInstanceState(outState: Bundle) {
        @Suppress("UNCHECKED_CAST")
        outState.putParcelableArrayList("Items", getItems() as ArrayList<android.os.Parcelable>)
        // 记录列表数据所属的数据源代次，供恢复时校验（见 onViewCreated）
        outState.putLong(KEY_DATA_SOURCE_GENERATION, JAViewer.dataSourceGeneration.get())
        // 视图可能尚未创建（LayoutManager 为 null），此时跳过滚动位置保存
        mRecyclerView.layoutManager?.let {
            outState.putParcelable("LayoutManagerState", it.onSaveInstanceState())
        }
        getOnScrollListener()?.let { outState.putBundle("ScrollListenerState", it.saveState()) }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        // 在销毁监听器之前保留分页状态，供视图重建时恢复
        retainedScrollState = mScrollListener?.saveState()
        mScrollListener?.onViewDestroyed()
        mScrollListener = null
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        /** 列表数据所属数据源代次在 [onSaveInstanceState] 中的键 */
        const val KEY_DATA_SOURCE_GENERATION = "DataSourceGeneration"
    }
}
