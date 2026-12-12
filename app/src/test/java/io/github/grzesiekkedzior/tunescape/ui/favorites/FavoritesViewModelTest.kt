package io.github.grzesiekkedzior.tunescape.ui.favorites

import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteCollection
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoriteResult
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesAvailability
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesRepository
import io.github.grzesiekkedzior.tunescape.data.favorites.FavoritesState
import io.github.grzesiekkedzior.tunescape.data.settings.withRestoredThemeSettings
import io.github.grzesiekkedzior.tunescape.model.RadioStation
import io.github.grzesiekkedzior.tunescape.model.ThemeId
import io.github.grzesiekkedzior.tunescape.playback.FavoriteSelection
import io.github.grzesiekkedzior.tunescape.playback.playbackIdentity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class FavoritesViewModelTest {
    private val station = RadioStation("one", "Station", "https://radio.example.org/live")

    @Test
    fun settingsAndCommittedFavoriteMembershipChangeIndependently() = withModels { repository, first, second ->
        first.add(station)
        repository.addOutcome.complete(FavoriteResult.Applied)
        val saved = second.state.first { station.id in it.collection.ids }
        withRestoredThemeSettings { settings ->
            settings.selectTheme(ThemeId.Ivory)
            settings.state.first { it.confirmed.theme == ThemeId.Ivory }
            assertSame(saved, first.state.value)
            assertSame(saved, second.state.value)
            assertEquals(1, repository.adds)

            first.remove(station.id)
            second.state.first { it.collection.ids.isEmpty() }
            assertEquals(ThemeId.Ivory, settings.state.value.confirmed.theme)
        }
    }

    @Test
    fun rapidActionsShareOneCommittedStateAndFailuresKeepMembership() = withModels { repository, first, second ->
        first.add(station)
        first.add(station)
        yield()
        assertEquals(1, repository.adds)
        assertEquals(setOf(station.id), first.pending.value)
        assertTrue(second.state.value.collection.ids.isEmpty())
        repository.addOutcome.complete(FavoriteResult.Applied)
        second.state.first { station.id in it.collection.ids }
        assertSame(first.state.value, second.state.value)

        repository.removeOutcome = FavoriteResult.Unavailable
        second.remove(station.id)
        second.error.first { it == FavoriteResult.Unavailable }
        assertTrue(station.id in first.state.value.collection.ids)
        second.dismiss(FavoriteResult.Unavailable)
        assertNull(second.error.value)

        repository.removeOutcome = FavoriteResult.Applied
        second.remove(station.id)
        first.state.first { it.collection.ids.isEmpty() }
    }

    @Test
    fun staleSaveReportsFailureAndExplicitPlayUsesTheDurableRecord() = withModels { repository, first, _ ->
        var askedFor: FavoriteSelection? = null
        val expected = FavoriteSelection(station.id, 3)
        first.saveCurrent(expected) {
            askedFor = it
            FavoriteResult.StaleSelection
        }
        first.error.first { it == FavoriteResult.StaleSelection }
        assertEquals(expected, askedFor)
        assertTrue(first.state.value.collection.ids.isEmpty())
        assertEquals(0, repository.adds)

        repository.saved = station
        val played = CompletableDeferred<RadioStation>()
        first.playSaved(station.id) { played.complete(it) }
        assertEquals(station, played.await())
    }

    @Test
    fun newerPlaybackActionCancelsPendingFavoriteLookup() = withModels { repository, first, _ ->
        val lookup = CompletableDeferred<RadioStation?>()
        repository.lookup = lookup
        var played = false
        first.playSaved(station.id) { played = true }
        repository.lookupStarted.await()
        first.cancelPlayLookup()
        lookup.complete(station)
        yield()
        assertFalse(played)
        assertNull(first.error.value)
    }

    private fun withModels(test: suspend (TestRepository, FavoritesViewModel, FavoritesViewModel) -> Unit) =
        runBlocking {
            val scope = CoroutineScope(coroutineContext + SupervisorJob(coroutineContext[Job]))
            val repository = TestRepository()
            try {
                withTimeout(5_000) {
                    test(repository, FavoritesViewModel(repository, scope), FavoritesViewModel(repository, scope))
                }
            } finally {
                scope.cancel()
            }
        }

    private class TestRepository : FavoritesRepository {
        override val state = MutableStateFlow(FavoritesState(availability = FavoritesAvailability.Ready))
        var adds = 0
        val addOutcome = CompletableDeferred<FavoriteResult>()
        var removeOutcome = FavoriteResult.Applied
        var saved: RadioStation? = null
        var lookup: CompletableDeferred<RadioStation?>? = null
        val lookupStarted = CompletableDeferred<Unit>()

        override suspend fun load() = Unit
        override suspend fun add(station: RadioStation): FavoriteResult {
            adds++
            return addOutcome.await().also {
                if (it == FavoriteResult.Applied) {
                    saved = station
                    state.value = state.value.copy(collection = FavoriteCollection(listOf(station.playbackIdentity())))
                }
            }
        }

        override suspend fun remove(stationId: String): FavoriteResult {
            if (removeOutcome == FavoriteResult.Applied) {
                saved = null
                state.value = state.value.copy(collection = FavoriteCollection())
            }
            return removeOutcome
        }

        override suspend fun stationForPlayback(stationId: String): RadioStation? {
            lookupStarted.complete(Unit)
            return (lookup?.await() ?: saved)?.takeIf { it.id == stationId }
        }
    }
}
