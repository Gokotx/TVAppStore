package com.tvappstore.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Text
import com.tvappstore.tv.TvAppStoreApp
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.install.AppInstallController
import com.tvappstore.tv.install.InstallManager
import com.tvappstore.tv.install.InstalledAppInfo
import com.tvappstore.tv.install.InstalledAppMatcher
import com.tvappstore.tv.install.InstalledAppsSnapshot
import com.tvappstore.tv.linkinstall.LinkInstallRecord
import com.tvappstore.tv.ui.components.LinkUpdateInstallHost
import com.tvappstore.tv.ui.components.TopNavTab
import com.tvappstore.tv.ui.components.TvEditorialCard
import com.tvappstore.tv.ui.components.TvLinkUpdateDialog
import com.tvappstore.tv.ui.components.TvTopNavBar
import com.tvappstore.tv.ui.components.TvTopNavBarHeight
import com.tvappstore.tv.ui.components.trackedFocusRequester
import com.tvappstore.tv.ui.components.tvLightFocusHalo
import com.tvappstore.tv.ui.i18n.AppStrings
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.LocalIsDarkTheme
import com.tvappstore.tv.ui.theme.TvColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.Locale

internal data class InstalledUiItem(
    val packageName: String,
    val label: String,
    val versionCode: Long,
    val versionName: String?,
    val catalogApp: AppEntry?,
    val updateAvailable: Boolean,
    val linkUpdateAvailable: Boolean,
    val linkRecord: LinkInstallRecord?,
    val isLaunchable: Boolean,
    val icon: ImageBitmap?,
)

internal fun installedVersionText(
    versionName: String?,
    versionCode: Long,
    strings: AppStrings,
): String {
    val name = versionName?.trim().orEmpty()
    return when {
        name.isEmpty() -> strings.installedVersionFallback(versionCode)
        name.startsWith("v", ignoreCase = true) -> name
        else -> "v$name"
    }
}

/** Pure, in-memory mapping from the cached snapshot to sorted UI cards. */
private fun buildInstalledItems(
    snapshot: InstalledAppsSnapshot,
    installController: AppInstallController,
    apps: List<AppEntry>,
    resolvedPackages: Map<String, String>,
    linkRecords: List<LinkInstallRecord>,
): List<InstalledUiItem> {
    val appsByPackageName = apps.associateBy { it.packageName }
    val appsById = apps.associateBy { it.id }
    val linkRecordsByPackage = if (linkRecords.isEmpty()) emptyMap() else linkRecords.associateBy { it.packageName }
    return snapshot.records.mapNotNull { record ->
        val catalogApp = InstalledAppMatcher.catalogAppFor(
            packageName = record.packageName,
            appsByPackageName = appsByPackageName,
            appsById = appsById,
            resolvedPackages = resolvedPackages,
        )
        val linkRecord = linkRecordsByPackage[record.packageName]
        // Only user-facing apps are listed; catalog matches and link-pushed installs stay
        // visible even if they have no launcher entry so updates can still be managed.
        if (!record.isLaunchable && catalogApp == null && linkRecord == null) return@mapNotNull null
        val targetRelease = catalogApp?.let { installController.targetRelease(it) }
        val catalogUpdate = InstalledAppMatcher.isUpdateAvailable(
            catalogApp = catalogApp,
            targetRelease = targetRelease,
            installed = InstalledAppInfo(record.versionCode, record.versionName),
        )
        val linkUpdateAvailable = linkRecord != null &&
            linkRecord.updateAvailable &&
            !linkRecord.updateApkUrl.isNullOrBlank() &&
            (linkRecord.updateLatestVersionCode ?: 0L) > record.versionCode
        InstalledUiItem(
            packageName = record.packageName,
            label = record.label?.takeIf { it.isNotBlank() } ?: record.packageName,
            versionCode = record.versionCode,
            versionName = record.versionName,
            catalogApp = catalogApp,
            updateAvailable = catalogUpdate || linkUpdateAvailable,
            linkUpdateAvailable = linkUpdateAvailable,
            linkRecord = linkRecord,
            isLaunchable = record.isLaunchable,
            icon = snapshot.icons[record.packageName],
        )
    }.sortedWith(
        compareByDescending<InstalledUiItem> { it.updateAvailable }
            .thenBy { it.catalogApp == null }
            .thenBy { it.label.lowercase(Locale.getDefault()) }
            .thenBy { it.packageName },
    )
}

@Composable
fun InstalledScreen(
    apps: List<AppEntry>,
    onAppClick: (String) -> Unit,
    onLocalAppClick: (String) -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateCategories: () -> Unit,
    onNavigateSearch: () -> Unit,
    onOpenSettings: () -> Unit = {},
    showTopNavBar: Boolean = true,
    topTabFocusRequester: FocusRequester? = null,
    firstCardFocusOverride: FocusRequester? = null,
    listStateOverride: androidx.compose.foundation.lazy.LazyListState? = null,
    restoreFocusKey: String? = null,
    onRememberFocusKey: (String) -> Unit = {},
    onFocusRestored: () -> Unit = {},
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val tvApplication = remember(context) { context.applicationContext as? TvAppStoreApp }
    val installController = tvApplication?.installController
    val resolvedPackages by (installController?.resolvedPackages ?: flowOf(emptyMap()))
        .collectAsState(initial = emptyMap())
    val installedStore = tvApplication?.installedAppsStore
    val installedSnapshotFlow = remember(installedStore) {
        installedStore?.state ?: MutableStateFlow(InstalledAppsSnapshot(loaded = true))
    }
    val snapshot by installedSnapshotFlow.collectAsState()
    val linkInstallStore = tvApplication?.linkInstallStore
    val linkUpdateChecker = tvApplication?.linkUpdateChecker
    val linkRecordsFlow = remember(linkInstallStore) {
        linkInstallStore?.records ?: MutableStateFlow(emptyList<LinkInstallRecord>())
    }
    val linkRecords by linkRecordsFlow.collectAsState()
    val linkRecordsByPackage = remember(linkRecords) { linkRecords.associateBy { it.packageName } }
    var pendingLinkUpdatePackage by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val internalListState = rememberLazyListState()
    val listState = listStateOverride ?: internalListState
    val internalTopTabFocus = remember { FocusRequester() }
    val internalFirstCardFocus = remember { FocusRequester() }
    val topTabFocus = topTabFocusRequester ?: internalTopTabFocus
    val firstCardFocus = firstCardFocusOverride ?: internalFirstCardFocus
    var didAutoFocusTopNav by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val items = remember(snapshot, apps, resolvedPackages, installController, linkRecords) {
        val controller = installController
        if (controller == null) emptyList()
        else buildInstalledItems(snapshot, controller, apps, resolvedPackages, linkRecords)
    }
    // Only show the skeleton before the first scan finishes; cached data stays on screen
    // while a refresh runs in the background.
    val loading = !snapshot.loaded && installedStore != null && installController != null

    // Entering the tab refreshes in the background while cached items stay on screen.
    LaunchedEffect(installedStore) {
        installedStore?.refresh()
    }
    // Align link-install records with what is actually installed on this TV. Uses a live
    // PackageManager lookup off the main thread so a stale cached snapshot cannot drop a
    // record created moments ago by a link-pushed install.
    LaunchedEffect(snapshot.loaded, snapshot.records) {
        if (!snapshot.loaded) return@LaunchedEffect
        linkInstallStore?.reconcileWithDeviceAsync()
    }
    // Background update checks run only while the Installed tab is visible.
    DisposableEffect(lifecycleOwner, linkUpdateChecker) {
        if (linkUpdateChecker == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> linkUpdateChecker.onInstalledVisible()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> linkUpdateChecker.onInstalledHidden()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            linkUpdateChecker.onInstalledVisible()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            linkUpdateChecker.onInstalledHidden()
        }
    }
    var observedFirstResume by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, installedStore) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // The initial resume coincides with LaunchedEffect above; refresh only on
                // later resumes (e.g. returning from the system installer or background).
                if (observedFirstResume) installedStore?.refresh() else observedFirstResume = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Returning from a detail page lands on the exact installed card that was opened.
    val cardFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requesterFor(packageName: String): FocusRequester {
        if (packageName == items.firstOrNull()?.packageName && firstCardFocusOverride != null) {
            return firstCardFocus
        }
        return cardFocusRequesters.getOrPut(packageName) { FocusRequester() }
    }

    var openingFocusKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(restoreFocusKey, items) {
        val targetKey = restoreFocusKey ?: return@LaunchedEffect
        if (targetKey == openingFocusKey) {
            onFocusRestored()
            return@LaunchedEffect
        }
        val index = items.indexOfFirst { it.packageName == targetKey }
        val targetItemIndex = if (index >= 0) 2 + index / 3 else -1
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

    val listAtTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }
    BackHandler(enabled = !listAtTop) {
        scope.launch {
            listState.animateScrollToItem(0)
            runCatching { firstCardFocus.requestFocus() }
        }
    }

    val rows = remember(items) { items.chunked(3) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(if (showTopNavBar) Modifier.background(TvColors.Background) else Modifier),
        contentPadding = PaddingValues(bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item(key = "installed_top") {
            if (showTopNavBar) {
                LaunchedEffect(Unit) {
                    if (restoreFocusKey == null && !didAutoFocusTopNav) {
                        didAutoFocusTopNav = true
                        runCatching { topTabFocus.requestFocus() }
                    }
                }
                TvTopNavBar(
                    activeTab = TopNavTab.INSTALLED,
                    activeTabFocusRequester = topTabFocus,
                    downFocusRequester = firstCardFocus,
                    autoFocusActiveTab = false,
                    onSelectHome = onNavigateHome,
                    onSelectCategories = onNavigateCategories,
                    onSelectInstalled = {},
                    onSelectSearch = onNavigateSearch,
                    onOpenSettings = onOpenSettings,
                    onRefresh = null,
                )
            } else {
                Spacer(modifier = Modifier.height(TvTopNavBarHeight - 24.dp))
            }
        }
        item(key = "installed_title") {
            Text(
                text = if (loading) strings.installedLoading else strings.installedTitle(items.size),
                color = if (loading) TvColors.OnSurfaceSecondary else TvColors.OnSurface,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 56.dp),
            )
        }
        if (loading) {
            items(count = 2, key = { "installed_skeleton_$it" }) {
                InstalledSkeletonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 56.dp),
                )
            }
        }
        if (!loading && items.isEmpty()) {
            item(key = "installed_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 56.dp, vertical = 72.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = strings.installedEmptyTitle,
                            color = TvColors.OnSurfaceSecondary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = strings.installedEmptyHint,
                            color = TvColors.OnSurfaceMuted,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
        itemsIndexed(rows, key = { _, row -> row.first().packageName }) { rowIndex, rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                rowItems.forEach { item ->
                    val versionText = installedVersionText(item.versionName, item.versionCode, strings)
                    val onClick: () -> Unit = {
                        if (item.linkUpdateAvailable && item.linkRecord != null) {
                            pendingLinkUpdatePackage = item.packageName
                        } else {
                            openingFocusKey = item.packageName
                            onRememberFocusKey(item.packageName)
                            val catalogApp = item.catalogApp
                            if (catalogApp != null) onAppClick(catalogApp.id)
                            else onLocalAppClick(item.packageName)
                        }
                    }
                    val cardModifier = Modifier
                        .weight(1f)
                        .trackedFocusRequester(requesterFor(item.packageName))
                        .then(
                            // Leaving the top card row upwards returns to the active top tab.
                            if (rowIndex == 0) {
                                Modifier.onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                        runCatching { topTabFocus.requestFocus() }.isSuccess
                                    } else {
                                        false
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                    val catalogApp = item.catalogApp
                    if (catalogApp != null) {
                        TvEditorialCard(
                            app = catalogApp,
                            width = null,
                            subtitle = versionText,
                            badge = if (item.updateAvailable) strings.installedBadgeUpdate else null,
                            onClick = onClick,
                            modifier = cardModifier,
                        )
                    } else {
                        LocalInstalledCard(
                            item = item,
                            subtitle = versionText,
                            badge = if (item.linkUpdateAvailable) strings.installedBadgeUpdate else strings.installedBadgeNotInCatalog,
                            onClick = onClick,
                            modifier = cardModifier,
                        )
                    }
                }
                repeat((3 - rowItems.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    val pendingRecord = pendingLinkUpdatePackage?.let { linkRecordsByPackage[it] }
    LaunchedEffect(linkRecordsByPackage, pendingLinkUpdatePackage) {
        val packageName = pendingLinkUpdatePackage ?: return@LaunchedEffect
        val record = linkRecordsByPackage[packageName]
        if (record == null || !record.updateAvailable || record.updateApkUrl.isNullOrBlank()) {
            pendingLinkUpdatePackage = null
        }
    }
    if (pendingRecord != null && pendingRecord.updateAvailable && !pendingRecord.updateApkUrl.isNullOrBlank()) {
        val newVersion = pendingRecord.updateVersionLabel ?: pendingRecord.installedVersionCode.toString()
        val currentVersion = pendingRecord.installedVersionName?.takeIf { it.isNotBlank() }
            ?: pendingRecord.installedVersionCode.toString()
        TvLinkUpdateDialog(
            appName = pendingRecord.label,
            newVersion = newVersion,
            currentVersion = currentVersion,
            onConfirm = {
                pendingLinkUpdatePackage = null
                installController?.startLinkUpdateInstall(
                    pendingRecord.packageName,
                    pendingRecord.apkFileName,
                )
            },
            onDismiss = { pendingLinkUpdatePackage = null },
        )
    }
    if (installController != null) {
        LinkUpdateInstallHost(installController)
    }
}

/** Apple TV style quiet skeleton shown only while the very first scan is running. */
@Composable
private fun InstalledSkeletonRow(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "installedSkeleton")
    val pulse = transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "installedSkeletonPulse",
    )
    val cardBrush = remember {
        Brush.linearGradient(listOf(Color(0xFF2B2E36), Color(0xFF1B1D22)))
    }
    Row(
        // Read the animation state only in the draw layer: no recomposition per frame.
        modifier = modifier.graphicsLayer { alpha = pulse.value },
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        repeat(3) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardBrush),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF24262D)),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF24262D)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.34f)
                                .height(9.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF1F2127)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalInstalledCard(
    item: InstalledUiItem,
    subtitle: String,
    badge: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val darkTheme = LocalIsDarkTheme.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) (if (darkTheme) 1.055f else 1.062f) else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
        label = "localInstalledCardScale",
    )
    val artShape = remember { RoundedCornerShape(16.dp) }
    val cardBgBrush = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFF3A3D45), Color(0xFF23252B), Color(0xFF111216)),
        )
    }
    val badgeAccent = Color(0xFFBFC5D2)

    Column(
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
            }
            .focusable()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    val elevationPx = if (focused) (if (darkTheme) 18.dp else 24.dp).toPx() else 0f
                    if (elevationPx > 0.5f) {
                        shadowElevation = elevationPx
                        shape = artShape
                        ambientShadowColor = Color.Black
                        spotShadowColor = Color.Black
                    } else {
                        shadowElevation = 0f
                    }
                }
                .tvLightFocusHalo(
                    focused = focused,
                    cornerRadius = 16.dp,
                    ringColor = TvColors.SolidFocusBg,
                    enabled = !darkTheme,
                    gap = 3.dp,
                    strokeWidth = 3.5.dp,
                )
                .clip(artShape)
                .background(cardBgBrush)
                .border(
                    border = if (focused) {
                        if (darkTheme) {
                            androidx.compose.foundation.BorderStroke(
                                2.2.dp,
                                TvColors.ArtworkFocusRing.copy(alpha = 0.88f),
                            )
                        } else {
                            androidx.compose.foundation.BorderStroke(
                                1.2.dp,
                                Color.White.copy(alpha = 0.88f),
                            )
                        }
                    } else {
                        androidx.compose.foundation.BorderStroke(
                            0.75.dp,
                            Color.White.copy(alpha = 0.08f),
                        )
                    },
                    shape = artShape,
                ),
        ) {
            if (item.icon != null) {
                Image(
                    bitmap = item.icon,
                    contentDescription = item.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 4.dp)
                        .size(92.dp)
                        .clip(RoundedCornerShape(22.dp)),
                )
            } else {
                Text(
                    text = item.label.take(2).uppercase(),
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.5).sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Text(
                text = strings.installedLocalLabel,
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 14.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 14.dp, top = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .border(0.75.dp, badgeAccent.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = badge,
                    color = badgeAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            InstalledIconTile(
                icon = item.icon,
                label = item.label,
                size = 38.dp,
                cornerRadius = 10.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.label,
                    color = TvColors.OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = TvColors.OnSurfaceMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun InstalledIconTile(
    icon: ImageBitmap?,
    label: String,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF4A4E58), Color(0xFF1D1F24)),
                ),
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = label.take(1).uppercase(),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
