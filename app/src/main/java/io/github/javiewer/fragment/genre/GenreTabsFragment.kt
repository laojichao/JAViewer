package io.github.javiewer.fragment.genre

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import io.github.javiewer.JAViewer
import io.github.javiewer.adapter.ViewPagerAdapter
import io.github.javiewer.databinding.FragmentGenreBinding
import io.github.javiewer.fragment.ExtendedAppBarFragment
import io.github.javiewer.network.provider.AVMOProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 类别标签页 Fragment，加载类别数据并为每个类别组创建 [GenreFragment] 标签。
 *
 * 使用协程异步加载类别页面 HTML，解析后动态创建 ViewPager 标签。
 * 加载完成前显示 ProgressBar，完成后显示 TabLayout。
 */
class GenreTabsFragment : ExtendedAppBarFragment() {

    private var _binding: FragmentGenreBinding? = null
    private val binding get() = _binding!!
    private var mAdapter: ViewPagerAdapter? = null
    private var genreJob: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentGenreBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        mAdapter = ViewPagerAdapter(childFragmentManager)
        binding.genreViewPager.adapter = mAdapter
        binding.genreTabs.setupWithViewPager(binding.genreViewPager)

        genreJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val html = JAViewer.SERVICE?.getGenre()?.string()
                if (html.isNullOrEmpty()) {
                    Log.w(TAG, "Genre page returned empty response")
                    showLoadError()
                    return@launch
                }
                // 视图可能已被销毁（用户返回），此时不应再触碰 binding
                if (_binding == null) return@launch
                val genres = AVMOProvider.parseGenres(html)
                if (genres.isEmpty()) {
                    Log.w(TAG, "No genres parsed from response")
                    showLoadError()
                    return@launch
                }
                val adapter = mAdapter ?: return@launch
                for ((title, genreList) in genres) {
                    // 通过 arguments 传递数据而非直接调用 getGenres()：
                    // Fragment 在 add 之前尚未 attach，直接持有可变列表
                    // 会在配置变更重建后丢失数据。
                    val fragment = GenreFragment().apply {
                        arguments = Bundle().apply {
                            putParcelableArrayList(GenreFragment.ARG_GENRES, ArrayList(genreList))
                        }
                    }
                    adapter.addFragment(fragment, title)
                }
                adapter.notifyDataSetChanged()
                if (_binding != null) {
                    binding.genreProgressBar.visibility = View.GONE
                    binding.genreTabs.visibility = View.VISIBLE
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load genres", e)
                showLoadError()
            }
        }
    }

    /** 加载失败时隐藏进度条，避免一直停留在加载态 */
    private fun showLoadError() {
        if (_binding == null) return
        binding.genreProgressBar.visibility = View.GONE
        Toast.makeText(context, "类别加载失败，请检查网络后重试", Toast.LENGTH_SHORT).show()
    }

    private companion object {
        private const val TAG = "GenreTabsFragment"
    }

    override fun onDestroyView() {
        genreJob?.cancel()
        genreJob = null
        mAdapter = null
        super.onDestroyView()
        _binding = null
    }
}
