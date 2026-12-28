package com.tvappstore.tv.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import kotlin.math.abs
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.ui.TvArtwork
import com.tvappstore.tv.ui.components.TopNavTab
import com.tvappstore.tv.ui.components.TvAppIconTile
import com.tvappstore.tv.ui.components.TvChartRow
import com.tvappstore.tv.ui.components.TvEditorialCard
import com.tvappstore.tv.ui.components.TvIconShelfCard
import com.tvappstore.tv.ui.components.TvPillButton
import com.tvappstore.tv.ui.components.TvSectionTitle
import com.tvappstore.tv.ui.components.TvTopNavBar
import com.tvappstore.tv.ui.components.TvTopNavBarHeight

import com.tvappstore.tv.ui.components.backdropBlurIfSupported
import com.tvappstore.tv.ui.i18n.LocalAppLanguage
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.i18n.localizedName
import com.tvappstore.tv.ui.i18n.localizedSummary
import com.tvappstore.tv.ui.theme.TvColors

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen(
    apps: List<AppEntry>,
    restoreFocusKey: String? = null,
    initialHeroIndex: Int = 0,
    onRememberFocusKey: (String, Int) -> Unit = { _, _ -> },
    onFocusRestored: () -> Unit = {},
    onAppClick: (String) -> Unit,
    onNavigateCategories: () -> Unit,
    onNavigateSearch: () -> Unit,
    onOpenSettings: () -> Unit = {},
    showTopNavBar: Boolean = true,
    topTabFocusRequester: FocusRequester? = null,
    heroFocusRequesterOverride: FocusRequester? = null,
    listStateOverride: androidx.compose.foundation.lazy.LazyListState? = null,
    onAmbientTintChange: (Color) -> Unit = {},
    onRefresh: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val featured = remember(apps) { apps.filter { it.featured }.ifEmpty { apps.take(3) } }
    val editorialApps = remember(apps, featured) {
        val heroIds = featured.map { it.id }.toSet()
        apps.filterNot { it.id in heroIds }
            .sortedByDescending { it.popularity.stars ?: 0 }
            .take(6)
    }
    var heroIndex by remember { mutableIntStateOf(initialHeroIndex) }
    val cardFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requesterFor(key: String): FocusRequester =
        cardFocusRequesters.getOrPut(key) { FocusRequester() }
    fun openWithFocusKey(key: String, appId: String) {
        onRememberFocusKey(key, heroIndex)
        onAppClick(appId)
    }
    val lastFocusedKeyByShelf = remember { mutableMapOf<String, String>() }
    fun shelfEnterRequester(shelfId: String, defaultKey: String?): FocusRequester {
        val targetKey = lastFocusedKeyByShelf[shelfId] ?: defaultKey
        return if (targetKey != null) {
            cardFocusRequesters[targetKey] ?: FocusRequester.Default
        } else {
            FocusRequester.Default
        }
    }
    fun trackCardFocus(shelfId: String, key: String): Modifier =
        Modifier
            .focusRequester(requesterFor(key))
            .onFocusChanged { if (it.hasFocus) lastFocusedKeyByShelf[shelfId] = key }

    var heroSlideDirection by remember { mutableIntStateOf(1) }
    val activeHero = featured.getOrNull(heroIndex % featured.size.coerceAtLeast(1))
    val heroPalette = remember(activeHero?.id, language) { activeHero?.let { TvArtwork.paletteFor(it, language) } }
    val targetAmbientGlow = heroPalette?.accentGlow ?: Color(0xFF0A84FF)
    LaunchedEffect(targetAmbientGlow) {
        onAmbientTintChange(targetAmbientGlow)
    }
    val ambientGlow by animateColorAsState(
        targetValue = targetAmbientGlow,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "ambientGlow",
    )

    val mediaApps = remember(apps) {
        apps.filter { app ->
            app.categories.any { it.id in setOf("video-player", "music", "iptv") }
        }
    }
    val toolApps = remember(apps) {
        apps.filter { app ->
            app.categories.any { it.id in setOf("launcher", "file-manager", "system-tools", "browser") }
        }
    }
    val chartApps = remember(apps) {
        apps.sortedByDescending { it.popularity.stars ?: 0 }.take(6)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (showTopNavBar) Modifier.background(TvColors.Background) else Modifier,
            ),
    ) {
        if (showTopNavBar) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ambientGlow.copy(alpha = 0.28f),
                                ambientGlow.copy(alpha = 0.08f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }

        val internalColumnListState = rememberLazyListState()
        val columnListState = listStateOverride ?: internalColumnListState
        val editorialRowState = rememberLazyListState()
        val chartRowState = rememberLazyListState()
        val mediaRowState = rememberLazyListState()
        val toolRowState = rememberLazyListState()
        val allIconsRowState = rememberLazyListState()

        // Returning from a detail page must land on the exact card that was opened.
        // Lazily laid out shelves restart at their first item on re-entry, so an
        // off-screen card has no focus node yet: scroll the owning shelf to the
        // card first, then focus it once it has been composed.
        LaunchedEffect(restoreFocusKey) {
            val targetKey = restoreFocusKey ?: return@LaunchedEffect
            val shelfTarget = when {
                targetKey.startsWith("chart_") -> {
                    val index = chartApps.indexOfFirst { "chart_" + it.id == targetKey }
                    if (index >= 0) Triple("chart", chartRowState, index / 2) else null
                }
                targetKey.startsWith("media_") -> {
                    val index = mediaApps.indexOfFirst { "media_" + it.id == targetKey }
                    if (index >= 0) Triple("media", mediaRowState, index) else null
                }
                targetKey.startsWith("tool_") -> {
                    val index = toolApps.indexOfFirst { "tool_" + it.id == targetKey }
                    if (index >= 0) Triple("tool", toolRowState, index) else null
                }
                targetKey.startsWith("icon_") -> {
                    val index = apps.indexOfFirst { "icon_" + it.id == targetKey }
                    if (index >= 0) Triple("icon", allIconsRowState, index) else null
                }
                else -> null
            }
            if (shelfTarget != null) {
                lastFocusedKeyByShelf[shelfTarget.first] = targetKey
                runCatching { shelfTarget.second.scrollToItem(shelfTarget.third) }
            }
            val req = requesterFor(targetKey)
            val attempts = if (shelfTarget != null) 12 else 2
            for (attempt in 0 until attempts) {
                withFrameNanos { }
                if (runCatching { req.requestFocus() }.isSuccess) break
                delay(40)
            }
            onFocusRestored()
        }

        val internalHomeTabFocus = remember { FocusRequester() }
        val homeTabFocus = topTabFocusRequester ?: internalHomeTabFocus
        val heroFocusRequester = heroFocusRequesterOverride ?: requesterFor("hero")
        var didAutoFocusTopNav by remember { mutableStateOf(false) }

        LaunchedEffect(ambientGlow) {
            onAmbientTintChange(ambientGlow)
        }

        LazyColumn(
            state = columnListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 52.dp),
            verticalArrangement = Arrangement.spacedBy(30.dp),
        ) {
            item {
                if (showTopNavBar) {
                    LaunchedEffect(Unit) {
                        if (restoreFocusKey == null && !didAutoFocusTopNav) {
                            didAutoFocusTopNav = true
                            runCatching { homeTabFocus.requestFocus() }
                        }
                    }
                    TvTopNavBar(
                        activeTab = TopNavTab.HOME,
                        ambientTint = ambientGlow,
                        autoFocusActiveTab = false,
                        activeTabFocusRequester = homeTabFocus,
                        downFocusRequester = if (activeHero != null) heroFocusRequester else null,
                        onSelectHome = {},
                        onSelectCategories = onNavigateCategories,
                        onSelectSearch = onNavigateSearch,
                        onOpenSettings = onOpenSettings,
                        onRefresh = null,
                    )
                } else {
                    Spacer(modifier = Modifier.height(TvTopNavBarHeight - 30.dp))
                }
            }

            if (activeHero != null && heroPalette != null) {
                item {
                    HeroShowcaseBanner(
                        app = activeHero,
                        featuredCount = featured.size,
                        activeIndex = heroIndex % featured.size.coerceAtLeast(1),
                        slideDirection = heroSlideDirection,
                        onOpenDetail = { openWithFocusKey("hero", activeHero.id) },
                        onPrevHero = {
                            if (featured.size > 1) {
                                heroSlideDirection = -1
                                heroIndex = (heroIndex - 1 + featured.size) % featured.size
                            }
                        },
                        onNextHero = {
                            if (featured.size > 1) {
                                heroSlideDirection = 1
                                heroIndex = (heroIndex + 1) % featured.size
                            }
                        },
                        modifier = Modifier
                            .padding(horizontal = 56.dp)
                            .focusRequester(heroFocusRequester)
                            .focusProperties { up = homeTabFocus },
                    )
                }
            }

            // Shelf 1: Editorial widescreen 16:9 shelf (deduplicated from Hero Banner)
            if (editorialApps.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        TvSectionTitle(
                            title = strings.shelfEditorial,
                            subtitle = strings.shelfEditorialSubtitle,
                        )
                        LazyRow(
                            state = editorialRowState,
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            modifier = Modifier.focusProperties {
                                enter = {
                                    shelfEnterRequester(
                                        "editorial",
                                        editorialApps.firstOrNull()?.let { "feat_${it.id}" },
                                    )
                                }
                            },
                        ) {
                            itemsIndexed(editorialApps, key = { _, it -> "feat_${it.id}" }) { _, app ->
                                val key = "feat_${app.id}"
                                TvEditorialCard(
                                    app = app,
                                    width = 296.dp,
                                    onClick = { openWithFocusKey(key, app.id) },
                                    modifier = trackCardFocus("editorial", key).then(
                                        if (activeHero != null) {
                                            Modifier.focusProperties { up = heroFocusRequester }
                                        } else {
                                            Modifier
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Shelf 2: Signature Apple TV App Store Top Charts (2 rows × 3 columns scrollable)
            if (chartApps.isNotEmpty()) {
                item {
                    val columns = remember(chartApps) { chartApps.chunked(2) }
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        TvSectionTitle(
                            title = strings.shelfCharts,
                            subtitle = strings.shelfChartsSubtitle,
                        )
                        LazyRow(
                            state = chartRowState,
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.focusProperties {
                                enter = {
                                    shelfEnterRequester(
                                        "chart",
                                        chartApps.firstOrNull()?.let { "chart_${it.id}" },
                                    )
                                }
                            },
                        ) {
                            itemsIndexed(columns) { colIdx, colItems ->
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    colItems.forEachIndexed { rowIdx, app ->
                                        val key = "chart_${app.id}"
                                        TvChartRow(
                                            rank = colIdx * 2 + rowIdx + 1,
                                            app = app,
                                            onClick = { openWithFocusKey(key, app.id) },
                                            modifier = trackCardFocus("chart", key),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Shelf 3: Media & Entertainment
            if (mediaApps.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        TvSectionTitle(title = strings.shelfMedia)
                        LazyRow(
                            state = mediaRowState,
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            modifier = Modifier.focusProperties {
                                enter = {
                                    shelfEnterRequester(
                                        "media",
                                        mediaApps.firstOrNull()?.let { "media_${it.id}" },
                                    )
                                }
                            },
                        ) {
                            items(mediaApps, key = { "media_${it.id}" }) { app ->
                                val key = "media_${app.id}"
                                TvEditorialCard(
                                    app = app,
                                    width = 276.dp,
                                    onClick = { openWithFocusKey(key, app.id) },
                                    modifier = trackCardFocus("media", key),
                                )
                            }
                        }
                    }
                }
            }

            // Shelf 4: Launcher, Browser & Utilities
            if (toolApps.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        TvSectionTitle(title = strings.shelfTools)
                        LazyRow(
                            state = toolRowState,
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            modifier = Modifier.focusProperties {
                                enter = {
                                    shelfEnterRequester(
                                        "tool",
                                        toolApps.firstOrNull()?.let { "tool_${it.id}" },
                                    )
                                }
                            },
                        ) {
                            items(toolApps, key = { "tool_${it.id}" }) { app ->
                                val key = "tool_${app.id}"
                                TvEditorialCard(
                                    app = app,
                                    width = 276.dp,
                                    onClick = { openWithFocusKey(key, app.id) },
                                    modifier = trackCardFocus("tool", key),
                                )
                            }
                        }
                    }
                }
            }

            // Shelf 5: All Apps rounded-square App Store icons
            if (apps.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        TvSectionTitle(title = strings.shelfAll, subtitle = strings.appsCountSuffix(apps.size))
                        LazyRow(
                            state = allIconsRowState,
                            contentPadding = PaddingValues(horizontal = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            modifier = Modifier.focusProperties {
                                enter = {
                                    shelfEnterRequester(
                                        "icon",
                                        apps.firstOrNull()?.let { "icon_${it.id}" },
                                    )
                                }
                            },
                        ) {
                            items(apps, key = { "icon_${it.id}" }) { app ->
                                val key = "icon_${app.id}"
                                TvIconShelfCard(
                                    app = app,
                                    onClick = { openWithFocusKey(key, app.id) },
                                    modifier = trackCardFocus("icon", key),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroShowcaseBanner(
    app: AppEntry,
    featuredCount: Int,
    activeIndex: Int,
    slideDirection: Int,
    onOpenDetail: () -> Unit,
    onPrevHero: () -> Unit,
    onNextHero: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val palette = remember(app.id, language) { TvArtwork.paletteFor(app, language) }
    var cardFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)

    val bgStart by animateColorAsState(
        targetValue = palette.start,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "heroBgStart",
    )
    val bgMid by animateColorAsState(
        targetValue = palette.mid,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "heroBgMid",
    )
    val bgEnd by animateColorAsState(
        targetValue = palette.end,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "heroBgEnd",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(292.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(bgEnd, bgMid, bgStart),
                ),
            )
            .border(
                border = if (cardFocused) {
                    BorderStroke(2.2.dp, TvColors.FocusRing.copy(alpha = 0.85f))
                } else {
                    BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f))
                },
                shape = shape,
            )
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && featuredCount > 1) {
                    when (event.key) {
                        Key.DirectionRight -> {
                            onNextHero()
                            true
                        }
                        Key.DirectionLeft -> {
                            onPrevHero()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .onFocusChanged { cardFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onOpenDetail),
    ) {
        // Directional animated key art + glow orb
        AnimatedContent(
            targetState = app,
            transitionSpec = {
                val enterOffset = if (slideDirection >= 0) { full: Int -> full / 4 } else { full: Int -> -full / 4 }
                val exitOffset = if (slideDirection >= 0) { full: Int -> -full / 4 } else { full: Int -> full / 4 }
                (slideInHorizontally(
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                    initialOffsetX = enterOffset,
                ) + fadeIn(animationSpec = tween(durationMillis = 420))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                        targetOffsetX = exitOffset,
                    ) + fadeOut(animationSpec = tween(durationMillis = 260)))
            },
            label = "heroArtworkTransition",
            modifier = Modifier.fillMaxSize(),
        ) { targetApp ->
            val targetLanguage = LocalAppLanguage.current
            val targetPalette = remember(targetApp.id, targetLanguage) { TvArtwork.paletteFor(targetApp, targetLanguage) }
            val heroUrl = targetApp.media.hero ?: targetApp.media.banner ?: targetApp.media.screenshots.firstOrNull()?.url
            val context = LocalContext.current
            var heroImgLoaded by remember(heroUrl) { mutableStateOf(false) }

            Box(modifier = Modifier.fillMaxSize()) {
                if (!heroImgLoaded) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 56.dp)
                            .size(270.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        targetPalette.accentGlow.copy(alpha = 0.72f),
                                        targetPalette.accentGlow.copy(alpha = 0.18f),
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                    Text(
                        text = targetPalette.monogram,
                        color = Color.White.copy(alpha = 0.22f),
                        fontSize = 148.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-4).sp,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 88.dp),
                    )
                }
                if (!heroUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = remember(heroUrl) {
                            ImageRequest.Builder(context)
                                .data(heroUrl)
                                .crossfade(true)
                                .build()
                        },
                        contentDescription = targetApp.localizedName(targetLanguage),
                        contentScale = ContentScale.Crop,
                        onSuccess = { heroImgLoaded = true },
                        onError = { heroImgLoaded = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Left-to-right scrim for crisp Apple TV text legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.88f),
                            Color.Black.copy(alpha = 0.62f),
                            Color.Black.copy(alpha = 0.16f),
                        ),
                    ),
                ),
        )
        // Bottom vignette
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.45f),
                        ),
                    ),
                ),
        )

        // Right-side 3D tilted floating app icon (tech showcase feel)
        // Stored as State<Float> (NOT delegated with `by`) so animation frames NEVER trigger recomposition!
        val floatTransition = rememberInfiniteTransition(label = "heroIconFloat")
        val floatOffsetYState = floatTransition.animateFloat(
            initialValue = -7f,
            targetValue = 7f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "heroIconFloatY",
        )
        val floatTiltShiftState = floatTransition.animateFloat(
            initialValue = -2.2f,
            targetValue = 2.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "heroIconTiltShift",
        )
        val particleProgressState = floatTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "heroMistDiffuseProgress",
        )
        AnimatedContent(
            targetState = app,
            transitionSpec = {
                val enterOffset = if (slideDirection >= 0) { full: Int -> full / 5 } else { full: Int -> -full / 5 }
                val exitOffset = if (slideDirection >= 0) { full: Int -> -full / 5 } else { full: Int -> full / 5 }
                ((slideInHorizontally(
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                    initialOffsetX = enterOffset,
                ) + fadeIn(animationSpec = tween(durationMillis = 380))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                        targetOffsetX = exitOffset,
                    ) + fadeOut(animationSpec = tween(durationMillis = 220))))
                    .using(SizeTransform(clip = false))
            },
            label = "hero3dIconTransition",
            modifier = Modifier.fillMaxSize(),
        ) { targetApp ->
            val targetLanguage = LocalAppLanguage.current
            val targetPalette = remember(targetApp.id, targetLanguage) { TvArtwork.paletteFor(targetApp, targetLanguage) }
            val seed = remember(targetApp.id) { abs(targetApp.id.hashCode()) }
            val baseRotZ = remember(seed) { ((seed % 15) - 7).toFloat() * 1.3f }
            val baseRotY = remember(seed) { if (seed % 2 == 0) -16f else 14f }
            val baseRotX = remember(seed) { 7f + (seed % 6).toFloat() }
            val pedestalShape = remember { RoundedCornerShape(30.dp) }
            val auraBrush = remember(targetPalette.accentGlow) {
                Brush.radialGradient(
                    colors = listOf(
                        targetPalette.accentGlow.copy(alpha = 0.44f),
                        targetPalette.accentGlow.copy(alpha = 0.16f),
                        targetPalette.accentGlow.copy(alpha = 0.04f),
                        Color.Transparent,
                    ),
                )
            }
            // Pre-bake 2 tiny 64x64 bokeh stamps ONCE per slide (ZERO per-frame shader allocations!)
            val glowStamp = remember(targetPalette.accentGlow) {
                createBokehStamp(targetPalette.accentGlow, targetPalette.accentGlow)
            }
            val warmStamp = remember(targetPalette.accentGlow) {
                createBokehStamp(Color.White, targetPalette.accentGlow)
            }
            // Precomputed radial bloom specs: (angleRad, phaseOffset, baseRadiusDp, travelFraction, isWarmWhite)
            val particles = remember(seed) {
                (0 until 12).map { i ->
                    val golden = (i * 2.399963f) + ((seed % 19) * 0.17f)
                    val phaseOffset = (i / 12f)
                    val baseR = 14f + (i % 4) * 5.5f
                    val travel = 0.34f + (i % 3) * 0.08f
                    val warm = i % 3 == 0
                    floatArrayOf(golden, phaseOffset, baseR, travel, if (warm) 1f else 0f)
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 56.dp, bottom = 8.dp)
                        .size(260.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Deep diffused ambient aura behind floating icon
                    Box(
                        modifier = Modifier
                            .size(240.dp)
                            .background(auraBrush),
                    )
                    // Soft diffused bokeh/mist particles via GPU-cached ImageBitmap stamps (60fps zero-alloc)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val progress = particleProgressState.value
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxSpan = size.minDimension * 0.50f
                        for (spec in particles) {
                            val angle = spec[0]
                            val offset = spec[1]
                            val baseRadius = spec[2].dp.toPx()
                            val travel = spec[3]
                            val isWarm = spec[4] > 0.5f

                            val life = (progress + offset) % 1f
                            val eased = 1f - (1f - life) * (1f - life)
                            val dist = maxSpan * (0.30f + travel * 1.45f * eased)
                            val swirl = angle + (life - 0.5f) * 0.28f
                            val px = cx + cos(swirl) * dist
                            val py = cy + sin(swirl) * dist

                            val r = baseRadius * (0.65f + 1.35f * eased)
                            val fade = sin(life * PI.toFloat()).coerceIn(0f, 1f)
                            val alpha = (fade * fade * 0.42f).coerceIn(0f, 0.45f)
                            val d = (r * 2f).toInt().coerceAtLeast(1)

                            drawImage(
                                image = if (isWarm) warmStamp else glowStamp,
                                dstOffset = IntOffset((px - r).toInt(), (py - r).toInt()),
                                dstSize = IntSize(d, d),
                                alpha = alpha,
                            )
                        }
                    }
                    // Glass 3D tilted floating pedestal holding the app icon (read animation state in draw phase only)
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                val tilt = floatTiltShiftState.value
                                translationY = floatOffsetYState.value
                                rotationX = baseRotX + tilt * 0.5f
                                rotationY = baseRotY + tilt
                                rotationZ = baseRotZ
                                cameraDistance = 16f * density
                            }
                            .clip(pedestalShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(
                                width = 1.2.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.55f),
                                        targetPalette.accentGlow.copy(alpha = 0.35f),
                                        Color.White.copy(alpha = 0.12f),
                                    ),
                                ),
                                shape = pedestalShape,
                            )
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TvAppIconTile(
                            app = targetApp,
                            size = 112.dp,
                            cornerRadius = 24.dp,
                        )
                    }
                }
            }
        }

        // Hero content: animated text block + anchored CTA button (preserves D-pad focus)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.62f)
                .padding(horizontal = 40.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedContent(
                targetState = app,
                transitionSpec = {
                    val enterOffset = if (slideDirection >= 0) { full: Int -> full / 5 } else { full: Int -> -full / 5 }
                    val exitOffset = if (slideDirection >= 0) { full: Int -> -full / 5 } else { full: Int -> full / 5 }
                    (slideInHorizontally(
                        animationSpec = tween(durationMillis = 420, delayMillis = 40, easing = FastOutSlowInEasing),
                        initialOffsetX = enterOffset,
                    ) + fadeIn(animationSpec = tween(durationMillis = 360, delayMillis = 40))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                            targetOffsetX = exitOffset,
                        ) + fadeOut(animationSpec = tween(durationMillis = 200)))
                },
                label = "heroTextTransition",
            ) { targetApp ->
                val targetLanguage = LocalAppLanguage.current
                val targetPalette = remember(targetApp.id, targetLanguage) { TvArtwork.paletteFor(targetApp, targetLanguage) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(targetPalette.accentGlow),
                        )
                        Text(
                            text = "${strings.heroEditorialPrefix} · ${targetPalette.categoryLabel}",
                            color = TvColors.OnSurfaceSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                        )
                    }
                    Text(
                        text = targetApp.localizedName(targetLanguage),
                        color = Color.White,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = targetApp.localizedSummary(targetLanguage),
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            TvPillButton(
                label = strings.viewDetails,
                primary = true,
                onClick = onOpenDetail,
            )
        }

        // Bottom-right carousel dots with fluid pill width & color animation
        if (featuredCount > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 36.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(featuredCount) { idx ->
                    val active = idx == activeIndex
                    val dotWidth by animateDpAsState(
                        targetValue = if (active) 24.dp else 7.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dotWidth_$idx",
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (active) Color.White else Color.White.copy(alpha = 0.34f),
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                        label = "dotColor_$idx",
                    )
                    Box(
                        modifier = Modifier
                            .height(7.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }
        }
    }
}
private fun createBokehStamp(centerColor: Color, edgeColor: Color): ImageBitmap {
    val size = 64
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val half = size / 2f
    val c0 = android.graphics.Color.argb(
        255,
        (centerColor.red * 255f).toInt(),
        (centerColor.green * 255f).toInt(),
        (centerColor.blue * 255f).toInt(),
    )
    val c1 = android.graphics.Color.argb(
        118,
        (edgeColor.red * 255f).toInt(),
        (edgeColor.green * 255f).toInt(),
        (edgeColor.blue * 255f).toInt(),
    )
    val c2 = android.graphics.Color.argb(
        30,
        (edgeColor.red * 255f).toInt(),
        (edgeColor.green * 255f).toInt(),
        (edgeColor.blue * 255f).toInt(),
    )
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(
            half,
            half,
            half,
            intArrayOf(c0, c1, c2, android.graphics.Color.TRANSPARENT),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
    }
    canvas.drawCircle(half, half, half, paint)
    return bitmap.asImageBitmap()
}