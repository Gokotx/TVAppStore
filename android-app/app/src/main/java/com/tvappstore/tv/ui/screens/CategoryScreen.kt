package com.tvappstore.tv.ui.screens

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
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
    onNavigateSearch: () -> Unit,
    onOpenSettings: () -> Unit = {},
    showTopNavBar: Boolean = true,
    topTabFocusRequester: FocusRequester? = null,
    selectedCategoryFocusOverride: FocusRequester? = null,
    listStateOverride: androidx.compose.foundation.lazy.LazyListState? = null,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val categories = remember(language) { categoryOrder.map { it to localizedCategoryLabel(it, language) } }
    var selected by remember { mutableStateOf("all") }
    val internalListState = rememberLazyListState()
    val listState = listStateOverride ?: internalListState
    val internalCategoriesTabFocus = remember { FocusRequester() }
    val internalSelectedCategoryFocus = remember { FocusRequester() }
    val categoriesTabFocus = topTabFocusRequester ?: internalCategoriesTabFocus
    val selectedCategoryFocus = selectedCategoryFocusOverride ?: internalSelectedCategoryFocus
    var didAutoFocusTopNav by remember { mutableStateOf(false) }
    val filtered = remember(apps, selected) {
        if (selected == "all") apps
        else apps.filter { app -> app.categories.any { it.id == selected } }
    }
    val rows = remember(filtered) { filtered.chunked(3) }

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
                    if (!didAutoFocusTopNav) {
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
                        primary = selected == id,
                        compact = true,
                        onFocused = { if (selected != id) selected = id },
                        onClick = { selected = id },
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
                        onClick = { onAppClick(app.id) },
                        modifier = Modifier
                            .weight(1f)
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