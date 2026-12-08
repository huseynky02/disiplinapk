package com.disiplin.app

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
fun SettingsScreen() {
    Store.rev.intValue
    val p = LocalPal.current
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(Store.str("name")) }
    var newReason by remember { mutableStateOf("") }
    val reasons = Store.reasons()

    fun apply() { Alarms.scheduleAll(ctx) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item { LargeTitle("Ayarlar") }
        item {
            Section("Profil") {
                Field(name, { name = it; Store.setStr("name", it) }, "Sana nasıl hitap edelim?")
            }
        }
        item {
            Section("Akıllı bildirimler") {
                SwitchRow("Sabah motivasyonu", "Günün sözü ve bugünkü görev özeti", Store.bool("m_on", true)) {
                    Store.setBool("m_on", it); apply()
                }
                if (Store.bool("m_on", true)) TimeRow("Saat", Store.int("m_h", 8), Store.int("m_m", 30)) { h, m ->
                    Store.setInt("m_h", h); Store.setInt("m_m", m); apply()
                }
                Line()
                SwitchRow("Akşam değerlendirmesi", "Kalan görevleri ve gününü özetler", Store.bool("e_on", true)) {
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
                SwitchRow("Akıllı takip", "Görevi yapmadıysan 90 dk sonra bir kez nazikçe hatırlatır", Store.bool("smart", true)) {
                    Store.setBool("smart", it)
                }
                Line()
                SwitchRow("Kilometre taşı bildirimleri", "7, 30, 90… gün hedeflerine ulaşınca kutlar", Store.bool("ms_on", true)) {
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
            Section("Güvenlik") {
                if (Store.hasPin() && Bio.available(ctx)) {
                    SwitchRow("Biyometrik kilit", "Kilitli Arşiv'i parmak izi veya yüzle aç", Store.bool("bio", false)) {
                        Store.setBool("bio", it)
                    }
                } else {
                    T(
                        if (!Store.hasPin()) "Kilitli Arşiv için önce Notlar sekmesinden PIN belirle."
                        else "Bu cihazda kayıtlı güçlü biyometrik yöntem bulunamadı.",
                        14, c = p.sub
                    )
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
                T("Disiplin 2.0", 17, FontWeight.SemiBold)
                Gap(4)
                T(
                    "Notların ve görevlerin yalnızca bu cihazda saklanır; hiçbir sunucuya gönderilmez. Bu uygulama profesyonel destek yerine geçmez. Kendini güvende hissetmediğinde 112'yi ya da ALO 183 Sosyal Destek Hattı'nı arayabilirsin.",
                    13, c = p.sub, lh = 19
                )
            }
        }
    }
}
