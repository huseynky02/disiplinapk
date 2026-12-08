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
import java.time.LocalDate
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class Task(val id: Long, val title: String, val h: Int, val m: Int, val created: Long)
data class Note(val id: Long, val title: String, val body: String, val locked: Boolean = false, val updated: Long = 0L)

/** Ekranlar arası geçici arayüz durumu. */
object UiState {
    var sos by mutableStateOf(false)
}

object Store {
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
        }
        if (sp.getLong("ss", 0) == 0L) sp.edit().putLong("ss", System.currentTimeMillis()).apply()
    }

    private fun put(f: android.content.SharedPreferences.Editor.() -> Unit) {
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

    // ---------- Ayarlar ----------
    fun bool(k: String, d: Boolean) = sp.getBoolean(k, d)
    fun int(k: String, d: Int) = sp.getInt(k, d)
    fun str(k: String, d: String = ""): String = sp.getString(k, d) ?: d
    fun setBool(k: String, v: Boolean) = put { putBoolean(k, v) }
    fun setInt(k: String, v: Int) = put { putInt(k, v) }
    fun setStr(k: String, v: String) = put { putString(k, v) }

    // ---------- Sayaç ----------
    val start get() = sp.getLong("ss", 0)
    fun days(): Int = ((System.currentTimeMillis() - start) / 86_400_000L).toInt().coerceAtLeast(0)
    fun hist(): List<Long> = arr("hist").let { a -> List(a.length()) { a.getLong(it) } }
    fun best() = maxOf(hist().maxOrNull() ?: 0L, System.currentTimeMillis() - start)
    fun reset() {
        val h = hist() + (System.currentTimeMillis() - start)
        put { putString("hist", JSONArray(h).toString()); putLong("ss", System.currentTimeMillis()) }
        Alarms.scheduleMilestone(ctx)
    }

    // ---------- Görevler ----------
    fun tasks(): List<Task> {
        val a = arr("tasks")
        return List(a.length()) {
            val o = a.getJSONObject(it)
            Task(o.getLong("id"), o.getString("t"), o.getInt("h"), o.getInt("m"), o.getLong("c"))
        }.sortedWith(compareBy({ it.h }, { it.m }, { it.id }))
    }

    private fun saveTasks(l: List<Task>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("t", it.title).put("h", it.h).put("m", it.m).put("c", it.created)) }
        put { putString("tasks", a.toString()) }
    }

    fun addTask(title: String, h: Int, m: Int) {
        val t = Task(nid(), title, h, m, LocalDate.now().toEpochDay())
        saveTasks(tasks() + t)
        Alarms.scheduleTask(ctx, t.id, t.title, t.h, t.m)
    }

    fun updateTask(id: Long, title: String, h: Int, m: Int) {
        saveTasks(tasks().map { if (it.id == id) it.copy(title = title, h = h, m = m) else it })
        Alarms.scheduleTask(ctx, id, title, h, m)
    }

    fun delTask(id: Long) {
        saveTasks(tasks().filter { it.id != id })
        Alarms.cancelTask(ctx, id)
    }

    fun isDone(day: Long, id: Long) = sp.getStringSet("done", emptySet())!!.contains("$day|$id")

    fun toggle(day: Long, id: Long) {
        val s = sp.getStringSet("done", emptySet())!!.toMutableSet()
        val k = "$day|$id"
        if (!s.remove(k)) s.add(k)
        put { putStringSet("done", s) }
    }

    /** (yapıldı, kaçırıldı) */
    fun stats(t: Task): Pair<Int, Int> {
        val today = LocalDate.now().toEpochDay()
        val past = (t.created until today).toList()
        val doneToday = if (isDone(today, t.id)) 1 else 0
        val donePast = past.count { isDone(it, t.id) }
        return (donePast + doneToday) to (past.size - donePast)
    }

    /** Arka arkaya kaç gündür yapılıyor (bugün yapılmadıysa dünden geriye sayar). */
    fun taskStreak(t: Task): Int {
        val today = LocalDate.now().toEpochDay()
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

    /** Başarılıysa true. */
    fun saveNote(n0: Note): Boolean {
        return try {
            val id = if (n0.id == 0L) nid() else n0.id
            val n = n0.copy(id = id, updated = System.currentTimeMillis())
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
            put { }
            true
        } catch (e: Exception) { false }
    }

    fun delNote(id: Long) {
        File(dir(), "$id.json").delete()
        File(dir(), "$id.lock").delete()
        noteCache = null; vaultCache = null
        put { }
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

    /** 0 = doğru, 1 = yanlış, 2 = geçici kilit */
    fun checkPin(pin: String): Int {
        if (lockRemaining() > 0) return 2
        val salt = Base64.decode(sp.getString("pin_salt", "") ?: "", Base64.NO_WRAP)
        val want = Base64.decode(sp.getString("pin_hash", "") ?: "", Base64.NO_WRAP)
        if (MessageDigest.isEqual(hash(pin, salt), want)) {
            sp.edit().putInt("fails", 0).putLong("lock_until", 0L).apply()
            openVault()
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
        put { remove("pin_salt"); remove("pin_hash"); remove("fails"); remove("lock_until"); remove("bio") }
    }
}
