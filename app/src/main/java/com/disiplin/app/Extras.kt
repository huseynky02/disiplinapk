package com.disiplin.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Başlatıcı ikonunu ve adını değiştirir (activity-alias açıp kapatarak). */
object AppIcon {
    fun apply(c: Context, logo: Int, label: Int) {
        val pm = c.packageManager
        fun cn(a: Int, b: Int) = ComponentName(c.packageName, "com.disiplin.app.Alias_${a}_${b}")
        pm.setComponentEnabledSetting(cn(logo, label), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (a in 0..7) for (b in 0..2) {
            if (a == logo && b == label) continue
            pm.setComponentEnabledSetting(cn(a, b), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}

/** İlerleme kartını görsel olarak paylaşır. */
object Share {
    fun card(c: Context, bgRes: Int?, accent: Int, big: String, label: String, sub: String) {
        val s = 1080
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (bgRes != null) {
            val src = BitmapFactory.decodeResource(c.resources, bgRes)
            val top = (src.height - src.width) / 2
            cv.drawBitmap(src, Rect(0, top, src.width, top + src.width), Rect(0, 0, s, s), p)
            p.color = Color.argb(110, 0, 0, 0)
            cv.drawRect(0f, 0f, s.toFloat(), s.toFloat(), p)
        } else {
            p.shader = LinearGradient(0f, 0f, s.toFloat(), s.toFloat(), Color.rgb(20, 24, 48), accent, Shader.TileMode.CLAMP)
            cv.drawRect(0f, 0f, s.toFloat(), s.toFloat(), p)
            p.shader = null
        }
        p.textAlign = Paint.Align.CENTER
        p.color = Color.WHITE
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = 420f
        cv.drawText(big, s / 2f, 600f, p)
        p.textSize = 72f
        p.color = accent
        cv.drawText(label, s / 2f, 700f, p)
        p.typeface = Typeface.DEFAULT
        p.color = Color.argb(210, 255, 255, 255)
        p.textSize = 48f
        cv.drawText(sub, s / 2f, 860f, p)
        p.textSize = 36f
        p.color = Color.argb(150, 255, 255, 255)
        cv.drawText("Disiplin", s / 2f, 1000f, p)

        val dir = File(c.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "card.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        c.startActivity(Intent.createChooser(i, "Paylaş"))
    }
}

/** Parola korumalı, şifreli yedek dosyası. */
object Backup {
    private const val MAGIC = "DSPB1"

    private fun key(pw: String, salt: ByteArray): SecretKeySpec = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pw.toCharArray(), salt, 100_000, 256)).encoded, "AES"
    )

    private fun noteObj(n: Note) = JSONObject().put("id", n.id).put("t", n.title).put("b", n.body).put("u", n.updated)

    fun export(pw: String): ByteArray {
        val (plain, locked) = Store.notesForBackup()
        val root = JSONObject()
            .put("prefs", Store.dumpPrefs())
            .put("notes", JSONArray().also { a -> plain.forEach { a.put(noteObj(it)) } })
            .put("locked", JSONArray().also { a -> locked.forEach { a.put(noteObj(it)) } })
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(pw, salt), GCMParameterSpec(128, iv))
        return MAGIC.toByteArray() + salt + iv + cipher.doFinal(root.toString().toByteArray(Charsets.UTF_8))
    }

    /** Kullanıcıya gösterilecek sonuç mesajını döndürür. */
    fun import(c: Context, bytes: ByteArray, pw: String): String {
        val m = MAGIC.length
        if (bytes.size < m + 28 || String(bytes, 0, m) != MAGIC) return "Bu bir Disiplin yedeği değil."
        val root = try {
            val salt = bytes.copyOfRange(m, m + 16)
            val iv = bytes.copyOfRange(m + 16, m + 28)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(pw, salt), GCMParameterSpec(128, iv))
            JSONObject(String(cipher.doFinal(bytes, m + 28, bytes.size - m - 28), Charsets.UTF_8))
        } catch (e: Exception) { return "Parola yanlış ya da dosya bozuk." }
        return try {
            Store.loadPrefs(root.getJSONArray("prefs"))
            var count = 0
            var skipped = 0
            val notes = root.getJSONArray("notes")
            for (i in 0 until notes.length()) {
                val o = notes.getJSONObject(i)
                if (Store.saveNote(Note(o.getLong("id"), o.getString("t"), o.getString("b"), false, o.optLong("u")), false) >= 0) count++
            }
            val locked = root.getJSONArray("locked")
            for (i in 0 until locked.length()) {
                val o = locked.getJSONObject(i)
                if (Store.hasPin() && Store.saveNote(Note(o.getLong("id"), o.getString("t"), o.getString("b"), true, o.optLong("u")), false) >= 0) count++
                else skipped++
            }
            Alarms.scheduleAll(c)
            Notifs.ongoing(c)
            Notifs.pinned(c)
            "Geri yüklendi: $count not." + if (skipped > 0) " $skipped kilitli not için önce Kilitli Arşiv PIN'i belirleyip yedeği tekrar yükle." else ""
        } catch (e: Exception) { "Geri yükleme sırasında hata oluştu." }
    }
}
