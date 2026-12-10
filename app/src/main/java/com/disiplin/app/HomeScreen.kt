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

@Composable
fun HomeScreen(goTasks: () -> Unit, onTracker: (Long) -> Unit) {
    Store.rev.intValue
    val p = LocalPal.current
    val today = LocalDate.now().toEpochDay()
    val tasks = Store.tasks()
    val done = tasks.count { Store.isDone(today, it.id) }
    var shift by remember { mutableIntStateOf(0) }
    val dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", TR)).uppercase(TR)
    val identity = Store.str("identity")

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(Modifier.padding(top = 8.dp)) {
                T(dateStr, 13, FontWeight.SemiBold, p.sub)
                T(Coach.greeting(LocalTime.now().hour, Store.str("name")), 32, FontWeight.Bold)
                if (identity.isNotBlank()) T(identity, 15, FontWeight.Medium, p.accent, Modifier.padding(top = 2.dp))
            }
        }
        item { HeroCard() }
        item { QuoteCard(Coach.quoteOfDay(today + shift)) { shift++ } }
        item { TodayCard(tasks, done, today, goTasks) }
        item { TrackersStrip(onTracker) }
        item { MicroCard(today) }
        item { MoodCard(today) }
        item { JournalCard() }
        item {
            Card2(onClick = { UiState.progress = true }, pad = 16) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T("İlerleme ve istatistikler", 17, FontWeight.SemiBold)
                        T("Haftalık grafik, ruh hali, kilometre taşları", 13, c = p.sub)
                    }
                    T("›", 24, c = p.sub)
                }
            }
        }
        item { SosCard() }
    }
}

@Composable
fun HeroCard() {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val days = Store.days()
    val next = Coach.nextMilestone(days)
    val prev = Coach.prevMilestone(days)
    val frac = if (next == null) 1f else (days - prev).toFloat() / (next - prev)
    val hasTasks = Store.tasks().isNotEmpty()
    Card2 {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(frac, 124.dp, 12.dp, p.accent, p.card2) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T("$days", 44, FontWeight.Bold)
                    T("gün", 14, c = p.sub)
                }
            }
            Gw(18)
            Column(Modifier.weight(1f)) {
                T("DİSİPLİN SERİSİ", 12, FontWeight.Bold, p.sub)
                T(if (hasTasks) "Tüm görevleri tamamladığın ardışık gün" else "Görev ekleyerek serini başlat", 14, c = p.sub)
                Gap(8)
                if (next != null) T("Sıradaki: ${Coach.milestoneName(next)} · ${next - days} gün kaldı", 14, FontWeight.Medium)
                else T("Tüm hedefleri aştın 🏆", 14, FontWeight.Medium)
                T("En uzun seri: ${Store.bestDiscipline()} gün", 13, c = p.sub)
            }
        }
        Gap(12)
        SoftButton("Paylaş") {
            val th = themeById(Store.str("theme", "auto"))
            Share.card(ctx, th.res, th.accent.toArgb(), "$days", "gün disiplin serisi", "Her gün bir adım daha")
        }
    }
}

@Composable
fun TrackersStrip(onTracker: (Long) -> Unit) {
    Store.rev.intValue
    val p = LocalPal.current
    val l = Store.trackers()
    if (l.isEmpty()) return
    val stealth = Store.bool("stealth", false)
    Card2 {
        T("Sayaçlar", 20, FontWeight.Bold)
        l.forEach { t ->
            val d = ((System.currentTimeMillis() - t.start) / 86_400_000L).toInt()
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp))
                    .clickable { onTracker(t.id) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (stealth) "🎯" else t.emoji, fontSize = 24.sp)
                Gw(12)
                T(t.name, 17, FontWeight.Medium, m = Modifier.weight(1f), maxLines = 1)
                T("$d gün", 17, FontWeight.Bold, p.accent)
                T("  ›", 20, c = p.sub)
            }
        }
    }
}

@Composable
fun JournalCard() {
    val p = LocalPal.current
    val evening = LocalTime.now().hour >= 18
    Card2(onClick = { UiState.journal = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(if (evening) "Akşam günlüğü zamanı" else "Günlük", 17, FontWeight.SemiBold)
                T("3 kısa soruyla günü kapat", 13, c = p.sub)
            }
            T("✍️", 28)
        }
    }
}

@Composable
fun QuoteCard(q: String, onNext: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF5E5CE6), Color(0xFF0A84FF))))
            .clickable(onClick = onNext).padding(20.dp)
    ) {
        Column {
            T("GÜNÜN SÖZÜ", 12, FontWeight.Bold, Color.White.copy(alpha = 0.7f))
            Gap(10)
            T("“$q”", 21, FontWeight.SemiBold, Color.White, lh = 28)
            Gap(12)
            T("Yenilemek için dokun", 12, c = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
fun TodayCard(tasks: List<Task>, done: Int, today: Long, goTasks: () -> Unit) {
    val p = LocalPal.current
    val pending = tasks.filter { !Store.isDone(today, it.id) }
    Card2 {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("Bugünün görevleri", 20, FontWeight.Bold)
                T(if (tasks.isEmpty()) "Henüz görev eklemedin" else "$done/${tasks.size} tamamlandı", 14, c = p.sub)
            }
            if (tasks.isNotEmpty()) {
                Ring(done.toFloat() / tasks.size, 48.dp, 6.dp, p.green, p.card2) {
                    T("%" + (100 * done / tasks.size), 12, FontWeight.SemiBold)
                }
            }
        }
        if (tasks.isEmpty()) {
            Gap(12)
            SoftButton("Görev ekle", onClick = goTasks)
        } else if (pending.isEmpty()) {
            Gap(12)
            T("Harika! Bugünkü tüm görevler tamam 🎉", 15, c = p.green)
        } else {
            pending.take(3).forEach { t ->
                Gap(12)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tick(false) { Store.toggle(today, t.id) }
                    Gw(12)
                    Column(Modifier.weight(1f)) {
                        T(t.title, 17, maxLines = 1)
                        T(if (Store.taskStreak(t) >= 2) "🔥 ${Store.taskStreak(t)} gün" else "Bekliyor", 12, c = p.sub)
                    }
                }
            }
        }
    }
}

@Composable
fun MicroCard(today: Long) {
    Store.rev.intValue
    val p = LocalPal.current
    val done = Store.microDone(today)
    Card2 {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("GÜNÜN MİKRO GÖREVİ", 12, FontWeight.Bold, p.orange)
                Gap(4)
                T(Coach.microOfDay(today), 17, FontWeight.SemiBold, if (done) p.sub else p.text,
                    deco = if (done) TextDecoration.LineThrough else null)
            }
            Gw(12)
            Tick(done) { Store.toggleMicro(today) }
        }
    }
}

@Composable
fun MoodCard(today: Long) {
    Store.rev.intValue
    val p = LocalPal.current
    val haptic = LocalHapticFeedback.current
    val faces = listOf("😞", "😕", "😐", "🙂", "😄")
    val cur = Store.mood(today)
    Card2 {
        T("Bugün nasıl hissediyorsun?", 20, FontWeight.Bold)
        Gap(12)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            faces.forEachIndexed { i, e ->
                val sel = cur == i + 1
                Box(
                    Modifier.size(54.dp).clip(CircleShape)
                        .background(if (sel) p.accent.copy(alpha = 0.22f) else p.card2)
                        .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); Store.setMood(today, i + 1) },
                    contentAlignment = Alignment.Center
                ) { Text(e, fontSize = 28.sp) }
            }
        }
        if (cur != null) {
            Gap(12)
            T(Coach.moodReply(cur), 14, c = p.sub)
        }
    }
}

@Composable
fun SosCard() {
    val p = LocalPal.current
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFF453A), Color(0xFFFF9F0A))))
            .clickable { UiState.sos = true }.padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("Zorlanıyorum", 20, FontWeight.Bold, Color.White)
                T("Dürtü geldiğinde dokun. Birlikte atlatalım.", 14, c = Color.White.copy(alpha = 0.85f))
            }
            Text("🫁", fontSize = 34.sp)
        }
    }
}

@Composable
fun SosScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var inhale by remember { mutableStateOf(true) }
    var secs by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { inhale = true; delay(4000); inhale = false; delay(6000) } }
    LaunchedEffect(Unit) { while (true) { delay(1000); secs++ } }
    val scale by animateFloatAsState(
        if (inhale) 1f else 0.6f, tween(if (inhale) 4000 else 6000, easing = LinearEasing), label = "breath"
    )
    val reasons = Store.reasons()
    val white = Color.White
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1B3A), Color(0xFF123E6B))))
            .blockTouches()
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                T("Kapat", 17, FontWeight.SemiBold, white, Modifier.clickable(onClick = onClose).padding(8.dp))
            }
            Gap(8)
            T("Bu dalga geçecek.", 28, FontWeight.Bold, white, align = TextAlign.Center)
            Gap(6)
            T("Sadece nefesine odaklan. Dürtüler genelde birkaç dakikada zayıflar.", 15,
                c = white.copy(alpha = 0.75f), align = TextAlign.Center)
            Gap(28)
            Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size((220f * scale).dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF64D2FF), Color(0xFF0A84FF)))),
                    contentAlignment = Alignment.Center
                ) { T(if (inhale) "Nefes al" else "Yavaşça ver", 22, FontWeight.SemiBold, white) }
            }
            Gap(12)
            T("%d:%02d".format(secs / 60, secs % 60), 20, FontWeight.Medium, white.copy(alpha = 0.8f))
            Gap(24)
            SosBox("5-4-3-2-1 yöntemi", Coach.grounding.joinToString("\n"))
            Gap(12)
            SosBox(
                "Neden başladığını hatırla",
                if (reasons.isEmpty()) "• Bunu kendim için başlattım.\n• Yarın sabah gurur duyacağım.\n• Ayarlar'dan kendi nedenlerini ekleyebilirsin."
                else reasons.joinToString("\n") { "• $it" }
            )
            Gap(12)
            val letter = Store.str("letter")
            if (letter.isNotBlank()) { SosBox("Kendime mektup", letter); Gap(12) }
            SosBox("Ortamı değiştir", "Ayağa kalk, bir bardak su iç, başka bir odaya geç ya da kısa bir yürüyüşe çık.")
            Gap(20)
            BigButton("Atlattım 💪", Color(0xFF30D158)) { Store.addWin(); onClose() }
            Gap(12)
            T("Kendini güvende hissetmiyorsan 112'yi ara. Yalnız değilsin.", 13,
                c = white.copy(alpha = 0.65f), align = TextAlign.Center)
        }
    }
}

@Composable
fun SosBox(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.1f)).padding(16.dp)
    ) {
        T(title, 16, FontWeight.Bold, Color.White)
        Gap(6)
        T(body, 15, c = Color.White.copy(alpha = 0.85f), lh = 22)
    }
}
