package io.github.javiewer.fragment

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dagger.hilt.android.AndroidEntryPoint
import io.github.javiewer.JAViewer
import io.github.javiewer.adapter.ActressAdapter
import io.github.javiewer.adapter.item.Actress
import io.github.javiewer.network.provider.AVMOProvider
import io.github.javiewer.repository.ConfigRepository
import io.github.javiewer.view.decoration.ActressItemDecoration
import io.github.javiewer.view.listener.EndlessOnScrollListener
import okhttp3.ResponseBody
import javax.inject.Inject

/**
 * 女优列表 Fragment，展示女优卡片列表，支持无限滚动分页。
 *
 * 使用 Hilt 注入 [ConfigRepository] 以支持收藏操作。
 */
@AndroidEntryPoint
class ActressesFragment : RecyclerFragment<Actress, LinearLayoutManager>() {

    private companion object {
        private const val TAG = "ActressesFragment"
    }

    @Inject lateinit var configRepository: ConfigRepository

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setLayoutManager(LinearLayoutManager(context))
        setAdapter(ActressAdapter(getItems(), activity, configRepository))
        mRecyclerView.addItemDecoration(ActressItemDecoration())

        setOnRefreshListener { getOnScrollListener()?.refresh() }

        addOnScrollListener(object : EndlessOnScrollListener<Actress>(viewLifecycleOwner.lifecycleScope) {
            override suspend fun loadData(page: Int): ResponseBody? = JAViewer.SERVICE?.getActresses(page)
            override fun getLayoutManager() = this@ActressesFragment.getLayoutManager()
            override fun getRefreshLayout() = this@ActressesFragment.mRefreshLayout
            override fun getItems() = this@ActressesFragment.getItems()
            override fun getAdapter() = this@ActressesFragment.getAdapter()

            override fun onResult(response: ResponseBody) {
                super.onResult(response)
                val wrappers = try {
                    AVMOProvider.parseActresses(response.string())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to parse actress list", e)
                    emptyList()
                }
                if (wrappers.isEmpty()) return
                val pos = getItems().size
                getItems().addAll(wrappers)
                getAdapter()?.notifyItemRangeInserted(pos, wrappers.size)
            }

            override fun onExceptionCaught(t: Throwable) {
                super.onExceptionCaught(t)
                Log.w(TAG, "Failed to load actress page", t)
                if (getItems().isEmpty() && isAdded) {
                    Toast.makeText(context, "加载失败，请检查网络后重试", Toast.LENGTH_SHORT).show()
                }
            }
        })

        // 仅在列表为空时自动加载，避免视图重建后清空已恢复的列表
        if (isItemsEmpty()) {
            mRefreshLayout.post {
                mRefreshLayout.isRefreshing = true
                getOnRefreshListener()?.onRefresh()
            }
        }
    }
}
