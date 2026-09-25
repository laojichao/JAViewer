package io.github.javiewer.fragment.genre

import android.os.Bundle
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.javiewer.adapter.GenreAdapter
import io.github.javiewer.adapter.item.Genre
import io.github.javiewer.fragment.RecyclerFragment
import io.github.javiewer.view.decoration.GridSpacingItemDecoration

/**
 * 类别列表 Fragment，以网格形式展示单个类别组下的所有类别标签。
 *
 * 类别数据由 [GenreTabsFragment] 通过 `arguments` 传入，
 * 而非由外部直接写入可变列表——这样在配置变更/进程重建后，
 * Fragment 重建时仍能恢复数据。
 *
 * 下拉刷新功能禁用。
 */
class GenreFragment : RecyclerFragment<Genre, LinearLayoutManager>() {

    /** 从 arguments 读取的类别数据 */
    private val genres: ArrayList<Genre> = ArrayList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 优先使用已保存的状态（进程重建），否则从 arguments 读取
        val restored = savedInstanceState?.getParcelableArrayList<Genre>(ARG_GENRES)
        val initial = restored ?: arguments?.getParcelableArrayList<Genre>(ARG_GENRES)
        if (initial != null) {
            genres.clear()
            genres.addAll(initial)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setLayoutManager(LinearLayoutManager(context))
        setAdapter(GenreAdapter(genres, activity))
        mRecyclerView.addItemDecoration(GridSpacingItemDecoration(2, 16, true))
        mRefreshLayout.isEnabled = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putParcelableArrayList(ARG_GENRES, genres)
        super.onSaveInstanceState(outState)
    }

    companion object {
        /** 类别列表在 arguments / savedInstanceState 中的键 */
        const val ARG_GENRES = "genres"
    }
}
