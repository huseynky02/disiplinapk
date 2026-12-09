package com.disiplin.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

class MainActivity : FragmentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        enableEdgeToEdge()
        Store.init(this)
        Notifs.ensureChannels(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Alarms.scheduleAll(this)
        handle(intent)
        addOnNewIntentListener { handle(it) }
        setContent { DisiplinTheme { App() } }
    }

    private fun handle(i: Intent?) {
        if (i?.getBooleanExtra("sos", false) == true) {
            UiState.sos = true
            i.removeExtra("sos")
        }
    }

    override fun onStop() {
        super.onStop()
        Store.lockVault()
    }
}

@Composable
fun App() {
    val p = LocalPal.current
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Note?>(null) }
    var vault by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = p.bg,
            contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            bottomBar = { TabBar(tab) { tab = it } }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (tab) {
                    0 -> HomeScreen(goTasks = { tab = 1 })
                    1 -> TasksScreen()
                    2 -> ProgressScreen()
                    3 -> NotesScreen(onEdit = { editing = it }, onVault = { vault = true })
                    else -> SettingsScreen()
                }
            }
        }
        if (vault) VaultScreen(onClose = { vault = false }, onEdit = { editing = it })
        editing?.let { n -> NoteEditor(n) { editing = null } }
        if (UiState.sos) SosScreen { UiState.sos = false }
    }
}

@Composable
fun TabBar(sel: Int, onSel: (Int) -> Unit) {
    val p = LocalPal.current
    val items = listOf(
        "Ana Sayfa" to Icons.Filled.Home,
        "Görevler" to Icons.Filled.CheckCircle,
        "İlerleme" to Icons.Filled.DateRange,
        "Notlar" to Icons.Filled.Edit,
        "Ayarlar" to Icons.Filled.Settings
    )
    NavigationBar(containerColor = p.card.copy(alpha = 0.97f)) {
        items.forEachIndexed { i, (n, ic) ->
            NavigationBarItem(
                selected = sel == i, onClick = { onSel(i) },
                icon = { Icon(ic, n) },
                label = { Text(n, fontSize = 10.sp, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = p.accent, selectedTextColor = p.accent,
                    unselectedIconColor = p.sub, unselectedTextColor = p.sub,
                    indicatorColor = Color.Transparent
                )
            )
        }
    }
}
