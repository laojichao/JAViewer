package io.github.javiewer.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.javiewer.adapter.item.Movie
import io.github.javiewer.adapter.item.MovieDetail
import io.github.javiewer.adapter.item.MovieDetail.Header
import io.github.javiewer.repository.ConfigRepository
import io.github.javiewer.repository.MovieRepository
import io.github.javiewer.util.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 影片详情页 ViewModel，管理影片详情加载和收藏状态。
 *
 * 通过 [detail] 暴露加载状态（Loading/Success/Error），
 * 通过 [starred] 暴露收藏状态变更。
 *
 * @property movieRepository 影片数据仓库
 * @property configRepository 用户配置仓库（收藏管理）
 */
@HiltViewModel
class MovieDetailViewModel @Inject constructor(
    private val movieRepository: MovieRepository,
    private val configRepository: ConfigRepository
) : ViewModel() {

    private companion object {
        private const val TAG = "MovieDetailViewModel"
    }

    private val _detail = MutableStateFlow<UiState<MovieDetail>>(UiState.Loading)
    /** 影片详情的加载状态 */
    val detail: StateFlow<UiState<MovieDetail>> = _detail

    private val _starred = MutableStateFlow(false)
    /** 影片收藏状态，用于驱动菜单图标与标题 */
    val starred: StateFlow<Boolean> = _starred

    /**
     * 用户主动切换收藏后的事件流，仅在 [toggleStarMovie] 成功后发射。
     *
     * 与 [starred] 分离，避免初始加载状态（[loadStarStatus]）被 UI 误判为用户操作
     * 而弹出"已收藏/已取消收藏"提示。
     */
    private val _starToggleEvents = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val starToggleEvents: SharedFlow<Boolean> = _starToggleEvents

    /**
     * 加载影片详情。
     *
     * @param link 影片详情页 URL
     * @param movieTitle 影片标题，插入到详情头部
     */
    fun loadDetail(link: String, movieTitle: String) {
        viewModelScope.launch {
            _detail.value = UiState.Loading
            try {
                val detail = movieRepository.getMovieDetail(link)
                // Create a copy with the title header prepended to avoid mutating shared state
                val headersWithTitle = mutableListOf(Header.create("影片名", movieTitle, null))
                headersWithTitle.addAll(detail.headers)
                val detailWithTitle = detail.copy(headers = headersWithTitle)
                _detail.value = UiState.Success(detailWithTitle)
            } catch (e: CancellationException) {
                // 协程取消不应被当作加载失败上报
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load movie detail: $link", e)
                _detail.value = UiState.Error("加载失败，请检查网络后重试")
            }
        }
    }

    /**
     * 异步加载影片收藏状态，结果通过 [starred] 发出。
     *
     * @param movie 目标影片
     */
    fun loadStarStatus(movie: Movie) {
        viewModelScope.launch {
            _starred.value = configRepository.isMovieStarred(movie)
        }
    }

    /**
     * 切换影片收藏状态，结果通过 [starred] 发出。
     *
     * @param movie 目标影片
     */
    fun toggleStarMovie(movie: Movie) {
        viewModelScope.launch {
            try {
                val isStarred = configRepository.toggleStarMovie(movie)
                _starred.value = isStarred
                _starToggleEvents.emit(isStarred)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to toggle star for ${movie.code}", e)
                _toggleErrorMessage.value = "操作失败，请重试"
            }
        }
    }

    private val _toggleErrorMessage = MutableStateFlow<String?>(null)
    /** 收藏切换失败提示，消费后需调用 [clearToggleError] 复位 */
    val toggleErrorMessage: StateFlow<String?> = _toggleErrorMessage

    /** 清除收藏切换错误提示 */
    fun clearToggleError() {
        _toggleErrorMessage.value = null
    }
}
