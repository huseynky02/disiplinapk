package com.disiplin.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.LocalTime

object Notifs {
    private const val CH_REM = "rem2"
    private const val CH_COACH = "coach2"
    private const val CH_MILE = "mile2"

    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("d")
        nm.createNotificationChannel(NotificationChannel(CH_REM, "Görev hatırlatıcıları", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "Görev saatlerinde ve akıllı takip hatırlatmaları" })
        nm.createNotificationChannel(NotificationChannel(CH_COACH, "Koç mesajları", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Sabah motivasyonu, akşam değerlendirmesi ve zor saat uyarısı" })
        nm.createNotificationChannel(NotificationChannel(CH_MILE, "Kilometre taşları", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "Seri hedeflerine ulaştığında" })
    }

    private fun open(c: Context, sos: Boolean): PendingIntent = PendingIntent.getActivity(
        c, if (sos) 7001 else 7000,
        Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("sos", sos),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun act(c: Context, action: String, t: Task, n: Int): PendingIntent = PendingIntent.getBroadcast(
        c, t.id.toInt() * 10 + n,
        Intent(c, ActionReceiver::class.java).setAction(action)
            .putExtra("id", t.id).putExtra("t", t.title).putExtra("h", t.h).putExtra("m", t.m),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun post(
        c: Context, nid: Int, ch: String, title: String, text: String, content: PendingIntent,
        actions: List<NotificationCompat.Action> = emptyList()
    ) {
        val b = NotificationCompat.Builder(c, ch)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(0xFF0A84FF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(content)
            .setAutoCancel(true)
        actions.forEach { b.addAction(it) }
        c.getSystemService(NotificationManager::class.java).notify(nid, b.build())
    }

    fun task(c: Context, t: Task) {
        val today = LocalDate.now().toEpochDay()
        val missed = t.created < today && !Store.isDone(today - 1, t.id)
        val (head, body) = Coach.taskNudge(t.title, Store.taskStreak(t), missed, today)
        post(c, t.id.toInt(), CH_REM, head, body, open(c, false), listOf(
            NotificationCompat.Action.Builder(0, "Yaptım ✓", act(c, "done", t, 1)).build(),
            NotificationCompat.Action.Builder(0, "30 dk ertele", act(c, "snooze", t, 2)).build()
        ))
    }

    fun followUp(c: Context, t: Task) {
        post(c, t.id.toInt(), CH_REM, "Hâlâ vakit var", "${t.title} · Sadece 2 dakika ayır, sonrası kolay.", open(c, false), listOf(
            NotificationCompat.Action.Builder(0, "Yaptım ✓", act(c, "done", t, 1)).build()
        ))
    }

    fun morning(c: Context) {
        val today = LocalDate.now().toEpochDay()
        val n = Store.tasks().size
        val title = Coach.greeting(LocalTime.now().hour, Store.str("name")) + " · ${Store.days() + 1}. gün"
        var text = "“${Coach.quoteOfDay(today)}”"
        if (n > 0) text += "\nBugün $n görevin var."
        post(c, 9001, CH_COACH, title, text, open(c, false))
    }

    fun evening(c: Context) {
        val today = LocalDate.now().toEpochDay()
        val ts = Store.tasks()
        val rem = ts.filter { !Store.isDone(today, it.id) }
        val done = ts.size - rem.size
        val text = when {
            ts.isEmpty() -> "Günü kısaca değerlendir: nasıl geçti? Ruh halini işaretle."
            rem.isEmpty() -> "Bugünkü ${ts.size} görevin de tamam 🎉 Ruh halini işaretleyip günü kapat."
            else -> "$done/${ts.size} tamam. Kalan: ${rem.take(3).joinToString(", ") { it.title }}. Gün bitmeden küçük bir adım at."
        }
        post(c, 9002, CH_COACH, "Gün sonu değerlendirmesi", text, open(c, false))
    }

    fun risk(c: Context) {
        post(c, 9003, CH_COACH, "Zor saat yaklaşıyor",
            "Dürtü gelirse dokun: 2 dakikalık nefes egzersizi seni bekliyor.", open(c, true))
    }

    fun milestone(c: Context, n: Int) {
        post(c, 9004, CH_MILE, "🏆 ${Coach.milestoneName(n)}!",
            "$n gündür devam ediyorsun. Bu, her gün verdiğin kararların sonucu.", open(c, false))
    }
}
