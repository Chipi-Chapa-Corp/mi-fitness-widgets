package dev.kitkat.s5widgets

import android.graphics.Bitmap
import android.graphics.Color
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.PaletteId
import dev.kitkat.s5widgets.model.PaletteResolver
import dev.kitkat.s5widgets.model.ThemeMode
import dev.kitkat.s5widgets.render.FloatingRouteRenderer
import dev.kitkat.s5widgets.render.FloatingSleepRenderer
import dev.kitkat.s5widgets.render.Glyphs
import dev.kitkat.s5widgets.render.NotchedCalendarRenderer
import dev.kitkat.s5widgets.render.SunburstDialRenderer
import org.junit.Assert.assertEquals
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
        assertEquals("29:38", Glyphs.formatDuration(29 * 60 + 38))
        assertEquals("1:05:09", Glyphs.formatDuration(3600 + 309))
    }

    @Test
    fun allFourWidgetsRenderCleanTransparentBitmaps() {
        val context = RuntimeEnvironment.getApplication()
        val snap = HealthSnapshot.sample(LocalDate.of(2026, 12, 22))
        val light = PaletteResolver.resolve(context, PaletteId.SAGE, ThemeMode.LIGHT)
        val dark = PaletteResolver.resolve(context, PaletteId.SAGE, ThemeMode.DARK)

        val dial = SunburstDialRenderer.render(600, 600, snap, light)
        val route = FloatingRouteRenderer.render(600, 560, snap, light)
        val sleep = FloatingSleepRenderer.render(800, 480, snap, dark)
        val cal = NotchedCalendarRenderer.render(920, 730, snap, 10_000L, dark)

        assertTrue("Dial top-left corner must be transparent", Color.alpha(dial.getPixel(4, 4)) == 0)
        assertTrue("Dial center must be solid matte", Color.alpha(dial.getPixel(300, 300)) == 255)
        assertTrue("Route top-left must be transparent", Color.alpha(route.getPixel(4, 4)) == 0)
        assertTrue("Sleep top-right must be transparent", Color.alpha(sleep.getPixel(795, 4)) == 0)
        assertTrue("Calendar top-left concave gap pixel must be transparent", Color.alpha(cal.getPixel(382, 57)) == 0)
        assertTrue("Calendar bottom gap under pill must be transparent", Color.alpha(cal.getPixel(150, 127)) == 0)
        assertTrue("Calendar body pixel must be opaque", Color.alpha(cal.getPixel(460, 365)) == 255)

        val sandLight = PaletteResolver.resolve(context, PaletteId.SAND, ThemeMode.LIGHT)
        val cobaltDark = PaletteResolver.resolve(context, PaletteId.COBALT, ThemeMode.DARK)
        val calSand = NotchedCalendarRenderer.render(920, 730, snap, 10_000L, sandLight)
        val dialCobalt = SunburstDialRenderer.render(600, 600, snap, cobaltDark)

        val outDir = File(System.getProperty("user.dir"), "build/rendered_widgets")
        outDir.mkdirs()
        save(dial, File(outDir, "dial_light.png"))
        save(route, File(outDir, "route_light.png"))
        save(sleep, File(outDir, "sleep_dark.png"))
        save(cal, File(outDir, "cal_dark.png"))
        save(calSand, File(outDir, "cal_sand_light.png"))
        save(dialCobalt, File(outDir, "dial_cobalt_dark.png"))
    }

    private fun save(bmp: Bitmap, file: File) {
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
