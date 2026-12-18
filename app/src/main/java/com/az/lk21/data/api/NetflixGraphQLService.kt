package com.az.lk21.data.api

import com.az.lk21.data.api.netflix.NetflixCatalogService
import com.az.lk21.data.api.netflix.NetflixDetailService
import com.az.lk21.model.Movie
import com.az.lk21.model.MovieCategory

/**
 * Facade Object untuk mempertahankan backward compatibility
 * Delegasi tugas dipisahkan secara modular ke sub-service:
 * - NetflixCatalogService: Penanganan Katalog Beranda (PinotUpdatePage & pinotPageById)
 * - NetflixDetailService: Penanganan Detail Film (FullDpVideoDetails)
 */
object NetflixGraphQLService {

    suspend fun fetchNetflixHomeCategories(): List<MovieCategory> {
        return NetflixCatalogService.fetchHomeCategories()
    }

    suspend fun fetchFullDpVideoDetails(videoId: String): Movie? {
        return NetflixDetailService.fetchMovieDetails(videoId)
    }
}
