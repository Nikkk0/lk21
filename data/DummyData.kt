package com.az.lk21.data

import com.az.lk21.model.Movie
import com.az.lk21.model.MovieCategory

object DummyData {

    val featuredMovie = Movie(
        id = "m1",
        title = "Cyberpunk 2077: Edgerunners",
        description = "Seorang anak jalanan yang mencoba bertahan hidup di kota masa depan yang terobsesi dengan teknologi dan modifikasi tubuh. Dengan segala taruhan, ia memilih untuk tetap hidup dengan menjadi seorang Edgerunner.",
        posterUrl = "https://images.unsplash.com/photo-1578632767115-351597cf2477?w=800&q=80",
        bannerUrl = "https://images.unsplash.com/photo-1542751371-adc38448a05e?w=1200&q=80",
        videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
        rating = 8.9,
        releaseYear = 2024,
        duration = "2j 15m",
        ageRating = "18+",
        genres = listOf("Action", "Sci-Fi", "Anime", "Cyberpunk"),
        cast = listOf("David Martinez", "Lucy", "Rebecca", "Maine"),
        isFeatured = true,
        isTrending = true
    )

    val sampleMovies = listOf(
        featuredMovie,
        Movie(
            id = "m2",
            title = "The Dark Realm",
            description = "Petualangan mendebarkan melintasi dimensi kegelapan tempat pahlawan terakhir manusia bertarung melawan kekuatan jahat Kuno.",
            posterUrl = "https://images.unsplash.com/photo-1536440136628-849c177e76a1?w=800&q=80",
            bannerUrl = "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=1200&q=80",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            rating = 8.5,
            releaseYear = 2023,
            duration = "1j 58m",
            ageRating = "13+",
            genres = listOf("Fantasy", "Action", "Adventure"),
            cast = listOf("Alexander Vance", "Elena Rostova", "Marcus Thorne"),
            isTrending = true
        ),
        Movie(
            id = "m3",
            title = "Galactic Horizon",
            description = "Eksplorasi luar angkasa menemukan planet misterius yang menyimpan rahasia tentang asal-usul kehidupan di alam semesta.",
            posterUrl = "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=800&q=80",
            bannerUrl = "https://images.unsplash.com/photo-1446776811953-b23d57bd21aa?w=1200&q=80",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
            rating = 9.1,
            releaseYear = 2024,
            duration = "2j 30m",
            ageRating = "13+",
            genres = listOf("Sci-Fi", "Drama", "Mystery"),
            cast = listOf("Dr. Sarah Croft", "Captain Leo Roy", "A.I. ATLAS"),
            isTrending = true
        ),
        Movie(
            id = "m4",
            title = "Speed Demons: Formula Apex",
            description = "Kisah nyata persaingan sengit para pembalap kelas dunia memperebutkan gelar juara dunia di sirkuit paling berbahaya.",
            posterUrl = "https://images.unsplash.com/photo-1568605117036-5fe5e7bab0b7?w=800&q=80",
            bannerUrl = "https://images.unsplash.com/photo-1511919884226-fd3cad34687c?w=1200&q=80",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            rating = 8.7,
            releaseYear = 2023,
            duration = "1j 45m",
            ageRating = "SU",
            genres = listOf("Sports", "Action", "Documentary"),
            cast = listOf("Jack Miller", "Carlos Sainz", "Niki Kovac")
        ),
        Movie(
            id = "m5",
            title = "Shadow of Venice",
            description = "Konspirasi detektif di kanal-kanal rahasia kota Venesia menguji keberanian seorang agen rahasia veteran.",
            posterUrl = "https://images.unsplash.com/photo-1514890547357-a9ee288728e0?w=800&q=80",
            bannerUrl = "https://images.unsplash.com/photo-1527631746610-bca00a040d60?w=1200&q=80",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
            rating = 8.3,
            releaseYear = 2022,
            duration = "2j 05m",
            ageRating = "16+",
            genres = listOf("Crime", "Thriller", "Mystery"),
            cast = listOf("Marco Bellini", "Sofia Rossi", "Lucas Wright")
        ),
        Movie(
            id = "m6",
            title = "Neon Samurai",
            description = "Di Tokyo masa depan, seorang prajurit pedang cybernetic melindungi kota dari invasi pasukan kecerdasan buatan ilegal.",
            posterUrl = "https://images.unsplash.com/photo-1607604276583-eef5d076aa5f?w=800&q=80",
            bannerUrl = "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?w=1200&q=80",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyrides.mp4",
            rating = 8.8,
            releaseYear = 2024,
            duration = "1j 52m",
            ageRating = "18+",
            genres = listOf("Action", "Sci-Fi", "Cyberpunk"),
            cast = listOf("Kenji Sato", "Aoi Takahashi", "Ryu Tanaka"),
            isTrending = true
        ),
        Movie(
            id = "m7",
            title = "The Silent Echo",
            description = "Misteri stasiun radio terbengkalai di pegunungan salju yang memancarkan sinyal dari masa depan.",
            posterUrl = "https://images.unsplash.com/photo-1486406146926-c627a92ad1ab?w=800&q=80",
            bannerUrl = "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?w=1200&q=80",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            rating = 8.2,
            releaseYear = 2023,
            duration = "1j 40m",
            ageRating = "13+",
            genres = listOf("Horror", "Mystery", "Thriller"),
            cast = listOf("Emily Blunt", "John Krasinski", "Millicent Simmonds")
        ),
        Movie(
            id = "m8",
            title = "Ocean Realm: Deep Blue",
            description = "Dokumenter keindahan laut dalam serta makhluk-makhluk eksotis yang belum pernah terjamah oleh peradaban.",
            posterUrl = "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800&q=80",
            bannerUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=1200&q=80",
            videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            rating = 9.3,
            releaseYear = 2024,
            duration = "1j 30m",
            ageRating = "SU",
            genres = listOf("Documentary", "Nature"),
            cast = listOf("David Attenborough")
        )
    )

    val categories = listOf(
        MovieCategory("Sedang Tren di LK21", sampleMovies.filter { it.isTrending }),
        MovieCategory("Film Aksi & Cyberpunk", sampleMovies.filter { "Action" in it.genres || "Cyberpunk" in it.genres }),
        MovieCategory("Sci-Fi & Petualangan", sampleMovies.filter { "Sci-Fi" in it.genres }),
        MovieCategory("Rating Tertinggi", sampleMovies.sortedByDescending { it.rating }),
        MovieCategory("Rekomendasi Pilihan", sampleMovies.shuffled())
    )

    fun getMovieById(id: String): Movie {
        return sampleMovies.find { it.id == id } ?: featuredMovie
    }
}
