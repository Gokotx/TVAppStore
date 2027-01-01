package com.tvappstore.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.ui.components.FocusAttachment
import com.tvappstore.tv.ui.components.TopNavTab
import com.tvappstore.tv.ui.components.TvEditorialCard
import com.tvappstore.tv.ui.components.TvTopNavBar
import com.tvappstore.tv.ui.components.TvTopNavBarHeight
import com.tvappstore.tv.ui.components.trackedFocusRequester
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.TvColors
import kotlinx.coroutines.launch

private val SearchAlphabetKeys = ('A'..'Z').map(Char::toString) + "⌫"
private const val SearchDeleteKeyIndex = 26

@Composable
fun SearchScreen(
    apps: List<AppEntry>,
    onQueryChange: (String) -> Unit,
    onAppClick: (String) -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateCategories: () -> Unit,
    onNavigateInstalled: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    showTopNavBar: Boolean = true,
    topTabFocusRequester: FocusRequester? = null,
    searchInputFocusOverride: FocusRequester? = null,
    listStateOverride: androidx.compose.foundation.lazy.LazyListState? = null,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    val hasQuery = query.isNotBlank()
    val rows = remember(apps, hasQuery) { if (hasQuery) apps.chunked(3) else emptyList() }
    val internalListState = rememberLazyListState()
    val listState = listStateOverride ?: internalListState
    val internalSearchTabFocus = remember { FocusRequester() }
    val internalSearchInputFocus = remember { FocusRequester() }
    val searchTabFocus = topTabFocusRequester ?: internalSearchTabFocus
    // Focus target for entering the keyboard from the top nav / returning from results.
    val searchInputFocus = searchInputFocusOverride ?: internalSearchInputFocus
    var didAutoFocusTopNav by remember { mutableStateOf(false) }

    fun updateQuery(next: String) {
        if (next == query) return
        query = next
        onQueryChange(next)
    }

    // When scrolled down, Back first returns to the top of the results (and focuses the
    // search keyboard); only at the top does Back leave the page.
    val listAtTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = !listAtTop) {
        scope.launch {
            listState.animateScrollToItem(0)
            runCatching { searchInputFocus.requestFocus() }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(if (showTopNavBar) Modifier.background(TvColors.Background) else Modifier),
        contentPadding = PaddingValues(bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item {
            if (showTopNavBar) {
                LaunchedEffect(Unit) {
                    if (!didAutoFocusTopNav) {
                        didAutoFocusTopNav = true
                        runCatching { searchTabFocus.requestFocus() }
                    }
                }
                TvTopNavBar(
                    activeTab = TopNavTab.SEARCH,
                    activeTabFocusRequester = searchTabFocus,
                    downFocusRequester = searchInputFocus,
                    autoFocusActiveTab = false,
                    onSelectHome = onNavigateHome,
                    onSelectCategories = onNavigateCategories,
                    onSelectInstalled = onNavigateInstalled,
                    onSelectSearch = {},
                    onOpenSettings = onOpenSettings,
                    onRefresh = null,
                )
            } else {
                Spacer(modifier = Modifier.height(TvTopNavBarHeight - 22.dp))
            }
        }
        item(key = "search_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SearchAlphabetKeyboard(
                    focusRequester = searchInputFocus,
                    upFocusRequester = searchTabFocus,
                    onLetter = { letter -> updateQuery(query + letter) },
                    onDelete = {
                        if (query.isNotEmpty()) updateQuery(query.dropLast(1))
                    },
                )
                SearchQueryField(
                    query = query,
                    placeholder = strings.searchPlaceholder,
                )
            }
        }
        if (!hasQuery) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 56.dp, vertical = 96.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = strings.searchEmptyTitle,
                            color = TvColors.OnSurfaceSecondary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = strings.searchEmptyHint,
                            color = TvColors.OnSurfaceMuted,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    text = strings.searchResults(apps.size),
                    color = TvColors.OnSurface,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 56.dp),
                )
            }
            if (apps.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 56.dp, vertical = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.searchNoResults,
                            color = TvColors.OnSurfaceMuted,
                            fontSize = 15.sp,
                        )
                    }
                }
            } else {
                items(
                    items = rows,
                    key = { row -> row.joinToString("_") { it.id } },
                ) { rowItems ->
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 56.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        items(rowItems, key = { it.id }) { app ->
                            TvEditorialCard(
                                app = app,
                                width = 270.dp,
                                onClick = { onAppClick(app.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchAlphabetKeyboard(
    focusRequester: FocusRequester,
    upFocusRequester: FocusRequester,
    onLetter: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val lastKeyFocusRequester = remember { FocusRequester() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchAlphabetKeys.forEachIndexed { index, key ->
            val isFirst = index == 0
            val isLast = index == SearchAlphabetKeys.lastIndex
            val isDelete = index == SearchDeleteKeyIndex
            SearchKeyboardKey(
                label = key,
                modifier = Modifier
                    .weight(if (isDelete) 1.35f else 1f)
                    .then(
                        when {
                            isFirst -> Modifier.trackedFocusRequester(focusRequester)
                            isLast -> Modifier.trackedFocusRequester(lastKeyFocusRequester)
                            else -> Modifier
                        }
                    ),
                upFocusRequester = upFocusRequester,
                wrapLeftFocusRequester = if (isFirst) lastKeyFocusRequester else null,
                wrapRightFocusRequester = if (isLast) focusRequester else null,
                isDelete = isDelete,
                onFocused = {},
                onClick = {
                    if (isDelete) onDelete() else onLetter(key)
                },
            )
        }
    }
}

@Composable
private fun SearchKeyboardKey(
    label: String,
    upFocusRequester: FocusRequester,
    wrapLeftFocusRequester: FocusRequester?,
    wrapRightFocusRequester: FocusRequester?,
    isDelete: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.12f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "searchKeyScale",
    )
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .height(42.dp)
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                if (focused) TvColors.ActivePillBg
                else TvColors.SurfaceElevated.copy(alpha = 0.88f)
            )
            .border(
                width = if (focused) 1.5.dp else 0.75.dp,
                color = if (focused) TvColors.FocusRing else TvColors.GlassBorder,
                shape = shape,
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusProperties {
                up = FocusAttachment.orDefault(upFocusRequester)
                if (wrapLeftFocusRequester != null) {
                    left = FocusAttachment.orDefault(wrapLeftFocusRequester)
                }
                if (wrapRightFocusRequester != null) {
                    right = FocusAttachment.orDefault(wrapRightFocusRequester)
                }
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) TvColors.ActivePillInk else TvColors.OnSurface,
            fontSize = if (isDelete) 15.sp else 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun SearchQueryField(
    query: String,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 56.dp)
            .height(56.dp)
            .clip(shape)
            .background(TvColors.Surface)
            .border(1.dp, TvColors.GlassBorder, shape)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = query.ifEmpty { placeholder },
            color = if (query.isEmpty()) TvColors.OnSurfaceMuted else TvColors.OnSurface,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
