package com.az.lk21.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.az.lk21.data.AuthManager
import com.az.lk21.data.repository.MovieRepository
import com.az.lk21.ui.components.BottomNavBar
import com.az.lk21.ui.screens.DetailScreen
import com.az.lk21.ui.screens.DownloadsScreen
import com.az.lk21.ui.screens.HomeScreen
import com.az.lk21.ui.screens.LoginScreen
import com.az.lk21.ui.screens.PlayerScreen
import com.az.lk21.ui.screens.ProfileScreen
import com.az.lk21.ui.screens.RegisterScreen
import com.az.lk21.ui.screens.SearchScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import java.net.URLDecoder
import java.net.URLEncoder

object Screen {
    const val Home = "home"
    const val Search = "search"
    const val Detail = "detail/{movieId}"
    const val Player = "player/{movieId}"
    const val Login = "login"
    const val Register = "register"

    fun createDetailRoute(movieId: String): String {
        val encoded = URLEncoder.encode(movieId, "UTF-8")
        return "detail/$encoded"
    }

    fun createPlayerRoute(movieId: String): String {
        val encoded = URLEncoder.encode(movieId, "UTF-8")
        return "player/$encoded"
    }
}

@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val movieRepository = MovieRepository()
    val currentUser by AuthManager.currentUser.collectAsState()

    val startDestination = if (currentUser != null) Screen.Home else Screen.Login

    // Hide bottom navigation bar when not logged in or on Detail/Player/Auth screens
    val showBottomBar = (currentRoute in listOf(Screen.Home, Screen.Search, "downloads", "profile")) && currentUser != null

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                BottomNavBar(
                    currentRoute = currentRoute,
                    onNavItemSelect = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        },
        modifier = modifier
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            // Home Screen
            composable(Screen.Home) {
                HomeScreen(
                    onMovieClick = { movie ->
                        navController.navigate(Screen.createDetailRoute(movie.id))
                    },
                    onPlayClick = { selectedMovie ->
                        movieRepository.saveMovieToCache(selectedMovie)
                        val targetRouteId = selectedMovie.videoUrl.ifBlank { selectedMovie.id }
                        navController.navigate(Screen.createPlayerRoute(targetRouteId))
                    },
                    onSearchClick = {
                        navController.navigate(Screen.Search)
                    }
                )
            }

            // Search Screen
            composable(Screen.Search) {
                SearchScreen(
                    onMovieClick = { movie ->
                        navController.navigate(Screen.createDetailRoute(movie.id))
                    }
                )
            }

            // Detail Screen
            composable(
                route = Screen.Detail,
                arguments = listOf(navArgument("movieId") { type = NavType.StringType })
            ) { backStackEntry ->
                val rawId = backStackEntry.arguments?.getString("movieId") ?: ""
                val movieId = try { URLDecoder.decode(rawId, "UTF-8") } catch (e: Exception) { rawId }

                DetailScreen(
                    movieId = movieId,
                    onBackClick = { navController.popBackStack() },
                    onPlayClick = { selectedMovie ->
                        movieRepository.saveMovieToCache(selectedMovie)
                        val targetRouteId = selectedMovie.videoUrl.ifBlank { selectedMovie.id }
                        navController.navigate(Screen.createPlayerRoute(targetRouteId))
                    },
                    onMovieClick = { selectedMovie ->
                        navController.navigate(Screen.createDetailRoute(selectedMovie.id))
                    }
                )
            }

            // Fullscreen Player Screen
            composable(
                route = Screen.Player,
                arguments = listOf(navArgument("movieId") { type = NavType.StringType })
            ) { backStackEntry ->
                val rawId = backStackEntry.arguments?.getString("movieId") ?: ""
                val movieId = try { URLDecoder.decode(rawId, "UTF-8") } catch (e: Exception) { rawId }
                val baseMovie = movieRepository.getMovieById(movieId)
                val movie = if (movieId.startsWith("http")) baseMovie.copy(videoUrl = movieId) else baseMovie

                PlayerScreen(
                    movie = movie,
                    onBackClick = { navController.popBackStack() }
                )
            }

            // Downloads Screen
            composable("downloads") {
                DownloadsScreen(
                    onPlayOffline = { offlineMovie ->
                        movieRepository.saveMovieToCache(offlineMovie)
                        navController.navigate(Screen.createPlayerRoute(offlineMovie.id.ifBlank { offlineMovie.videoUrl }))
                    }
                )
            }

            // Profile Screen
            composable("profile") {
                ProfileScreen(
                    onMovieClick = { movie ->
                        movieRepository.saveMovieToCache(movie)
                        navController.navigate(Screen.createDetailRoute(movie.id))
                    },
                    onNavigateToLogin = {
                        navController.navigate(Screen.Login)
                    },
                    onNavigateToRegister = {
                        navController.navigate(Screen.Register)
                    }
                )
            }

            // Login Screen
            composable(Screen.Login) {
                LoginScreen(
                    onLoginSuccess = {
                        navController.navigate(Screen.Home) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onNavigateToRegister = {
                        navController.navigate(Screen.Register)
                    }
                )
            }

            // Register Screen
            composable(Screen.Register) {
                RegisterScreen(
                    onRegisterSuccess = {
                        navController.navigate(Screen.Home) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onNavigateToLogin = {
                        navController.navigate(Screen.Login) {
                            popUpTo(Screen.Register) { inclusive = true }
                        }
                    },
                    onBackClick = {
                        navController.popBackStack()
                    }
                )
            }
        }
    }
}
