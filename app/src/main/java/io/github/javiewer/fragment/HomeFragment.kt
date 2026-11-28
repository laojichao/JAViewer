package io.github.javiewer.fragment

import dagger.hilt.android.AndroidEntryPoint
import io.github.javiewer.adapter.item.Movie
import io.github.javiewer.repository.MovieRepository
import javax.inject.Inject

/** 首页影片列表 Fragment，加载站点首页的影片。 */
@AndroidEntryPoint
class HomeFragment : MovieFragment() {

    @Inject lateinit var movieRepository: MovieRepository

    override suspend fun loadData(page: Int): List<Movie> = movieRepository.getMovies(page)
}
