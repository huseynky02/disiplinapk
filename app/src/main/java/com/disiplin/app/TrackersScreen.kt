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

fun pickDateTime(ctx: android.content.Context, initial: Long, onPick: (Long) -> Unit) {
    val dt = java.time.LocalDateTime.ofInstant(Instant.ofEpochMilli(initial), ZoneId.systemDefault())
    android.app.DatePickerDialog(ctx, { _, y, m, d ->
        android.app.TimePickerDialog(ctx, { _, hh, mm ->
            val picked = java.time.LocalDateTime.of(y, m + 1, d, hh, mm).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            onPick(minOf(picked, System.currentTimeMillis()))
        }, dt.hour, dt.minute, true).show()
    }, dt.year, dt.monthValue - 1, dt.dayOfMonth).show()
}

fun fmtDur(ms: Long): String {
    val d = ms / 86_400_000L
    return if (d >= 1) "$d gün" else "${ms / 3_600_000L} sa"
}

@Composable
fun Chip(label: String, sel: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (sel) p.accent else p.card2)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    ) { T(label, 14, FontWeight.Medium, if (sel) Color.White else p.text) }
}

@Composable
fun TrackersScreen(onOpen: (Long) -> Unit) {
    Store.rev.intValue
    val p = LocalPal.current
    val l = Store.trackers()
    val stealth = Store.bool("stealth", false)
    var adding by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { LargeTitle("Sayaçlar", "Bırakmak ve sürdürmek istediklerin") }
            if (l.isEmpty()) item { T("Henüz sayaç yok. + ile ekle.", 14, c = p.sub, m = Modifier.padding(8.dp)) }
            items(l, key = { it.id }) { t ->
                val days = ((System.currentTimeMillis() - t.start) / 86_400_000L).toInt()
                val next = Coach.nextMilestone(days)
                val prev = Coach.prevMilestone(days)
                val frac = if (next == null) 1f else (days - prev).toFloat() / (next - prev)
                Card2(onClick = { onOpen(t.id) }, pad = 14) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ring(frac, 64.dp, 7.dp, p.accent, p.card2) { T("$days", 20, FontWeight.Bold) }
                        Gw(14)
                        Column(Modifier.weight(1f)) {
                            T((if (stealth) "🎯" else t.emoji) + " " + t.name, 18, FontWeight.SemiBold, maxLines = 1)
                            T(if (next != null) "${Coach.milestoneName(next)} için ${next - days} gün" else "Tüm hedefler aşıldı", 13, c = p.sub)
                        }
                        T("›", 24, c = p.sub)
                    }
                }
            }
        }
        Fab(Modifier.align(Alignment.BottomEnd).padding(20.dp)) { adding = true }
    }
    if (adding) AddTrackerDialog({ adding = false }) { name, emoji, start ->
        val id = Store.addTracker(name, emoji, start); adding = false; onOpen(id)
    }
}

@Composable
fun AddTrackerDialog(onDismiss: () -> Unit, onAdd: (String, String, Long) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var sel by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(Coach.templates[0].first) }
    var start by remember { mutableLongStateOf(System.currentTimeMillis()) }
    AlertDialog(
        onDismissRequest = onDismiss, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
        title = { T("Yeni sayaç", 20, FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Coach.templates.chunked(2).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        row.forEachIndexed { c, tpl ->
                            val idx = r * 2 + c
                            Chip(tpl.second + " " + tpl.first, sel == idx) {
                                sel = idx
                                name = if (tpl.first == "Özel sayaç") "" else tpl.first
                            }
                        }
                    }
                }
                Gap(4)
                Field(name, { name = it }, "Sayaç adı")
                Gap(12)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.card2)
                        .clickable { pickDateTime(ctx, start) { start = it } }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    T("Başlangıç", 17, m = Modifier.weight(1f))
                    T(fmtDate(start) + " " + "%02d:%02d".format(
                        Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).hour,
                        Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).minute
                    ), 15, FontWeight.SemiBold, p.accent)
                }
                Gap(6)
                T("Zaten bir süredir devam ediyorsan başlangıcı geriye alabilirsin.", 12, c = p.sub)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onAdd(name.trim(), Coach.templates[sel].second, start) }) {
                T("Ekle", 17, FontWeight.SemiBold, p.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { T("Vazgeç", 17, c = p.accent) } }
    )
}

@Composable
fun TrackerHero(t: Tracker) {
    val p = LocalPal.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val d = Duration.ofMillis((now - t.start).coerceAtLeast(0L))
    val days = d.toDays().toInt()
    val next = Coach.nextMilestone(days)
    val prev = Coach.prevMilestone(days)
    val frac = if (next == null) 1f else (((now - t.start) / 86_400_000f) - prev) / (next - prev)
    Card2 {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(frac, 132.dp, 12.dp, p.accent, p.card2) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    T("$days", 44, FontWeight.Bold)
                    T("gün", 14, c = p.sub)
                }
            }
            Gw(18)
            Column(Modifier.weight(1f)) {
                T("%02d:%02d:%02d".format(d.toHours() % 24, d.toMinutes() % 60, d.seconds % 60), 30, FontWeight.Bold)
                Gap(6)
                if (next != null) T("Sıradaki: ${Coach.milestoneName(next)} · ${next - days} gün kaldı", 14, c = p.sub)
                else T("Tüm hedefleri aştın 🏆", 14, c = p.sub)
                if (days > 0) T(Coach.milestoneNote(Coach.prevMilestone(days)), 13, c = p.sub, m = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun UrgeCard(tid: Long, today: Long) {
    val p = LocalPal.current
    var lvl by remember(tid) { mutableFloatStateOf((Store.urge(tid, today) ?: 0).toFloat()) }
    val avg = Store.urgeAvg(tid)
    Card2 {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("Bugünkü dürtü şiddeti", 18, FontWeight.Bold)
                if (avg != null) T("Son 14 gün ortalaması: %.1f".format(avg), 13, c = p.sub)
            }
            T("${lvl.toInt()}/10", 26, FontWeight.Bold, p.accent)
        }
        Slider(
            value = lvl, onValueChange = { lvl = it }, valueRange = 0f..10f, steps = 9,
            onValueChangeFinished = { Store.setUrge(tid, today, lvl.toInt()) },
            colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = p.card2)
        )
    }
}

@Composable
fun HeatCard(t: Tracker) {
    Store.rev.intValue
    val p = LocalPal.current
    val today = LocalDate.now().toEpochDay()
    val (clean, reds) = Store.calendar(t)
    Card2 {
        T("Son 12 hafta", 20, FontWeight.Bold)
        Row(Modifier.padding(top = 4.dp)) {
            T("■ ", 12, c = p.green); T("temiz   ", 12, c = p.sub)
            T("■ ", 12, c = p.red); T("sıfırlama", 12, c = p.sub)
        }
        Gap(10)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (col in 0 until 12) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (row in 0 until 7) {
                        val d = today - 83 + col * 7 + row
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(4.dp))
                                .background(if (d in reds) p.red else if (d in clean) p.green else p.card2)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TriggerCard(st: TStats) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val rh = Store.riskHour()
    val peak = if (st.hours.sum() >= 2) st.hours.indices.maxByOrNull { st.hours[it] } else null
    Card2 {
        T("Tetikleyiciler", 20, FontWeight.Bold)
        if (st.triggers.isEmpty()) {
            T("Sıfırlarken tetikleyiciyi seçtikçe seni en çok neyin zorladığı burada görünür.", 13, c = p.sub)
        } else {
            val mx = st.triggers.maxOf { it.second }
            st.triggers.take(4).forEach { (n, c) ->
                Gap(10)
                Row { T(n, 15, m = Modifier.weight(1f)); T("$c", 15, FontWeight.SemiBold, p.sub) }
                Gap(4)
                Box(Modifier.fillMaxWidth(c.toFloat() / mx).height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.accent))
            }
        }
        if (peak != null) { Gap(12); T("Sıfırlamalar en çok %02d:00 civarında oluyor.".format(peak), 14, c = p.sub) }
        if (rh != null) {
            Gap(12)
            T("Önerim: %02d:30'da zor saat uyarısı al.".format((rh + 23) % 24), 14, FontWeight.Medium)
            Gap(8)
            SoftButton("Uyarıyı aç") {
                Store.setBool("r_on", true); Store.setInt("r_h", (rh + 23) % 24); Store.setInt("r_m", 30)
                Alarms.scheduleAll(ctx)
                Toast.makeText(ctx, "Zor saat uyarısı açıldı", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
fun TrackerDetail(id: Long, onClose: () -> Unit) {
    Store.rev.intValue
    val t = Store.tracker(id)
    if (t == null) { LaunchedEffect(Unit) { onClose() }; return }
    BackHandler(onBack = onClose)
    val p = LocalPal.current
    val ctx = LocalContext.current
    val today = LocalDate.now().toEpochDay()
    val st = Store.trackerStats(t)
    val hist = Store.relapses(id)
    val stealth = Store.bool("stealth", false)
    var askReset by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf(false) }
    var askEdit by remember { mutableStateOf(false) }

    Overlay {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    T("Kapat", 17, FontWeight.SemiBold, p.accent, Modifier.clickable(onClick = onClose).padding(vertical = 8.dp))
                    Spacer(Modifier.weight(1f))
                    T("Düzenle", 17, c = p.accent, m = Modifier.clickable { askEdit = true }.padding(vertical = 8.dp))
                }
            }
            item { LargeTitle(t.emoji + " " + t.name) }
            item { TrackerHero(t) }
            item { UrgeCard(id, today) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Modifier.weight(1f), fmtDur(st.best), "En uzun")
                    Tile(Modifier.weight(1f), fmtDur(st.avg), "Ortalama")
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Modifier.weight(1f), "${st.cleanDays}", "Toplam temiz gün")
                    Tile(Modifier.weight(1f), "${st.resets}", "Sıfırlama")
                }
            }
            item { HeatCard(t) }
            item { TriggerCard(st) }
            item {
                Card2 {
                    T("Geçmiş", 20, FontWeight.Bold)
                    if (hist.isEmpty()) {
                        T("Henüz sıfırlama kaydı yok.", 13, c = p.sub)
                    } else {
                        hist.forEach { r ->
                            Gap(12)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                T(fmtDate(r.start) + " → " + fmtDate(r.end), 15, FontWeight.Medium, m = Modifier.weight(1f))
                                T(fmtDur(r.end - r.start), 15, FontWeight.Bold, p.accent)
                            }
                            if (r.trigger.isNotBlank()) T("Tetikleyici: ${r.trigger}", 13, c = p.sub)
                            if (r.note.isNotBlank()) T(r.note, 13, c = p.sub)
                        }
                    }
                }
            }
            item {
                BigButton("Sayacı sıfırla", p.red) { askReset = true }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton("Başlangıcı düzenle") { pickDateTime(ctx, t.start) { Store.setTrackerStart(id, it) } }
                    SoftButton("Paylaş") {
                        val th = themeById(Store.str("theme", "auto"))
                        val days = ((System.currentTimeMillis() - t.start) / 86_400_000L).toInt()
                        Share.card(ctx, th.res, th.accent.toArgb(), "$days", if (stealth) "gün" else "gün · " + t.name, "Her gün bir adım daha")
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    T("Sayacı sil", 15, c = p.red, m = Modifier.clickable { askDel = true }.padding(12.dp))
                }
            }
        }
    }

    if (askReset) {
        var trig by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { askReset = false }, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
            title = { T("Sayaç sıfırlansın mı?", 20, FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    T("Bu bir son değil, yeni bir başlangıç. Geçmişin ve en uzun serin korunur. Ne tetiklediğini seçersen örüntüleri birlikte görürüz.", 14, c = p.sub)
                    Gap(12)
                    Coach.triggers.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                            row.forEach { g -> Chip(g, trig == g) { trig = if (trig == g) "" else g } }
                        }
                    }
                    Gap(4)
                    Field(note, { note = it }, "Not (isteğe bağlı)")
                }
            },
            confirmButton = {
                TextButton({ Store.resetTracker(id, trig, note.trim()); askReset = false }) { T("Sıfırla", 17, FontWeight.SemiBold, p.red) }
            },
            dismissButton = { TextButton({ askReset = false }) { T("Vazgeç", 17, c = p.accent) } }
        )
    }
    if (askDel) AlertDialog(
        onDismissRequest = { askDel = false }, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
        title = { T("Sayaç silinsin mi?", 20, FontWeight.Bold) },
        text = { T("Sayacın tüm geçmişi de silinir. Bu işlem geri alınamaz.", 15, c = p.sub) },
        confirmButton = { TextButton({ Store.delTracker(id); askDel = false; onClose() }) { T("Sil", 17, FontWeight.SemiBold, p.red) } },
        dismissButton = { TextButton({ askDel = false }) { T("Vazgeç", 17, c = p.accent) } }
    )
    if (askEdit) {
        var nm by remember { mutableStateOf(t.name) }
        var em by remember { mutableStateOf(t.emoji) }
        AlertDialog(
            onDismissRequest = { askEdit = false }, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
            title = { T("Sayacı düzenle", 20, FontWeight.Bold) },
            text = {
                Column {
                    Field(nm, { nm = it }, "Ad")
                    Gap(10)
                    Field(em, { em = it.take(2) }, "Emoji")
                }
            },
            confirmButton = {
                TextButton({ if (nm.isNotBlank()) { Store.updateTracker(id, nm.trim(), em.ifBlank { "⏳" }); askEdit = false } }) {
                    T("Kaydet", 17, FontWeight.SemiBold, p.accent)
                }
            },
            dismissButton = { TextButton({ askEdit = false }) { T("Vazgeç", 17, c = p.accent) } }
        )
    }
}
