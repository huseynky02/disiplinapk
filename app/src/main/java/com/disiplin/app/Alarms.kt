package com.disiplin.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object Alarms {
    const val K_TASK = "task"
    const val K_FOLLOW = "follow"
    const val K_MORNING = "morning"
    const val K_EVENING = "evening"
    const val K_RISK = "risk"
    const val K_MILE = "mile"
    const val C_MORNING = -1
    const val C_EVENING = -2
    const val C_RISK = -3
    const val C_MILE = -4
    private const val FOLLOW_BASE = 1_000_000
    private const val SNOOZE_BASE = 2_000_000

    private fun pi(c: Context, code: Int, kind: String, id: Long, t: String, h: Int, m: Int, once: Boolean = false): PendingIntent =
        PendingIntent.getBroadcast(
            c, code,
            Intent(c, AlarmReceiver::class.java)
                .putExtra("k", kind).putExtra("id", id).putExtra("t", t)
                .putExtra("h", h).putExtra("m", m).putExtra("once", once),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun setAt(c: Context, at: Long, p: PendingIntent) =
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)

    private fun nextAt(h: Int, m: Int): Long {
        var at = LocalDateTime.now().withHour(h).withMinute(m).withSecond(0).withNano(0)
        if (!at.isAfter(LocalDateTime.now().plusSeconds(5))) at = at.plusDays(1)
        return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun schedule(c: Context, code: Int, kind: String, id: Long, t: String, h: Int, m: Int) =
        setAt(c, nextAt(h, m), pi(c, code, kind, id, t, h, m))

    fun once(c: Context, code: Int, kind: String, id: Long, t: String, h: Int, m: Int, at: Long) =
        setAt(c, at, pi(c, code, kind, id, t, h, m, true))

    fun cancel(c: Context, code: Int) =
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, code, "", 0, "", 0, 0))

    fun scheduleTask(c: Context, id: Long, t: String, h: Int, m: Int) =
        schedule(c, id.toInt(), K_TASK, id, t, h, m)

    fun cancelTask(c: Context, id: Long) {
        cancel(c, id.toInt()); cancel(c, FOLLOW_BASE + id.toInt()); cancel(c, SNOOZE_BASE + id.toInt())
        c.getSystemService(NotificationManager::class.java).cancel(id.toInt())
    }

    fun scheduleFollow(c: Context, id: Long, t: String, h: Int, m: Int, at: Long) =
        once(c, FOLLOW_BASE + id.toInt(), K_FOLLOW, id, t, h, m, at)

    fun snooze(c: Context, id: Long, t: String, h: Int, m: Int, at: Long) =
        once(c, SNOOZE_BASE + id.toInt(), K_TASK, id, t, h, m, at)

    fun scheduleMilestone(c: Context) {
        val day = 86_400_000L
        val s = Store.start
        val next = Coach.MILESTONES.firstOrNull { s + it * day > System.currentTimeMillis() + 60_000L }
        if (next == null || !Store.bool("ms_on", true)) { cancel(c, C_MILE); return }
        once(c, C_MILE, K_MILE, next.toLong(), "", 0, 0, s + next * day)
    }

    fun scheduleAll(c: Context) {
        cancel(c, 0) // v1'den kalan eski akşam alarmı
        Store.tasks().forEach { scheduleTask(c, it.id, it.title, it.h, it.m) }
        if (Store.bool("m_on", true)) schedule(c, C_MORNING, K_MORNING, 0, "", Store.int("m_h", 8), Store.int("m_m", 30))
        else cancel(c, C_MORNING)
        if (Store.bool("e_on", true)) schedule(c, C_EVENING, K_EVENING, 0, "", Store.int("e_h", 21), Store.int("e_m", 0))
        else cancel(c, C_EVENING)
        if (Store.bool("r_on", false)) schedule(c, C_RISK, K_RISK, 0, "", Store.int("r_h", 23), Store.int("r_m", 0))
        else cancel(c, C_RISK)
        scheduleMilestone(c)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        Notifs.ensureChannels(c)
        val kind = i.getStringExtra("k") ?: Alarms.K_TASK
        val id = i.getLongExtra("id", 0L)
        val t = i.getStringExtra("t") ?: ""
        val h = i.getIntExtra("h", 9)
        val m = i.getIntExtra("m", 0)
        val once = i.getBooleanExtra("once", false)
        val today = LocalDate.now().toEpochDay()

        when (kind) {
            Alarms.K_TASK -> {
                val task = Store.tasks().firstOrNull { it.id == id }
                if (task == null) return // silinmiş görev: yeniden kurma
                if (!Store.isDone(today, id)) {
                    Notifs.task(c, task)
                    val followAt = System.currentTimeMillis() + 90 * 60_000L
                    val limit = LocalDate.now().atTime(22, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    if (!once && Store.bool("smart", true) && followAt < limit)
                        Alarms.scheduleFollow(c, id, task.title, task.h, task.m, followAt)
                }
                if (!once) Alarms.scheduleTask(c, task.id, task.title, task.h, task.m)
            }
            Alarms.K_FOLLOW -> {
                val task = Store.tasks().firstOrNull { it.id == id } ?: return
                if (!Store.isDone(today, id)) Notifs.followUp(c, task)
            }
            Alarms.K_MORNING -> {
                if (Store.bool("m_on", true)) {
                    Notifs.morning(c)
                    Alarms.schedule(c, Alarms.C_MORNING, Alarms.K_MORNING, 0, "", Store.int("m_h", 8), Store.int("m_m", 30))
                }
            }
            Alarms.K_EVENING -> {
                if (Store.bool("e_on", true)) {
                    Notifs.evening(c)
                    Alarms.schedule(c, Alarms.C_EVENING, Alarms.K_EVENING, 0, "", Store.int("e_h", 21), Store.int("e_m", 0))
                }
            }
            Alarms.K_RISK -> {
                if (Store.bool("r_on", false)) {
                    Notifs.risk(c)
                    Alarms.schedule(c, Alarms.C_RISK, Alarms.K_RISK, 0, "", Store.int("r_h", 23), Store.int("r_m", 0))
                }
            }
            Alarms.K_MILE -> {
                val n = id.toInt()
                if (Store.start + n * 86_400_000L <= System.currentTimeMillis() + 60_000L) Notifs.milestone(c, n)
                Alarms.scheduleMilestone(c)
            }
        }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        val id = i.getLongExtra("id", 0L)
        val t = i.getStringExtra("t") ?: ""
        val h = i.getIntExtra("h", 9)
        val m = i.getIntExtra("m", 0)
        val nm = c.getSystemService(NotificationManager::class.java)
        when (i.action) {
            "done" -> {
                val d = LocalDate.now().toEpochDay()
                if (!Store.isDone(d, id)) Store.toggle(d, id)
                nm.cancel(id.toInt())
            }
            "snooze" -> {
                Alarms.snooze(c, id, t, h, m, System.currentTimeMillis() + 30 * 60_000L)
                nm.cancel(id.toInt())
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        Notifs.ensureChannels(c)
        Alarms.scheduleAll(c)
    }
}
