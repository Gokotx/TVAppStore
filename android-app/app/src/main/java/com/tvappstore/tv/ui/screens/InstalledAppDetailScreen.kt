package com.tvappstore.tv.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Text
import com.tvappstore.tv.TvAppStoreApp
import com.tvappstore.tv.install.InstalledPackageRecord
import com.tvappstore.tv.ui.components.TvActionPillButton
import com.tvappstore.tv.ui.components.TvBackButton
import com.tvappstore.tv.ui.components.tvGlassPlate
import com.tvappstore.tv.ui.i18n.LocalAppStrings
import com.tvappstore.tv.ui.theme.TvColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Detail page for an installed app that is not part of the catalog. Shows only local,
 * verified package-manager data; update checks are intentionally unavailable.
 */
@Composable
fun InstalledAppDetailScreen(
    packageName: String,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val tvApplication = remember(context) { context.applicationContext as? TvAppStoreApp }
    val installManager = tvApplication?.installManager
    val installController = tvApplication?.installController
    val lifecycleOwner = LocalLifecycleOwner.current

    var refreshTick by remember { mutableIntStateOf(0) }
    var record by remember { mutableStateOf<InstalledPackageRecord?>(null) }
    var icon by remember { mutableStateOf<ImageBitmap?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var hadRecord by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refreshTick, packageName, installManager) {
        val manager = installManager ?: return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            val rec = manager.getInstalledPackageRecord(packageName)
            val bitmap = if (rec != null) {
                runCatching {
                    manager.getInstalledAppIcon(packageName)
                        ?.toBitmap(192, 192, Bitmap.Config.ARGB_8888)
                        ?.asImageBitmap()
                }.getOrNull()
            } else {
                null
            }
            rec to bitmap
        }
        record = result.first
        icon = result.second
        loaded = true
        if (result.first != null) {
            hadRecord = true
        } else if (hadRecord) {
            // The app was uninstalled while this page was in the background.
            onBack()
        }
    }

    val accent = Color(0xFF9AA2B4)
    val ambientStart = Color(0xFF2E3138)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
    ) {
        // Ambient glow matching the catalog detail page's neutral dark palette.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.30f),
                            ambientStart.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        val rec = record
        if (loaded && rec != null) {
            val displayLabel = rec.label?.takeIf { it.isNotBlank() } ?: rec.packageName
            val versionText = installedVersionText(rec.versionName, rec.versionCode, strings)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 56.dp),
            ) {
                item(key = "installed_detail_topbar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 56.dp, vertical = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TvBackButton(
                            onClick = onBack,
                            ambientTint = accent,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = strings.installedLocalLabel,
                            color = TvColors.OnSurfaceMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                item(key = "installed_detail_hero") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 56.dp)
                            .padding(top = 8.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(44.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                                Text(
                                    text = strings.installedLocalLabel,
                                    color = TvColors.OnSurfaceSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = displayLabel,
                                color = TvColors.OnSurface,
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.8).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = rec.packageName,
                                color = TvColors.OnSurfaceMuted,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = strings.installedLocalDetailHint,
                                color = TvColors.OnSurfaceSecondary,
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TvActionPillButton(
                                        label = strings.actionOpen,
                                        primary = true,
                                        ambientTint = accent,
                                        onClick = {
                                            actionMessage = null
                                            val opened = installController?.openApp(packageName) ?: false
                                            if (!opened) actionMessage = strings.installOpenFailed
                                        },
                                    )
                                    TvActionPillButton(
                                        label = strings.actionUninstall,
                                        primary = false,
                                        ambientTint = accent,
                                        onClick = {
                                            actionMessage = null
                                            if (installController != null) {
                                                installController.uninstallApp(packageName)
                                            } else {
                                                runCatching {
                                                    val intent = installManager?.createUninstallIntent(packageName)
                                                        ?: return@runCatching
                                                    context.startActivity(intent)
                                                }
                                            }
                                        },
                                    )
                                }
                                if (actionMessage != null) {
                                    Text(
                                        text = actionMessage.orEmpty(),
                                        color = TvColors.CompatWarn,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 560.dp),
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.shadow(
                                elevation = 28.dp,
                                shape = RoundedCornerShape(36.dp),
                                ambientColor = accent,
                                spotColor = accent,
                            ),
                        ) {
                            InstalledIconTile(
                                icon = icon,
                                label = displayLabel,
                                size = 176.dp,
                                cornerRadius = 36.dp,
                            )
                        }
                    }
                }

                item(key = "installed_detail_info") {
                    Column(
                        modifier = Modifier.padding(horizontal = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = strings.infoTitle,
                            color = TvColors.OnSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvGlassPlate(
                                    shape = RoundedCornerShape(18.dp),
                                    ambientTint = accent,
                                    baseColor = TvColors.GlassCardBase,
                                    baseAlpha = TvColors.GlassCardAlpha,
                                    tintStrength = 0.08f,
                                    borderWidth = 0.75.dp,
                                )
                                .padding(horizontal = 22.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LocalInfoRow(strings.installedVersionLabel, versionText)
                            LocalInfoRow(strings.installedVersionCodeLabel, rec.versionCode.toString())
                            LocalInfoRow(strings.infoPackage, rec.packageName)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = TvColors.OnSurfaceMuted,
            fontSize = 13.sp,
            modifier = Modifier.width(150.dp),
        )
        Text(
            text = value,
            color = TvColors.OnSurface,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
