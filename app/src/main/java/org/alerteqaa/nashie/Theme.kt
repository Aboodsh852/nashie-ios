package org.alerteqaa.nashie

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/* The logo's colours and nothing else: its blue, its green, and the inks and papers drawn from them. */
object Brand {
    val blue = Color(0xFF0150A7); val blueStrong = Color(0xFF003E85); val blueDeep = Color(0xFF062F66); val navy = Color(0xFF0B2148)
    val blue50 = Color(0xFFF1F6FD); val blue100 = Color(0xFFE1ECFA); val blue200 = Color(0xFFBFD4F2); val blue300 = Color(0xFF8FB3E3); val blueMid = Color(0xFF2F78D0)
    /** The foot of a home's sky: the logo's blue with 14% white. */
    val skyEnd = Color(0xFF2569B3)
    val green = Color(0xFF93C55B); val greenStrong = Color(0xFF4F9628); val greenDeep = Color(0xFF3E7A1F); val green50 = Color(0xFFF3F9EC); val green100 = Color(0xFFE4F1D4); val green200 = Color(0xFFC6E2A4); val greenMid = Color(0xFF6FAE3F); val greenLeaf = Color(0xFF79B547)
    val ink = Color(0xFF2B3A55); val muted = Color(0xFF56657C); val faint = Color(0xFF596981); val line = Color(0xFFDDE5F0); val lineSoft = Color(0xFFE8EEF6); val paper = Color(0xFFF8FBFF)
    val night = Color(0xFF06152F); val nightPaper = Color(0xFF091A38); val nightSurface = Color(0xFF0B1F40); val nightTint = Color(0xFF112B52); val nightRaised = Color(0xFF17335D); val nightLine = Color(0xFF1C3760)
}

@Immutable data class Palette(val paper: Color, val card: Color, val tint: Color, val ink: Color, val muted: Color, val line: Color, val accent: Color, val accentSoft: Color, val green: Color, val greenSoft: Color, val warn: Color, val warnSoft: Color, val dark: Boolean, val head: Color = ink) {
    /** Green for words: it stays readable on white and on its own pale tint. */
    val greenInk: Color get() = if (dark) Brand.green else Brand.greenDeep
}

/* Day: white cards on the logo's palest blue, headings in its navy, so the page has light and depth without new hues. */
private val Day = Palette(Brand.blue50, Color.White, Brand.blue50, Brand.ink, Brand.muted, Brand.line, Brand.blue, Brand.blue100, Brand.greenStrong, Brand.green100, Brand.navy, Brand.blue100, false, head = Brand.navy)
private val Night = Palette(Brand.night, Brand.nightSurface, Brand.nightTint, Brand.blue100, Brand.blue200, Brand.nightLine, Brand.blue300, Brand.nightRaised, Brand.green, Brand.nightRaised, Brand.blue200, Brand.nightRaised, true, head = Color.White)
val LocalPalette = compositionLocalOf { Day }

val Plex = FontFamily(Font(R.font.plex_regular, FontWeight.Normal), Font(R.font.plex_medium, FontWeight.Medium), Font(R.font.plex_semibold, FontWeight.SemiBold), Font(R.font.plex_bold, FontWeight.Bold))
val Hafs = FontFamily(Font(R.font.kfgqpc_hafs))

private fun style(size: Int, weight: FontWeight, line: Int) = TextStyle(fontFamily = Plex, fontSize = size.sp, fontWeight = weight, lineHeight = line.sp)
private val Type = Typography(
    displaySmall = style(30, FontWeight.Bold, 42), headlineLarge = style(27, FontWeight.Bold, 39), headlineSmall = style(23, FontWeight.Bold, 34), titleLarge = style(18, FontWeight.Bold, 28), titleMedium = style(16, FontWeight.Bold, 25),
    titleSmall = style(14, FontWeight.SemiBold, 22), bodyLarge = style(16, FontWeight.Normal, 27), bodyMedium = style(14, FontWeight.Normal, 23), bodySmall = style(13, FontWeight.Normal, 20), labelLarge = style(14, FontWeight.Bold, 20), labelMedium = style(13, FontWeight.SemiBold, 18), labelSmall = style(12, FontWeight.SemiBold, 16),
)

/** The look chosen on this phone: it is the phone's own, and stays when an account leaves it. */
object AppLook {
    var mode by mutableStateOf("auto"); private set
    /** «الخطّ الأكبر»: larger than the phone's own letters by this much, never smaller. */
    const val LARGER = 1.15f
    var big by mutableStateOf(false); private set
    /** The three pages of the first opening have been seen. */
    var met by mutableStateOf(false); private set
    private fun kept(context: Context) = context.getSharedPreferences("look", 0)
    fun init(context: Context) { mode = kept(context).getString("mode", "auto") ?: "auto"; big = kept(context).getBoolean("big", false); met = kept(context).getBoolean("met", false) }
    fun choose(context: Context, next: String) { mode = next; kept(context).edit().putString("mode", next).apply() }
    fun enlarge(context: Context, on: Boolean) { big = on; kept(context).edit().putBoolean("big", on).apply() }
    fun meet(context: Context) { met = true; kept(context).edit().putBoolean("met", true).apply() }
    /** The activity's own ground, with only the size of letters changed: its sheets and dialogs take the size from it too. */
    fun enlarged(base: Context): Context { if (!big) return base; val change = android.content.res.Configuration(); change.fontScale = base.resources.configuration.fontScale * LARGER; return base.createConfigurationContext(change) }
}

@Composable fun NashieTheme(content: @Composable () -> Unit) {
    val dark = when (AppLook.mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect { (view.context as? android.app.Activity)?.window?.let { WindowCompat.getInsetsController(it, view).apply { isAppearanceLightStatusBars = Signs.dark ?: !dark; isAppearanceLightNavigationBars = !dark } } }
    val palette = if (dark) Night else Day
    val scheme = if (dark) darkColorScheme(primary = Brand.blue300, onPrimary = Brand.navy, secondary = Brand.green, background = palette.paper, surface = palette.card, onSurface = palette.ink, onBackground = palette.ink, surfaceContainer = palette.card, surfaceContainerHigh = palette.card, surfaceContainerLow = palette.card, outline = palette.line, onSurfaceVariant = palette.muted, secondaryContainer = palette.accentSoft)
    else lightColorScheme(primary = Brand.blue, onPrimary = Color.White, secondary = Brand.greenStrong, background = palette.paper, surface = palette.card, onSurface = palette.ink, onBackground = palette.ink, surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerLow = Color.White, outline = palette.line, onSurfaceVariant = palette.muted, secondaryContainer = palette.accentSoft)
    CompositionLocalProvider(LocalPalette provides palette) { MaterialTheme(colorScheme = scheme, typography = Type, content = content) }
}

fun iconOf(name: String?): ImageVector = when (name) {
    "today" -> Icons.Outlined.EventNote; "mushaf" -> Icons.AutoMirrored.Outlined.MenuBook; "book" -> Icons.AutoMirrored.Outlined.MenuBook; "garden" -> Icons.Outlined.Park; "sprout" -> Icons.Outlined.Spa
    "home" -> Icons.Outlined.Home; "child" -> Icons.Outlined.Person; "notebook" -> Icons.Outlined.EditNote; "bell" -> Icons.Outlined.Notifications; "halaqa" -> Icons.Outlined.Groups
    "plan" -> Icons.Outlined.CalendarViewWeek; "activity" -> Icons.Outlined.Celebration; "interview" -> Icons.Outlined.EventAvailable; "students" -> Icons.Outlined.School; "overview" -> Icons.Outlined.Dashboard
    "inbox" -> Icons.Outlined.Inbox; "program" -> Icons.Outlined.Layers; "more" -> Icons.Outlined.MoreHoriz; "people" -> Icons.Outlined.ContactPage; "settings" -> Icons.Outlined.Tune
    "fruit" -> Icons.Outlined.Eco; "star" -> Icons.Outlined.StarOutline; "medal" -> Icons.Outlined.WorkspacePremium; "chest" -> Icons.Outlined.Redeem; "market" -> Icons.Outlined.Storefront; "heart" -> Icons.Outlined.FavoriteBorder
    "crown" -> Icons.Outlined.EmojiEvents; "lesson" -> Icons.Outlined.CastForEducation; "play" -> Icons.Filled.PlayArrow; "listen" -> Icons.Outlined.Headphones; "repeat" -> Icons.Filled.Repeat; "mic" -> Icons.Outlined.Mic
    "check" -> Icons.Filled.Check; "clock" -> Icons.Outlined.Schedule; "calendar" -> Icons.Outlined.CalendarMonth; "leave" -> Icons.Outlined.EventBusy; "message" -> Icons.Outlined.ChatBubbleOutline; "gift" -> Icons.Outlined.CardGiftcard
    "lock" -> Icons.Outlined.Lock; "shield" -> Icons.Outlined.PrivacyTip; "trash" -> Icons.Outlined.DeleteOutline; "logout" -> Icons.AutoMirrored.Outlined.Logout; "plus" -> Icons.Filled.Add; "edit" -> Icons.Outlined.Edit
    "send" -> Icons.AutoMirrored.Filled.Send; "flag" -> Icons.Outlined.Flag; "info" -> Icons.Outlined.Info; "seat" -> Icons.Outlined.ViewModule
    "search" -> Icons.Outlined.Search; "bookmark" -> Icons.Outlined.BookmarkBorder; "veil" -> Icons.Outlined.VisibilityOff; "size" -> Icons.Outlined.FormatSize; "share" -> Icons.Outlined.Share; "stop" -> Icons.Filled.Stop; "news" -> Icons.Outlined.NotificationsActive
    "shuffle" -> Icons.Filled.Shuffle; "pause" -> Icons.Filled.Pause; "timer" -> Icons.Outlined.Timer; "again" -> Icons.Filled.Replay; "close" -> Icons.Outlined.Close; "passage" -> Icons.Outlined.ImportContacts; "phone" -> Icons.Outlined.Phone
    else -> Icons.Outlined.Circle
}

private const val ARABIC = "٠١٢٣٤٥٦٧٨٩"
fun Int.ar(): String = toString().map { if (it.isDigit()) ARABIC[it - '0'] else it }.joinToString("")
