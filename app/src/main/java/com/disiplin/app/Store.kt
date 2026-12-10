package com.disiplin.app

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class Task(val id: Long, val title: String, val created: Long, val order: Int)
data class Note(val id: Long, val title: String, val body: String, val locked: Boolean = false, val updated: Long = 0L)
data class Tracker(val id: Long, val name: String, val emoji: String, val start: Long)
data class Relapse(val tid: Long, val start: Long, val end: Long, val trigger: String, val note: String)
class TStats(
    val best: Long, val avg: Long, val cleanDays: Int, val resets: Int,
    val triggers: List<Pair<String, Int>>, val hours: IntArray
)

/** Ekranlar arası geçici arayüz durumu. */
object UiState {
    var sos by mutableStateOf(false)
    var journal by mutableStateOf(false)
    var progress by mutableStateOf(false)
    var appLocked by mutableStateOf(false)
}

object Store {
    private const val DAY = 86_400_000L
    private val NOBACKUP = setOf("pin_salt", "pin_hash", "fails", "lock_until", "bio")
    private lateinit var sp: SharedPreferences
    private lateinit var ctx: Context
    val rev = mutableIntStateOf(0)
    var vaultOpen by mutableStateOf(false)
    private var noteCache: List<Note>? = null
    private var vaultCache: List<Note>? = null

    @Synchronized
    fun init(c: Context) {
        if (!::sp.isInitialized) {
            ctx = c.applicationContext
            sp = ctx.getSharedPreferences("d", 0)
            migrateNotes()
            migrateTrackers()
        }
        if (sp.getLong("ss", 0) == 0L) sp.edit().putLong("ss", System.currentTimeMillis()).apply()
    }

    private fun put(f: SharedPreferences.Editor.() -> Unit) {
        sp.edit().apply(f).apply()
        rev.intValue++
        StreakWidget.refresh(ctx)
    }

    private fun nid(): Long {
        val n = sp.getLong("nid", 1)
        sp.edit().putLong("nid", n + 1).apply()
        return n
    }

    private fun arr(k: String) = JSONArray(sp.getString(k, "[]"))
    private fun today() = LocalDate.now().toEpochDay()
    private fun dayOf(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    private fun hourOf(ms: Long): Int = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).hour

    // ---------- Ayarlar ----------
    fun bool(k: String, d: Boolean) = sp.getBoolean(k, d)
    fun int(k: String, d: Int) = sp.getInt(k, d)
    fun str(k: String, d: String = ""): String = sp.getString(k, d) ?: d
    fun setBool(k: String, v: Boolean) = put { putBoolean(k, v) }
    fun setInt(k: String, v: Int) = put { putInt(k, v) }
    fun setStr(k: String, v: String) = put { putString(k, v) }

    // ---------- Görevler (her gün tekrarlanır, sıralıdır) ----------
    fun tasks(): List<Task> {
        val a = arr("tasks")
        return List(a.length()) {
            val o = a.getJSONObject(it)
            Task(o.getLong("id"), o.getString("t"), o.getLong("c"), o.optInt("o", it))
        }.sortedWith(compareBy({ it.order }, { it.id }))
    }

    private fun saveTasks(l: List<Task>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("t", it.title).put("c", it.created).put("o", it.order)) }
        put { putString("tasks", a.toString()) }
        Notifs.ongoing(ctx)
    }

    fun addTask(title: String) {
        val l = tasks()
        saveTasks(l + Task(nid(), title, today(), (l.maxOfOrNull { it.order } ?: -1) + 1))
    }

    fun updateTask(id: Long, title: String) = saveTasks(tasks().map { if (it.id == id) it.copy(title = title) else it })

    fun delTask(id: Long) {
        saveTasks(tasks().filter { it.id != id })
        Alarms.cancelLegacy(ctx, id)
    }

    fun moveTask(id: Long, dir: Int) {
        val l = tasks().toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + dir
        if (i < 0 || j < 0 || j >= l.size) return
        java.util.Collections.swap(l, i, j)
        saveTasks(l.mapIndexed { k, t -> t.copy(order = k) })
    }

    fun isDone(day: Long, id: Long) = sp.getStringSet("done", emptySet())!!.contains("$day|$id")

    fun toggle(day: Long, id: Long) {
        val s = sp.getStringSet("done", emptySet())!!.toMutableSet()
        val k = "$day|$id"
        if (!s.remove(k)) s.add(k)
        put { putStringSet("done", s) }
        Notifs.ongoing(ctx)
    }

    private fun skippedToday(): Set<Long> {
        val d = today()
        return sp.getStringSet("skip", emptySet())!!.mapNotNull {
            val p = it.split("|")
            if (p.size == 2 && p[0] == d.toString()) p[1].toLongOrNull() else null
        }.toSet()
    }

    fun skip(id: Long) {
        val d = today()
        val s = sp.getStringSet("skip", emptySet())!!.filter { it.startsWith("$d|") }.toMutableSet()
        s.add("$d|$id")
        put { putStringSet("skip", s) }
        Notifs.ongoing(ctx)
    }

    /** Bugün sıradaki yapılmamış görev (atlananlar sona kalır). */
    fun currentTask(): Task? {
        val d = today()
        val pending = tasks().filter { !isDone(d, it.id) }
        if (pending.isEmpty()) return null
        val sk = skippedToday()
        pending.firstOrNull { it.id !in sk }?.let { return it }
        sp.edit().remove("skip").apply()
        return pending.first()
    }

    /** (yapıldı, kaçırıldı) */
    fun taskStats(t: Task): Pair<Int, Int> {
        val today = today()
        val past = (t.created until today).toList()
        val doneToday = if (isDone(today, t.id)) 1 else 0
        val donePast = past.count { isDone(it, t.id) }
        return (donePast + doneToday) to (past.size - donePast)
    }

    fun taskStreak(t: Task): Int {
        val today = today()
        var d = if (isDone(today, t.id)) today else today - 1
        var n = 0
        while (d >= t.created && isDone(d, t.id)) { n++; d-- }
        return n
    }

    fun dayRate(day: Long): Float? {
        val l = tasks().filter { it.created <= day }
        if (l.isEmpty()) return null
        return l.count { isDone(day, it.id) }.toFloat() / l.size
    }

    private fun dayFull(ts: List<Task>, done: Set<String>, d: Long): Boolean? {
        val l = ts.filter { it.created <= d }
        if (l.isEmpty()) return null
        return l.all { done.contains("$d|${it.id}") }
    }

    /** Disiplin serisi: tüm görevleri tamamladığın ardışık gün sayısı (otomatik). */
    fun disciplineStreak(): Int {
        val ts = tasks()
        val done = sp.getStringSet("done", emptySet())!!
        var d = today()
        if (dayFull(ts, done, d) != true) d--
        var n = 0
        while (n < 3000 && dayFull(ts, done, d) == true) { n++; d-- }
        return n
    }

    fun bestDiscipline(): Int {
        val ts = tasks()
        if (ts.isEmpty()) return 0
        val done = sp.getStringSet("done", emptySet())!!
        var best = 0
        var cur = 0
        for (d in ts.minOf { it.created }..today()) {
            if (dayFull(ts, done, d) == true) { cur++; if (cur > best) best = cur } else cur = 0
        }
        return best
    }

    fun days(): Int = disciplineStreak()

    // ---------- Sayaçlar (NoFap vb.) ----------
    private fun migrateTrackers() {
        if (sp.contains("trackers")) return
        val s = sp.getLong("ss", 0L).let { if (it == 0L) System.currentTimeMillis() else it }
        val a = JSONArray().put(JSONObject().put("id", 1000).put("n", "NoFap").put("e", "🛡️").put("s", s))
        sp.edit().putString("trackers", a.toString()).apply()
    }

    fun trackers(): List<Tracker> {
        val a = arr("trackers")
        return List(a.length()) {
            val o = a.getJSONObject(it)
            Tracker(o.getLong("id"), o.getString("n"), o.getString("e"), o.getLong("s"))
        }
    }

    fun tracker(id: Long): Tracker? = trackers().firstOrNull { it.id == id }

    private fun saveTrackers(l: List<Tracker>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("e", it.emoji).put("s", it.start)) }
        put { putString("trackers", a.toString()) }
        Alarms.scheduleMilestone(ctx)
    }

    fun addTracker(name: String, emoji: String, start: Long): Long {
        val id = nid()
        saveTrackers(trackers() + Tracker(id, name, emoji, start))
        return id
    }

    fun updateTracker(id: Long, name: String, emoji: String) =
        saveTrackers(trackers().map { if (it.id == id) it.copy(name = name, emoji = emoji) else it })

    fun setTrackerStart(id: Long, start: Long) =
        saveTrackers(trackers().map { if (it.id == id) it.copy(start = start) else it })

    fun delTracker(id: Long) {
        saveTrackers(trackers().filter { it.id != id })
        val r = JSONArray()
        val a = arr("relapses")
        for (i in 0 until a.length()) if (a.getJSONObject(i).getLong("t") != id) r.put(a.getJSONObject(i))
        val u = sp.getStringSet("urges", emptySet())!!.filter { !it.startsWith("$id|") }.toSet()
        put { putString("relapses", r.toString()); putStringSet("urges", u) }
    }

    fun relapses(tid: Long): List<Relapse> {
        val a = arr("relapses")
        return List(a.length()) { a.getJSONObject(it) }.filter { it.getLong("t") == tid }
            .map { Relapse(tid, it.getLong("s"), it.getLong("e"), it.optString("g"), it.optString("n")) }
            .sortedByDescending { it.end }
    }

    fun resetTracker(tid: Long, trigger: String, note: String) {
        val t = tracker(tid) ?: return
        val now = System.currentTimeMillis()
        val a = arr("relapses")
        a.put(JSONObject().put("t", tid).put("s", t.start).put("e", now).put("g", trigger).put("n", note))
        put { putString("relapses", a.toString()) }
        setTrackerStart(tid, now)
    }

    fun urge(tid: Long, day: Long): Int? =
        sp.getStringSet("urges", emptySet())!!.firstOrNull { it.startsWith("$tid|$day|") }
            ?.substringAfterLast('|')?.toIntOrNull()

    fun setUrge(tid: Long, day: Long, level: Int) {
        val s = sp.getStringSet("urges", emptySet())!!.toMutableSet()
        s.removeAll { it.startsWith("$tid|$day|") }
        s.add("$tid|$day|$level")
        put { putStringSet("urges", s) }
    }

    fun urgeAvg(tid: Long, n: Int = 14): Double? {
        val t = today()
        val l = (0 until n).mapNotNull { urge(tid, t - it) }
        return if (l.isEmpty()) null else l.average()
    }

    fun trackerStats(t: Tracker): TStats {
        val r = relapses(t.id)
        val cur = (System.currentTimeMillis() - t.start).coerceAtLeast(0L)
        val durs = r.map { it.end - it.start }
        val all = durs + cur
        val hours = IntArray(24)
        r.forEach { hours[hourOf(it.end)]++ }
        return TStats(
            best = maxOf(durs.maxOrNull() ?: 0L, cur),
            avg = all.sum() / all.size,
            cleanDays = (all.sum() / DAY).toInt(),
            resets = r.size,
            triggers = r.filter { it.trigger.isNotBlank() }.groupingBy { it.trigger }.eachCount()
                .toList().sortedByDescending { it.second },
            hours = hours
        )
    }

    /** (temiz günler, sıfırlama günleri) */
    fun calendar(t: Tracker): Pair<Set<Long>, Set<Long>> {
        val now = System.currentTimeMillis()
        val clean = HashSet<Long>()
        val reds = HashSet<Long>()
        val floor = today() - 100
        val spans = relapses(t.id).map { it.start to it.end } + (t.start to now)
        spans.forEach { (s, e) ->
            var sd = dayOf(s)
            if (s > java.time.LocalDate.ofEpochDay(sd).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()) sd++
            val ed = dayOf(e)
            var d = maxOf(sd, floor)
            while (d < ed) { clean.add(d); d++ }
        }
        relapses(t.id).forEach { reds.add(dayOf(it.end)) }
        return clean to reds
    }

    /** Sıfırlama ve atlatılan dürtülerin en yoğun olduğu saat (yeterli veri yoksa null). */
    fun riskHour(): Int? {
        val h = IntArray(24)
        var total = 0
        trackers().forEach { t -> relapses(t.id).forEach { h[hourOf(it.end)] += 2; total += 2 } }
        sp.getStringSet("wins", emptySet())!!.forEach { s -> s.toLongOrNull()?.let { h[hourOf(it)]++; total++ } }
        if (total < 3) return null
        return h.indices.maxByOrNull { h[it] }
    }

    // ---------- Ruh hali, mikro görev, zaferler, nedenler ----------
    fun mood(day: Long): Int? =
        sp.getStringSet("mood", emptySet())!!.firstOrNull { it.startsWith("$day|") }?.substringAfter('|')?.toIntOrNull()

    fun setMood(day: Long, score: Int) {
        val s = sp.getStringSet("mood", emptySet())!!.toMutableSet()
        s.removeAll { it.startsWith("$day|") }
        s.add("$day|$score")
        put { putStringSet("mood", s) }
    }

    fun microDone(day: Long) = sp.getStringSet("micro", emptySet())!!.contains("$day")
    fun toggleMicro(day: Long) {
        val s = sp.getStringSet("micro", emptySet())!!.toMutableSet()
        if (!s.remove("$day")) s.add("$day")
        put { putStringSet("micro", s) }
    }

    fun winCount() = sp.getStringSet("wins", emptySet())!!.size
    fun addWin() {
        val s = sp.getStringSet("wins", emptySet())!!.toMutableSet()
        s.add(System.currentTimeMillis().toString())
        put { putStringSet("wins", s) }
    }

    fun reasons(): List<String> = arr("reasons").let { a -> List(a.length()) { a.getString(it) } }
    fun addReason(r: String) = put { putString("reasons", JSONArray(reasons() + r).toString()) }
    fun delReason(i: Int) = put { putString("reasons", JSONArray(reasons().filterIndexed { idx, _ -> idx != i }).toString()) }

    /** Haftalık özet metni. */
    fun weekSummary(): String {
        val t = today()
        val rates = (0..6).mapNotNull { dayRate(t - it) }
        val moods = (0..6).mapNotNull { mood(t - it) }
        val sb = StringBuilder()
        sb.append(if (rates.isEmpty()) "Bu hafta görev eklemedin." else "Görevlerin %" + (rates.average() * 100).toInt() + " tamamlandı.")
        if (moods.isNotEmpty()) sb.append(" Ruh hali ortalaman %.1f/5.".format(moods.average()))
        sb.append(" Disiplin serin ${disciplineStreak()} gün.")
        return sb.toString()
    }

    // ---------- Notlar: her not kendi dosyasında ----------
    private fun dir(): File = File(ctx.filesDir, "notes").apply { mkdirs() }

    private fun noteJson(n: Note) =
        JSONObject().put("id", n.id).put("t", n.title).put("b", n.body).put("u", n.updated).toString()

    private fun parse(s: String, locked: Boolean): Note? = try {
        val o = JSONObject(s)
        Note(o.getLong("id"), o.getString("t"), o.getString("b"), locked, o.optLong("u", 0L))
    } catch (e: Exception) { null }

    private fun writeAtomic(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) { f.writeBytes(bytes); tmp.delete() }
    }

    private fun migrateNotes() {
        val old = sp.getString("notes", null) ?: return
        try {
            val a = JSONArray(old)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val n = Note(o.getLong("id"), o.getString("t"), o.getString("b"), false,
                    System.currentTimeMillis() - (a.length() - i) * 1000L)
                writeAtomic(File(dir(), "${n.id}.json"), noteJson(n).toByteArray())
            }
            sp.edit().remove("notes").apply()
        } catch (e: Exception) { }
    }

    fun notes(): List<Note> = noteCache ?: (dir().listFiles()?.filter { it.extension == "json" }.orEmpty()
        .mapNotNull { parse(it.readText(), false) }.sortedByDescending { it.updated }).also { noteCache = it }

    fun lockedCount(): Int = dir().listFiles()?.count { it.extension == "lock" } ?: 0

    fun lockedNotes(): List<Note> {
        if (!vaultOpen) return emptyList()
        return vaultCache ?: (dir().listFiles()?.filter { it.extension == "lock" }.orEmpty()
            .mapNotNull { f -> try { parse(Vault.decrypt(f.readBytes()), true) } catch (e: Exception) { null } }
            .sortedByDescending { it.updated }).also { vaultCache = it }
    }

    fun notesForBackup(): Pair<List<Note>, List<Note>> = notes() to lockedNotes()

    fun pinnedNote(): Long = sp.getLong("pin_note", 0L)

    fun setPinnedNote(id: Long) {
        put { putLong("pin_note", id) }
        Notifs.pinned(ctx)
    }

    /** Başarılıysa notun id'si, olmazsa -1. */
    fun saveNote(n0: Note, touch: Boolean = true): Long {
        return try {
            val id = if (n0.id == 0L) nid() else n0.id
            val n = n0.copy(id = id, updated = if (touch) System.currentTimeMillis() else n0.updated)
            val plain = File(dir(), "$id.json")
            val lock = File(dir(), "$id.lock")
            if (n.locked) {
                writeAtomic(lock, Vault.encrypt(noteJson(n)))
                plain.delete()
            } else {
                writeAtomic(plain, noteJson(n).toByteArray())
                lock.delete()
            }
            noteCache = null; vaultCache = null
            if (n.locked && pinnedNote() == id) setPinnedNote(0) else put { }
            Notifs.pinned(ctx)
            id
        } catch (e: Exception) { -1L }
    }

    fun delNote(id: Long) {
        File(dir(), "$id.json").delete()
        File(dir(), "$id.lock").delete()
        noteCache = null; vaultCache = null
        if (pinnedNote() == id) setPinnedNote(0) else put { }
    }

    // ---------- Kilitli arşiv: PIN ----------
    fun hasPin() = sp.contains("pin_hash")

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)).encoded

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val h = hash(pin, salt)
        put {
            putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            putString("pin_hash", Base64.encodeToString(h, Base64.NO_WRAP))
            putInt("fails", 0); putLong("lock_until", 0L)
        }
    }

    fun lockRemaining(): Long = (sp.getLong("lock_until", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)
    fun attemptsLeft(): Int = (5 - sp.getInt("fails", 0)).coerceAtLeast(0)

    /** 0 = doğru, 1 = yanlış, 2 = geçici kilit. [open] doğruysa arşivi de açar. */
    fun checkPin(pin: String, open: Boolean = true): Int {
        if (lockRemaining() > 0) return 2
        val salt = Base64.decode(sp.getString("pin_salt", "") ?: "", Base64.NO_WRAP)
        val want = Base64.decode(sp.getString("pin_hash", "") ?: "", Base64.NO_WRAP)
        if (MessageDigest.isEqual(hash(pin, salt), want)) {
            sp.edit().putInt("fails", 0).putLong("lock_until", 0L).apply()
            if (open) openVault()
            return 0
        }
        val f = sp.getInt("fails", 0) + 1
        val wait = if (f >= 5) minOf(30_000L * (1L shl minOf(f - 5, 5)), 900_000L) else 0L
        sp.edit().putInt("fails", f).putLong("lock_until", if (wait > 0) System.currentTimeMillis() + wait else 0L).apply()
        return if (wait > 0) 2 else 1
    }

    fun openVault() { vaultCache = null; vaultOpen = true }
    fun lockVault() { vaultCache = null; vaultOpen = false }

    /** PIN unutulduysa: tüm kilitli notları siler ve arşivi sıfırlar. */
    fun resetVault() {
        dir().listFiles()?.filter { it.extension == "lock" }?.forEach { it.delete() }
        vaultCache = null; vaultOpen = false
        put {
            remove("pin_salt"); remove("pin_hash"); remove("fails"); remove("lock_until"); remove("bio")
            remove("app_lock")
        }
    }

    // ---------- Yedekleme ----------
    fun dumpPrefs(): JSONArray {
        val a = JSONArray()
        for ((k, v) in sp.all) {
            if (k in NOBACKUP || k.startsWith("ml_")) continue
            val o = JSONObject().put("k", k)
            val ok = when (v) {
                is String -> { o.put("t", "s").put("v", v); true }
                is Int -> { o.put("t", "i").put("v", v); true }
                is Long -> { o.put("t", "l").put("v", v); true }
                is Boolean -> { o.put("t", "b").put("v", v); true }
                is Set<*> -> { o.put("t", "ss").put("v", JSONArray(v.map { it.toString() })); true }
                else -> false
            }
            if (ok) a.put(o)
        }
        return a
    }

    fun loadPrefs(a: JSONArray) {
        val nidNow = sp.getLong("nid", 1L)
        val e = sp.edit()
        for (k in sp.all.keys.toList()) if (k !in NOBACKUP) e.remove(k)
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val k = o.getString("k")
            if (k in NOBACKUP) continue
            when (o.getString("t")) {
                "s" -> e.putString(k, o.getString("v"))
                "i" -> e.putInt(k, o.getInt("v"))
                "l" -> e.putLong(k, if (k == "nid") maxOf(nidNow, o.getLong("v")) else o.getLong("v"))
                "b" -> e.putBoolean(k, o.getBoolean("v"))
                "ss" -> {
                    val arr = o.getJSONArray("v")
                    val set = HashSet<String>()
                    for (j in 0 until arr.length()) set.add(arr.getString(j))
                    e.putStringSet(k, set)
                }
            }
        }
        e.apply()
        noteCache = null; vaultCache = null
        rev.intValue++
    }
}
