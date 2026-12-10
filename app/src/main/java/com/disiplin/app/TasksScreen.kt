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
fun TasksScreen() {
    Store.rev.intValue
    val p = LocalPal.current
    val today = LocalDate.now().toEpochDay()
    val list = Store.tasks()
    val done = list.count { Store.isDone(today, it.id) }
    val cur = Store.currentTask()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Task?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { LargeTitle("Görevler", if (list.isEmpty()) "Her gün tekrarlanan rutinin" else "Bugün $done/${list.size} tamamlandı") }
            if (list.isEmpty()) {
                item {
                    Card2 {
                        T("İlk görevini ekle", 18, FontWeight.Bold)
                        Gap(4)
                        T("Görevler her gün sırayla tekrarlanır. Sıradaki görev bildirim çubuğunda kalıcı görünür; bildirimden 'Yaptım' dediğinde bir sonraki gelir.", 14, c = p.sub)
                    }
                }
            } else {
                item {
                    Card2(bg = p.accent.copy(alpha = 0.18f), pad = 14) {
                        T("ŞİMDİ", 12, FontWeight.Bold, p.accent)
                        T(cur?.title ?: "Bugünkü görevlerin hepsi tamam 🎉", 20, FontWeight.Bold)
                    }
                }
            }
            items(list, key = { it.id }) { t ->
                val isDone = Store.isDone(today, t.id)
                val streak = Store.taskStreak(t)
                Card2(onClick = { editing = t }, pad = 14) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tick(isDone) { Store.toggle(today, t.id) }
                        Gw(14)
                        Column(Modifier.weight(1f)) {
                            T(t.title, 17, FontWeight.Medium, if (isDone) p.sub else p.text,
                                deco = if (isDone) TextDecoration.LineThrough else null)
                            T(if (streak >= 2) "🔥 $streak gündür aksatmadın" else if (isDone) "Bugün tamam" else "Bekliyor", 13, c = p.sub)
                        }
                    }
                }
            }
        }
        Fab(Modifier.align(Alignment.BottomEnd).padding(20.dp)) { adding = true }
    }

    if (adding) TaskDialog(null, { adding = false }, { title -> Store.addTask(title); adding = false }, null, null)
    editing?.let { t ->
        TaskDialog(t, { editing = null }, { title -> Store.updateTask(t.id, title); editing = null },
            { Store.delTask(t.id); editing = null }, { dir -> Store.moveTask(t.id, dir) })
    }
}

@Composable
fun TaskDialog(
    init: Task?, onDismiss: () -> Unit, onSave: (String) -> Unit,
    onDelete: (() -> Unit)?, onMove: ((Int) -> Unit)?
) {
    val p = LocalPal.current
    var title by remember { mutableStateOf(init?.title ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
        title = { T(if (init == null) "Yeni görev" else "Görevi düzenle", 20, FontWeight.Bold) },
        text = {
            Column {
                Field(title, { title = it }, "Ne yapacaksın?")
                if (onMove != null) {
                    Gap(14)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SoftButton("↑ Yukarı") { onMove(-1) }
                        SoftButton("↓ Aşağı") { onMove(1) }
                    }
                }
                if (onDelete != null) {
                    Gap(14)
                    T("Görevi sil", 16, c = p.red, m = Modifier.clickable { onDelete() }.padding(vertical = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (title.isNotBlank()) onSave(title.trim()) }) {
                T("Kaydet", 17, FontWeight.SemiBold, p.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { T("Vazgeç", 17, c = p.accent) } }
    )
}

@Composable
fun Tile(m: Modifier, value: String, label: String) {
    Card2(m, pad = 14) {
        T(value, 28, FontWeight.Bold)
        T(label, 12, c = LocalPal.current.sub)
    }
}

@Composable
fun ProgressScreen(onClose: () -> Unit) {
    Store.rev.intValue
    val p = LocalPal.current
    val today = LocalDate.now().toEpochDay()
    var ask by remember { mutableStateOf(false) }
    val days = Store.days()
    val bestDays = Store.bestDiscipline()
    val tasks = Store.tasks()
    BackHandler(onBack = onClose)

    Overlay {
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { T("Kapat", 17, FontWeight.SemiBold, p.accent, Modifier.clickable(onClick = onClose).padding(vertical = 8.dp)) }
        item { LargeTitle("İlerleme") }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Modifier.weight(1f), "$days", "Disiplin serisi")
                Tile(Modifier.weight(1f), "$bestDays", "En uzun seri")
                Tile(Modifier.weight(1f), "${Store.winCount()}", "Atlatılan dürtü")
            }
        }
        item {
            Card2 {
                T("Son 7 gün", 20, FontWeight.Bold)
                T("Günlük görev tamamlama oranı", 13, c = p.sub)
                Gap(14)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (6 downTo 0).map { today - it }.forEach { d ->
                        val r = Store.dayRate(d)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.height(90.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(
                                    Modifier.width(18.dp).height(maxOf(6f, 90f * (r ?: 0f)).dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (r == null) p.card2 else if (r >= 1f) p.green else p.accent)
                                )
                            }
                            Gap(6)
                            T(LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(DowStyle.SHORT, TR), 11, c = p.sub, maxLines = 1)
                        }
                    }
                }
            }
        }
        item {
            val faces = (13 downTo 0).map { Store.mood(today - it) }
            val known = faces.filterNotNull()
            val colors = listOf(p.red, p.orange, Color(0xFFFFD60A), Color(0xFF63E6BE), p.green)
            Card2 {
                T("Ruh hali", 20, FontWeight.Bold)
                T(if (known.isEmpty()) "Ana sayfadan günlük ruh halini işaretle" else "Son 14 gün ortalaması: %.1f / 5".format(known.average()), 13, c = p.sub)
                Gap(14)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    faces.forEach { s ->
                        Box(
                            Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (s == null) p.card2 else colors[s - 1])
                        )
                    }
                }
            }
        }
        item {
            Card2 {
                T("Kilometre taşları", 20, FontWeight.Bold)
                Gap(12)
                Coach.MILESTONES.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { n ->
                            val ok = bestDays >= n
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                    .background(if (ok) p.accent else p.card2).padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                T("$n", 20, FontWeight.Bold, if (ok) Color.White else p.sub)
                                T("gün", 11, c = if (ok) Color.White.copy(alpha = 0.85f) else p.sub)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (tasks.isNotEmpty()) {
            item {
                Card2 {
                    T("Görev istatistikleri", 20, FontWeight.Bold)
                    tasks.forEach { t ->
                        val r = Store.taskStats(t)
                        val tot = r.first + r.second
                        Gap(14)
                        T(t.title, 16, FontWeight.SemiBold)
                        T("Yapıldı ${r.first} · Kaçırıldı ${r.second} · %" + (if (tot == 0) 0 else r.first * 100 / tot), 13, c = p.sub)
                        Gap(6)
                        LinearProgressIndicator(
                            progress = { if (tot == 0) 0f else r.first.toFloat() / tot },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = p.green, trackColor = p.card2
                        )
                    }
                }
            }
        }
    }
    }
}
