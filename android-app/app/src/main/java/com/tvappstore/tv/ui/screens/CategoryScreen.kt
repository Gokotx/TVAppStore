package com.tvappstore.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.ui.components.FocusAttachment
import com.tvappstore.tv.ui.components.TopNavTab
import com.tvappstore.tv.ui.components.TvEditorialCard
import com.tvappstore.tv.ui.components.TvPillButton
import com.tvappstore.tv.ui.components.TvTopNavBar
import com.tvappstore.tv.ui.components.TvTopNavBarHeight
import com.tvappstore.tv.ui.components.trackedFocusRequester
import com.tvappstore.tv.ui.i18n.LocalAppLanguage
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.i18n.categoryOrder
import com.tvappstore.tv.ui.i18n.localizedCategoryLabel
import com.tvappstore.tv.ui.theme.TvColors

@Composable
fun CategoryScreen(
    apps: List<AppEntry>,
    onAppClick: (String) -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateInstalled: () -> Unit = {},
    onNavigateSearch: () -> Unit,
    onOpenSettings: () -> Unit = {},
    showTopNavBar: Boolean = true,
    topTabFocusRequester: FocusRequester? = null,
    selectedCategoryFocusOverride: FocusRequester? = null,
    listStateOverride: androidx.compose.foundation.lazy.LazyListState? = null,
    selectedCategoryId: String = "all",
    onSelectCategory: (String) -> Unit = {},
    restoreFocusKey: String? = null,
    onRememberFocusKey: (String) -> Unit = {},
    onFocusRestored: () -> Unit = {},
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val categories = remember(language) { categoryOrder.map { it to localizedCategoryLabel(it, language) } }
    val selected = selectedCategoryId
    val internalListState = rememberLazyListState()
    val listState = listStateOverride ?: internalListState
    val internalCategoriesTabFocus = remember { FocusRequester() }
    val internalSelectedCategoryFocus = remember { FocusRequester() }
    val categoriesTabFocus = topTabFocusRequester ?: internalCategoriesTabFocus
    val selectedCategoryFocus = selectedCategoryFocusOverride ?: internalSelectedCategoryFocus
    var didAutoFocusTopNav by remember { mutableStateOf(false) }

    // When scrolled down, Back first returns to the top of the list (and focuses the
    // category pills); only at the top does Back leave the page.
    val listAtTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = !listAtTop) {
        scope.launch {
            listState.animateScrollToItem(0)
            runCatching { selectedCategoryFocus.requestFocus() }
        }
    }

    val filtered = remember(apps, selected) {
        if (selected == "all") apps
        else apps.filter { app -> app.categories.any { it.id == selected } }
    }
    val rows = remember(filtered) { filtered.chunked(3) }
    val cardFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requesterFor(appId: String): FocusRequester =
        cardFocusRequesters.getOrPut(appId) { FocusRequester() }

    // Returning from a detail page must land on the exact app card that was opened.
    // The row may have been recycled while the detail page was open, so bring it
    // back into view first and then focus the card once it has been laid out.
    // Clicking a card updates the hoisted restore key; skip the restore pass while the
    // detail page is opening so the grid does not scroll first.
    var openingFocusKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(restoreFocusKey, filtered) {
        val targetKey = restoreFocusKey ?: return@LaunchedEffect
        if (targetKey == openingFocusKey) {
            onFocusRestored()
            return@LaunchedEffect
        }
        val index = filtered.indexOfFirst { it.id == targetKey }
        val targetItemIndex = if (index >= 0) 3 + index / 3 else -1
        if (targetItemIndex >= 0) {
            withFrameNanos { }
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetItemIndex }
            if (!visible) runCatching { listState.scrollToItem(targetItemIndex) }
        }
        val req = requesterFor(targetKey)
        val attempts = if (targetItemIndex >= 0) 12 else 2
        for (attempt in 0 until attempts) {
            withFrameNanos { }
            if (runCatching { req.requestFocus() }.isSuccess) break
            delay(40)
        }
        onFocusRestored()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(if (showTopNavBar) Modifier.background(TvColors.Background) else Modifier),
        contentPadding = PaddingValues(bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            if (showTopNavBar) {
                LaunchedEffect(Unit) {
                    if (restoreFocusKey == null && !didAutoFocusTopNav) {
                        didAutoFocusTopNav = true
                        runCatching { categoriesTabFocus.requestFocus() }
                    }
                }
                TvTopNavBar(
                    activeTab = TopNavTab.CATEGORIES,
                    activeTabFocusRequester = categoriesTabFocus,
                    downFocusRequester = selectedCategoryFocus,
                    autoFocusActiveTab = false,
                    onSelectHome = onNavigateHome,
                    onSelectCategories = {},
                    onSelectInstalled = onNavigateInstalled,
                    onSelectSearch = onNavigateSearch,
                    onOpenSettings = onOpenSettings,
                    onRefresh = null,
                )
            } else {
                Spacer(modifier = Modifier.height(TvTopNavBarHeight - 24.dp))
            }
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(categories, key = { it.first }) { (id, label) ->
                    TvPillButton(
                        label = label,
                        primary = false,
                        selected = selected == id,
                        neutralGlass = true,
                        compact = true,
                        ambientTint = Color.White,
                        onFocused = { if (selected != id) onSelectCategory(id) },
                        onClick = { onSelectCategory(id) },
                        modifier = Modifier
                            .then(
                                if (selected == id) {
                                    Modifier.trackedFocusRequester(selectedCategoryFocus)
                                } else {
                                    Modifier
                                },
                            )
                            .focusProperties { up = FocusAttachment.orDefault(categoriesTabFocus) },
                    )
                }
            }
        }
        item {
            Text(
                text = strings.matchingApps(filtered.size),
                color = TvColors.OnSurface,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 56.dp),
            )
        }
        itemsIndexed(rows, key = { _, row -> row.first().id }) { rowIndex, rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                rowItems.forEach { app ->
                    TvEditorialCard(
                        app = app,
                        width = null,
                        onClick = {
                            openingFocusKey = app.id
                            onRememberFocusKey(app.id)
                            onAppClick(app.id)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .trackedFocusRequester(requesterFor(app.id))
                            .then(
                                // Leaving the top card row upwards must return to the selected
                                // category pill, not whichever pill happens to sit above the card.
                                if (rowIndex == 0) {
                                    Modifier.onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                            runCatching { selectedCategoryFocus.requestFocus() }.isSuccess
                                        } else {
                                            false
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
                repeat((3 - rowItems.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}