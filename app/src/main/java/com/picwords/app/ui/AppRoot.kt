package com.picwords.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.picwords.app.R
import com.picwords.app.ui.browser.BrowserScreen
import com.picwords.app.ui.decks.DeckListScreen
import com.picwords.app.ui.detail.CardDetailScreen
import com.picwords.app.ui.edit.EditWordScreen
import com.picwords.app.ui.listening.EpisodeScreen
import com.picwords.app.ui.listening.ImportScreen
import com.picwords.app.ui.listening.ListeningScreen
import com.picwords.app.ui.settings.SettingsScreen
import com.picwords.app.ui.stats.StatsScreen
import com.picwords.app.ui.study.StudyScreen
import com.picwords.app.ui.theme.AppBarBlue
import kotlinx.coroutines.launch

/** Route patterns; the helpers build concrete routes. */
object Routes {
    const val DECKS = "decks"
    const val BROWSER = "browser?deckId={deckId}"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val LISTENING = "listening"
    const val IMPORT = "import"
    const val STUDY = "study/{deckId}"
    const val CARD = "card/{cardId}"

    /** The optional arguments default to "add" (a negative card id), the first deck (negative) and no word. */
    const val EDIT = "edit?cardId={cardId}&deckId={deckId}&word={word}"

    /** [at] is where to start in milliseconds, or negative to carry on from where the episode stopped. */
    const val EPISODE = "episode/{episodeId}?at={at}"

    fun study(deckId: Long) = "study/$deckId"
    fun card(cardId: Long) = "card/$cardId"
    fun browse(deckId: Long? = null) = "browser?deckId=${deckId ?: -1L}"
    fun addWord(deckId: Long, word: String = "") =
        if (word.isBlank()) "edit?deckId=$deckId" else "edit?deckId=$deckId&word=${Uri.encode(word)}"
    fun editCard(cardId: Long) = "edit?cardId=$cardId"
    fun episode(episodeId: Long, at: Long = -1L) = "episode/$episodeId?at=$at"
}

/** The navigation drawer plus every screen, like AnkiDroid's deck picker, browser, statistics and settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(invitation: String? = null) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val container = appContainer()
    val decks by container.repository.decks.collectAsStateWithLifecycle(initialValue = emptyList())
    val dueToday = decks.sumOf { it.dueToday }

    fun openTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.DECKS) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    androidx.compose.runtime.LaunchedEffect(invitation) {
        if (invitation != null) openTopLevel(Routes.LISTENING)
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        // A swipe from the edge opens the drawer only on the deck list, so it does not fight with other screens.
        gesturesEnabled = currentRoute == Routes.DECKS,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.fillMaxWidth().background(AppBarBlue).padding(24.dp)) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    val line = if (dueToday > 0) {
                        pluralStringResource(R.plurals.cards_due, dueToday, dueToday)
                    } else {
                        stringResource(R.string.all_done)
                    }
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                }
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.nav_decks)) },
                    icon = { Icon(Icons.Default.Layers, contentDescription = null) },
                    selected = currentRoute == Routes.DECKS,
                    onClick = {
                        scope.launch { drawerState.close() }
                        navController.navigate(Routes.DECKS) {
                            popUpTo(Routes.DECKS) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.nav_listening)) },
                    icon = { Icon(Icons.Default.Headphones, contentDescription = null) },
                    selected = currentRoute == Routes.LISTENING,
                    onClick = {
                        scope.launch { drawerState.close() }
                        openTopLevel(Routes.LISTENING)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.nav_browser)) },
                    icon = { Icon(Icons.Default.Search, contentDescription = null) },
                    selected = currentRoute == Routes.BROWSER,
                    onClick = {
                        scope.launch { drawerState.close() }
                        openTopLevel(Routes.browse())
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.nav_stats)) },
                    icon = { Icon(Icons.Default.DonutLarge, contentDescription = null) },
                    selected = currentRoute == Routes.STATS,
                    onClick = {
                        scope.launch { drawerState.close() }
                        openTopLevel(Routes.STATS)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.nav_settings)) },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    selected = currentRoute == Routes.SETTINGS,
                    onClick = {
                        scope.launch { drawerState.close() }
                        openTopLevel(Routes.SETTINGS)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        },
    ) {
        AppNavHost(navController, invitation, onOpenDrawer = { scope.launch { drawerState.open() } })
    }
}

@Composable
private fun AppNavHost(navController: NavHostController, invitation: String?, onOpenDrawer: () -> Unit) {
    val back: () -> Unit = { navController.popBackStack() }

    NavHost(navController = navController, startDestination = Routes.DECKS) {
        composable(Routes.DECKS) {
            DeckListScreen(
                onOpenDrawer = onOpenDrawer,
                onStudy = { deckId -> navController.navigate(Routes.study(deckId)) },
                onAddWord = { deckId -> navController.navigate(Routes.addWord(deckId)) },
                onBrowse = { navController.navigate(Routes.browse()) },
            )
        }
        composable(Routes.LISTENING) {
            ListeningScreen(
                invitation = invitation,
                onBack = back,
                // Whatever was opened from the list before is cleared, so that no episode is ever on the
                // stack twice: two players of one episode would each keep a position of their own.
                onOpenEpisode = { episodeId ->
                    navController.navigate(Routes.episode(episodeId)) {
                        popUpTo(Routes.LISTENING) { inclusive = false }
                    }
                },
                onImport = { navController.navigate(Routes.IMPORT) },
            )
        }
        composable(Routes.IMPORT) {
            ImportScreen(
                onBack = back,
                onImported = { episodeId ->
                    // The import screen is left behind, so Back from the new episode goes to the list.
                    navController.navigate(Routes.episode(episodeId)) {
                        popUpTo(Routes.IMPORT) { inclusive = true }
                    }
                },
            )
        }
        composable(
            Routes.EPISODE,
            arguments = listOf(
                navArgument("episodeId") { type = NavType.LongType },
                navArgument("at") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            EpisodeScreen(
                episodeId = entry.arguments?.getLong("episodeId") ?: -1L,
                startAtMs = entry.arguments?.getLong("at") ?: -1L,
                onBack = back,
                onOpenCard = { cardId -> navController.navigate(Routes.card(cardId)) },
                onAddWord = { deckId, word -> navController.navigate(Routes.addWord(deckId, word)) },
                onOpenDeck = { deckId -> navController.navigate(Routes.browse(deckId)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(
            Routes.STUDY,
            arguments = listOf(navArgument("deckId") { type = NavType.LongType }),
        ) { entry ->
            StudyScreen(deckId = entry.arguments?.getLong("deckId") ?: -1L, onBack = back)
        }
        composable(
            Routes.BROWSER,
            arguments = listOf(navArgument("deckId") { type = NavType.LongType; defaultValue = -1L }),
        ) { entry ->
            BrowserScreen(
                deckId = entry.arguments?.getLong("deckId") ?: -1L,
                onBack = back,
                onOpenCard = { cardId -> navController.navigate(Routes.card(cardId)) },
                onAddWord = { deckId -> navController.navigate(Routes.addWord(deckId)) },
            )
        }
        composable(Routes.CARD, arguments = listOf(navArgument("cardId") { type = NavType.LongType })) { entry ->
            CardDetailScreen(
                cardId = entry.arguments?.getLong("cardId") ?: -1L,
                onBack = back,
                onEdit = { cardId -> navController.navigate(Routes.editCard(cardId)) },
                // An episode already open beneath is replaced rather than stacked a second time.
                onListen = { episodeId, atMs ->
                    navController.navigate(Routes.episode(episodeId, atMs)) {
                        popUpTo(Routes.EPISODE) { inclusive = true }
                    }
                },
                onDeleted = back,
            )
        }
        composable(
            Routes.EDIT,
            arguments = listOf(
                navArgument("cardId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("deckId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("word") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            EditWordScreen(
                cardId = entry.arguments?.getLong("cardId") ?: -1L,
                deckId = entry.arguments?.getLong("deckId") ?: -1L,
                initialWord = entry.arguments?.getString("word").orEmpty(),
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onDone = back,
            )
        }
        composable(Routes.STATS) { StatsScreen(onBack = back) }
        composable(Routes.SETTINGS) { SettingsScreen(onBack = back) }
    }
}
