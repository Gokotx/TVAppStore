package com.tvappstore.tv

import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.data.recommend.HomeFeedLoader
import com.tvappstore.tv.data.recommend.RelatedAppsRecommender
import com.tvappstore.tv.ui.components.TopNavTab
import com.tvappstore.tv.ui.components.TvTopNavBar
import com.tvappstore.tv.ui.components.TvUpdateAvailableDialog
import com.tvappstore.tv.ui.i18n.AppLanguage
import com.tvappstore.tv.ui.i18n.LocalAppLanguage
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.i18n.loadSavedLanguage
import com.tvappstore.tv.ui.i18n.saveLanguage
import com.tvappstore.tv.ui.i18n.stringsFor
import com.tvappstore.tv.ui.screens.AppDetailScreen
import com.tvappstore.tv.ui.screens.CategoryScreen
import com.tvappstore.tv.ui.screens.HomeScreen
import com.tvappstore.tv.ui.screens.InstalledAppDetailScreen
import com.tvappstore.tv.ui.screens.InstalledScreen
import com.tvappstore.tv.ui.screens.ScanInstallScreen
import com.tvappstore.tv.ui.screens.SearchScreen
import com.tvappstore.tv.ui.screens.SettingsScreen
import com.tvappstore.tv.ui.screens.UpdateScreen
import com.tvappstore.tv.ui.theme.AppThemeMode
import com.tvappstore.tv.ui.theme.TvAppStoreTheme
import com.tvappstore.tv.ui.theme.TvColors
import com.tvappstore.tv.ui.theme.isAutoThemeDark
import com.tvappstore.tv.ui.theme.loadSavedThemeMode
import com.tvappstore.tv.ui.theme.saveThemeMode
import com.tvappstore.tv.update.AppUpdateRelease
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var onMenuKeyToggleSettings: ((isFromKeyboardM: Boolean) -> Unit)? = null

    @Volatile
    private var isTypingInSearch: Boolean = false

    private val catalogRefreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var catalogRefreshJob: Job? = null

    // Updated for keys, remote presses and touch. Home reads this inside its
    // coroutine only, so user activity never triggers Compose recomposition.
    private val userInteractionAtMs = MutableStateFlow(0L)

    override fun onUserInteraction() {
        super.onUserInteraction()
        userInteractionAtMs.value = SystemClock.elapsedRealtime()
    }

    override fun onResume() {
        super.onResume()
        // Refresh once on every foreground open (cold start and return from background),
        // not only when the composition is first created. Cancel a previous slow attempt
        // so it can never suppress the refresh for a later foreground open.
        catalogRefreshJob?.cancel()
        val repository = (application as TvAppStoreApp).repository
        catalogRefreshJob = catalogRefreshScope.launch {
            runCatching { repository.ensureBootstrapSeeded() }
            repository.syncRemoteCatalog()
        }
    }

    override fun onDestroy() {
        catalogRefreshScope.cancel()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU -> {
                    onMenuKeyToggleSettings?.invoke(false)
                    return true
                }
                KeyEvent.KEYCODE_M -> {
                    val handler = onMenuKeyToggleSettings
                    if (handler != null && !isTypingInSearch) {
                        handler.invoke(true)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as TvAppStoreApp).repository

        setContent {
            var currentLanguage by remember { mutableStateOf(loadSavedLanguage(this)) }
            var currentThemeMode by remember { mutableStateOf(loadSavedThemeMode(this)) }
            var autoDark by remember { mutableStateOf(isAutoThemeDark()) }
            LaunchedEffect(currentThemeMode) {
                if (currentThemeMode != AppThemeMode.AUTO) return@LaunchedEffect
                while (true) {
                    autoDark = isAutoThemeDark()
                    delay(60_000L)
                }
            }
            val useDarkTheme = when (currentThemeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.AUTO -> autoDark
            }
            val appStrings = remember(currentLanguage) { stringsFor(currentLanguage) }

            CompositionLocalProvider(
                LocalAppStrings provides appStrings,
                LocalAppLanguage provides currentLanguage,
            ) {
                TvAppStoreTheme(darkTheme = useDarkTheme) {
                    val navController = rememberNavController()
                    val scope = rememberCoroutineScope()
                    val app = application as TvAppStoreApp
                    val availableUpdate by app.availableUpdate.collectAsState()
                    var dismissedUpdateTag by rememberSaveable { mutableStateOf<String?>(null) }
                    var pendingUpdateRelease by remember { mutableStateOf<AppUpdateRelease?>(null) }
                    // Keep the flows alive across recompositions: creating a new Flow in
                    // composition restarted the Room query and re-decoded the whole catalog
                    // on the main thread every time the route changed.
                    val appsFlow = remember(repository) { repository.observeApps() }
                    val apps by appsFlow.collectAsState(initial = emptyList())
                    val catalogFeed by repository.homeFeed.collectAsState()
                    var searchQuery by remember { mutableStateOf("") }
                    val searchResults = if (searchQuery.isBlank()) {
                        apps
                    } else {
                        val searchFlow = remember(repository, searchQuery) {
                            repository.searchApps(searchQuery)
                        }
                        val results by searchFlow.collectAsState(initial = apps)
                        results
                    }
                    var lastHomeFocusKey by rememberSaveable { mutableStateOf<String?>(null) }
                    var lastHomeHeroIndex by rememberSaveable { mutableIntStateOf(0) }
                    var categoriesSelectedId by rememberSaveable { mutableStateOf("all") }
                    var lastCategoryFocusKey by rememberSaveable { mutableStateOf<String?>(null) }
                    var lastInstalledFocusKey by rememberSaveable { mutableStateOf<String?>(null) }

                    LaunchedEffect(navController) {
                        navController.addOnDestinationChangedListener { _, destination, _ ->
                            isTypingInSearch = destination.route == "search"
                        }
                        onMenuKeyToggleSettings = { _ ->
                            val current = navController.currentDestination?.route
                            if (current == "settings") {
                                navController.popBackStack()
                            } else {
                                navController.navigate("settings") {
                                    launchSingleTop = true
                                }
                            }
                        }
                    }

                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route ?: "home"
                    val isTopLevelRoute = currentRoute == "home" || currentRoute == "categories" ||
                        currentRoute == "installed" || currentRoute == "search"
                    // Home shelf order comes from the catalog builder (catalog.homeFeed);
                    // the client only resolves IDs to entries and displays them.
                    val homeFeed = remember(apps, catalogFeed) { HomeFeedLoader.load(catalogFeed, apps) }
                    // Hero's per-frame effects stay idle until the push/pop transition settles.
                    var homeAnimationsActive by remember { mutableStateOf(false) }
                    LaunchedEffect(currentRoute) {
                        if (currentRoute == "home") {
                            delay(280)
                            homeAnimationsActive = true
                        } else {
                            homeAnimationsActive = false
                        }
                    }
                    val activeTopTab = when (currentRoute) {
                        "categories" -> TopNavTab.CATEGORIES
                        "installed" -> TopNavTab.INSTALLED
                        "search" -> TopNavTab.SEARCH
                        else -> TopNavTab.HOME
                    }

                    // Single persistent top bar state across Home / Categories / Search:
                    // eliminates top-bar fade/recreation flicker and focus bounce bugs permanently.
                    val homeListState = rememberLazyListState()
                    val categoriesListState = rememberLazyListState()
                    val installedListState = rememberLazyListState()
                    val searchListState = rememberLazyListState()
                    val activeListState = when (activeTopTab) {
                        TopNavTab.HOME -> homeListState
                        TopNavTab.CATEGORIES -> categoriesListState
                        TopNavTab.INSTALLED -> installedListState
                        TopNavTab.SEARCH -> searchListState
                    }
                    val sharedActiveTabFocus = remember { FocusRequester() }
                    val homeHeroFocus = remember { FocusRequester() }
                    val categoriesSelectedFocus = remember { FocusRequester() }
                    val installedFirstFocus = remember { FocusRequester() }
                    val searchInputFocus = remember { FocusRequester() }
                    val activeDownFocus = when (activeTopTab) {
                        TopNavTab.HOME -> homeHeroFocus
                        TopNavTab.CATEGORIES -> categoriesSelectedFocus
                        TopNavTab.INSTALLED -> installedFirstFocus
                        TopNavTab.SEARCH -> searchInputFocus
                    }

                    fun navigateTopTab(route: String) {
                        if (navController.currentDestination?.route == route) return
                        navController.navigate(route) {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(TvColors.Background)
                            // No accessibility semantics: on TV hardware (with an always-on
                            // accessibility service such as HaloTV's launcher guard) Compose's
                            // accessibility bridge rebuilt and re-sorted the whole semantics tree
                            // on every page change and animation frame, which was the main source
                            // of detail push/pop jank. Clearing the root subtree removes that work.
                            .clearAndSetSemantics { },
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = "home",
                            enterTransition = { fadeIn(tween(110, easing = FastOutSlowInEasing)) },
                            exitTransition = { fadeOut(tween(80, easing = FastOutSlowInEasing)) },
                            popEnterTransition = { fadeIn(tween(110, easing = FastOutSlowInEasing)) },
                            popExitTransition = { fadeOut(tween(80, easing = FastOutSlowInEasing)) },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            composable(
                                route = "home",
                                enterTransition = { fadeIn(tween(110, easing = FastOutSlowInEasing)) },
                                exitTransition = {
                                    if (targetState.destination.route?.startsWith("detail/") == true) {
                                        fadeOut(tween(150, easing = FastOutSlowInEasing), targetAlpha = 0.75f) +
                                            scaleOut(
                                                targetScale = 1.035f,
                                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                            )
                                    } else {
                                        fadeOut(tween(80, easing = FastOutSlowInEasing))
                                    }
                                },
                                popEnterTransition = {
                                    if (initialState.destination.route?.startsWith("detail/") == true) {
                                        fadeIn(tween(150, easing = FastOutSlowInEasing), initialAlpha = 0.75f) +
                                            scaleIn(
                                                initialScale = 1.035f,
                                                animationSpec = tween(210, easing = FastOutSlowInEasing),
                                            )
                                    } else {
                                        fadeIn(tween(110, easing = FastOutSlowInEasing))
                                    }
                                },
                                popExitTransition = { fadeOut(tween(80, easing = FastOutSlowInEasing)) },
                            ) {
                                HomeScreen(
                                    apps = apps,
                                    feed = homeFeed,
                                    animationsEnabled = homeAnimationsActive,
                                    userInteractionAtMs = userInteractionAtMs,
                                    restoreFocusKey = lastHomeFocusKey,
                                    initialHeroIndex = lastHomeHeroIndex,
                                    onRememberFocusKey = { key, heroIdx ->
                                        lastHomeFocusKey = key
                                        lastHomeHeroIndex = heroIdx
                                    },
                                    onFocusRestored = {},
                                    onAppClick = { id -> navController.navigate("detail/$id") },
                                    onNavigateCategories = {
                                        lastHomeFocusKey = null
                                        lastCategoryFocusKey = null
                                        lastInstalledFocusKey = null
                                        navigateTopTab("categories")
                                    },
                                    onNavigateInstalled = {
                                        lastHomeFocusKey = null
                                        lastInstalledFocusKey = null
                                        navigateTopTab("installed")
                                    },
                                    onNavigateSearch = {
                                        lastHomeFocusKey = null
                                        lastCategoryFocusKey = null
                                        lastInstalledFocusKey = null
                                        navigateTopTab("search")
                                    },
                                    onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
                                    showTopNavBar = false,
                                    topTabFocusRequester = sharedActiveTabFocus,
                                    heroFocusRequesterOverride = homeHeroFocus,
                                    listStateOverride = homeListState,
                                    onAmbientTintChange = {},
                                    onRefresh = { scope.launch { repository.syncRemoteCatalog() } },
                                )
                            }
                            composable(
                                route = "categories",
                                enterTransition = { fadeIn(tween(110, easing = FastOutSlowInEasing)) },
                                exitTransition = {
                                    if (targetState.destination.route?.startsWith("detail/") == true) {
                                        fadeOut(tween(150, easing = FastOutSlowInEasing), targetAlpha = 0.75f) +
                                            scaleOut(
                                                targetScale = 1.035f,
                                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                            )
                                    } else {
                                        fadeOut(tween(80, easing = FastOutSlowInEasing))
                                    }
                                },
                                popEnterTransition = {
                                    if (initialState.destination.route?.startsWith("detail/") == true) {
                                        fadeIn(tween(150, easing = FastOutSlowInEasing), initialAlpha = 0.75f) +
                                            scaleIn(
                                                initialScale = 1.035f,
                                                animationSpec = tween(210, easing = FastOutSlowInEasing),
                                            )
                                    } else {
                                        fadeIn(tween(110, easing = FastOutSlowInEasing))
                                    }
                                },
                                popExitTransition = { fadeOut(tween(80, easing = FastOutSlowInEasing)) },
                            ) {
                                CategoryScreen(
                                    apps = apps,
                                    onAppClick = { id -> navController.navigate("detail/$id") },
                                    onNavigateHome = {
                                        lastCategoryFocusKey = null
                                        navigateTopTab("home")
                                    },
                                    onNavigateInstalled = {
                                        lastCategoryFocusKey = null
                                        lastInstalledFocusKey = null
                                        navigateTopTab("installed")
                                    },
                                    onNavigateSearch = {
                                        lastCategoryFocusKey = null
                                        lastInstalledFocusKey = null
                                        navigateTopTab("search")
                                    },
                                    onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
                                    showTopNavBar = false,
                                    topTabFocusRequester = sharedActiveTabFocus,
                                    selectedCategoryFocusOverride = categoriesSelectedFocus,
                                    listStateOverride = categoriesListState,
                                    selectedCategoryId = categoriesSelectedId,
                                    onSelectCategory = { categoriesSelectedId = it },
                                    restoreFocusKey = lastCategoryFocusKey,
                                    onRememberFocusKey = { lastCategoryFocusKey = it },
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable(
                                route = "installed",
                                enterTransition = { fadeIn(tween(110, easing = FastOutSlowInEasing)) },
                                exitTransition = {
                                    if (targetState.destination.route?.startsWith("detail/") == true ||
                                        targetState.destination.route?.startsWith("installed-detail/") == true
                                    ) {
                                        fadeOut(tween(150, easing = FastOutSlowInEasing), targetAlpha = 0.75f) +
                                            scaleOut(
                                                targetScale = 1.035f,
                                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                            )
                                    } else {
                                        fadeOut(tween(80, easing = FastOutSlowInEasing))
                                    }
                                },
                                popEnterTransition = {
                                    if (initialState.destination.route?.startsWith("detail/") == true ||
                                        initialState.destination.route?.startsWith("installed-detail/") == true
                                    ) {
                                        fadeIn(tween(150, easing = FastOutSlowInEasing), initialAlpha = 0.75f) +
                                            scaleIn(
                                                initialScale = 1.035f,
                                                animationSpec = tween(210, easing = FastOutSlowInEasing),
                                            )
                                    } else {
                                        fadeIn(tween(110, easing = FastOutSlowInEasing))
                                    }
                                },
                                popExitTransition = { fadeOut(tween(80, easing = FastOutSlowInEasing)) },
                            ) {
                                InstalledScreen(
                                    apps = apps,
                                    onAppClick = { id -> navController.navigate("detail/$id") },
                                    onLocalAppClick = { pkg -> navController.navigate("installed-detail/$pkg") },
                                    onNavigateHome = {
                                        if (currentRoute == "installed") lastInstalledFocusKey = null
                                        navigateTopTab("home")
                                    },
                                    onNavigateCategories = {
                                        lastInstalledFocusKey = null
                                        navigateTopTab("categories")
                                    },
                                    onNavigateSearch = {
                                        lastInstalledFocusKey = null
                                        navigateTopTab("search")
                                    },
                                    onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
                                    showTopNavBar = false,
                                    topTabFocusRequester = sharedActiveTabFocus,
                                    firstCardFocusOverride = installedFirstFocus,
                                    listStateOverride = installedListState,
                                    restoreFocusKey = lastInstalledFocusKey,
                                    onRememberFocusKey = { lastInstalledFocusKey = it },
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable(
                                route = "search",
                                enterTransition = { fadeIn(tween(110, easing = FastOutSlowInEasing)) },
                                exitTransition = {
                                    if (targetState.destination.route?.startsWith("detail/") == true) {
                                        fadeOut(tween(150, easing = FastOutSlowInEasing), targetAlpha = 0.75f) +
                                            scaleOut(
                                                targetScale = 1.035f,
                                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                            )
                                    } else {
                                        fadeOut(tween(80, easing = FastOutSlowInEasing))
                                    }
                                },
                                popEnterTransition = {
                                    if (initialState.destination.route?.startsWith("detail/") == true) {
                                        fadeIn(tween(150, easing = FastOutSlowInEasing), initialAlpha = 0.75f) +
                                            scaleIn(
                                                initialScale = 1.035f,
                                                animationSpec = tween(210, easing = FastOutSlowInEasing),
                                            )
                                    } else {
                                        fadeIn(tween(110, easing = FastOutSlowInEasing))
                                    }
                                },
                                popExitTransition = { fadeOut(tween(80, easing = FastOutSlowInEasing)) },
                            ) {
                                SearchScreen(
                                    apps = searchResults,
                                    onQueryChange = { searchQuery = it },
                                    onAppClick = { id -> navController.navigate("detail/$id") },
                                    onNavigateHome = { navigateTopTab("home") },
                                    onNavigateCategories = { navigateTopTab("categories") },
                                    onNavigateInstalled = {
                                        lastInstalledFocusKey = null
                                        navigateTopTab("installed")
                                    },
                                    onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
                                    showTopNavBar = false,
                                    topTabFocusRequester = sharedActiveTabFocus,
                                    searchInputFocusOverride = searchInputFocus,
                                    listStateOverride = searchListState,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                        composable(
                            route = "settings",
                            enterTransition = { fadeIn(tween(160, easing = FastOutSlowInEasing)) },
                            exitTransition = { fadeOut(tween(120, easing = FastOutSlowInEasing)) },
                            popEnterTransition = { fadeIn(tween(140, easing = FastOutSlowInEasing)) },
                            popExitTransition = { fadeOut(tween(120, easing = FastOutSlowInEasing)) },
                        ) {
                            SettingsScreen(
                                currentLanguage = currentLanguage,
                                onSelectLanguage = { lang: AppLanguage ->
                                    currentLanguage = lang
                                    saveLanguage(this@MainActivity, lang)
                                },
                                currentThemeMode = currentThemeMode,
                                onSelectThemeMode = { mode: AppThemeMode ->
                                    currentThemeMode = mode
                                    saveThemeMode(this@MainActivity, mode)
                                },
                                onOpenUpdate = {
                                    navController.navigate("update") { launchSingleTop = true }
                                },
                                onOpenScanInstall = {
                                    navController.navigate("scan-install") { launchSingleTop = true }
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            route = "scan-install",
                            enterTransition = { fadeIn(tween(180, easing = FastOutSlowInEasing)) },
                            exitTransition = { fadeOut(tween(120, easing = FastOutSlowInEasing)) },
                            popEnterTransition = { fadeIn(tween(160, easing = FastOutSlowInEasing)) },
                            popExitTransition = { fadeOut(tween(120, easing = FastOutSlowInEasing)) },
                        ) {
                            ScanInstallScreen(
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            route = "update",
                            enterTransition = { fadeIn(tween(180, easing = FastOutSlowInEasing)) },
                            exitTransition = { fadeOut(tween(120, easing = FastOutSlowInEasing)) },
                            popEnterTransition = { fadeIn(tween(160, easing = FastOutSlowInEasing)) },
                            popExitTransition = { fadeOut(tween(120, easing = FastOutSlowInEasing)) },
                        ) {
                            val initialUpdate = remember { pendingUpdateRelease }
                            LaunchedEffect(Unit) { pendingUpdateRelease = null }
                            UpdateScreen(
                                onBack = { navController.popBackStack() },
                                initialUpdate = initialUpdate,
                            )
                        }
                        // Apple TV App Store style push/pop: the detail page scales up from
                        // the card on enter and scales back down on Back while the list behind
                        // returns to its resting scale. Only GPU-layer scale and alpha are
                        // animated with short curves; first-frame work (ranking, related apps)
                        // is kept off the main thread so the scale stays smooth on TV.
                        composable(
                            route = "detail/{appId}",
                            enterTransition = {
                                fadeIn(tween(170, easing = FastOutSlowInEasing), initialAlpha = 0.8f) +
                                    scaleIn(
                                        initialScale = 0.94f,
                                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    )
                            },
                            exitTransition = {
                                fadeOut(tween(150, easing = FastOutSlowInEasing), targetAlpha = 0.75f) +
                                    scaleOut(
                                        targetScale = 1.035f,
                                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                                    )
                            },
                            popEnterTransition = {
                                fadeIn(tween(150, easing = FastOutSlowInEasing), initialAlpha = 0.75f) +
                                    scaleIn(
                                        initialScale = 1.035f,
                                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    )
                            },
                            popExitTransition = {
                                fadeOut(tween(170, easing = FastOutSlowInEasing), targetAlpha = 0.8f) +
                                    scaleOut(
                                        targetScale = 0.94f,
                                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    )
                            },
                        ) { entry ->
                            val appId = entry.arguments?.getString("appId") ?: return@composable
                            val app = apps.firstOrNull { it.id == appId } ?: return@composable
                            val related by produceState<List<AppEntry>>(
                                initialValue = emptyList(),
                                app.id,
                                apps,
                            ) {
                                value = withContext(Dispatchers.Default) {
                                    RelatedAppsRecommender.recommend(app, apps)
                                }
                            }
                            AppDetailScreen(
                                app = app,
                                relatedApps = related,
                                onRelatedAppClick = { nextId -> navController.navigate("detail/$nextId") },
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(
                            route = "installed-detail/{packageName}",
                            enterTransition = {
                                fadeIn(tween(170, easing = FastOutSlowInEasing), initialAlpha = 0.8f) +
                                    scaleIn(
                                        initialScale = 0.94f,
                                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    )
                            },
                            exitTransition = {
                                fadeOut(tween(150, easing = FastOutSlowInEasing), targetAlpha = 0.75f) +
                                    scaleOut(
                                        targetScale = 1.035f,
                                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                                    )
                            },
                            popEnterTransition = {
                                fadeIn(tween(150, easing = FastOutSlowInEasing), initialAlpha = 0.75f) +
                                    scaleIn(
                                        initialScale = 1.035f,
                                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    )
                            },
                            popExitTransition = {
                                fadeOut(tween(170, easing = FastOutSlowInEasing), targetAlpha = 0.8f) +
                                    scaleOut(
                                        targetScale = 0.94f,
                                        animationSpec = tween(210, easing = FastOutSlowInEasing),
                                    )
                            },
                        ) { entry ->
                            val packageName = entry.arguments?.getString("packageName") ?: return@composable
                            InstalledAppDetailScreen(
                                packageName = packageName,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }

                    if (isTopLevelRoute) {
                        TvTopNavBar(
                            activeTab = activeTopTab,
                            ambientTint = Color.White,
                            // Never steal focus from a restored detail-return card: only
                            // auto-focus the active tab when this top-level screen has no
                            // remembered card focus to restore.
                            autoFocusActiveTab = when (activeTopTab) {
                                TopNavTab.HOME -> lastHomeFocusKey == null
                                TopNavTab.CATEGORIES -> lastCategoryFocusKey == null
                                TopNavTab.INSTALLED -> lastInstalledFocusKey == null
                                TopNavTab.SEARCH -> true
                            },
                            activeTabFocusRequester = sharedActiveTabFocus,
                            downFocusRequester = activeDownFocus,
                            onSelectHome = {
                                if (currentRoute == "categories") lastCategoryFocusKey = null
                                if (currentRoute == "installed") lastInstalledFocusKey = null
                                navigateTopTab("home")
                            },
                            onSelectCategories = {
                                lastHomeFocusKey = null
                                lastCategoryFocusKey = null
                                if (currentRoute == "installed") lastInstalledFocusKey = null
                                navigateTopTab("categories")
                            },
                            onSelectInstalled = {
                                lastHomeFocusKey = null
                                if (currentRoute == "categories") lastCategoryFocusKey = null
                                lastInstalledFocusKey = null
                                navigateTopTab("installed")
                            },
                            onSelectSearch = {
                                lastHomeFocusKey = null
                                if (currentRoute == "categories") lastCategoryFocusKey = null
                                if (currentRoute == "installed") lastInstalledFocusKey = null
                                navigateTopTab("search")
                            },
                            onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
                            onRefresh = null,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .graphicsLayer {
                                    val offset = if (activeListState.firstVisibleItemIndex == 0) {
                                        activeListState.firstVisibleItemScrollOffset.toFloat()
                                    } else {
                                        600f
                                    }
                                    translationY = -offset
                                    alpha = (1f - (offset / 164f)).coerceIn(0f, 1f)
                                },
                        )
                    }

                    // Opening the update page manually also counts as seeing the prompt.
                    LaunchedEffect(currentRoute, availableUpdate?.tagName) {
                        val update = availableUpdate
                        if (currentRoute == "update" && update != null) {
                            dismissedUpdateTag = update.tagName
                        }
                    }

                    val updateToShow = availableUpdate
                    if (updateToShow != null &&
                        updateToShow.tagName != dismissedUpdateTag &&
                        currentRoute != "update" &&
                        currentRoute != "scan-install"
                    ) {
                        TvUpdateAvailableDialog(
                            release = updateToShow,
                            currentVersion = BuildConfig.VERSION_NAME,
                            onViewUpdate = {
                                dismissedUpdateTag = updateToShow.tagName
                                pendingUpdateRelease = updateToShow
                                navController.navigate("update") { launchSingleTop = true }
                            },
                            onDismiss = { dismissedUpdateTag = updateToShow.tagName },
                        )
                    }
                    }
                }
            }
        }
    }
}