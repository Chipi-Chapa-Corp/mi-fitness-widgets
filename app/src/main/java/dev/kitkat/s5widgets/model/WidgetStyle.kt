package dev.kitkat.s5widgets.model

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.core.graphics.ColorUtils
import java.time.LocalDate

enum class WidgetKind(val key: String, val title: String) {
    DIAL("dial", "24h Rhythm"),
    ROUTE("route", "Last Route"),
    SLEEP("sleep", "Sleep Bars"),
    CALENDAR("calendar", "Steps Calendar")
}

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class PaletteId(val key: String, val label: String) {
    DYNAMIC("dynamic", "Material You"),
    SAGE("sage", "Sage"),
    MONO("mono", "Mono"),
    SAND("sand", "Sand"),
    COBALT("cobalt", "Cobalt");

    companion object {
        fun fromKey(key: String?): PaletteId = entries.firstOrNull { it.key == key } ?: DYNAMIC
    }
}

data class ResolvedColors(
    val isDark: Boolean,
    val surface: Int,
    val surfaceInverse: Int,
    val textPrimary: Int,
    val textOnInverse: Int,
    val textMuted: Int,
    val textFuture: Int,
    val stepAccent: Int,
    val stepOnAccent: Int,
    val stepMidBg: Int,
    val stepMidText: Int,
    val stepPrevBg: Int,
    val sleepAccent: Int,
    val sleepBarShort: Int,
    val sleepBarNow: Int,
    val sleepDeep: Int,
    val sleepLight: Int,
    val sleepRem: Int,
    val sleepAwake: Int,
    val guideLine: Int,
    val routeStroke: Int,
    val routeHalo: Int
)

object PaletteResolver {

    fun isDarkActive(context: Context, mode: ThemeMode): Boolean = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> {
            val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            mask == Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun resolve(context: Context, palette: PaletteId, mode: ThemeMode): ResolvedColors {
        val dark = isDarkActive(context, mode)
        if (palette == PaletteId.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return resolveDynamic(context, dark)
        }
        return when (palette) {
            PaletteId.DYNAMIC, PaletteId.SAGE -> resolveSage(dark)
            PaletteId.MONO -> resolveMono(dark)
            PaletteId.SAND -> resolveSand(dark)
            PaletteId.COBALT -> resolveCobalt(dark)
        }
    }

    private fun resolveDynamic(context: Context, dark: Boolean): ResolvedColors {
        val accent1Light = context.getColor(android.R.color.system_accent1_600)
        val accent1Dark = context.getColor(android.R.color.system_accent1_200)
        val accent2Light = context.getColor(android.R.color.system_accent2_500)
        val accent2Dark = context.getColor(android.R.color.system_accent2_200)
        val accent2DeepLight = context.getColor(android.R.color.system_accent2_700)
        val accent2DeepDark = context.getColor(android.R.color.system_accent2_500)
        val accent3Light = context.getColor(android.R.color.system_accent3_500)
        val accent3Dark = context.getColor(android.R.color.system_accent3_200)
        val neutralLight = context.getColor(android.R.color.system_neutral1_50)
        val neutralDark = context.getColor(android.R.color.system_neutral1_900)
        val neutralMidDark = context.getColor(android.R.color.system_neutral2_800)
        val neutralMidLight = context.getColor(android.R.color.system_accent1_100)

        return if (dark) {
            ResolvedColors(
                isDark = true,
                surface = neutralDark,
                surfaceInverse = neutralLight,
                textPrimary = Color.parseColor("#F4F6FA"),
                textOnInverse = neutralDark,
                textMuted = ColorUtils.setAlphaComponent(Color.WHITE, 140),
                textFuture = ColorUtils.setAlphaComponent(Color.WHITE, 96),
                stepAccent = accent1Dark,
                stepOnAccent = neutralDark,
                stepMidBg = neutralMidDark,
                stepMidText = Color.parseColor("#EEF3F0"),
                stepPrevBg = ColorUtils.setAlphaComponent(accent1Dark, 145),
                sleepAccent = accent2Dark,
                sleepBarShort = ColorUtils.setAlphaComponent(accent2Dark, 112),
                sleepBarNow = Color.parseColor("#EDF2FF"),
                sleepDeep = ColorUtils.blendARGB(Color.parseColor("#3E4FC4"), accent2DeepDark, 0.14f),
                sleepLight = ColorUtils.blendARGB(Color.parseColor("#7D92B8"), accent2Dark, 0.18f),
                sleepRem = ColorUtils.blendARGB(Color.parseColor("#54D6C4"), accent3Dark, 0.12f),
                sleepAwake = Color.parseColor("#EE945C"),
                guideLine = ColorUtils.setAlphaComponent(Color.WHITE, 34),
                routeStroke = Color.parseColor("#F4F6FA"),
                routeHalo = ColorUtils.setAlphaComponent(neutralDark, 175)
            )
        } else {
            ResolvedColors(
                isDark = false,
                surface = neutralLight,
                surfaceInverse = neutralDark,
                textPrimary = Color.parseColor("#16181E"),
                textOnInverse = neutralLight,
                textMuted = ColorUtils.setAlphaComponent(Color.parseColor("#16181E"), 138),
                textFuture = ColorUtils.setAlphaComponent(Color.parseColor("#16181E"), 92),
                stepAccent = accent1Light,
                stepOnAccent = Color.WHITE,
                stepMidBg = neutralMidLight,
                stepMidText = Color.parseColor("#14191F"),
                stepPrevBg = ColorUtils.setAlphaComponent(accent1Light, 128),
                sleepAccent = accent2Light,
                sleepBarShort = ColorUtils.setAlphaComponent(accent2Light, 112),
                sleepBarNow = accent2DeepLight,
                sleepDeep = ColorUtils.blendARGB(Color.parseColor("#2B3896"), accent2DeepLight, 0.14f),
                sleepLight = ColorUtils.blendARGB(Color.parseColor("#8CA3CC"), accent2Light, 0.18f),
                sleepRem = ColorUtils.blendARGB(Color.parseColor("#1D9E8E"), accent3Light, 0.12f),
                sleepAwake = Color.parseColor("#D96C34"),
                guideLine = ColorUtils.setAlphaComponent(Color.parseColor("#16181E"), 34),
                routeStroke = Color.parseColor("#16181E"),
                routeHalo = ColorUtils.setAlphaComponent(neutralLight, 200)
            )
        }
    }

    private fun resolveSage(dark: Boolean): ResolvedColors = if (dark) {
        ResolvedColors(
            isDark = true,
            surface = Color.parseColor("#17191E"),
            surfaceInverse = Color.parseColor("#F4F6FA"),
            textPrimary = Color.parseColor("#F4F6FA"),
            textOnInverse = Color.parseColor("#14171A"),
            textMuted = Color.parseColor("#8A909E"),
            textFuture = Color.parseColor("#5C616E"),
            stepAccent = Color.parseColor("#8FBEA5"),
            stepOnAccent = Color.parseColor("#0E1712"),
            stepMidBg = Color.parseColor("#2A3531"),
            stepMidText = Color.parseColor("#E8F2EC"),
            stepPrevBg = Color.parseColor("#526F61"),
            sleepAccent = Color.parseColor("#7D8FD4"),
            sleepBarShort = Color.parseColor("#444D73"),
            sleepBarNow = Color.parseColor("#DCE4FF"),
            sleepDeep = Color.parseColor("#3E4FC4"),
            sleepLight = Color.parseColor("#7D92B8"),
            sleepRem = Color.parseColor("#54D6C4"),
            sleepAwake = Color.parseColor("#EE945C"),
            guideLine = ColorUtils.setAlphaComponent(Color.WHITE, 46),
            routeStroke = Color.parseColor("#F4F6FA"),
            routeHalo = Color.parseColor("#99101218")
        )
    } else {
        ResolvedColors(
            isDark = false,
            surface = Color.parseColor("#F7F8FA"),
            surfaceInverse = Color.parseColor("#17191E"),
            textPrimary = Color.parseColor("#16181E"),
            textOnInverse = Color.parseColor("#F4F6FA"),
            textMuted = Color.parseColor("#787D8A"),
            textFuture = Color.parseColor("#A5AAB5"),
            stepAccent = Color.parseColor("#3B725A"),
            stepOnAccent = Color.WHITE,
            stepMidBg = Color.parseColor("#D7E6DF"),
            stepMidText = Color.parseColor("#152D22"),
            stepPrevBg = Color.parseColor("#7FA594"),
            sleepAccent = Color.parseColor("#5A6BA8"),
            sleepBarShort = Color.parseColor("#A7B2D6"),
            sleepBarNow = Color.parseColor("#2D3C78"),
            sleepDeep = Color.parseColor("#2B3896"),
            sleepLight = Color.parseColor("#8CA3CC"),
            sleepRem = Color.parseColor("#1D9E8E"),
            sleepAwake = Color.parseColor("#D96C34"),
            guideLine = ColorUtils.setAlphaComponent(Color.BLACK, 42),
            routeStroke = Color.parseColor("#181920"),
            routeHalo = Color.parseColor("#C8FFFFFF")
        )
    }

    private fun resolveMono(dark: Boolean): ResolvedColors = if (dark) {
        ResolvedColors(
            isDark = true,
            surface = Color.parseColor("#141416"),
            surfaceInverse = Color.parseColor("#F5F5F7"),
            textPrimary = Color.parseColor("#F5F5F7"),
            textOnInverse = Color.parseColor("#121214"),
            textMuted = Color.parseColor("#85858A"),
            textFuture = Color.parseColor("#525257"),
            stepAccent = Color.parseColor("#D6D6DC"),
            stepOnAccent = Color.parseColor("#111113"),
            stepMidBg = Color.parseColor("#2B2B30"),
            stepMidText = Color.parseColor("#ECECF0"),
            stepPrevBg = Color.parseColor("#6D6D73"),
            sleepAccent = Color.parseColor("#A0A0AA"),
            sleepBarShort = Color.parseColor("#4A4A52"),
            sleepBarNow = Color.parseColor("#FFFFFF"),
            sleepDeep = Color.parseColor("#60606A"),
            sleepLight = Color.parseColor("#9C9CA6"),
            sleepRem = Color.parseColor("#E4E4EC"),
            sleepAwake = Color.parseColor("#E08E5A"),
            guideLine = ColorUtils.setAlphaComponent(Color.WHITE, 46),
            routeStroke = Color.parseColor("#FFFFFF"),
            routeHalo = Color.parseColor("#990F0F12")
        )
    } else {
        ResolvedColors(
            isDark = false,
            surface = Color.parseColor("#F6F6F7"),
            surfaceInverse = Color.parseColor("#141416"),
            textPrimary = Color.parseColor("#141416"),
            textOnInverse = Color.parseColor("#F6F6F7"),
            textMuted = Color.parseColor("#76767C"),
            textFuture = Color.parseColor("#A6A6AC"),
            stepAccent = Color.parseColor("#26262B"),
            stepOnAccent = Color.WHITE,
            stepMidBg = Color.parseColor("#DFDFE4"),
            stepMidText = Color.parseColor("#18181B"),
            stepPrevBg = Color.parseColor("#7A7A82"),
            sleepAccent = Color.parseColor("#54545E"),
            sleepBarShort = Color.parseColor("#B0B0B8"),
            sleepBarNow = Color.parseColor("#18181C"),
            sleepDeep = Color.parseColor("#222228"),
            sleepLight = Color.parseColor("#7C7C86"),
            sleepRem = Color.parseColor("#4D5C70"),
            sleepAwake = Color.parseColor("#CC6A35"),
            guideLine = ColorUtils.setAlphaComponent(Color.BLACK, 42),
            routeStroke = Color.parseColor("#141416"),
            routeHalo = Color.parseColor("#CCFFFFFF")
        )
    }

    private fun resolveSand(dark: Boolean): ResolvedColors = if (dark) {
        ResolvedColors(
            isDark = true,
            surface = Color.parseColor("#1B1917"),
            surfaceInverse = Color.parseColor("#F5EFE6"),
            textPrimary = Color.parseColor("#F5EFE6"),
            textOnInverse = Color.parseColor("#1B1917"),
            textMuted = Color.parseColor("#9E9386"),
            textFuture = Color.parseColor("#686057"),
            stepAccent = Color.parseColor("#D99B72"),
            stepOnAccent = Color.parseColor("#1E1510"),
            stepMidBg = Color.parseColor("#352C25"),
            stepMidText = Color.parseColor("#F3E5D8"),
            stepPrevBg = Color.parseColor("#836049"),
            sleepAccent = Color.parseColor("#B59D84"),
            sleepBarShort = Color.parseColor("#5C5044"),
            sleepBarNow = Color.parseColor("#F0DFC8"),
            sleepDeep = Color.parseColor("#7A6352"),
            sleepLight = Color.parseColor("#BCA68E"),
            sleepRem = Color.parseColor("#92B8A6"),
            sleepAwake = Color.parseColor("#E68A5C"),
            guideLine = ColorUtils.setAlphaComponent(Color.WHITE, 46),
            routeStroke = Color.parseColor("#F5EFE6"),
            routeHalo = Color.parseColor("#99181512")
        )
    } else {
        ResolvedColors(
            isDark = false,
            surface = Color.parseColor("#F6F2EB"),
            surfaceInverse = Color.parseColor("#201D1A"),
            textPrimary = Color.parseColor("#201D1A"),
            textOnInverse = Color.parseColor("#F6F2EB"),
            textMuted = Color.parseColor("#80776C"),
            textFuture = Color.parseColor("#B1A89B"),
            stepAccent = Color.parseColor("#B55E3A"),
            stepOnAccent = Color.WHITE,
            stepMidBg = Color.parseColor("#E9D7CC"),
            stepMidText = Color.parseColor("#361C12"),
            stepPrevBg = Color.parseColor("#C78A70"),
            sleepAccent = Color.parseColor("#7D6955"),
            sleepBarShort = Color.parseColor("#C6B9AA"),
            sleepBarNow = Color.parseColor("#4D3E30"),
            sleepDeep = Color.parseColor("#4E3D2E"),
            sleepLight = Color.parseColor("#A38E78"),
            sleepRem = Color.parseColor("#4D8272"),
            sleepAwake = Color.parseColor("#D96236"),
            guideLine = ColorUtils.setAlphaComponent(Color.BLACK, 42),
            routeStroke = Color.parseColor("#201D1A"),
            routeHalo = Color.parseColor("#CCF6F2EB")
        )
    }

    private fun resolveCobalt(dark: Boolean): ResolvedColors = if (dark) {
        ResolvedColors(
            isDark = true,
            surface = Color.parseColor("#151821"),
            surfaceInverse = Color.parseColor("#F2F5FC"),
            textPrimary = Color.parseColor("#F2F5FC"),
            textOnInverse = Color.parseColor("#151821"),
            textMuted = Color.parseColor("#8892AA"),
            textFuture = Color.parseColor("#576075"),
            stepAccent = Color.parseColor("#7BA6F7"),
            stepOnAccent = Color.parseColor("#0D1524"),
            stepMidBg = Color.parseColor("#242D42"),
            stepMidText = Color.parseColor("#E3ECFF"),
            stepPrevBg = Color.parseColor("#4D699C"),
            sleepAccent = Color.parseColor("#9E8CE8"),
            sleepBarShort = Color.parseColor("#4F4775"),
            sleepBarNow = Color.parseColor("#DFD8FF"),
            sleepDeep = Color.parseColor("#4D3EC9"),
            sleepLight = Color.parseColor("#7B8CB5"),
            sleepRem = Color.parseColor("#52CEE8"),
            sleepAwake = Color.parseColor("#EE945C"),
            guideLine = ColorUtils.setAlphaComponent(Color.WHITE, 46),
            routeStroke = Color.parseColor("#F2F5FC"),
            routeHalo = Color.parseColor("#9911141E")
        )
    } else {
        ResolvedColors(
            isDark = false,
            surface = Color.parseColor("#F4F7FC"),
            surfaceInverse = Color.parseColor("#151821"),
            textPrimary = Color.parseColor("#151821"),
            textOnInverse = Color.parseColor("#F4F7FC"),
            textMuted = Color.parseColor("#727B91"),
            textFuture = Color.parseColor("#A3ABC0"),
            stepAccent = Color.parseColor("#2B5CC8"),
            stepOnAccent = Color.WHITE,
            stepMidBg = Color.parseColor("#D6E2FA"),
            stepMidText = Color.parseColor("#12244D"),
            stepPrevBg = Color.parseColor("#7797DC"),
            sleepAccent = Color.parseColor("#5D4BB5"),
            sleepBarShort = Color.parseColor("#B2A7DF"),
            sleepBarNow = Color.parseColor("#382A7D"),
            sleepDeep = Color.parseColor("#372882"),
            sleepLight = Color.parseColor("#8475CF"),
            sleepRem = Color.parseColor("#2182B0"),
            sleepAwake = Color.parseColor("#D46C35"),
            guideLine = ColorUtils.setAlphaComponent(Color.BLACK, 42),
            routeStroke = Color.parseColor("#151821"),
            routeHalo = Color.parseColor("#CCF4F7FC")
        )
    }

    fun previewSwatches(context: Context, palette: PaletteId): Pair<Int, Int> {
        val c = resolve(context, palette, ThemeMode.LIGHT)
        return c.stepAccent to c.sleepAccent
    }
}

class WidgetPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("s5_widgets_prefs", Context.MODE_PRIVATE)

    var globalTheme: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString("global_theme", ThemeMode.SYSTEM.key))
        set(value) = prefs.edit().putString("global_theme", value.key).apply()

    var globalPalette: PaletteId
        get() = PaletteId.fromKey(prefs.getString("global_palette", PaletteId.DYNAMIC.key))
        set(value) = prefs.edit().putString("global_palette", value.key).apply()

    var dailyStepGoal: Long
        get() = prefs.getLong("daily_step_goal", 10_000L)
        set(value) = prefs.edit().putLong("daily_step_goal", value).apply()

    var useSamplePreview: Boolean
        get() = prefs.getBoolean("use_sample_preview", false)
        set(value) = prefs.edit().putBoolean("use_sample_preview", value).apply()

    fun getKindPalette(kind: WidgetKind): PaletteId? =
        prefs.getString("kind_palette_${kind.key}", null)?.let { PaletteId.fromKey(it) }

    fun setKindPalette(kind: WidgetKind, palette: PaletteId?) {
        val edit = prefs.edit()
        if (palette == null) edit.remove("kind_palette_${kind.key}")
        else edit.putString("kind_palette_${kind.key}", palette.key)
        edit.apply()
    }

    fun getKindTheme(kind: WidgetKind): ThemeMode? =
        prefs.getString("kind_theme_${kind.key}", null)?.let { ThemeMode.fromKey(it) }

    fun setKindTheme(kind: WidgetKind, theme: ThemeMode?) {
        val edit = prefs.edit()
        if (theme == null) edit.remove("kind_theme_${kind.key}")
        else edit.putString("kind_theme_${kind.key}", theme.key)
        edit.apply()
    }

    fun getWidgetPalette(appWidgetId: Int): PaletteId? =
        prefs.getString("wid_palette_$appWidgetId", null)?.let { PaletteId.fromKey(it) }

    fun setWidgetPalette(appWidgetId: Int, palette: PaletteId?) {
        val edit = prefs.edit()
        if (palette == null) edit.remove("wid_palette_$appWidgetId")
        else edit.putString("wid_palette_$appWidgetId", palette.key)
        edit.apply()
    }

    fun getWidgetTheme(appWidgetId: Int): ThemeMode? =
        prefs.getString("wid_theme_$appWidgetId", null)?.let { ThemeMode.fromKey(it) }

    fun setWidgetTheme(appWidgetId: Int, theme: ThemeMode?) {
        val edit = prefs.edit()
        if (theme == null) edit.remove("wid_theme_$appWidgetId")
        else edit.putString("wid_theme_$appWidgetId", theme.key)
        edit.apply()
    }

    fun getSelectedCalendarDate(appWidgetId: Int): LocalDate? {
        val raw = prefs.getString("wid_cal_date_$appWidgetId", null) ?: return null
        return runCatching { LocalDate.parse(raw) }.getOrNull()
    }

    fun setSelectedCalendarDate(appWidgetId: Int, date: LocalDate?) {
        val edit = prefs.edit()
        if (date == null) edit.remove("wid_cal_date_$appWidgetId")
        else edit.putString("wid_cal_date_$appWidgetId", date.toString())
        edit.apply()
    }

    fun clearWidget(appWidgetId: Int) {
        prefs.edit()
            .remove("wid_palette_$appWidgetId")
            .remove("wid_theme_$appWidgetId")
            .remove("wid_cal_date_$appWidgetId")
            .apply()
    }

    fun resolveFor(context: Context, kind: WidgetKind, appWidgetId: Int? = null): ResolvedColors {
        val palette = appWidgetId?.let { getWidgetPalette(it) } ?: getKindPalette(kind) ?: globalPalette
        val theme = appWidgetId?.let { getWidgetTheme(it) } ?: getKindTheme(kind) ?: globalTheme
        return PaletteResolver.resolve(context, palette, theme)
    }
}
