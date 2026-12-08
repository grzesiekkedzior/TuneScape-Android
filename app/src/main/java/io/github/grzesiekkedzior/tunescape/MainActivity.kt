package io.github.grzesiekkedzior.tunescape

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.grzesiekkedzior.tunescape.ui.discover.DiscoverViewModel
import io.github.grzesiekkedzior.tunescape.ui.discover.DiscoverCatalogViewModel
import io.github.grzesiekkedzior.tunescape.ui.discover.browseRoute
import io.github.grzesiekkedzior.tunescape.ui.navigation.AppViewModel
import io.github.grzesiekkedzior.tunescape.ui.navigation.TuneScapeAppShell
import io.github.grzesiekkedzior.tunescape.ui.theme.TuneScapeTheme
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkBars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    navigation.state.collect {
                        catalog.activate(it.browseRoute)
                        discover.setPopularActive(it.isPopular)
                        discover.setSearchRoute(it.searchQuery, it.isSearchActive)
                    }
                } finally {
                    catalog.activate(null)
                    discover.setSearchRoute(navigation.state.value.searchQuery, active = false)
                }
            }
        }
        setContent {
            val popular by discover.state.collectAsStateWithLifecycle()
            val search by discover.searchState.collectAsStateWithLifecycle()
            val browse by catalog.state.collectAsStateWithLifecycle()
            TuneScapeTheme {
                TuneScapeAppShell(
                    navigation, popular = popular, onPopularRetry = discover::retry,
                    stationArtwork = (application as TuneScapeApplication).stationArtwork,
                    search = search,
                    browse = browse,
                    onBrowseRetry = {
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                            navigation.state.value.browseRoute == it.route
                        ) catalog.retry(it)
                    },
                    onSearchSubmit = {
                        val route = navigation.state.value
                        if (route.isSearchActive && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                            route.searchQuery?.let {
                                discover.setSearchRoute(it, active = true)
                                discover.submitSearch(it)
                            }
                        }
                    },
                    onSearchRetry = {
                        val route = navigation.state.value
                        if (route.isSearchActive && route.searchQuery == it &&
                            lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                        ) discover.retrySearch(it)
                    },
                )
            }
        }
    }
}
