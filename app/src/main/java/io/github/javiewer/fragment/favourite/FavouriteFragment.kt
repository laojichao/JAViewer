package io.github.javiewer.fragment.favourite

import android.os.Bundle
import android.os.Parcelable
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import io.github.javiewer.adapter.ItemAdapter
import io.github.javiewer.fragment.RecyclerFragment
import androidx.recyclerview.widget.LinearLayoutManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 收藏列表 Fragment 抽象基类，用于展示收藏的影片或女优。
 *
 * 下拉刷新功能禁用。子类需实现 [loadItems] 提供数据加载逻辑。
 *
 * @param T 收藏项数据类型，必须实现 [Parcelable]
 */
abstract class FavouriteFragment<T : Parcelable> : RecyclerFragment<T, LinearLayoutManager>() {

    /**
     * 重新从数据库加载收藏数据并刷新列表。
     *
     * 由 [io.github.javiewer.activity.FavouriteActivity.update] 遍历所有已添加的
     * Fragment 调用。注意 ViewPager2 会销毁非当前页的 Fragment 视图，
     * 此时访问 `viewLifecycleOwner` 会抛出 IllegalStateException，
     * 因此必须先确认 `view != null`。
     */
    fun update() {
        if (!isAdded || view == null) return
        viewLifecycleOwner.lifecycleScope.launch {
            val newItems = withContext(Dispatchers.IO) { loadItems() }
            // 加载期间视图可能已被销毁
            if (!isAdded || view == null) return@launch
            val adapter = getAdapter()
            if (adapter is ItemAdapter<*, *>) {
                @Suppress("UNCHECKED_CAST")
                (adapter as ItemAdapter<T, *>).setItems(newItems)
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setLayoutManager(LinearLayoutManager(context))
        mRefreshLayout.isEnabled = false
        decoration()?.let { mRecyclerView.addItemDecoration(it) }

        viewLifecycleOwner.lifecycleScope.launch {
            // 数据库查询可能耗时，期间视图可能已被销毁
            val items = withContext(Dispatchers.IO) { loadItems() }
            if (!isAdded || view == null) return@launch
            setAdapter(createAdapter(items))
        }
    }

    /**
     * 异步加载收藏数据，由子类实现。
     *
     * @return 收藏数据列表
     */
    abstract suspend fun loadItems(): MutableList<T>

    /**
     * 创建列表适配器，由子类实现。
     *
     * @param items 数据列表
     * @return 适配器实例
     */
    abstract fun createAdapter(items: MutableList<T>): ItemAdapter<T, *>

    /** 可选的列表项装饰 */
    open fun decoration(): RecyclerView.ItemDecoration? = null
}
