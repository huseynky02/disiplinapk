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
fun NoteRow(n: Note, onClick: () -> Unit) {
    val p = LocalPal.current
    Card2(onClick = onClick, pad = 14) {
        T(n.title.ifBlank { "Başlıksız" }, 17, FontWeight.SemiBold, maxLines = 1)
        if (n.body.isNotBlank()) T(n.body, 14, c = p.sub, maxLines = 2)
        Gap(4)
        T(fmtDate(n.updated), 12, c = p.sub.copy(alpha = 0.8f))
    }
}

@Composable
fun NotesScreen(onEdit: (Note) -> Unit, onVault: () -> Unit) {
    Store.rev.intValue
    val p = LocalPal.current
    var q by remember { mutableStateOf("") }
    val all = Store.notes()
    val l = all.filter { it.title.contains(q, true) || it.body.contains(q, true) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { LargeTitle("Notlar", "${all.size} not") }
            item { Field(q, { q = it }, "Ara") }
            item {
                Card2(onClick = onVault, pad = 14) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Filled.Lock, null, tint = p.accent, modifier = Modifier.size(22.dp)) }
                        Gw(14)
                        Column(Modifier.weight(1f)) {
                            T("Kilitli Arşiv", 17, FontWeight.SemiBold)
                            T(
                                if (!Store.hasPin()) "PIN ile koru, şifreli sakla" else "${Store.lockedCount()} kilitli not",
                                13, c = p.sub
                            )
                        }
                        T("›", 24, c = p.sub)
                    }
                }
            }
            items(l, key = { it.id }) { n -> NoteRow(n) { onEdit(n) } }
            if (all.isEmpty()) item { T("Henüz not yok. Düşüncelerini yazmak için + 'ya dokun.", 14, c = p.sub, m = Modifier.padding(8.dp)) }
        }
        Fab(Modifier.align(Alignment.BottomEnd).padding(20.dp)) { onEdit(Note(0, "", "")) }
    }
}

@Composable
fun NoteEditor(init: Note, onClose: () -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var t by remember(init) { mutableStateOf(init.title) }
    var b by remember(init) { mutableStateOf(init.body) }
    var lock by remember(init) { mutableStateOf(init.locked) }
    var pin by remember(init) { mutableStateOf(init.id != 0L && Store.pinnedNote() == init.id) }
    var askDel by remember { mutableStateOf(false) }

    fun finish() {
        if (t.isBlank() && b.isBlank()) {
            if (init.id != 0L) Store.delNote(init.id)
        } else {
            val id = Store.saveNote(Note(init.id, t.trim(), b, lock))
            if (id < 0) {
                Toast.makeText(ctx, "Not kaydedilemedi", Toast.LENGTH_LONG).show()
                return
            }
            if (pin && !lock) Store.setPinnedNote(id) else if (Store.pinnedNote() == id) Store.setPinnedNote(0L)
        }
        onClose()
    }
    BackHandler { finish() }

    Overlay {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(if (lock) p.accent.copy(alpha = 0.16f) else p.card2)
                        .clickable {
                            if (!lock && !Store.hasPin())
                                Toast.makeText(ctx, "Önce Notlar › Kilitli Arşiv'den PIN belirle", Toast.LENGTH_LONG).show()
                            else lock = !lock
                        }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Lock, null, tint = if (lock) p.accent else p.sub, modifier = Modifier.size(16.dp))
                    Gw(6)
                    T(if (lock) "Kilitli arşivde" else "Arşive taşı", 14, FontWeight.SemiBold, if (lock) p.accent else p.sub)
                }
                Spacer(Modifier.weight(1f))
                T("Bitti", 17, FontWeight.SemiBold, p.accent, Modifier.clickable { finish() }.padding(8.dp))
            }
            Field(t, { t = it }, "Başlık", size = 28, bold = true, boxed = false)
            Gap(8)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Field(b, { b = it }, "Yazmaya başla…", singleLine = false, minLines = 12, boxed = false)
            }
            if (!lock) SwitchRow("Bildirime sabitle", "Notu bildirim çubuğunda göster", pin) { pin = it }
            if (init.id != 0L) {
                T("Notu sil", 16, c = p.red, m = Modifier.clickable { askDel = true }.padding(12.dp))
            }
        }
    }
    if (askDel) AlertDialog(
        onDismissRequest = { askDel = false }, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
        title = { T("Not silinsin mi?", 20, FontWeight.Bold) },
        text = { T("Bu işlem geri alınamaz.", 15, c = p.sub) },
        confirmButton = { TextButton({ Store.delNote(init.id); askDel = false; onClose() }) { T("Sil", 17, FontWeight.SemiBold, p.red) } },
        dismissButton = { TextButton({ askDel = false }) { T("Vazgeç", 17, c = p.accent) } }
    )
}

@Composable
fun JournalScreen(onClose: () -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    BackHandler(onBack = onClose)
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    var lock by remember { mutableStateOf(false) }
    val dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM", TR))
    Overlay {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(20.dp)
        ) {
            Row(Modifier.fillMaxWidth()) {
                T("Vazgeç", 17, c = p.accent, m = Modifier.clickable(onClick = onClose).padding(vertical = 8.dp))
                Spacer(Modifier.weight(1f))
                T("Kaydet", 17, FontWeight.SemiBold, p.accent, Modifier.clickable {
                    if (a.isNotBlank() || b.isNotBlank() || c.isNotBlank()) {
                        val body = "Gurur duyduğum:\n$a\n\nBeni zorlayan:\n$b\n\nYarın için hedefim:\n$c"
                        val id = Store.saveNote(Note(0, "Günlük · $dateStr", body, lock))
                        Toast.makeText(ctx, if (id >= 0) "Günlüğe kaydedildi" else "Kaydedilemedi", Toast.LENGTH_SHORT).show()
                    }
                    onClose()
                }.padding(vertical = 8.dp))
            }
            LargeTitle("Akşam günlüğü", dateStr)
            Gap(8)
            T("Bugün neyle gurur duydum?", 16, FontWeight.SemiBold)
            Gap(6)
            Field(a, { a = it }, "Küçük de olsa…", singleLine = false, minLines = 3)
            Gap(16)
            T("Beni ne zorladı?", 16, FontWeight.SemiBold)
            Gap(6)
            Field(b, { b = it }, "Ne hissettim, ne tetikledi?", singleLine = false, minLines = 3)
            Gap(16)
            T("Yarın için tek hedefim", 16, FontWeight.SemiBold)
            Gap(6)
            Field(c, { c = it }, "Tek bir şey…", singleLine = false, minLines = 2)
            if (Store.hasPin()) {
                Gap(12)
                SwitchRow("Kilitli arşive kaydet", "Günlük şifreli saklanır", lock) { lock = it }
            }
        }
    }
}

@Composable
fun AppLockScreen() {
    val ctx = LocalContext.current
    val act = ctx as? FragmentActivity
    val haptic = LocalHapticFeedback.current
    var pin by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("PIN'ini gir") }
    val p = LocalPal.current
    val bioOk = Store.bool("bio", false) && Bio.available(ctx)
    LaunchedEffect(Unit) {
        if (bioOk && act != null && Store.lockRemaining() == 0L) Bio.prompt(act) { UiState.appLocked = false }
    }
    Overlay {
        PinPad(
            title = "Kilitli", sub = info, pin = pin, bad = bad,
            bottomLeft = {
                if (bioOk && act != null) T("Biyometrik", 13, FontWeight.SemiBold, p.accent,
                    Modifier.clickable { Bio.prompt(act) { UiState.appLocked = false } }, align = TextAlign.Center)
            },
            onDigit = { d ->
                if (pin.length < 6) {
                    val np = pin + d
                    pin = np
                    bad = false
                    if (np.length == 6) {
                        when (Store.checkPin(np, false)) {
                            0 -> UiState.appLocked = false
                            1 -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                bad = true; pin = ""
                                info = "Yanlış PIN · ${Store.attemptsLeft()} hak kaldı"
                            }
                            else -> {
                                bad = true; pin = ""
                                info = "Çok fazla deneme. ${Store.lockRemaining() / 1000 + 1} sn bekle"
                            }
                        }
                    }
                }
            },
            onDel = { pin = pin.dropLast(1) }
        )
    }
}

@Composable
fun VaultScreen(onClose: () -> Unit, onEdit: (Note) -> Unit) {
    Store.rev.intValue
    val p = LocalPal.current
    BackHandler { onClose() }
    Overlay {
        when {
            !Store.hasPin() -> { PinSetup(); CloseLink(onClose) }
            !Store.vaultOpen -> { PinUnlock(); CloseLink(onClose) }
            else -> VaultList(onClose, onEdit)
        }
    }
}

@Composable
fun BoxScope.CloseLink(onClose: () -> Unit) {
    val p = LocalPal.current
    T("Kapat", 17, FontWeight.SemiBold, p.accent,
        Modifier.align(Alignment.TopStart).statusBarsPadding().clickable(onClick = onClose).padding(16.dp))
}

@Composable
fun VaultList(onClose: () -> Unit, onEdit: (Note) -> Unit) {
    val p = LocalPal.current
    val l = Store.lockedNotes()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("Kilitle", 17, FontWeight.SemiBold, p.accent,
                        Modifier.clickable { Store.lockVault(); onClose() }.padding(vertical = 8.dp))
                }
            }
            item { LargeTitle("Kilitli Arşiv", "${l.size} not · şifreli saklanıyor") }
            items(l, key = { it.id }) { n -> NoteRow(n) { onEdit(n) } }
            if (l.isEmpty()) item {
                T("Burada yazdıkların cihazında şifrelenmiş dosyalarda saklanır. İlk notunu eklemek için + 'ya dokun.", 14,
                    c = p.sub, m = Modifier.padding(8.dp))
            }
        }
        Fab(Modifier.align(Alignment.BottomEnd).padding(20.dp)) { onEdit(Note(0, "", "", true)) }
    }
}

@Composable
fun PinSetup() {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    PinPad(
        title = if (first == null) "Arşiv için PIN belirle" else "PIN'i tekrar gir",
        sub = if (bad) "PIN'ler eşleşmedi, baştan dene" else "6 haneli bir PIN seç. Unutursan kilitli notlar kurtarılamaz.",
        pin = pin, bad = bad, bottomLeft = { },
        onDigit = { d ->
            if (pin.length < 6) {
                val np = pin + d
                bad = false
                pin = np
                if (np.length == 6) {
                    val f = first
                    if (f == null) { first = np; pin = "" }
                    else if (f == np) { Store.setPin(np); Store.openVault() }
                    else { bad = true; first = null; pin = "" }
                }
            }
        },
        onDel = { pin = pin.dropLast(1) }
    )
}

@Composable
fun PinUnlock() {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val act = ctx as? FragmentActivity
    val haptic = LocalHapticFeedback.current
    var pin by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("PIN'ini gir") }
    var askReset by remember { mutableStateOf(false) }
    val bioOk = Store.bool("bio", false) && Bio.available(ctx)

    LaunchedEffect(Unit) {
        if (bioOk && act != null && Store.lockRemaining() == 0L) Bio.prompt(act) { Store.openVault() }
    }

    Box(Modifier.fillMaxSize()) {
        PinPad(
            title = "Kilitli Arşiv", sub = info, pin = pin, bad = bad,
            bottomLeft = {
                if (bioOk && act != null) T("Biyometrik", 13, FontWeight.SemiBold, p.accent, Modifier.clickable { Bio.prompt(act) { Store.openVault() } }, align = TextAlign.Center)
            },
            onDigit = { d ->
                if (pin.length < 6) {
                    val np = pin + d
                    pin = np
                    bad = false
                    if (np.length == 6) {
                        when (Store.checkPin(np)) {
                            0 -> { }
                            1 -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                bad = true; pin = ""
                                info = "Yanlış PIN · ${Store.attemptsLeft()} hak kaldı"
                            }
                            else -> {
                                bad = true; pin = ""
                                info = "Çok fazla deneme. ${Store.lockRemaining() / 1000 + 1} sn bekle"
                            }
                        }
                    }
                }
            },
            onDel = { pin = pin.dropLast(1) }
        )
        T("PIN'imi unuttum", 14, c = p.sub,
            m = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().clickable { askReset = true }.padding(20.dp))
    }
    if (askReset) AlertDialog(
        onDismissRequest = { askReset = false }, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
        title = { T("Arşiv sıfırlansın mı?", 20, FontWeight.Bold) },
        text = { T("PIN kurtarılamaz. Sıfırlarsan tüm kilitli notlar kalıcı olarak silinir ve yeni bir PIN belirlersin.", 15, c = p.sub) },
        confirmButton = { TextButton({ Store.resetVault(); askReset = false }) { T("Sil ve sıfırla", 17, FontWeight.SemiBold, p.red) } },
        dismissButton = { TextButton({ askReset = false }) { T("Vazgeç", 17, c = p.accent) } }
    )
}

@Composable
fun PinPad(
    title: String, sub: String, pin: String, bad: Boolean, bottomLeft: @Composable () -> Unit,
    onDigit: (String) -> Unit, onDel: () -> Unit
) {
    val p = LocalPal.current
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.Lock, null, tint = p.accent, modifier = Modifier.size(36.dp))
        Gap(12)
        T(title, 22, FontWeight.Bold, align = TextAlign.Center)
        Gap(6)
        T(sub, 14, c = if (bad) p.red else p.sub, align = TextAlign.Center)
        Gap(24)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(6) { i ->
                Box(
                    Modifier.size(14.dp).clip(CircleShape)
                        .background(if (i < pin.length) (if (bad) p.red else p.accent) else Color.Transparent)
                        .border(1.5.dp, if (bad) p.red else p.sub, CircleShape)
                )
            }
        }
        Gap(32)
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9")).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { r.forEach { d -> PinKey(d) { onDigit(d) } } }
            Gap(16)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) { bottomLeft() }
            PinKey("0") { onDigit("0") }
            Box(Modifier.size(76.dp).clip(CircleShape).clickable { onDel() }, contentAlignment = Alignment.Center) {
                T("⌫", 26, c = p.sub)
            }
        }
    }
}

@Composable
fun PinKey(d: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        Modifier.size(76.dp).clip(CircleShape).background(p.card).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { T(d, 30, FontWeight.Medium) }
}
