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
fun SwitchRow(title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(title, 17)
            if (sub != null) T(sub, 13, c = p.sub)
        }
        Gw(12)
        Switch(
            checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = p.green, checkedThumbColor = Color.White)
        )
    }
}

@Composable
fun TimeRow(label: String, hour: Int, minute: Int, onPick: (Int, Int) -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable {
            android.app.TimePickerDialog(ctx, { _, a, b -> onPick(a, b) }, hour, minute, true).show()
        }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        T(label, 17, m = Modifier.weight(1f))
        T("%02d:%02d".format(hour, minute), 17, FontWeight.SemiBold, p.accent)
    }
}

@Composable
fun ThemeThumb(t: AppTheme, sel: Boolean, m: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val r = t.res
    val shape = RoundedCornerShape(16.dp)
    Box(
        m.aspectRatio(0.62f).clip(shape)
            .border(if (sel) 3.dp else 0.dp, if (sel) p.accent else Color.Transparent, shape)
            .clickable(onClick = onClick)
    ) {
        if (r != null) Image(painterResource(r), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF2F2F7), Color(0xFF1C1C1E)))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(vertical = 4.dp)) {
            T(t.name, 11, FontWeight.SemiBold, Color.White, Modifier.fillMaxWidth(), maxLines = 1, align = TextAlign.Center)
        }
    }
}

@Composable
fun LogoThumb(i: Int, sel: Boolean, m: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(18.dp)
    Image(
        painterResource(LOGOS[i]), null,
        m.aspectRatio(1f).clip(shape).border(if (sel) 3.dp else 0.dp, if (sel) p.accent else Color.Transparent, shape)
            .clickable(onClick = onClick),
        contentScale = ContentScale.Crop
    )
}

@Composable
fun SettingsScreen() {
    Store.rev.intValue
    val p = LocalPal.current
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Store.str("name")) }
    var identity by remember { mutableStateOf(Store.str("identity")) }
    var letter by remember { mutableStateOf(Store.str("letter")) }
    var newReason by remember { mutableStateOf("") }
    val reasons = Store.reasons()
    val curTheme = Store.str("theme", "auto")
    val alias = Store.str("alias", "0_0").split("_")
    val curLogo = alias.getOrNull(0)?.toIntOrNull() ?: 0
    val curLabel = alias.getOrNull(1)?.toIntOrNull() ?: 0
    var pend by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var pwMode by remember { mutableIntStateOf(0) }
    var pw by remember { mutableStateOf("") }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }

    fun apply() { Alarms.scheduleAll(ctx) }

    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            try {
                val bytes = Backup.export(pw)
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                Toast.makeText(ctx, "Yedek kaydedildi", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Yedek alınamadı", Toast.LENGTH_LONG).show()
            }
        }
        pw = ""
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { pendingUri = uri; pw = ""; pwMode = 2 }
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item { LargeTitle("Ayarlar") }
        item {
            Section("Görünüm") {
                T("Tema", 17, FontWeight.SemiBold)
                Gap(10)
                THEMES.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { t -> ThemeThumb(t, curTheme == t.id, Modifier.weight(1f)) { Store.setStr("theme", t.id) } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Line()
                Gap(12)
                T("Uygulama ikonu", 17, FontWeight.SemiBold)
                Gap(10)
                LOGOS.indices.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { i -> LogoThumb(i, curLogo == i, Modifier.weight(1f)) { if (i != curLogo) pend = i to curLabel } }
                    }
                }
                T("Uygulama adı", 14, c = p.sub)
                Gap(6)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LABELS.forEachIndexed { j, l -> Chip(l, curLabel == j) { if (j != curLabel) pend = curLogo to j } }
                }
            }
        }
        item {
            Section("Kişisel") {
                Field(name, { name = it; Store.setStr("name", it) }, "Sana nasıl hitap edelim?")
                Gap(10)
                Field(identity, { identity = it; Store.setStr("identity", it) }, "Olmak istediğim kişi (ana sayfada görünür)")
                Gap(10)
                T("Kendime mektup", 15, FontWeight.SemiBold)
                T("Sakin bir anda yaz. Zorlandığında Nefes ekranında karşına çıkar.", 12, c = p.sub)
                Gap(6)
                Field(letter, { letter = it; Store.setStr("letter", it) }, "Sevgili ben…", singleLine = false, minLines = 4)
            }
        }
        item {
            Section("Bildirimler") {
                SwitchRow("Kalıcı görev bildirimi", "Sıradaki görevi gösterir; 'Yaptım' deyince sonraki gelir", Store.bool("og_on", true)) {
                    Store.setBool("og_on", it); Notifs.ongoing(ctx)
                }
                Line()
                SwitchRow("Sabah motivasyonu", "Günün sözü ve bugünkü görev özeti", Store.bool("m_on", true)) {
                    Store.setBool("m_on", it); apply()
                }
                if (Store.bool("m_on", true)) TimeRow("Saat", Store.int("m_h", 8), Store.int("m_m", 30)) { h, m ->
                    Store.setInt("m_h", h); Store.setInt("m_m", m); apply()
                }
                Line()
                SwitchRow("Akşam değerlendirmesi", "Kalan görevleri özetler, günlüğe götürür", Store.bool("e_on", true)) {
                    Store.setBool("e_on", it); apply()
                }
                if (Store.bool("e_on", true)) TimeRow("Saat", Store.int("e_h", 21), Store.int("e_m", 0)) { h, m ->
                    Store.setInt("e_h", h); Store.setInt("e_m", m); apply()
                }
                Line()
                SwitchRow("Zor saat uyarısı", "En çok zorlandığın saatte nefes egzersizi hatırlatır", Store.bool("r_on", false)) {
                    Store.setBool("r_on", it); apply()
                }
                if (Store.bool("r_on", false)) TimeRow("Saat", Store.int("r_h", 23), Store.int("r_m", 0)) { h, m ->
                    Store.setInt("r_h", h); Store.setInt("r_m", m); apply()
                }
                Line()
                SwitchRow("Haftalık özet", "Pazar akşamı haftanı özetler", Store.bool("w_on", true)) {
                    Store.setBool("w_on", it); apply()
                }
                Line()
                SwitchRow("Kilometre taşı bildirimleri", "Sayaç hedeflerine ulaşınca kutlar", Store.bool("ms_on", true)) {
                    Store.setBool("ms_on", it); apply()
                }
                Gap(8)
                SoftButton("Bildirim izinlerini aç") {
                    val i = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    ctx.startActivity(i)
                }
            }
        }
        item {
            Section("Gizlilik ve güvenlik") {
                SwitchRow("Gizli mod", "Son uygulamalarda ve ekran görüntüsünde içeriği gizler; bildirimlerde sayaç adı görünmez", Store.bool("stealth", false)) {
                    Store.setBool("stealth", it)
                }
                Line()
                if (Store.hasPin()) {
                    SwitchRow("Açılışta PIN iste", "Uygulamayı açarken Kilitli Arşiv PIN'ini sorar", Store.bool("app_lock", false)) {
                        Store.setBool("app_lock", it)
                    }
                    if (Bio.available(ctx)) {
                        Line()
                        SwitchRow("Biyometrik kilit", "PIN yerine parmak izi veya yüz kullan", Store.bool("bio", false)) {
                            Store.setBool("bio", it)
                        }
                    }
                } else {
                    T("Açılışta PIN ve biyometrik kilit için önce Notlar sekmesinden Kilitli Arşiv PIN'i belirle.", 14, c = p.sub)
                }
            }
        }
        item {
            Section("Yedekleme") {
                T("Notların, sayaçların ve ayarların parola korumalı tek bir dosyaya aktarılır. Telefon değiştirirsen buradan geri yüklersin.", 13, c = p.sub)
                Gap(10)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton("Yedek al") { pw = ""; pwMode = 1 }
                    SoftButton("Geri yükle") { openLauncher.launch(arrayOf("*/*")) }
                }
                if (!Store.vaultOpen && Store.hasPin()) {
                    Gap(8)
                    T("Kilitli notlar yedeğe girsin istiyorsan önce Kilitli Arşiv'i aç.", 12, c = p.sub)
                }
            }
        }
        item {
            Section("Nedenlerim") {
                T("Zorlandığında Nefes ekranında sana gösterilir.", 13, c = p.sub)
                reasons.forEachIndexed { i, r ->
                    Gap(10)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(r, 16, m = Modifier.weight(1f))
                        Icon(
                            Icons.Filled.Close, null, tint = p.sub,
                            modifier = Modifier.size(32.dp).clip(CircleShape).clickable { Store.delReason(i) }.padding(6.dp)
                        )
                    }
                }
                Gap(12)
                Field(newReason, { newReason = it }, "Neden başladın?")
                Gap(8)
                SoftButton("Ekle") {
                    if (newReason.isNotBlank()) { Store.addReason(newReason.trim()); newReason = "" }
                }
            }
        }
        item {
            Section("Hakkında") {
                T("Disiplin 3.0", 17, FontWeight.SemiBold)
                Gap(4)
                T(
                    "Notların, görevlerin ve sayaçların yalnızca bu cihazda saklanır; hiçbir sunucuya gönderilmez. Bu uygulama profesyonel destek yerine geçmez. Kendini güvende hissetmediğinde 112'yi ya da ALO 183 Sosyal Destek Hattı'nı arayabilirsin.",
                    13, c = p.sub, lh = 19
                )
            }
        }
    }

    pend?.let { (lg, lb) ->
        AlertDialog(
            onDismissRequest = { pend = null }, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
            title = { T("Uygulama ikonu değişsin mi?", 20, FontWeight.Bold) },
            text = {
                T("Ana ekrandaki ikon birkaç saniye içinde yenilenir. Bazı telefonlarda kısayol kaybolabilir; o zaman uygulamayı çekmeceden yeniden ana ekrana ekle.", 15, c = p.sub)
            },
            confirmButton = {
                TextButton({
                    AppIcon.apply(ctx, lg, lb)
                    Store.setStr("alias", "${lg}_${lb}")
                    pend = null
                }) { T("Değiştir", 17, FontWeight.SemiBold, p.accent) }
            },
            dismissButton = { TextButton({ pend = null }) { T("Vazgeç", 17, c = p.accent) } }
        )
    }
    if (pwMode != 0) {
        AlertDialog(
            onDismissRequest = { pwMode = 0; pw = "" }, shape = RoundedCornerShape(26.dp), containerColor = p.solid,
            title = { T(if (pwMode == 1) "Yedek parolası" else "Yedeğin parolası", 20, FontWeight.Bold) },
            text = {
                Column {
                    T(if (pwMode == 1) "En az 4 karakter. Parolayı unutursan yedek açılamaz." else "Yedek alırken belirlediğin parolayı gir. Mevcut verilerin yedekteki verilerle değiştirilir.", 14, c = p.sub)
                    Gap(10)
                    Field(pw, { pw = it }, "Parola")
                }
            },
            confirmButton = {
                TextButton({
                    if (pw.length >= 4) {
                        if (pwMode == 1) {
                            pwMode = 0
                            createLauncher.launch("disiplin-yedek.dsp")
                        } else {
                            val uri = pendingUri
                            pwMode = 0
                            val msg = try {
                                val bytes = uri?.let { ctx.contentResolver.openInputStream(it)?.use { s -> s.readBytes() } }
                                if (bytes == null) "Dosya okunamadı." else Backup.import(ctx, bytes, pw)
                            } catch (e: Exception) { "Dosya okunamadı." }
                            pw = ""
                            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }) { T(if (pwMode == 1) "Devam" else "Geri yükle", 17, FontWeight.SemiBold, p.accent) }
            },
            dismissButton = { TextButton({ pwMode = 0; pw = "" }) { T("Vazgeç", 17, c = p.accent) } }
        )
    }
}
