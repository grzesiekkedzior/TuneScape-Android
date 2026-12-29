package io.github.grzesiekkedzior.tunescape

import android.app.SearchManager
import android.content.Intent
import io.github.grzesiekkedzior.tunescape.ui.settings.UpdateDialog
import android.graphics.Color
import android.provider.MediaStore
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.grzesiekkedzior.tunescape.data.settings.SettingsRepository
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.StationInteraction
import io.github.grzesiekkedzior.tunescape.ui.discover.DiscoverCatalogViewModel
import io.github.grzesiekkedzior.tunescape.ui.discover.DiscoverViewModel
import io.github.grzesiekkedzior.tunescape.ui.discover.StationListTarget
import io.github.grzesiekkedzior.tunescape.ui.discover.browseRoute
import io.github.grzesiekkedzior.tunescape.ui.favorites.FavoritesViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.TuneScapeAppShell
import io.github.grzesiekkedzior.tunescape.playback.CarLibraryPolicy
import io.github.grzesiekkedzior.tunescape.playback.SessionPlaybackController
import io.github.grzesiekkedzior.tunescape.ui.playback.PlaybackViewModel
import io.github.grzesiekkedzior.tunescape.ui.playback.StationControl
import io.github.grzesiekkedzior.tunescape.ui.theme.ThemeSpecifications
import io.github.grzesiekkedzior.tunescape.ui.theme.SystemBarAppearance
import io.github.grzesiekkedzior.tunescape.ui.theme.TuneScapeTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val navigation by viewModels<AppViewModel>()
    private val discover by viewModels<DiscoverViewModel> {
        viewModelFactory {
            initializer { DiscoverViewModel((application as TuneScapeApplication).stationRepository) }
        }
    }
    private val catalog by viewModels<DiscoverCatalogViewModel> {
        viewModelFactory {
            initializer { DiscoverCatalogViewModel((application as TuneScapeApplication).stationRepository) }
        }
    }
    private val playback by viewModels<PlaybackViewModel> {
        viewModelFactory {
            initializer {
                val app = application as TuneScapeApplication
                PlaybackViewModel({ SessionPlaybackController(app) }, { app.hasRetainedPlaybackSession },
                    serviceTimer = { app.serviceTimer }, deadline = app.sleepDeadline,
                    stopRevision = { app.playbackStopRevision },
                )
            }
        }
    }
    private val favorites by viewModels<FavoritesViewModel> {
        viewModelFactory {
            initializer {
                val app = application as TuneScapeApplication
                FavoritesViewModel(app.favoritesRepository, history = app.history)
            }
        }
    }

    private val updates get() = (application as TuneScapeApplication).updates

    override fun onStop() {
        updates.setForeground(false)
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        playback.attachExisting()
        updates.setForeground(true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        prefillSearch(intent)
    }

    private fun prefillSearch(intent: Intent) {
        if (intent.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            intent.getStringExtra(SearchManager.QUERY)?.let(CarLibraryPolicy::searchQuery)?.let(navigation::prefill)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A public search intent can prefill the phone form. Only authenticated session
        // commands may resolve and play a station without the user's confirmation.
        if (savedInstanceState == null) prefillSearch(intent)
        // API 24–25 have white navigation icons. A fixed dark scrim keeps them visible on light themes.
        val navigationScrim = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) Color.DKGRAY else Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(navigationScrim))
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    navigation.state.map { it.catalogDestination }.distinctUntilChanged().collect {
                        discover.setSearchRoute(it.searchQuery, active = it.isSearchActive && !it.pendingExternal)
                        if (!it.isPopular) discover.setPopularActive(false)
                        catalog.activate(it.browseRoute)
                        if (it.isPopular) discover.setPopularActive(true)
                    }
                } finally {
                    catalog.activate(null)
                    discover.pausePopularPagination()
                    discover.setSearchRoute(navigation.state.value.catalogDestination.searchQuery, active = false)
                }
            }
        }
        val settings = (application as TuneScapeApplication).settingsRepository
        lifecycleScope.launch {
            // Install Compose with the restored palette on its first frame.
            settings.state.first { it.isRestored }
            showApp(settings)
        }
    }

    private fun showApp(settingsRepository: SettingsRepository) {
        fun playCatalog(station: RadioStation, fromRow: Boolean) {
            val player = playback.state.value
            val control = if (fromRow) {
                if (settingsRepository.state.value.selectedInteraction != StationInteraction.EntireRow) return
                player.rowTapControl(station.id)
            } else player.rowControl(station.id)
            if (control != null) {
                favorites.cancelPlayLookup()
                playback.controlStation(station, control)
            }
        }

        fun playSaved(id: String, fromRow: Boolean, recent: Boolean = false) {
            val player = playback.state.value
            val control = if (fromRow) {
                if (settingsRepository.state.value.selectedInteraction != StationInteraction.EntireRow) return
                player.rowTapControl(id)
            } else player.rowControl(id)
            when (control) {
                StationControl.Play -> favorites.playSaved(id, recent, playback.deferredPlay())
                null -> Unit
                else -> {
                    favorites.cancelPlayLookup()
                    playback.controlPlayer(control)
                }
            }
        }

        setContent {
            val popular by discover.state.collectAsStateWithLifecycle()
            val search by discover.searchState.collectAsStateWithLifecycle()
            val browse by catalog.state.collectAsStateWithLifecycle()
            val deadline by (application as TuneScapeApplication).sleepDeadline.collectAsStateWithLifecycle()
            val player by playback.state.collectAsStateWithLifecycle()
            val settings by settingsRepository.state.collectAsStateWithLifecycle()
            val theme = ThemeSpecifications.resolve(settings.selectedTheme, isSystemInDarkTheme())
            LaunchedEffect(theme.systemBars) { updateSystemBars(theme.systemBars) }
            TuneScapeTheme(theme) {
                UpdateDialog(updates)
                TuneScapeAppShell(
                    navigation, popular = popular, onPopularRetry = discover::retry,
                    playback = player,
                    sleepDeadline = deadline,
                    onSleepTimer = playback::setSleepTimer,
                    settings = settings,
                    onSelectTheme = settingsRepository::selectTheme,
                    onSelectInteraction = settingsRepository::selectStationInteraction,
                    onSelectArtwork = settingsRepository::selectArtwork,
                    favorites = favorites,
                    history = (application as TuneScapeApplication).history,
                    onHistoryPlayback = { id, tap -> playSaved(id, tap, recent = true) },
                    onPlayFavorite = { id -> playSaved(id, fromRow = false) },
                    onTapFavorite = { id -> playSaved(id, fromRow = true) },
                    onSaveCurrentFavorite = { favorites.saveCurrent(it, playback::saveFavorite) },
                    onStationPlayback = { station -> playCatalog(station, fromRow = false) },
                    onTapStation = { station -> playCatalog(station, fromRow = true) },
                    onPlayerToggle = {
                        playback.state.value.control?.let {
                            favorites.cancelPlayLookup()
                            playback.controlPlayer(it)
                        }
                    },
                    onPlayerStop = {
                        favorites.cancelPlayLookup()
                        playback.stop()
                    },
                    stationArtwork = (application as TuneScapeApplication).stationArtwork,
                    search = search,
                    browse = browse,
                    onStationPage = { target, intent ->
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                            val route = navigation.state.value.catalogDestination
                            when (target) {
                                StationListTarget.Popular -> if (route.isPopular) discover.morePopular(intent)
                                is StationListTarget.Search -> if (route.isSearchActive && route.searchQuery == target.query) {
                                    discover.moreSearch(target.query, intent)
                                }
                                is StationListTarget.Browse -> if (route.browseRoute == target.route) {
                                    catalog.more(target.route, target.generation, intent)
                                }
                            }
                        }
                    },
                    onBrowseRetry = {
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                            navigation.state.value.catalogDestination.browseRoute == it.route
                        ) catalog.retry(it)
                    },
                    onSearchSubmit = { query ->
                        val route = navigation.state.value.catalogDestination
                        if (route.isSearchActive && route.searchQuery == query &&
                            lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                        ) {
                            navigation.confirmSearch(query)
                            discover.setSearchRoute(query, active = true)
                            discover.submitSearch(query)
                        }
                    },
                    onSearchRetry = {
                        val route = navigation.state.value.catalogDestination
                        if (route.isSearchActive && route.searchQuery == it &&
                            lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                        ) discover.retrySearch(it)
                    },
                )
            }
        }
    }

    private fun updateSystemBars(appearance: SystemBarAppearance) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = appearance.darkStatusIcons
            isAppearanceLightNavigationBars = appearance.darkNavigationIcons
        }
    }
}
