package com.disiplin.app

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DowStyle
import java.util.Locale

val TR: Locale = Locale.forLanguageTag("tr-TR")

class Pal(
    val dark: Boolean, val bg: Color, val card: Color, val card2: Color, val text: Color,
    val sub: Color, val accent: Color, val green: Color, val orange: Color, val red: Color, val sep: Color,
    val solid: Color, val bar: Color, val image: Int?
)

val LightPal = Pal(
    false, Color(0xFFF2F2F7), Color.White, Color(0xFFF2F2F7), Color.Black, Color(0xFF8E8E93),
    Color(0xFF007AFF), Color(0xFF34C759), Color(0xFFFF9500), Color(0xFFFF3B30), Color(0x333C3C43),
    Color.White, Color(0xF8FFFFFF), null
)
val DarkPal = Pal(
    true, Color.Black, Color(0xFF1C1C1E), Color(0xFF2C2C2E), Color.White, Color(0xFF8E8E93),
    Color(0xFF0A84FF), Color(0xFF30D158), Color(0xFFFF9F0A), Color(0xFFFF453A), Color(0x59545458),
    Color(0xFF1C1C1E), Color(0xF71C1C1E), null
)
val LocalPal = staticCompositionLocalOf { LightPal }

class AppTheme(val id: String, val name: String, val res: Int?, val accent: Color)

val THEMES = listOf(
    AppTheme("auto", "Sistem", null, Color(0xFF0A84FF)),
    AppTheme("aurora", "Aurora", R.drawable.theme_aurora, Color(0xFF5EEAD4)),
    AppTheme("mountains", "Dağ Alacası", R.drawable.theme_mountains, Color(0xFFFF9F6B)),
    AppTheme("desert", "Çöl Güneşi", R.drawable.theme_desert, Color(0xFFFFB454)),
    AppTheme("ocean", "Gece Denizi", R.drawable.theme_ocean, Color(0xFF64D2FF)),
    AppTheme("forest", "Orman Sisi", R.drawable.theme_forest, Color(0xFF7EE787)),
    AppTheme("city", "Şehir Gecesi", R.drawable.theme_city, Color(0xFFC084FC)),
    AppTheme("galaxy", "Galaksi", R.drawable.theme_galaxy, Color(0xFF818CF8)),
    AppTheme("synth", "Synthwave", R.drawable.theme_synthwave, Color(0xFFFF4FD8)),
    AppTheme("sakura", "Sakura", R.drawable.theme_sakura, Color(0xFFFF8FB8)),
    AppTheme("rain", "Yağmur", R.drawable.theme_rain, Color(0xFF7DD3FC)),
    AppTheme("lavender", "Lavanta", R.drawable.theme_lavender, Color(0xFFA78BFA)),
    AppTheme("topo", "Topografya", R.drawable.theme_topo, Color(0xFF34D399))
)

val LOGOS = listOf(
    R.drawable.logo0_fg, R.drawable.logo1_fg, R.drawable.logo2_fg, R.drawable.logo3_fg,
    R.drawable.logo4_fg, R.drawable.logo5_fg, R.drawable.logo6_fg, R.drawable.logo7_fg
)
val LABELS = listOf("Disiplin", "Notlar", "Takvim")

fun themeById(id: String): AppTheme = THEMES.firstOrNull { it.id == id } ?: THEMES[0]

fun palFor(t: AppTheme, sysDark: Boolean): Pal {
    val r = t.res ?: return if (sysDark) DarkPal else LightPal
    return Pal(
        true, Color.Transparent, Color(0xA6101420), Color(0x2EFFFFFF), Color.White, Color(0xFFC3CAD8),
        t.accent, Color(0xFF30D158), Color(0xFFFF9F0A), Color(0xFFFF6B63), Color(0x40FFFFFF),
        Color(0xFF151A2A), Color(0xE60C1020), r
    )
}

@Composable
fun Backdrop() {
    val p = LocalPal.current
    val img = p.image
    if (img != null) {
        Image(painterResource(img), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color(0x59000000)))
    } else {
        Box(Modifier.fillMaxSize().background(p.bg))
    }
}

@Composable
fun DisiplinTheme(content: @Composable () -> Unit) {
    Store.rev.intValue
    val sysDark = isSystemInDarkTheme()
    val p = palFor(themeById(Store.str("theme", "auto")), sysDark)
    val cs = if (p.dark) darkColorScheme(primary = p.accent, surface = p.solid, onSurface = p.text)
    else lightColorScheme(primary = p.accent, surface = p.solid, onSurface = p.text)
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) {
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = !p.dark
            c.isAppearanceLightNavigationBars = !p.dark
        }
    }
    CompositionLocalProvider(LocalPal provides p, LocalContentColor provides p.text) {
        MaterialTheme(colorScheme = cs) {
            Box(Modifier.fillMaxSize()) {
                Backdrop()
                content()
            }
        }
    }
}

@Composable
fun T(
    s: String, size: Int = 17, w: FontWeight = FontWeight.Normal, c: Color = LocalPal.current.text,
    m: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null, lh: Int = 0,
    deco: TextDecoration? = null
) {
    Text(
        text = s, modifier = m, color = c, fontSize = size.sp, fontWeight = w, textDecoration = deco,
        textAlign = align, lineHeight = if (lh > 0) lh.sp else TextUnit.Unspecified,
        overflow = TextOverflow.Ellipsis, maxLines = maxLines
    )
}

@Composable fun Gap(h: Int) { Spacer(Modifier.height(h.dp)) }
@Composable fun Gw(w: Int) { Spacer(Modifier.width(w.dp)) }

@Composable
fun Card2(
    m: Modifier = Modifier, bg: Color? = null, pad: Int = 16, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalPal.current
    var mod = m.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(bg ?: p.card)
    if (onClick != null) mod = mod.clickable(onClick = onClick)
    Column(mod.padding(pad.dp), content = content)
}

@Composable
fun SoftButton(label: String, color: Color? = null, onClick: () -> Unit) {
    val p = LocalPal.current
    val c = color ?: p.accent
    Box(
        Modifier.clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.14f)).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { T(label, 16, FontWeight.SemiBold, c) }
}

@Composable
fun BigButton(label: String, color: Color? = null, m: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        m.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(color ?: p.accent).clickable(onClick = onClick)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) { T(label, 17, FontWeight.SemiBold, Color.White) }
}

@Composable
fun Fab(m: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        m.size(58.dp).clip(CircleShape).background(p.accent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(28.dp)) }
}

@Composable
fun LargeTitle(title: String, sub: String? = null) {
    val p = LocalPal.current
    Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
        T(title, 34, FontWeight.Bold)
        if (sub != null) T(sub, 15, c = p.sub)
    }
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column {
        T(title.uppercase(TR), 13, FontWeight.SemiBold, p.sub, Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp))
        Card2(content = content)
    }
}

@Composable
fun Line() {
    val p = LocalPal.current
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(p.sep))
}

@Composable
fun Ring(progress: Float, dia: Dp, stroke: Dp, color: Color, track: Color, content: @Composable BoxScope.() -> Unit = {}) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "ring")
    Box(Modifier.size(dia), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val tl = Offset(s / 2f, s / 2f)
            val sz = Size(size.width - s, size.height - s)
            drawArc(track, 0f, 360f, false, topLeft = tl, size = sz, style = Stroke(s))
            drawArc(color, -90f, 360f * anim, false, topLeft = tl, size = sz, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun Tick(on: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    val haptic = LocalHapticFeedback.current
    val bg by animateColorAsState(if (on) p.green else Color.Transparent, label = "tick")
    Box(
        Modifier.size(28.dp).clip(CircleShape).background(bg)
            .border(2.dp, if (on) p.green else p.sub, CircleShape)
            .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        contentAlignment = Alignment.Center
    ) { if (on) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, hint: String, m: Modifier = Modifier, size: Int = 17,
    singleLine: Boolean = true, minLines: Int = 1, bold: Boolean = false, boxed: Boolean = true
) {
    val p = LocalPal.current
    BasicTextField(
        value = value, onValueChange = onChange,
        modifier = m.fillMaxWidth().then(if (boxed) Modifier.clip(RoundedCornerShape(12.dp)).background(p.card2) else Modifier),
        textStyle = TextStyle(color = p.text, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
        cursorBrush = SolidColor(p.accent), singleLine = singleLine, minLines = minLines,
        decorationBox = { inner ->
            Box(Modifier.padding(if (boxed) 12.dp else 0.dp)) {
                if (value.isEmpty()) T(hint, size, if (bold) FontWeight.Bold else FontWeight.Normal, p.sub.copy(alpha = 0.7f))
                inner()
            }
        }
    )
}

fun Modifier.blockTouches(): Modifier = pointerInput(Unit) { detectTapGestures { } }

@Composable
fun Overlay(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().blockTouches()) {
        Backdrop()
        content()
    }
}

fun fmtDate(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("d MMM", TR))
