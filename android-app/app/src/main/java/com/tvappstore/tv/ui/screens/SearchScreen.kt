package com.tvappstore.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.ui.components.FocusAttachment
import com.tvappstore.tv.ui.components.TopNavTab
import com.tvappstore.tv.ui.components.TvEditorialCard
import com.tvappstore.tv.ui.components.TvTopNavBar
import com.tvappstore.tv.ui.components.TvTopNavBarHeight
import com.tvappstore.tv.ui.components.trackedFocusRequester
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.TvColors

@Composable
fun SearchScreen(
    apps: List<AppEntry>,
    onQueryChange: (String) -> Unit,
    onAppClick: (String) -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateCategories: () -> Unit,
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
    val searchInputFocus = searchInputFocusOverride ?: internalSearchInputFocus
    var didAutoFocusTopNav by remember { mutableStateOf(false) }

    // When scrolled down, Back first returns to the top of the results (and focuses the
    // search box); only at the top does Back leave the page.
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
                    onSelectSearch = {},
                    onOpenSettings = onOpenSettings,
                    onRefresh = null,
                )
            } else {
                Spacer(modifier = Modifier.height(TvTopNavBarHeight - 22.dp))
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onQueryChange(it)
                },
                placeholder = {
                    Text(strings.searchPlaceholder, color = TvColors.OnSurfaceMuted)
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = TvColors.SurfaceElevated,
                    unfocusedContainerColor = TvColors.Surface,
                    focusedBorderColor = TvColors.FocusRing,
                    unfocusedBorderColor = TvColors.GlassBorder,
                    focusedTextColor = TvColors.OnSurface,
                    unfocusedTextColor = TvColors.OnSurface,
                    cursorColor = TvColors.Primary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 56.dp)
                    .trackedFocusRequester(searchInputFocus)
                    .focusProperties { up = FocusAttachment.orDefault(searchTabFocus) },
            )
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