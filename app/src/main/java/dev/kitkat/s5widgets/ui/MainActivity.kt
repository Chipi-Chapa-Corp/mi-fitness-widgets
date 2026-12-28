package dev.kitkat.s5widgets.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Sync
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.kitkat.s5widgets.data.HealthRepository
import dev.kitkat.s5widgets.data.SyncDiagnostics
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.PaletteId
import dev.kitkat.s5widgets.model.PaletteResolver
import dev.kitkat.s5widgets.model.ThemeMode
import dev.kitkat.s5widgets.model.WidgetKind
import dev.kitkat.s5widgets.model.WidgetPrefs
import dev.kitkat.s5widgets.render.FloatingRouteRenderer
import dev.kitkat.s5widgets.render.FloatingSleepRenderer
import dev.kitkat.s5widgets.render.NotchedCalendarRenderer
import dev.kitkat.s5widgets.render.SunburstDialRenderer
import dev.kitkat.s5widgets.widget.FloatingRouteWidget
import dev.kitkat.s5widgets.widget.FloatingSleepWidget
import dev.kitkat.s5widgets.widget.NotchedCalendarWidget
import dev.kitkat.s5widgets.widget.SunburstDialWidget
import dev.kitkat.s5widgets.widget.WidgetUpdateHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var permissionCallback: ((Set<String>) -> Unit)? = null

    private val requestPermissions = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        permissionCallback?.invoke(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WidgetUpdateHelper.schedulePeriodicSync(this)

        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(this)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(this)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = scheme) {
                MainScreen(
                    onRequestHealthPermissions = { perms, onDone ->
                        permissionCallback = onDone
                        requestPermissions.launch(perms)
                    }
                )
            }
        }
    }
}

@Composable
private fun MainScreen(
    onRequestHealthPermissions: (Set<String>, (Set<String>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = remember { WidgetPrefs(context) }
    val repo = remember { HealthRepository(context) }

    var globalTheme by remember { mutableStateOf(prefs.globalTheme) }
    var globalPalette by remember { mutableStateOf(prefs.globalPalette) }
    var dailyGoal by remember { mutableLongStateOf(prefs.dailyStepGoal) }
    var useSample by remember { mutableStateOf(prefs.useSamplePreview) }
    var revision by remember { mutableIntStateOf(0) }

    var hcAvailable by remember { mutableStateOf(repo.isAvailable()) }
    var hasPermissions by remember { mutableStateOf(false) }
    var hasBgPermission by remember { mutableStateOf(false) }
    var bgSupported by remember { mutableStateOf(repo.isBackgroundFeatureSupported()) }
    var batteryUnrestricted by remember { mutableStateOf(isBatteryUnrestricted(context)) }
    var diagnostics by remember { mutableStateOf(repo.loadDiagnostics()) }
    var setupExpanded by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf(WidgetUpdateHelper.resolveSnapshot(context)) }
    var syncing by remember { mutableStateOf(false) }

    fun triggerSync() {
        if (syncing) return
        scope.launch {
            syncing = true
            hcAvailable = repo.isAvailable()
            bgSupported = repo.isBackgroundFeatureSupported()
            batteryUnrestricted = isBatteryUnrestricted(context)
            val ok = withContext(Dispatchers.IO) { runCatching { repo.hasCorePermissions() }.getOrDefault(false) }
            val bg = withContext(Dispatchers.IO) { runCatching { repo.hasBackgroundPermission() }.getOrDefault(false) }
            hasPermissions = ok
            hasBgPermission = bg
            if (ok && !useSample) {
                val fresh = withContext(Dispatchers.IO) {
                    runCatching { repo.refreshFromHealthConnect(isBackground = false) }.getOrNull()
                }
                if (fresh != null) {
                    snapshot = fresh
                    WidgetUpdateHelper.updateAllWidgets(context, fresh)
                }
                WidgetUpdateHelper.schedulePeriodicSync(context)
            } else {
                snapshot = WidgetUpdateHelper.resolveSnapshot(context)
                WidgetUpdateHelper.updateAllWidgets(context, snapshot)
            }
            diagnostics = repo.loadDiagnostics()
            syncing = false
            revision++
        }
    }

    LaunchedEffect(Unit) {
        triggerSync()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                triggerSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val allReady = hasPermissions && hasBgPermission && batteryUnrestricted
    val showSetupChecklist = !allReady || setupExpanded

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "S5",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusDotPill(
                        connected = allReady,
                        onClick = { setupExpanded = !setupExpanded }
                    )
                    IconCircleButton(
                        icon = Icons.Rounded.Visibility,
                        active = useSample,
                        onClick = {
                            useSample = !useSample
                            prefs.useSamplePreview = useSample
                            snapshot = WidgetUpdateHelper.resolveSnapshot(context)
                            WidgetUpdateHelper.updateAllWidgets(context, snapshot)
                            revision++
                        }
                    )
                    IconCircleButton(
                        icon = Icons.Rounded.Refresh,
                        active = syncing,
                        onClick = { if (!syncing) triggerSync() }
                    )
                }
            }

            if (showSetupChecklist) {
                SetupChecklistCard(
                    hasData = !snapshot.isSample,
                    hcAvailable = hcAvailable,
                    hasPermissions = hasPermissions,
                    bgSupported = bgSupported,
                    hasBgPermission = hasBgPermission,
                    diagnostics = diagnostics,
                    batteryUnrestricted = batteryUnrestricted,
                    onMiFitness = { openMiFitness(context) },
                    onHealthConnect = {
                        if (!hcAvailable) {
                            openHealthConnectPlayStore(context)
                        } else {
                            val req = repo.coreRequestPermissions() + repo.backgroundRequestPermissions()
                            onRequestHealthPermissions(req) { granted ->
                                if (!granted.containsAll(HealthRepository.REQUIRED_PERMISSIONS)) {
                                    openHealthConnectSettings(context)
                                }
                                triggerSync()
                            }
                        }
                    },
                    onBackgroundAccess = {
                        val bgPerms = repo.backgroundRequestPermissions()
                        if (bgPerms.isEmpty()) {
                            openHealthConnectSettings(context)
                        } else {
                            onRequestHealthPermissions(bgPerms) { granted ->
                                if (!granted.contains(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND)) {
                                    openHealthConnectSettings(context)
                                }
                                triggerSync()
                            }
                        }
                    },
                    onBattery = { openAppBatterySettings(context) }
                )
            }

            GlobalControlsCard(
                theme = globalTheme,
                palette = globalPalette,
                dailyGoal = dailyGoal,
                onThemeChange = {
                    globalTheme = it
                    prefs.globalTheme = it
                    WidgetUpdateHelper.updateAllWidgets(context, snapshot)
                    revision++
                },
                onPaletteChange = {
                    globalPalette = it
                    prefs.globalPalette = it
                    WidgetUpdateHelper.updateAllWidgets(context, snapshot)
                    revision++
                },
                onGoalChange = {
                    dailyGoal = it
                    prefs.dailyStepGoal = it
                    WidgetUpdateHelper.updateAllWidgets(context, snapshot)
                    revision++
                }
            )

            for (kind in WidgetKind.entries) {
                WidgetShowcaseCard(
                    kind = kind,
                    snapshot = snapshot,
                    dailyGoal = dailyGoal,
                    prefs = prefs,
                    revision = revision,
                    onStyleChanged = {
                        WidgetUpdateHelper.updateAllWidgets(context, snapshot)
                        revision++
                    },
                    onPin = { pinWidget(context, kind) }
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatusDotPill(
    connected: Boolean,
    onClick: () -> Unit
) {
    val dotColor = if (connected) Color(0xFF4CA67D) else Color(0xFFD99B52)
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Text(
            text = if (connected) "Live" else "Setup",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
internal fun IconCircleButton(
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    size: Dp = 38.dp
) {
    val bg = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun SetupChecklistCard(
    hasData: Boolean,
    hcAvailable: Boolean,
    hasPermissions: Boolean,
    bgSupported: Boolean,
    hasBgPermission: Boolean,
    diagnostics: SyncDiagnostics,
    batteryUnrestricted: Boolean,
    onMiFitness: () -> Unit,
    onHealthConnect: () -> Unit,
    onBackgroundAccess: () -> Unit,
    onBattery: () -> Unit
) {
    val bgMeta = when {
        !hasBgPermission -> "Required for background widget sync"
        diagnostics.lastBgSyncAtMillis > 0L && diagnostics.lastBgSyncOk -> {
            val minsAgo = ((System.currentTimeMillis() - diagnostics.lastBgSyncAtMillis) / 60_000L).coerceAtLeast(0L)
            if (minsAgo < 1L) "Synced just now" else "Synced ${minsAgo}m ago"
        }
        diagnostics.lastBgSyncError != null -> diagnostics.lastBgSyncError
        else -> "Every 15 min · active"
    }
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SetupActionRow(
                icon = Icons.Rounded.Watch,
                title = "Mi Fitness",
                meta = "Health Connect",
                done = hasData,
                external = true,
                onClick = onMiFitness
            )
            SetupActionRow(
                icon = Icons.Rounded.MonitorHeart,
                title = "Health Connect",
                meta = if (hcAvailable) "Steps · Sleep · GPS" else "Install",
                done = hasPermissions,
                external = false,
                onClick = onHealthConnect
            )
            if (hcAvailable && bgSupported) {
                SetupActionRow(
                    icon = Icons.Rounded.Sync,
                    title = "Background sync",
                    meta = bgMeta,
                    done = hasBgPermission,
                    external = false,
                    onClick = onBackgroundAccess
                )
            }
            SetupActionRow(
                icon = Icons.Rounded.Bolt,
                title = "Battery",
                meta = "Unrestricted",
                done = batteryUnrestricted,
                external = false,
                onClick = onBattery
            )
        }
    }
}

@Composable
private fun SetupActionRow(
    icon: ImageVector,
    title: String,
    meta: String,
    done: Boolean,
    external: Boolean,
    onClick: () -> Unit
) {
    val iconBg = if (done) Color(0xFF3B725A) else MaterialTheme.colorScheme.surfaceContainerHighest
    val iconTint = if (done) Color.White else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(34.dp).clip(CircleShape).background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (done) Icons.Rounded.Check else icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = meta,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = if (external) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun GlobalControlsCard(
    theme: ThemeMode,
    palette: PaletteId,
    dailyGoal: Long,
    onThemeChange: (ThemeMode) -> Unit,
    onPaletteChange: (PaletteId) -> Unit,
    onGoalChange: (Long) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SwatchRow(
                    selected = palette,
                    includeInherit = false,
                    swatchSize = 32.dp,
                    onSelect = { if (it != null) onPaletteChange(it) }
                )
                ThemeIconBar(
                    selected = theme,
                    includeInherit = false,
                    onSelect = { if (it != null) onThemeChange(it) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(2.dp))
                listOf(6_000L, 8_000L, 10_000L, 12_000L, 15_000L).forEach { g ->
                    GoalPill(
                        label = "${g / 1000}k",
                        selected = dailyGoal == g,
                        onClick = { onGoalChange(g) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

@Composable
private fun WidgetShowcaseCard(
    kind: WidgetKind,
    snapshot: HealthSnapshot,
    dailyGoal: Long,
    prefs: WidgetPrefs,
    revision: Int,
    onStyleChanged: () -> Unit,
    onPin: () -> Unit
) {
    val context = LocalContext.current
    var kindPalette by remember(revision) { mutableStateOf(prefs.getKindPalette(kind)) }
    var kindTheme by remember(revision) { mutableStateOf(prefs.getKindTheme(kind)) }

    val resolvedColors = remember(kind, kindPalette, kindTheme, revision) {
        prefs.resolveFor(context, kind)
    }

    val previewBitmap = remember(kind, snapshot, dailyGoal, resolvedColors) {
        when (kind) {
            WidgetKind.DIAL -> SunburstDialRenderer.render(520, 520, snapshot, resolvedColors)
            WidgetKind.ROUTE -> FloatingRouteRenderer.render(540, 500, snapshot, resolvedColors)
            WidgetKind.SLEEP -> FloatingSleepRenderer.render(800, 480, snapshot, resolvedColors)
            WidgetKind.CALENDAR -> NotchedCalendarRenderer.render(920, 730, snapshot, dailyGoal, resolvedColors)
        }
    }

    val backdrop = if (resolvedColors.isDark) {
        Brush.linearGradient(listOf(Color(0xFF141C1B), Color(0xFF1A1B27)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFDCD5EB), Color(0xFFEBE2DC), Color(0xFFD2DFED)))
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(
                        when (kind) {
                            WidgetKind.DIAL, WidgetKind.ROUTE -> 220.dp
                            WidgetKind.SLEEP -> 200.dp
                            WidgetKind.CALENDAR -> 266.dp
                        }
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .background(backdrop)
                    .padding(14.dp)
            ) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = kind.title,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SwatchRow(
                    selected = kindPalette,
                    includeInherit = true,
                    swatchSize = 23.dp,
                    spacing = 6.dp,
                    onSelect = {
                        kindPalette = it
                        prefs.setKindPalette(kind, it)
                        onStyleChanged()
                    }
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThemeIconBar(
                        selected = kindTheme,
                        includeInherit = true,
                        onSelect = {
                            kindTheme = it
                            prefs.setKindTheme(kind, it)
                            onStyleChanged()
                        }
                    )
                    IconCircleButton(
                        icon = Icons.Rounded.Add,
                        active = true,
                        onClick = onPin,
                        size = 32.dp
                    )
                }
            }
        }
    }
}

@Composable
internal fun SwatchRow(
    selected: PaletteId?,
    includeInherit: Boolean,
    swatchSize: Dp,
    spacing: Dp = 8.dp,
    onSelect: (PaletteId?) -> Unit
) {
    val context = LocalContext.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (includeInherit) {
            val active = selected == null
            Box(
                modifier = Modifier
                    .size(swatchSize)
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .clickable { onSelect(null) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(swatchSize * 0.56f)
                )
            }
        }

        PaletteId.entries.forEach { p ->
            val (c1, c2) = remember(p) { PaletteResolver.previewSwatches(context, p) }
            val active = selected == p
            Box(
                modifier = Modifier
                    .size(swatchSize)
                    .clip(CircleShape)
                    .clickable { onSelect(p) },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = Color(c1),
                        startAngle = 135f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height)
                    )
                    drawArc(
                        color = Color(c2),
                        startAngle = 315f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height)
                    )
                }
                when {
                    active -> {
                        Box(
                            modifier = Modifier
                                .size(swatchSize * 0.56f)
                                .clip(CircleShape)
                                .background(Color(0xCC121418)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(swatchSize * 0.38f)
                            )
                        }
                    }
                    p == PaletteId.DYNAMIC -> {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(swatchSize * 0.48f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ThemeIconBar(
    selected: ThemeMode?,
    includeInherit: Boolean,
    onSelect: (ThemeMode?) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (includeInherit) {
            ThemeIconSegment(
                icon = Icons.Rounded.Link,
                selected = selected == null,
                onClick = { onSelect(null) }
            )
        }
        ThemeIconSegment(
            icon = Icons.Rounded.Contrast,
            selected = selected == ThemeMode.SYSTEM,
            onClick = { onSelect(ThemeMode.SYSTEM) }
        )
        ThemeIconSegment(
            icon = Icons.Rounded.LightMode,
            selected = selected == ThemeMode.LIGHT,
            onClick = { onSelect(ThemeMode.LIGHT) }
        )
        ThemeIconSegment(
            icon = Icons.Rounded.DarkMode,
            selected = selected == ThemeMode.DARK,
            onClick = { onSelect(ThemeMode.DARK) }
        )
    }
}

@Composable
private fun ThemeIconSegment(
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
    }
}

private fun isBatteryUnrestricted(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun openAppBatterySettings(context: Context) {
    if (!isBatteryUnrestricted(context)) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(direct) }.isSuccess
        if (opened) return
    }
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun openHealthConnectSettings(context: Context) {
    val hcIntent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { context.startActivity(hcIntent) }.isSuccess
    if (!opened) {
        Toast.makeText(context, "Settings → Health Connect → S5 Widgets", Toast.LENGTH_LONG).show()
    }
}

private fun pinWidget(context: Context, kind: WidgetKind) {
    val manager = AppWidgetManager.getInstance(context)
    val cls = when (kind) {
        WidgetKind.DIAL -> SunburstDialWidget::class.java
        WidgetKind.ROUTE -> FloatingRouteWidget::class.java
        WidgetKind.SLEEP -> FloatingSleepWidget::class.java
        WidgetKind.CALENDAR -> NotchedCalendarWidget::class.java
    }
    val provider = ComponentName(context, cls)
    if (manager.isRequestPinAppWidgetSupported) {
        manager.requestPinAppWidget(provider, null, null)
    } else {
        Toast.makeText(context, "Long-press Home → Widgets → S5", Toast.LENGTH_LONG).show()
    }
}

private fun openMiFitness(context: Context) {
    val launch = WidgetUpdateHelper.findMiFitnessIntent(context)
    if (launch != null) {
        context.startActivity(launch)
    } else {
        Toast.makeText(context, "Mi Fitness not found", Toast.LENGTH_SHORT).show()
    }
}

private fun openHealthConnectPlayStore(context: Context) {
    val uri = Uri.parse("market://details?id=com.google.android.apps.healthdata")
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Settings → Health Connect", Toast.LENGTH_LONG).show()
    }
}
