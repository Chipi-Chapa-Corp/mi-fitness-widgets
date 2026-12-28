package dev.kitkat.s5widgets

import android.graphics.Bitmap
import android.graphics.Color
import android.widget.FrameLayout
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.PaletteId
import dev.kitkat.s5widgets.model.PaletteResolver
import dev.kitkat.s5widgets.model.ThemeMode
import dev.kitkat.s5widgets.render.FloatingRouteRenderer
import dev.kitkat.s5widgets.render.FloatingSleepRenderer
import dev.kitkat.s5widgets.render.Glyphs
import dev.kitkat.s5widgets.render.NotchedCalendarRenderer
import dev.kitkat.s5widgets.render.SunburstDialRenderer
import dev.kitkat.s5widgets.widget.WidgetUpdateHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetRenderTest {

    @Test
    fun formattingHelpersAreClean() {
        assertEquals("8 420", Glyphs.formatSteps(8420))
        assertEquals("10 000", Glyphs.formatSteps(10000))
        assertEquals("7h 34m", Glyphs.formatSleepMinutes(454))
        assertEquals("18m", Glyphs.formatSleepCompact(18))
        assertEquals("2h", Glyphs.formatSleepCompact(120))
        assertEquals("1h 42m", Glyphs.formatSleepCompact(102))
        assertEquals("23:30", Glyphs.formatHourClock(-0.5f))
        assertEquals("07:15", Glyphs.formatHourClock(7.25f))
        assertEquals("29:38", Glyphs.formatDuration(29 * 60 + 38))
        assertEquals("1:05:09", Glyphs.formatDuration(3600 + 309))
    }

    @Test
    fun calendarRemoteViewsInflatesCleanlyAndResolvesDaySelection() {
        val context = RuntimeEnvironment.getApplication()
        val today = LocalDate.of(2026, 12, 22)
        val snap = HealthSnapshot.sample(today)
        val dark = PaletteResolver.resolve(context, PaletteId.SAGE, ThemeMode.DARK)

        val pastDate = LocalDate.of(2026, 12, 14)
        val earDate = snap.previousEarDays.first().date
        val futureDate = LocalDate.of(2026, 12, 28)

        assertEquals(pastDate, NotchedCalendarRenderer.resolveSelectedDay(snap, pastDate)?.date)
        assertEquals(earDate, NotchedCalendarRenderer.resolveSelectedDay(snap, earDate)?.date)
        assertNull(NotchedCalendarRenderer.resolveSelectedDay(snap, today))
        assertNull(NotchedCalendarRenderer.resolveSelectedDay(snap, futureDate))

        val bmpToday = NotchedCalendarRenderer.render(920, 730, snap, 10_000L, dark, null)
        val bmpPast = NotchedCalendarRenderer.render(920, 730, snap, 10_000L, dark, pastDate)
        assertNotEquals(
            "Selecting a past day must visually change rendered calendar bitmap",
            bitmapChecksum(bmpToday),
            bitmapChecksum(bmpPast)
        )

        val remoteViews = WidgetUpdateHelper.buildCalendarRemoteViews(context, 42, snap, bmpToday)
        val inflated = remoteViews.apply(context, FrameLayout(context))
        assertNotNull(inflated.findViewById(R.id.cal_steps_pill))
        assertNotNull(inflated.findViewById(R.id.cal_ear_0))
        assertNotNull(inflated.findViewById(R.id.cal_c0_0))
        assertNotNull(inflated.findViewById(R.id.cal_c4_6))
    }

    @Test
    fun sleepStageColorsAreDistinctAcrossAllPalettes() {
        val context = RuntimeEnvironment.getApplication()
        fun rgbDist(a: Int, b: Int): Double {
            val dr = Color.red(a) - Color.red(b)
            val dg = Color.green(a) - Color.green(b)
            val db = Color.blue(a) - Color.blue(b)
            return kotlin.math.sqrt((dr * dr + dg * dg + db * db).toDouble())
        }
        for (palette in PaletteId.entries) {
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                val c = PaletteResolver.resolve(context, palette, mode)
                assertTrue(
                    "$palette/$mode: sleepLight and sleepRem must be visually distinct",
                    rgbDist(c.sleepLight, c.sleepRem) >= 45.0
                )
                assertTrue(
                    "$palette/$mode: sleepDeep and sleepLight must be visually distinct",
                    rgbDist(c.sleepDeep, c.sleepLight) >= 45.0
                )
                assertTrue(
                    "$palette/$mode: sleepAwake and sleepRem must be visually distinct",
                    rgbDist(c.sleepAwake, c.sleepRem) >= 70.0
                )
            }
        }
    }

    @Test
    fun allFourWidgetsRenderCleanTransparentBitmaps() {
        val context = RuntimeEnvironment.getApplication()
        val today = LocalDate.of(2026, 12, 22)
        val snap = HealthSnapshot.sample(today)
        val light = PaletteResolver.resolve(context, PaletteId.SAGE, ThemeMode.LIGHT)
        val dark = PaletteResolver.resolve(context, PaletteId.SAGE, ThemeMode.DARK)

        val dial = SunburstDialRenderer.render(600, 600, snap, light)
        val route = FloatingRouteRenderer.render(600, 560, snap, light)
        val sleepDark = FloatingSleepRenderer.render(800, 480, snap, dark)
        val sleepLight = FloatingSleepRenderer.render(800, 480, snap, light)
        val sleepNoStages = FloatingSleepRenderer.render(
            800,
            480,
            snap.copy(
                sleepNights = snap.sleepNights.map {
                    it.copy(deepMinutes = 0, remMinutes = 0, lightMinutes = 0, awakeMinutes = 0, stages = emptyList())
                }
            ),
            dark
        )
        val cal = NotchedCalendarRenderer.render(920, 730, snap, 10_000L, dark)
        val calSelected = NotchedCalendarRenderer.render(920, 730, snap, 10_000L, dark, LocalDate.of(2026, 12, 14))

        assertTrue("Dial top-left corner must be transparent", Color.alpha(dial.getPixel(4, 4)) == 0)
        assertTrue("Dial center must be solid matte", Color.alpha(dial.getPixel(300, 300)) == 255)
        assertTrue("Route top-left must be transparent", Color.alpha(route.getPixel(4, 4)) == 0)
        assertTrue("Sleep top-left corner outside pill must be transparent", Color.alpha(sleepDark.getPixel(2, 2)) == 0)
        assertTrue("Calendar top-left concave gap pixel must be transparent", Color.alpha(cal.getPixel(376, 55)) == 0)
        assertTrue("Calendar bottom gap under pill must be transparent", Color.alpha(cal.getPixel(150, 121)) == 0)
        assertTrue("Calendar body pixel must be opaque", Color.alpha(cal.getPixel(460, 365)) == 255)

        val sandLight = PaletteResolver.resolve(context, PaletteId.SAND, ThemeMode.LIGHT)
        val cobaltDark = PaletteResolver.resolve(context, PaletteId.COBALT, ThemeMode.DARK)
        val calSand = NotchedCalendarRenderer.render(920, 730, snap, 10_000L, sandLight)
        val dialCobalt = SunburstDialRenderer.render(600, 600, snap, cobaltDark)

        val outDir = File(System.getProperty("user.dir"), "build/rendered_widgets")
        outDir.mkdirs()
        save(dial, File(outDir, "dial_light.png"))
        save(route, File(outDir, "route_light.png"))
        save(sleepDark, File(outDir, "sleep_dark.png"))
        save(sleepLight, File(outDir, "sleep_light.png"))
        save(sleepNoStages, File(outDir, "sleep_nostages_dark.png"))
        save(cal, File(outDir, "cal_dark.png"))
        save(calSelected, File(outDir, "cal_selected_dark.png"))
        save(calSand, File(outDir, "cal_sand_light.png"))
        save(dialCobalt, File(outDir, "dial_cobalt_dark.png"))
    }

    private fun bitmapChecksum(bmp: Bitmap): Long {
        var acc = 0L
        for (y in 0 until bmp.height step 8) {
            for (x in 0 until bmp.width step 8) {
                acc = acc * 31L + bmp.getPixel(x, y).toLong()
            }
        }
        return acc
    }

    private fun save(bmp: Bitmap, file: File) {
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
