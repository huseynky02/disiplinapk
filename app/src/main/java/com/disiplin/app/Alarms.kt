package com.disiplin.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Alarms {
    const val K_MORNING = "morning"
    const val K_EVENING = "evening"
    const val K_RISK = "risk"
    const val K_MILE = "mile"
    const val K_MID = "mid"
    const val K_WEEKLY = "weekly"
    const val C_MORNING = -1
    const val C_EVENING = -2
    const val C_RISK = -3
    const val C_MILE = -4
    const val C_MID = -5
    const val C_WEEKLY = -6

    private fun pi(c: Context, code: Int, kind: String): PendingIntent =
        PendingIntent.getBroadcast(
            c, code, Intent(c, AlarmReceiver::class.java).putExtra("k", kind),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun setAt(c: Context, at: Long, p: PendingIntent) =
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)

    private fun nextAt(h: Int, m: Int): Long {
        var at = LocalDateTime.now().withHour(h).withMinute(m).withSecond(0).withNano(0)
        if (!at.isAfter(LocalDateTime.now().plusSeconds(5))) at = at.plusDays(1)
        return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun schedule(c: Context, code: Int, kind: String, h: Int, m: Int) = setAt(c, nextAt(h, m), pi(c, code, kind))

    fun cancel(c: Context, code: Int) =
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, code, ""))

    /** v2'nin saatli görev alarmlarını temizler. */
    fun cancelLegacy(c: Context, id: Long) {
        cancel(c, id.toInt()); cancel(c, 1_000_000 + id.toInt()); cancel(c, 2_000_000 + id.toInt())
    }

    fun scheduleWeekly(c: Context) {
        var d = LocalDate.now()
        while (d.dayOfWeek != DayOfWeek.SUNDAY) d = d.plusDays(1)
        var at = d.atTime(20, 0)
        if (!at.isAfter(LocalDateTime.now().plusSeconds(5))) at = at.plusDays(7)
        setAt(c, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi(c, C_WEEKLY, K_WEEKLY))
    }

    fun scheduleMilestone(c: Context) {
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        var best = Long.MAX_VALUE
        for (t in Store.trackers()) {
            val n = Coach.MILESTONES.firstOrNull { t.start + it * day > now + 60_000L } ?: continue
            val at = t.start + n * day
            if (at < best) best = at
        }
        if (best == Long.MAX_VALUE || !Store.bool("ms_on", true)) { cancel(c, C_MILE); return }
        setAt(c, best, pi(c, C_MILE, K_MILE))
    }

    fun scheduleAll(c: Context) {
        cancel(c, 0)
        Store.tasks().forEach { cancelLegacy(c, it.id) }
        if (Store.bool("m_on", true)) schedule(c, C_MORNING, K_MORNING, Store.int("m_h", 8), Store.int("m_m", 30))
        else cancel(c, C_MORNING)
        if (Store.bool("e_on", true)) schedule(c, C_EVENING, K_EVENING, Store.int("e_h", 21), Store.int("e_m", 0))
        else cancel(c, C_EVENING)
        if (Store.bool("r_on", false)) schedule(c, C_RISK, K_RISK, Store.int("r_h", 23), Store.int("r_m", 0))
        else cancel(c, C_RISK)
        schedule(c, C_MID, K_MID, 0, 1)
        if (Store.bool("w_on", true)) scheduleWeekly(c) else cancel(c, C_WEEKLY)
        scheduleMilestone(c)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        Notifs.ensureChannels(c)
        when (i.getStringExtra("k")) {
            Alarms.K_MORNING -> if (Store.bool("m_on", true)) {
                Notifs.morning(c)
                Alarms.schedule(c, Alarms.C_MORNING, Alarms.K_MORNING, Store.int("m_h", 8), Store.int("m_m", 30))
            }
            Alarms.K_EVENING -> if (Store.bool("e_on", true)) {
                Notifs.evening(c)
                Alarms.schedule(c, Alarms.C_EVENING, Alarms.K_EVENING, Store.int("e_h", 21), Store.int("e_m", 0))
            }
            Alarms.K_RISK -> if (Store.bool("r_on", false)) {
                Notifs.risk(c)
                Alarms.schedule(c, Alarms.C_RISK, Alarms.K_RISK, Store.int("r_h", 23), Store.int("r_m", 0))
            }
            Alarms.K_MID -> {
                Notifs.ongoing(c)
                Alarms.schedule(c, Alarms.C_MID, Alarms.K_MID, 0, 1)
            }
            Alarms.K_WEEKLY -> if (Store.bool("w_on", true)) {
                Notifs.weekly(c)
                Alarms.scheduleWeekly(c)
            }
            Alarms.K_MILE -> {
                Notifs.milestones(c)
                Alarms.scheduleMilestone(c)
            }
        }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        val id = i.getLongExtra("id", 0L)
        when (i.action) {
            "done" -> {
                val d = LocalDate.now().toEpochDay()
                if (!Store.isDone(d, id)) Store.toggle(d, id) else Notifs.ongoing(c)
            }
            "skip" -> Store.skip(id)
            "unpin" -> Store.setPinnedNote(0L)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        Notifs.ensureChannels(c)
        Alarms.scheduleAll(c)
        Notifs.ongoing(c)
        Notifs.pinned(c)
    }
}
