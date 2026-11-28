package io.github.javiewer.fragment

import dagger.hilt.android.AndroidEntryPoint
import io.github.javiewer.adapter.item.Movie
import io.github.javiewer.repository.MovieRepository
import javax.inject.Inject

/** 热门影片列表 Fragment。 */
@AndroidEntryPoint
class PopularFragment : MovieFragment() {

    @Inject lateinit var movieRepository: MovieRepository

    override suspend fun loadData(page: Int): List<Movie> = movieRepository.getPopular(page)
}
