package com.disiplin.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.LocalTime

object Notifs {
    private const val CH_COACH = "coach2"
    private const val CH_MILE = "mile2"
    private const val CH_ONGOING = "ongoing2"
    private const val NID_OG = 9100
    private const val NID_PIN = 9200

    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("d")
        nm.deleteNotificationChannel("rem2")
        nm.createNotificationChannel(NotificationChannel(CH_COACH, "Koç mesajları", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Sabah motivasyonu, akşam değerlendirmesi, haftalık özet ve zor saat uyarısı" })
        nm.createNotificationChannel(NotificationChannel(CH_MILE, "Kilometre taşları", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "Sayaç hedeflerine ulaştığında" })
        nm.createNotificationChannel(NotificationChannel(CH_ONGOING, "Kalıcı bildirimler", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Sıradaki görev ve sabitlenmiş not"; setShowBadge(false) })
    }

    private fun open(c: Context, key: String?): PendingIntent = PendingIntent.getActivity(
        c, (key ?: "").hashCode(),
        Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (key != null) putExtra(key, true) },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun act(c: Context, action: String, id: Long, n: Int): PendingIntent = PendingIntent.getBroadcast(
        c, id.toInt() * 10 + n,
        Intent(c, ActionReceiver::class.java).setAction(action).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun base(c: Context, ch: String, title: String, text: String): NotificationCompat.Builder =
        NotificationCompat.Builder(c, ch)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(0xFF0A84FF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))

    private fun post(c: Context, nid: Int, b: NotificationCompat.Builder) =
        c.getSystemService(NotificationManager::class.java).notify(nid, b.build())

    private fun publicVersion(c: Context, ch: String, title: String, text: String): Notification =
        NotificationCompat.Builder(c, ch).setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text).build()

    /** Sıradaki görevi gösteren kalıcı bildirim. */
    fun ongoing(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val ts = Store.tasks()
        if (!Store.bool("og_on", true) || ts.isEmpty()) { nm.cancel(NID_OG); return }
        val today = LocalDate.now().toEpochDay()
        val done = ts.count { Store.isDone(today, it.id) }
        val cur = Store.currentTask()
        val pub = publicVersion(c, CH_ONGOING, "Günlük görevler", "$done/${ts.size} tamam")
        val b: NotificationCompat.Builder
        if (cur == null) {
            val active = nm.activeNotifications.any { it.id == NID_OG }
            if (!active && Store.str("og_done") == today.toString()) return
            Store.setStr("og_done", today.toString())
            b = base(c, CH_ONGOING, "Bugün tamam 🎉", "${ts.size} görevin hepsini bitirdin. Yarın görüşürüz!")
                .setOngoing(false).setAutoCancel(true)
        } else {
            val rest = ts.filter { !Store.isDone(today, it.id) && it.id != cur.id }
            var text = cur.title
            if (rest.isNotEmpty()) text += "\nSonra: " + rest.take(3).joinToString(", ") { it.title }
            b = base(c, CH_ONGOING, "Sıradaki görev · ${done + 1}/${ts.size}", text)
                .setContentText(cur.title)
                .setOngoing(true)
                .addAction(0, "Yaptım ✓", act(c, "done", cur.id, 1))
            if (rest.isNotEmpty()) b.addAction(0, "Atla", act(c, "skip", cur.id, 2))
        }
        b.setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(pub)
            .setContentIntent(open(c, null))
        nm.notify(NID_OG, b.build())
    }

    /** Bildirime sabitlenmiş not. */
    fun pinned(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val id = Store.pinnedNote()
        val n = if (id == 0L) null else Store.notes().firstOrNull { it.id == id }
        if (n == null) { nm.cancel(NID_PIN); return }
        val body = n.body.ifBlank { n.title }
        val b = base(c, CH_ONGOING, n.title.ifBlank { "Not" }, body)
            .setContentText(body.lineSequence().firstOrNull() ?: "")
            .setOngoing(true).setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion(c, CH_ONGOING, "Sabitlenmiş not", "Görmek için telefonun kilidini aç"))
            .setContentIntent(open(c, null))
            .addAction(0, "Kaldır", act(c, "unpin", id, 9))
        nm.notify(NID_PIN, b.build())
    }

    fun morning(c: Context) {
        val today = LocalDate.now().toEpochDay()
        val n = Store.tasks().size
        val title = Coach.greeting(LocalTime.now().hour, Store.str("name")) + " · ${Store.days()}. gün serisi"
        var text = "“${Coach.quoteOfDay(today)}”"
        if (n > 0) text += "\nBugün $n görevin var."
        post(c, 9001, base(c, CH_COACH, title, text).setAutoCancel(true).setContentIntent(open(c, null)))
    }

    fun evening(c: Context) {
        val today = LocalDate.now().toEpochDay()
        val ts = Store.tasks()
        val rem = ts.filter { !Store.isDone(today, it.id) }
        val done = ts.size - rem.size
        val text = when {
            ts.isEmpty() -> "Günü kısaca değerlendir: nasıl geçti? Günlüğüne birkaç satır yaz."
            rem.isEmpty() -> "Bugünkü ${ts.size} görevin de tamam 🎉 İstersen günlüğüne birkaç satır yaz."
            else -> "$done/${ts.size} tamam. Kalan: ${rem.take(3).joinToString(", ") { it.title }}. Gün bitmeden küçük bir adım at."
        }
        post(c, 9002, base(c, CH_COACH, "Gün sonu değerlendirmesi", text).setAutoCancel(true).setContentIntent(open(c, "journal")))
    }

    fun risk(c: Context) {
        post(c, 9003, base(c, CH_COACH, "Zor saat yaklaşıyor",
            "Dürtü gelirse dokun: 2 dakikalık nefes egzersizi seni bekliyor.")
            .setAutoCancel(true).setContentIntent(open(c, "sos")))
    }

    fun weekly(c: Context) {
        post(c, 9005, base(c, CH_COACH, "Haftalık özet", Store.weekSummary()).setAutoCancel(true).setContentIntent(open(c, null)))
    }

    /** Her sayaç için ulaştığı en son kilometre taşını (bir kez) bildirir. */
    fun milestones(c: Context) {
        val stealth = Store.bool("stealth", false)
        for (t in Store.trackers()) {
            val days = ((System.currentTimeMillis() - t.start) / 86_400_000L).toInt()
            val n = Coach.prevMilestone(days)
            if (n <= 0) continue
            val tag = "${t.start}|$n"
            if (Store.str("ml_${t.id}") == tag) continue
            Store.setStr("ml_${t.id}", tag)
            val title = if (stealth) "🎯 Hedefine ulaştın" else "🏆 ${t.emoji} ${t.name}: ${Coach.milestoneName(n)}!"
            post(c, 9400 + (t.id % 50).toInt(), base(c, CH_MILE, title, "$n gündür devam ediyorsun. ${Coach.milestoneNote(n)}")
                .setAutoCancel(true).setContentIntent(open(c, null)))
        }
    }
}
