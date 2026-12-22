package dev.kitkat.s5widgets.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kitkat.s5widgets.model.PaletteResolver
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

class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setResult(Activity.RESULT_CANCELED)
        val manager = AppWidgetManager.getInstance(this)
        val providerClass = manager.getAppWidgetInfo(appWidgetId)?.provider?.className
        val kind = when (providerClass) {
            FloatingRouteWidget::class.java.name -> WidgetKind.ROUTE
            FloatingSleepWidget::class.java.name -> WidgetKind.SLEEP
            NotchedCalendarWidget::class.java.name -> WidgetKind.CALENDAR
            else -> WidgetKind.DIAL
        }

        val prefs = WidgetPrefs(this)
        val snapshot = WidgetUpdateHelper.resolveSnapshot(this)

        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(this)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(this)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }

            var selectedPalette by remember { mutableStateOf(prefs.getWidgetPalette(appWidgetId)) }
            var selectedTheme by remember { mutableStateOf(prefs.getWidgetTheme(appWidgetId)) }

            val effectivePalette = selectedPalette ?: prefs.getKindPalette(kind) ?: prefs.globalPalette
            val effectiveTheme = selectedTheme ?: prefs.getKindTheme(kind) ?: prefs.globalTheme
            val resolved = remember(effectivePalette, effectiveTheme) {
                PaletteResolver.resolve(this, effectivePalette, effectiveTheme)
            }
            val bitmap = remember(resolved) {
                when (kind) {
                    WidgetKind.DIAL -> SunburstDialRenderer.render(520, 520, snapshot, resolved)
                    WidgetKind.ROUTE -> FloatingRouteRenderer.render(540, 500, snapshot, resolved)
                    WidgetKind.SLEEP -> FloatingSleepRenderer.render(800, 480, snapshot, resolved)
                    WidgetKind.CALENDAR -> NotchedCalendarRenderer.render(920, 730, snapshot, prefs.dailyStepGoal, resolved)
                }
            }
            val backdrop = if (resolved.isDark) {
                Brush.linearGradient(listOf(Color(0xFF141C1B), Color(0xFF1A1B27)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFDCD5EB), Color(0xFFEBE2DC), Color(0xFFD2DFED)))
            }

            MaterialTheme(colorScheme = scheme) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .statusBarsPadding()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(28.dp))
                                .background(backdrop)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = kind.title,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SwatchRow(
                                        selected = selectedPalette,
                                        includeInherit = true,
                                        swatchSize = 32.dp,
                                        onSelect = { selectedPalette = it }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ThemeIconBar(
                                        selected = selectedTheme,
                                        includeInherit = true,
                                        onSelect = { selectedTheme = it }
                                    )
                                    Button(
                                        onClick = {
                                            prefs.setWidgetPalette(appWidgetId, selectedPalette)
                                            prefs.setWidgetTheme(appWidgetId, selectedTheme)
                                            WidgetUpdateHelper.updateSingleWidget(
                                                this@WidgetConfigActivity,
                                                manager,
                                                kind,
                                                appWidgetId,
                                                snapshot
                                            )
                                            val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                            setResult(Activity.RESULT_OK, result)
                                            finish()
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier.height(42.dp)
                                    ) {
                                        Text("Done", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
