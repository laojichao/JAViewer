package io.github.javiewer.activity

import android.animation.AnimatorListenerAdapter
import android.animation.Animator
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.bumptech.glide.Glide
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import io.github.javiewer.JAViewer
import io.github.javiewer.R
import io.github.javiewer.adapter.ActressPaletteAdapter
import io.github.javiewer.adapter.MovieHeaderAdapter
import io.github.javiewer.adapter.ScreenshotAdapter
import io.github.javiewer.adapter.item.Movie
import io.github.javiewer.adapter.item.MovieDetail
import io.github.javiewer.databinding.ActivityMovieBinding
import io.github.javiewer.network.PSVS
import io.github.javiewer.network.item.AvgleSearchResult
import io.github.javiewer.repository.ConfigRepository
import io.github.javiewer.util.UiState
import io.github.javiewer.view.ViewUtil
import io.github.javiewer.viewmodel.MovieDetailViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

/**
 * 影片详情 Activity，展示影片的完整信息。
 *
 * 包含折叠工具栏（大封面）、头部信息、截图网格、女优列表、类别标签，
 * 以及预览/播放/下载/收藏/分享功能。
 *
 * 使用 [MovieDetailViewModel] 通过 StateFlow 管理 UI 状态，
 * 使用 [PSVS] API 搜索预览和在线视频源。
 *
 * @property configRepository 用户配置仓库
 */
@AndroidEntryPoint
class MovieActivity : SecureActivity() {

    private companion object {
        private const val TAG = "MovieActivity"
    }

    @Inject lateinit var configRepository: ConfigRepository
    private lateinit var binding: ActivityMovieBinding
    private val viewModel: MovieDetailViewModel by viewModels()
    lateinit var movie: Movie
    private var video: AvgleSearchResult.Response.Video? = null
    private var mStarButton: MenuItem? = null
    private var progressDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMovieBinding.inflate(layoutInflater)
        setContentView(binding.root)

        movie = androidx.core.content.IntentCompat.getParcelableExtra(intent, "movie", Movie::class.java)
            ?: run { finish(); return }

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = movie.title

        binding.fab.setOnClickListener {
            val intent = Intent(this, DownloadActivity::class.java)
            intent.putExtra("keyword", movie.code)
            startActivity(intent)
        }
        binding.fab.bringToFront()

        binding.movieContent.viewPreview.setOnClickListener { onClickPreview() }
        binding.movieContent.viewPlay.setOnClickListener { onPlay() }

        // Observe ViewModel StateFlows
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.detail.collect { state ->
                        when (state) {
                            is UiState.Loading -> { /* already showing progress bar */ }
                            is UiState.Success -> {
                                displayInfo(state.data)
                                Glide.with(this@MovieActivity).load(state.data.coverUrl).into(binding.toolbarLayoutBackground)
                            }
                            is UiState.Error -> {
                                // 失败时必须停止进度动画，否则页面会一直转圈且内容不可见
                                hideDetailProgress()
                                Toast.makeText(this@MovieActivity, state.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                launch {
                    viewModel.starred.collect { applyStarState(it) }
                }
                launch {
                    viewModel.starToggleEvents.collect { isStarred ->
                        if (isFinishing || isDestroyed) return@collect
                        val root = binding.movieContent.root
                        Snackbar.make(
                            root,
                            if (isStarred) "已收藏" else "已取消收藏",
                            Snackbar.LENGTH_LONG
                        ).show()
                        FavouriteActivity.update()
                    }
                }
                launch {
                    viewModel.toggleErrorMessage.collect { message ->
                        if (message != null && !isFinishing && !isDestroyed) {
                            Toast.makeText(this@MovieActivity, message, Toast.LENGTH_SHORT).show()
                            viewModel.clearToggleError()
                        }
                    }
                }
            }
        }

        // Load detail
        val movieLink = movie.link
        if (movieLink.isNullOrEmpty()) {
            Toast.makeText(this, "影片链接无效", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        viewModel.loadDetail(movieLink, movie.title)
        viewModel.loadStarStatus(movie)
    }

    /**
     * 应用收藏状态到菜单图标与标题。
     *
     * 菜单可能尚未创建（[mStarButton] 为 null），此时静默跳过；
     * [onCreateOptionsMenu] 会调用本方法补一次状态。
     */
    private fun applyStarState(isStarred: Boolean) {
        val button = mStarButton ?: return
        if (isStarred) {
            button.setIcon(R.drawable.ic_menu_star)
            button.title = "取消收藏"
        } else {
            button.setIcon(R.drawable.ic_menu_star_border)
            button.title = "收藏"
        }
    }

    /** 已渲染过的详情数据，用于避免重复渲染 */
    private var renderedDetail: MovieDetail? = null

    /**
     * 展示影片详情信息。
     *
     * StateFlow 在 [repeatOnLifecycle] 重新进入 STARTED 时会重发当前值，
     * 因此本方法可能被多次调用。重复渲染不仅浪费（重建全部适配器、
     * 重置内嵌列表滚动位置），还会因 `root.y += 40dp` 的累加
     * 导致内容每次回到前台都向下偏移。这里用 [renderedDetail] 去重。
     */
    private fun displayInfo(detail: MovieDetail) {
        if (renderedDetail === detail) return
        renderedDetail = detail

        val contentBinding = binding.movieContent
        val headersBinding = contentBinding.movieHeaders
        val screenshotsBinding = contentBinding.movieScreenshots
        val actressesBinding = contentBinding.movieActress
        val genreBinding = contentBinding.movieGenre

        // Headers
        if (detail.headers.isEmpty()) {
            headersBinding.headersRecyclerView.visibility = View.GONE
            headersBinding.headerEmptyText.visibility = View.VISIBLE
            ViewUtil.alignIconToView(headersBinding.movieIconHeader, headersBinding.headerEmptyText)
        } else {
            headersBinding.headersRecyclerView.adapter = MovieHeaderAdapter(detail.headers, this, headersBinding.movieIconHeader)
            headersBinding.headersRecyclerView.layoutManager = LinearLayoutManager(this)
            headersBinding.headersRecyclerView.isNestedScrollingEnabled = false
        }

        // Screenshots
        if (detail.screenshots.isEmpty()) {
            screenshotsBinding.screenshotsRecyclerView.visibility = View.GONE
            screenshotsBinding.screenshotsEmptyText.visibility = View.VISIBLE
            ViewUtil.alignIconToView(screenshotsBinding.movieIconScreenshots, screenshotsBinding.screenshotsEmptyText)
        } else {
            screenshotsBinding.screenshotsRecyclerView.adapter = ScreenshotAdapter(detail.screenshots, this, screenshotsBinding.movieIconScreenshots, movie)
            screenshotsBinding.screenshotsRecyclerView.layoutManager = StaggeredGridLayoutManager(4, StaggeredGridLayoutManager.VERTICAL)
            screenshotsBinding.screenshotsRecyclerView.isNestedScrollingEnabled = false
        }

        // Actresses
        if (detail.actresses.isEmpty()) {
            actressesBinding.actressesRecyclerView.visibility = View.GONE
            actressesBinding.actressesEmptyText.visibility = View.VISIBLE
            ViewUtil.alignIconToView(actressesBinding.movieIconActresses, actressesBinding.actressesEmptyText)
        } else {
            actressesBinding.actressesRecyclerView.adapter = ActressPaletteAdapter(detail.actresses, this, actressesBinding.movieIconActresses, configRepository)
            actressesBinding.actressesRecyclerView.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            actressesBinding.actressesRecyclerView.isNestedScrollingEnabled = false
        }

        // Genre
        genreBinding.genreChipGroup.removeAllViews()
        if (detail.genres.isEmpty()) {
            genreBinding.genreChipGroup.visibility = View.GONE
            genreBinding.genreEmptyText.visibility = View.VISIBLE
            ViewUtil.alignIconToView(genreBinding.movieIconGenre, genreBinding.genreEmptyText)
        } else {
            genreBinding.genreChipGroup.visibility = View.VISIBLE
            genreBinding.genreEmptyText.visibility = View.GONE
            for ((i, genre) in detail.genres.withIndex()) {
                val view = layoutInflater.inflate(R.layout.chip_genre, genreBinding.genreChipGroup, false)
                val chip = view.findViewById<Chip>(R.id.chip_genre)
                chip.setOnClickListener {
                    if (genre.link != null) {
                        startActivity(MovieListActivity.newIntent(this, genre.name, genre.link!!))
                    }
                }
                chip.text = genre.name
                genreBinding.genreChipGroup.addView(view)
                if (i == 0) ViewUtil.alignIconToView(genreBinding.movieIconGenre, view)
            }
        }

        hideDetailProgress()

        contentBinding.root.visibility = View.VISIBLE
        contentBinding.root.y = contentBinding.root.y + (40 * resources.displayMetrics.density)
        contentBinding.root.alpha = 0f
        contentBinding.root.animate().translationY(0f).alpha(1f).setDuration(500).start()
    }

    /**
     * 淡出并隐藏详情加载进度条（成功与失败路径共用）。
     *
     * 动画结束回调必须同时监听 `onAnimationEnd` 与 `onAnimationCancel`：
     * 若用户在此 200ms 内返回，动画会被取消而不触发 end 回调，
     * 进度条将永远停留在 VISIBLE（alpha 已为 0，不可见但仍参与布局）。
     */
    private fun hideDetailProgress() {
        val bar = binding.movieProgressBar
        if (bar.visibility != View.VISIBLE) return
        bar.animate().setDuration(200).alpha(0f).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                bar.visibility = View.GONE
            }

            override fun onAnimationCancel(animation: Animator) {
                bar.visibility = View.GONE
            }
        }).start()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.movie, menu)
        mStarButton = menu.findItem(R.id.action_star)
        // 菜单在 onResume 阶段创建，可能晚于 loadStarStatus() 完成，
        // 此时 collect 回调已执行但 mStarButton 仍为 null。这里补一次同步，
        // 否则已收藏的影片会错误显示为未收藏图标。
        applyStarState(viewModel.starred.value)
        mStarButton?.setOnMenuItemClickListener {
            viewModel.toggleStarMovie(movie)
            true
        }

        menu.findItem(R.id.action_share)?.setOnMenuItemClickListener {
            try {
                // getExternalFilesDir 可能返回 null（存储不可用），回退到内部 cacheDir
                val cacheDir = getExternalFilesDir("cache") ?: cacheDir
                val cache = File(cacheDir, "screenshot")
                val screenshot = getScreenBitmap()
                try {
                    FileOutputStream(cache).use { os ->
                        screenshot.compress(Bitmap.CompressFormat.JPEG, 100, os)
                    }
                } finally {
                    screenshot.recycle()
                }
                val uri = FileProvider.getUriForFile(applicationContext, "io.github.javiewer.fileprovider", cache)
                val intent = Intent(Intent.ACTION_SEND)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .setType("image/jpeg")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                startActivity(Intent.createChooser(intent, "分享此影片"))
                true
            } catch (e: Exception) {
                Log.w(TAG, "Failed to share screenshot", e)
                Toast.makeText(this, "无法分享：${e.message}", Toast.LENGTH_SHORT).show()
                false
            }
        }

        return super.onCreateOptionsMenu(menu)
    }

    /** 截取详情页完整截图用于分享 */
    private fun getScreenBitmap(): Bitmap {
        val contentView = binding.movieContent.root
        val imageHeight = binding.toolbarLayoutBackground.height
        var scrollViewHeight = 0
        for (i in 0 until contentView.childCount) {
            scrollViewHeight += contentView.getChildAt(i).height
        }
        val totalHeight = imageHeight + scrollViewHeight
        if (contentView.width <= 0 || totalHeight <= 0) {
            throw IllegalStateException("View not laid out yet")
        }
        val result = Bitmap.createBitmap(contentView.width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.parseColor("#FAFAFA"))

        val bitmap1 = Bitmap.createBitmap(binding.toolbarLayoutBackground.width, imageHeight, Bitmap.Config.ARGB_8888)
        binding.toolbarLayoutBackground.draw(Canvas(bitmap1))
        canvas.drawBitmap(bitmap1, 0f, 0f, null)
        bitmap1.recycle()

        val bitmap2 = Bitmap.createBitmap(contentView.width, scrollViewHeight, Bitmap.Config.ARGB_8888)
        contentView.draw(Canvas(bitmap2))
        canvas.drawBitmap(bitmap2, 0f, imageHeight.toFloat(), null)
        bitmap2.recycle()

        return result
    }

    /** 点击预览按钮，搜索并播放预览视频 */
    fun onClickPreview() {
        val v = video
        if (v != null) {
            VideoPlayerActivity.start(this, v.preview_video_url, movie.title)
            return
        }
        searchAndPlay("正在搜索该影片的预览视频") {
            val v2 = video ?: return@searchAndPlay
            VideoPlayerActivity.start(this@MovieActivity, v2.preview_video_url, movie.title)
            Toast.makeText(this@MovieActivity, "提示：预览视频可能需要科学上网", Toast.LENGTH_LONG).show()
        }
    }

    /** 点击播放按钮，搜索并播放在线视频 */
    fun onPlay() {
        if (video != null) {
            playOnlineVideo()
            return
        }
        searchAndPlay("正在搜索该影片的在线视频源") {
            playOnlineVideo()
        }
    }

    /** 构建在线视频播放 URL 并启动播放器 */
    private fun playOnlineVideo() {
        val v = video ?: return
        val ts = (System.currentTimeMillis() / 1000).toString()
        val url = "https://api.rekonquer.com/psvs/mp4.php?vid=${v.vid}&ts=$ts&sign=${JAViewer.b(v.vid, ts)}"
        VideoPlayerActivity.start(this, url, movie.title)
    }

    /**
     * 搜索影片视频源，成功后执行 [onFound] 回调。
     *
     * @param progressMessage 搜索进度提示文案
     * @param onFound 找到视频后的操作（在主线程执行）
     */
    private fun searchAndPlay(progressMessage: String, onFound: () -> Unit) {
        if (isFinishing || isDestroyed) return
        if (progressDialog?.isShowing == true) return
        progressDialog = showProgressDialog(progressMessage)
        lifecycleScope.launch {
            try {
                val result = PSVS.INSTANCE.search(movie.code)
                if (isFinishing || isDestroyed) return@launch
                if (result.success && result.response.videos.isNotEmpty()) {
                    video = result.response.videos[0]
                    onFound()
                } else {
                    Toast.makeText(this@MovieActivity, "该影片暂无可用视频源", Toast.LENGTH_LONG).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to search video source for ${movie.code}", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(this@MovieActivity, "获取视频源失败，请重试，或使用科学上网", Toast.LENGTH_LONG).show()
                }
            } finally {
                // 放在 finally 中，确保协程取消（如 Activity 销毁）时对话框也被关闭
                dismissProgress()
            }
        }
    }

    /** 显示进度对话框 */
    private fun showProgressDialog(message: String): AlertDialog {
        val padding = (20 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        layout.addView(ProgressBar(this).apply {
            isIndeterminate = true
        })
        layout.addView(TextView(this).apply {
            text = message
            setPadding((16 * resources.displayMetrics.density).toInt(), 0, 0, 0)
        })
        return AlertDialog.Builder(this)
            .setTitle("请稍后")
            .setView(layout)
            .setCancelable(false)
            .show()
    }

    /** 关闭进度对话框 */
    private fun dismissProgress() {
        progressDialog?.let {
            if (!isFinishing && !isDestroyed && it.isShowing) it.dismiss()
        }
        progressDialog = null
    }

    override fun onDestroy() {
        dismissProgress()
        super.onDestroy()
    }
}
