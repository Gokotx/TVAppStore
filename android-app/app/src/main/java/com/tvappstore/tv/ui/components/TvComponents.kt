package com.tvappstore.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.tv.material3.ExperimentalTvMaterial3Api
import coil3.compose.AsyncImage
import com.tvappstore.tv.R
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.tv.material3.Text
import com.tvappstore.tv.data.model.AppEntry
import com.tvappstore.tv.ui.TvArtwork
import com.tvappstore.tv.ui.i18n.LocalAppLanguage
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.i18n.localizedName
import com.tvappstore.tv.ui.i18n.localizedSecondaryName
import com.tvappstore.tv.ui.theme.LocalIsDarkTheme
import com.tvappstore.tv.ui.theme.TvColors


/**
 * Apple App Store-inspired geometric "A" logo mark rendered crisply via Canvas.
 * Three rounded-cap layered white strokes sit over a luminous blue gradient rounded tile
 * with a subtle widescreen frame cue tailored for Android TV.
 */
@Composable
fun TvAppStoreLogoMark(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val radius = size * 0.24f
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(radius))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF34B3FF),
                        Color(0xFF157EFF),
                        Color(0xFF0952E3),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val stroke = w * 0.118f
            val shadowColor = Color(0xFF002B80).copy(alpha = 0.22f)

            // Subtle upper ambient sheen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.28f, h * 0.16f),
                    radius = w * 0.65f,
                ),
                radius = w * 0.65f,
                center = Offset(w * 0.28f, h * 0.16f),
            )

            // Left diagonal stroke (with slight shadow offset)
            val leftStart = Offset(w * 0.56f, h * 0.20f)
            val leftEnd = Offset(w * 0.23f, h * 0.78f)
            drawLine(
                color = shadowColor,
                start = leftStart + Offset(0f, h * 0.025f),
                end = leftEnd + Offset(0f, h * 0.025f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White,
                start = leftStart,
                end = leftEnd,
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )

            // Right diagonal stroke
            val rightStart = Offset(w * 0.44f, h * 0.20f)
            val rightEnd = Offset(w * 0.77f, h * 0.78f)
            drawLine(
                color = shadowColor,
                start = rightStart + Offset(0f, h * 0.025f),
                end = rightEnd + Offset(0f, h * 0.025f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White,
                start = rightStart,
                end = rightEnd,
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )

            // Horizontal crossbar (layered on top like App Store icon)
            val barStart = Offset(w * 0.20f, h * 0.625f)
            val barEnd = Offset(w * 0.80f, h * 0.625f)
            drawLine(
                color = shadowColor,
                start = barStart + Offset(0f, h * 0.028f),
                end = barEnd + Offset(0f, h * 0.028f),
                strokeWidth = stroke * 0.96f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color.White,
                start = barStart,
                end = barEnd,
                strokeWidth = stroke * 0.96f,
                cap = StrokeCap.Round,
            )
        }
    }
}
enum class TopNavTab {
    HOME,
    CATEGORIES,
    INSTALLED,
    SEARCH,
}

val TvTopNavBarHeight = 82.dp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvTopNavBar(
    activeTab: TopNavTab,
    ambientTint: Color = Color(0xFF0A84FF),
    onSelectHome: () -> Unit,
    onSelectCategories: () -> Unit,
    onSelectInstalled: () -> Unit = {},
    onSelectSearch: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    autoFocusActiveTab: Boolean = true,
    activeTabFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onRefresh: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val internalActiveTabFocus = remember { FocusRequester() }
    val resolvedActiveTabFocus = activeTabFocusRequester ?: internalActiveTabFocus
    // Neutral glass: tab chrome never shifts color with the content scrolling underneath.
    val neutralTint = Color.White

    // Only auto-focus the active tab on initial screen entry, NEVER steal focus back
    // when LazyColumn scrolls up and recomposes the top bar.
    var hasAutoFocusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (autoFocusActiveTab && !hasAutoFocusedOnce) {
            hasAutoFocusedOnce = true
            runCatching { resolvedActiveTabFocus.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 56.dp, vertical = 18.dp),
    ) {
        // Left brand mark + TVAppStore (non-focusable static branding; Settings opens via Menu / 'M' key)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            TvAppStoreLogoMark(size = 28.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "TVAppStore",
                color = TvColors.OnSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
            )
        }

        // Centered unified Jelly Sliding Tab Bar
        TvJellyTabBar(
            options = listOf(
                TopNavTab.HOME to strings.tabHome,
                TopNavTab.CATEGORIES to strings.tabCategories,
                TopNavTab.SEARCH to strings.tabSearch,
                TopNavTab.INSTALLED to strings.tabInstalled,
            ),
            selected = activeTab,
            onSelect = { tab ->
                when (tab) {
                    TopNavTab.HOME -> onSelectHome()
                    TopNavTab.CATEGORIES -> onSelectCategories()
                    TopNavTab.INSTALLED -> onSelectInstalled()
                    TopNavTab.SEARCH -> onSelectSearch()
                }
            },
            ambientTint = neutralTint,
            autoSelectOnFocus = true,
            activeFocusRequester = if (autoFocusActiveTab || activeTabFocusRequester != null) resolvedActiveTabFocus else null,
            downFocusRequester = downFocusRequester,
            modifier = Modifier.align(Alignment.Center),
        )

        if (onRefresh != null || onOpenSettings != null) {
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onRefresh != null) {
                    TvPillButton(
                        label = LocalAppStrings.current.refresh,
                        primary = false,
                        compact = true,
                        ambientTint = neutralTint,
                        onClick = onRefresh,
                    )
                }
                if (onOpenSettings != null) {
                    TvSettingsIconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.focusProperties {
                            down = downFocusRequester ?: FocusRequester.Cancel
                        },
                    )
                }
            }
        }
    }
}

/**
 * Circular Settings entry shown at the right edge of the top navigation bar on every tab.
 * Uses the same frosted glass language as the pill buttons, adapts to light/dark themes and
 * keeps the Menu / 'M' shortcut as an alternative entry point.
 */
@Composable
fun TvSettingsIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val darkTheme = LocalIsDarkTheme.current
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "settingsBtnScale",
    )
    val shape = CircleShape
    val iconTint = when {
        focused -> TvColors.ActivePillInk
        darkTheme -> TvColors.OnSurface
        else -> TvColors.OnSurface
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(44.dp)
            .then(
                when {
                    focused -> Modifier.tvActivePill(
                        shape = shape,
                        ambientTint = Color.White,
                        elevation = 0.dp,
                    )
                    !darkTheme -> Modifier.tvGlassPlate(
                        shape = shape,
                        ambientTint = Color.White,
                        baseColor = TvColors.GlassBackBase,
                        baseAlpha = TvColors.GlassBackAlpha,
                        tintStrength = 0.08f,
                        borderWidth = 0.85.dp,
                        elevation = 0.dp,
                    )
                    else -> Modifier.tvGlassPlate(
                        shape = shape,
                        ambientTint = Color.White,
                        baseColor = TvColors.GlassButtonBase,
                        baseAlpha = TvColors.GlassButtonAlpha,
                        tintStrength = 0.10f,
                        borderWidth = 0.75.dp,
                        elevation = 0.dp,
                    )
                },
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_settings_gear),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Shared Apple-style frosted dock tab bar with a sliding white indicator pill
 * and subtle jelly spring overshoot / squash-and-stretch bounce.
 * Reused across Top Navigation and Settings Language Switcher.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun <T> TvJellyTabBar(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    ambientTint: Color = Color(0xFF0A84FF),
    autoSelectOnFocus: Boolean = true,
    compact: Boolean = false,
    activeFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
) {
    val density = LocalDensity.current
    val tabBounds = remember(options.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val tabFocusRequesters = remember(options.size) { List(options.size) { FocusRequester() } }
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val targetBounds = tabBounds[selectedIndex]
    val hasMeasurements = targetBounds != null
    var snappedOnce by remember { mutableStateOf(false) }
    var barHasFocus by remember { mutableStateOf(false) }
    var focusedIndex by remember { mutableStateOf(-1) }
    val isDarkTheme = LocalIsDarkTheme.current
    // Dark mode keeps the original subtle dimmed indicator until focused; light mode uses
    // the contrast-inverted dark capsule at full strength so selected tabs stay legible.
    val activePillAlphaState = animateFloatAsState(
        targetValue = if (isDarkTheme && !barHasFocus) 0.24f else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "jellyTabPillAlpha",
    )

    val targetX = targetBounds?.first ?: 0f
    val targetW = targetBounds?.second ?: 0f

    // Exact pixel-accurate gliding capsule with refined iOS 26/27 liquid-glass spring (no harsh bounce)
    val indicatorX = remember { Animatable(0f) }
    val indicatorW = remember { Animatable(0f) }
    val glassLift = remember { Animatable(1f) }

    LaunchedEffect(hasMeasurements, targetX, targetW) {
        if (!hasMeasurements || targetW <= 0f) return@LaunchedEffect
        if (!snappedOnce) {
            snappedOnce = true
            indicatorX.snapTo(targetX)
            indicatorW.snapTo(targetW)
        } else {
            // Subtle liquid-glass swell while gliding smoothly to the new tab (read in graphicsLayer only)
            glassLift.snapTo(1.03f)
            glassLift.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 560f),
            )
        }
    }
    LaunchedEffect(hasMeasurements, targetX) {
        if (!hasMeasurements || !snappedOnce) return@LaunchedEffect
        indicatorX.animateTo(
            targetValue = targetX,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 560f),
        )
    }

    val containerHeight = if (compact) 40.dp else 46.dp
    val pillHeight = containerHeight - 8.dp
    val tabWidth = if (compact) 96.dp else 120.dp
    val textSize = if (compact) 13.sp else 15.sp

    Box(
        modifier = modifier
            .onFocusChanged { barHasFocus = it.hasFocus }
            .height(containerHeight)
            .tvGlassPlate(
                shape = RoundedCornerShape(50),
                ambientTint = Color.White,
                baseColor = TvColors.GlassBarBase,
                baseAlpha = TvColors.GlassBarAlpha,
                tintStrength = 0f,
                borderWidth = 0.75.dp,
                elevation = 0.dp,
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Shared sculpted white liquid-glass capsule (offset/graphicsLayer only -> ZERO recomposition per frame)
        if (hasMeasurements) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorX.value.roundToInt(), 0) }
                    .width(tabWidth)
                    .height(pillHeight)
                    .graphicsLayer {
                        val lift = glassLift.value
                        scaleX = 1f + (lift - 1f) * 0.45f
                        scaleY = lift
                        alpha = activePillAlphaState.value
                    }
                    .tvActivePill(
                        shape = RoundedCornerShape(50),
                        ambientTint = Color.White,
                        elevation = 0.dp,
                    ),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { idx, (value, label) ->
                val isSelected = idx == selectedIndex
                val isFocused = idx == focusedIndex
                val textColor by animateColorAsState(
                    targetValue = when {
                        // Dark mode: white liquid-glass pill only while focused; light mode:
                        // the inverted dark capsule is always shown for the selected tab.
                        isSelected && (barHasFocus || !isDarkTheme) -> TvColors.ActivePillInk
                        isSelected -> TvColors.OnSurface
                        isFocused -> TvColors.OnSurface
                        else -> TvColors.TabUnselectedText
                    },
                    animationSpec = tween(durationMillis = 180),
                    label = "jellyTabText",
                )

                Box(
                    modifier = Modifier
                        .width(tabWidth)
                        .height(pillHeight)
                        .trackedFocusRequester(tabFocusRequesters[idx])
                        .then(
                            if (isSelected && activeFocusRequester != null) {
                                Modifier.trackedFocusRequester(activeFocusRequester)
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (upFocusRequester != null || downFocusRequester != null) {
                                Modifier.focusProperties {
                                    if (upFocusRequester != null) {
                                        up = FocusAttachment.orDefault(upFocusRequester)
                                    }
                                    if (downFocusRequester != null) {
                                        down = FocusAttachment.orDefault(downFocusRequester)
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .onGloballyPositioned { coords ->
                            tabBounds[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                        }
                        .clip(RoundedCornerShape(50))
                        .background(if (isFocused && !isSelected) TvColors.FocusFill else Color.Transparent)
                        .then(
                            when {
                                isFocused && !isSelected ->
                                    Modifier.border(2.dp, TvColors.FocusRing, RoundedCornerShape(50))
                                isFocused && isSelected && !isDarkTheme ->
                                    Modifier.border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(50))
                                else -> Modifier
                            },
                        )
                        .onFocusChanged {
                            focusedIndex = when {
                                it.isFocused -> idx
                                focusedIndex == idx -> -1
                                else -> focusedIndex
                            }
                            if (it.isFocused && autoSelectOnFocus && !isSelected) {
                                onSelect(value)
                            }
                        }
                        .clickable { onSelect(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        fontSize = textSize,
                        maxLines = 1,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}
@Composable
fun TvPillButton(
    label: String,
    primary: Boolean = false,
    selected: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
    ambientTint: Color = Color(0xFF0A84FF),
    neutralGlass: Boolean = false,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val darkTheme = LocalIsDarkTheme.current
    val filled = focused || (selected && !darkTheme)
    val scale by animateFloatAsState(
        targetValue = if (focused && enabled) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillBtnScale",
    )
    val fg = when {
        !enabled -> TvColors.OnSurfaceSubtle
        filled -> TvColors.ActivePillInk
        !darkTheme -> TvColors.OnSurface
        neutralGlass -> if (selected) TvColors.OnSurface else TvColors.TabUnselectedText
        primary -> TvColors.PrimaryButtonText
        else -> TvColors.OnSurface
    }
    val hPad = if (compact) 16.dp else 24.dp
    val vPad = if (compact) 8.dp else 11.dp
    val fontSize = if (compact) 13.sp else 15.sp

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                when {
                    !enabled -> Modifier
                        .clip(RoundedCornerShape(50))
                        .background(TvColors.DisabledFill)
                    filled -> Modifier.tvActivePill(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        elevation = 0.dp,
                    )
                    neutralGlass -> Modifier.tvGlassPlate(
                        shape = RoundedCornerShape(50),
                        ambientTint = Color.White,
                        baseColor = when {
                            !darkTheme -> TvColors.GlassBackBase
                            selected -> TvColors.GlassPrimaryButtonBase
                            else -> TvColors.GlassButtonBase
                        },
                        baseAlpha = when {
                            !darkTheme -> TvColors.GlassBackAlpha
                            selected -> TvColors.GlassPrimaryButtonAlpha
                            else -> TvColors.GlassButtonAlpha
                        },
                        tintStrength = 0f,
                        borderWidth = if (darkTheme) 0.75.dp else 0.85.dp,
                        elevation = 0.dp,
                    )
                    !darkTheme -> Modifier.tvGlassPlate(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        baseColor = TvColors.GlassBackBase,
                        baseAlpha = TvColors.GlassBackAlpha,
                        tintStrength = 0.14f,
                        borderWidth = 0.85.dp,
                        elevation = 0.dp,
                    )
                    primary -> Modifier.tvGlassPlate(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        baseColor = TvColors.GlassPrimaryButtonBase,
                        baseAlpha = TvColors.GlassPrimaryButtonAlpha,
                        tintStrength = 0.06f,
                        borderWidth = 0.75.dp,
                        elevation = 0.dp,
                    )
                    else -> Modifier.tvGlassPlate(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        baseColor = TvColors.GlassButtonBase,
                        baseAlpha = TvColors.GlassButtonAlpha,
                        tintStrength = 0.12f,
                        borderWidth = 0.75.dp,
                        elevation = 0.dp,
                    )
                },
            )
            .onFocusChanged {
                val nowFocused = it.isFocused
                focused = nowFocused
                if (nowFocused && enabled) {
                    onFocused?.invoke()
                }
            }
            .focusable(enabled)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = hPad, vertical = vPad),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * Pill action button that can host an inline circular progress ring, used for the install flow
 * (Apple TV style: the GET pill turns into a progress ring while the app downloads and installs).
 * Surface states (glass, focus scale, active pill) are identical to [TvPillButton].
 *
 * @param progress 0..1 determinate ring; null hides the ring unless [indeterminate] is true.
 * @param indeterminate spinning arc for phases without a measurable fraction.
 */
@Composable
fun TvActionPillButton(
    label: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
    ambientTint: Color = Color(0xFF0A84FF),
    progress: Float? = null,
    indeterminate: Boolean = false,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val darkTheme = LocalIsDarkTheme.current
    val scale by animateFloatAsState(
        targetValue = if (focused && enabled) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "actionPillScale",
    )
    val fg = when {
        !enabled -> TvColors.OnSurfaceSubtle
        focused -> TvColors.ActivePillInk
        !darkTheme -> TvColors.OnSurface
        primary -> TvColors.PrimaryButtonText
        else -> TvColors.OnSurface
    }
    val hPad = if (compact) 16.dp else 24.dp
    val vPad = if (compact) 8.dp else 11.dp
    val fontSize = if (compact) 13.sp else 15.sp
    val showRing = progress != null || indeterminate
    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "actionPillProgress",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                when {
                    !enabled -> Modifier
                        .clip(RoundedCornerShape(50))
                        .background(TvColors.DisabledFill)
                    focused -> Modifier.tvActivePill(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        elevation = 0.dp,
                    )
                    !darkTheme -> Modifier.tvGlassPlate(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        baseColor = TvColors.GlassBackBase,
                        baseAlpha = TvColors.GlassBackAlpha,
                        tintStrength = 0.14f,
                        borderWidth = 0.85.dp,
                        elevation = 0.dp,
                    )
                    primary -> Modifier.tvGlassPlate(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        baseColor = TvColors.GlassPrimaryButtonBase,
                        baseAlpha = TvColors.GlassPrimaryButtonAlpha,
                        tintStrength = 0.06f,
                        borderWidth = 0.75.dp,
                        elevation = 0.dp,
                    )
                    else -> Modifier.tvGlassPlate(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        baseColor = TvColors.GlassButtonBase,
                        baseAlpha = TvColors.GlassButtonAlpha,
                        tintStrength = 0.12f,
                        borderWidth = 0.75.dp,
                        elevation = 0.dp,
                    )
                },
            )
            .onFocusChanged {
                val nowFocused = it.isFocused
                focused = nowFocused
                if (nowFocused && enabled) {
                    onFocused?.invoke()
                }
            }
            .focusable(enabled)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = hPad, vertical = vPad),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (showRing) 9.dp else 0.dp),
        ) {
            if (showRing) {
                InstallProgressRing(
                    progress = if (indeterminate) null else animatedProgress,
                    color = fg,
                    trackColor = fg.copy(alpha = 0.22f),
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = label,
                color = fg,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Circular progress ring drawn inside a pill button. A non-null [progress] fills clockwise from
 * the top; null draws a spinning arc (indeterminate).
 */
@Composable
private fun InstallProgressRing(
    progress: Float?,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "installRing")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
        ),
        label = "installRingSpin",
    )
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.17f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth),
        )
        if (progress == null) {
            drawArc(
                color = color,
                startAngle = spin - 90f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
        } else {
            val sweep = 360f * progress.coerceIn(0f, 1f)
            if (sweep > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke,
                )
            }
            // Small centre dot echoes the tvOS pause/progress control.
            drawCircle(color = color, radius = size.minDimension * 0.11f)
        }
    }
}

@Composable
fun TvAppIconTile(
    app: AppEntry,
    size: Dp,
    cornerRadius: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    val language = LocalAppLanguage.current
    val palette = remember(app.id, language) { TvArtwork.paletteFor(app, language) }
    val shape = RoundedCornerShape(cornerRadius)
    val iconUrl = app.media.icon
    val context = LocalContext.current
    var imageLoaded by remember(iconUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.accentGlow.copy(alpha = 0.90f), palette.start, palette.end),
                ),
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (!imageLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.12f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.22f),
                            ),
                        ),
                    ),
            )
            Text(
                text = palette.monogram,
                color = Color.White,
                fontSize = (size.value * 0.34f).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1).sp,
            )
        }
        if (!iconUrl.isNullOrBlank()) {
            AsyncImage(
                model = remember(iconUrl) {
                    ImageRequest.Builder(context)
                        .data(iconUrl)
                        .size(256, 256)
                        .crossfade(100)
                        .build()
                },
                contentDescription = app.localizedName(language),
                contentScale = ContentScale.Crop,
                onSuccess = { imageLoaded = true },
                onError = { imageLoaded = false },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape),
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvEditorialCard(
    app: AppEntry,
    width: Dp? = 286.dp,
    subtitle: String? = null,
    badge: String? = null,
    badgeAccent: Color = Color(0xFFFF9F0A),
    onClick: () -> Unit,
    onFocused: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val language = LocalAppLanguage.current
    val palette = remember(app.id, language) { TvArtwork.paletteFor(app, language) }
    val cardBgBrush = remember(palette.start, palette.mid, palette.end) {
        Brush.linearGradient(colors = listOf(palette.start, palette.mid, palette.end))
    }
    val darkTheme = LocalIsDarkTheme.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) (if (darkTheme) 1.055f else 1.062f) else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
        label = "editorialCardScale",
    )
    val artShape = remember { RoundedCornerShape(16.dp) }

    Column(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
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
                    // Stable layer: elevation jumps on focus so the shadow animates on the GPU
                    // without recreating layout/modifier nodes or recomposing per frame.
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
                            BorderStroke(2.2.dp, TvColors.ArtworkFocusRing.copy(alpha = 0.88f))
                        } else {
                            BorderStroke(1.2.dp, Color.White.copy(alpha = 0.88f))
                        }
                    } else {
                        BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f))
                    },
                    shape = artShape,
                ),
        ) {
            val cardImageUrl = app.media.banner ?: app.media.tile ?: app.media.screenshots.firstOrNull()?.url
            val context = LocalContext.current
            var cardImageLoaded by remember(cardImageUrl) { mutableStateOf(false) }

            if (!cardImageLoaded) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 18.dp)
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    palette.accentGlow.copy(alpha = 0.50f),
                                    palette.accentGlow.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
            }
            if (!cardImageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = remember(cardImageUrl) {
                        ImageRequest.Builder(context)
                            .data(cardImageUrl)
                            .size(640, 360)
                            .crossfade(100)
                            .build()
                    },
                    contentDescription = app.localizedName(language),
                    contentScale = ContentScale.Crop,
                    onSuccess = { cardImageLoaded = true },
                    onError = { cardImageLoaded = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (cardImageLoaded) {
                                listOf(
                                    Color.Black.copy(alpha = 0.38f),
                                    Color.Black.copy(alpha = 0.14f),
                                    Color.Black.copy(alpha = 0.72f),
                                )
                            } else {
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.36f),
                                )
                            },
                        ),
                    ),
            )
            Text(
                text = palette.categoryLabel,
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 14.dp),
            )
            if (!badge.isNullOrBlank()) {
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
            // Quiet translucent compatibility badge
            if (!cardImageLoaded) {
                Text(
                    text = palette.monogram,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.5).sp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 18.dp, bottom = 14.dp),
                )
                app.localizedSecondaryName(language)?.let { en ->
                    Text(
                        text = en,
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 18.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TvAppIconTile(
                app = app,
                size = 38.dp,
                cornerRadius = 10.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = app.localizedName(language),
                    color = TvColors.OnSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle ?: palette.categoryLabel,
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
fun TvChartRow(
    rank: Int,
    app: AppEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val language = LocalAppLanguage.current
    val palette = remember(app.id, language) { TvArtwork.paletteFor(app, language) }
    val darkTheme = LocalIsDarkTheme.current
    var focused by remember { mutableStateOf(false) }
    val rowShape = RoundedCornerShape(16.dp)
    val scale by animateFloatAsState(
        targetValue = if (focused) (if (darkTheme) 1.03f else 1.045f) else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chartRowScale",
    )

    Row(
        modifier = modifier
            .width(390.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .tvLightFocusHalo(
                focused = focused,
                cornerRadius = 16.dp,
                ringColor = TvColors.SolidFocusBg,
                enabled = !darkTheme,
                gap = 3.dp,
                strokeWidth = 3.dp,
            )
            .tvGlassPlate(
                shape = rowShape,
                ambientTint = Color.White,
                baseColor = TvColors.GlassCardBase,
                baseAlpha = TvColors.GlassCardAlpha,
                tintStrength = 0f,
                focused = focused,
                borderWidth = 0.75.dp,
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "$rank",
            color = if (focused) TvColors.OnSurface else TvColors.OnSurfaceMuted,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(24.dp),
        )
        TvAppIconTile(
            app = app,
            size = 54.dp,
            cornerRadius = 13.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = app.localizedName(language),
                color = TvColors.OnSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = palette.categoryLabel,
                color = TvColors.OnSurfaceSecondary,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .then(
                    when {
                        focused -> Modifier
                            .clip(RoundedCornerShape(50))
                            .background(TvColors.SolidFocusBg)
                        !darkTheme -> Modifier.tvGlassPlate(
                            shape = RoundedCornerShape(50),
                            ambientTint = palette.accentGlow,
                            baseColor = TvColors.GlassBackBase,
                            baseAlpha = TvColors.GlassBackAlpha,
                            tintStrength = 0.14f,
                            borderWidth = 0.85.dp,
                        )
                        else -> Modifier
                            .clip(RoundedCornerShape(50))
                            .background(TvColors.ChipFill)
                    },
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(
                text = LocalAppStrings.current.getButton,
                color = if (focused) TvColors.SolidFocusInk else TvColors.ChipInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun TvIconShelfCard(
    app: AppEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val language = LocalAppLanguage.current
    val palette = remember(app.id, language) { TvArtwork.paletteFor(app, language) }
    val darkTheme = LocalIsDarkTheme.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) (if (darkTheme) 1.07f else 1.085f) else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "iconShelfScale",
    )
    val iconShape = remember { RoundedCornerShape(26.dp) }

    Column(
        modifier = modifier
            .width(136.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    val elevationPx = if (focused) (if (darkTheme) 16.dp else 22.dp).toPx() else 0f
                    if (elevationPx > 0.5f) {
                        shadowElevation = elevationPx
                        shape = iconShape
                        ambientShadowColor = Color.Black
                        spotShadowColor = Color.Black
                    } else {
                        shadowElevation = 0f
                    }
                }
                .tvLightFocusHalo(
                    focused = focused,
                    cornerRadius = 26.dp,
                    ringColor = TvColors.SolidFocusBg,
                    enabled = !darkTheme,
                    gap = 3.dp,
                    strokeWidth = 3.dp,
                )
                .border(
                    width = if (focused) (if (darkTheme) 2.dp else 1.5.dp) else 0.dp,
                    color = if (focused) {
                        if (darkTheme) TvColors.ArtworkFocusRing.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.88f)
                    } else {
                        Color.Transparent
                    },
                    shape = iconShape,
                ),
        ) {
            TvAppIconTile(app = app, size = 136.dp, cornerRadius = 26.dp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = app.localizedName(language),
                color = TvColors.OnSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = palette.categoryLabel,
                color = TvColors.OnSurfaceMuted,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun TvSectionTitle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 56.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            color = TvColors.OnSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = TvColors.OnSurfaceMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
    }
}
@Composable
fun TvBackButton(
    onClick: () -> Unit,
    ambientTint: Color = Color(0xFF0A84FF),
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "backBtnScale",
    )
    val contentColor by animateColorAsState(
        targetValue = if (focused) TvColors.SolidFocusInk else TvColors.OnSurface,
        animationSpec = tween(durationMillis = 150),
        label = "backBtnContent",
    )

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (focused) {
                    Modifier
                        .shadow(12.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.45f))
                        .clip(RoundedCornerShape(50))
                        .background(TvColors.SolidFocusBg)
                } else {
                    Modifier.tvGlassPlate(
                        shape = RoundedCornerShape(50),
                        ambientTint = ambientTint,
                        baseColor = TvColors.GlassBackBase,
                        baseAlpha = TvColors.GlassBackAlpha,
                        tintStrength = 0.14f,
                        borderWidth = 0.85.dp,
                    )
                },
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(modifier = Modifier.size(14.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.64f, size.height * 0.18f)
                lineTo(size.width * 0.30f, size.height * 0.50f)
                lineTo(size.width * 0.64f, size.height * 0.82f)
            }
            drawPath(
                path = path,
                color = contentColor,
                style = Stroke(
                    width = 2.1.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
        Text(
            text = LocalAppStrings.current.back,
            color = contentColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}