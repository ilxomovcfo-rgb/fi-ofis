package uz.fiagents.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Token telefonda shifrlangan holda saqlanadi (Android Keystore, AES-GCM). Chatga ham, repoga ham chiqmaydi. */
object Store {
    private const val ALIAS = "fi_token_key"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("fi", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val old = ks.getKey(ALIAS, null)
        if (old is SecretKey) return old
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return g.generateKey()
    }

    fun setToken(ctx: Context, t: String?) {
        if (t.isNullOrEmpty()) {
            prefs(ctx).edit().remove("tok").apply()
            return
        }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(t.toByteArray(Charsets.UTF_8))
        prefs(ctx).edit().putString("tok", Base64.encodeToString(out, Base64.NO_WRAP)).apply()
    }

    fun token(ctx: Context): String? {
        val s = prefs(ctx).getString("tok", null) ?: return null
        return try {
            val b = Base64.decode(s, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
            String(c.doFinal(b, 12, b.size - 12), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    /** Xizmatning oxirgi aloqasi (holat ekranida ko'rsatiladi). */
    fun setStatus(ctx: Context, ok: Boolean, err: String? = null) {
        val e = prefs(ctx).edit()
        if (ok) e.putLong("lastOk", System.currentTimeMillis()).remove("lastErr")
        else e.putString("lastErr", err ?: "aloqa yo'q").putLong("lastErrAt", System.currentTimeMillis())
        e.apply()
    }

    fun lastOk(ctx: Context): Long = prefs(ctx).getLong("lastOk", 0)
    fun lastErr(ctx: Context): String? = prefs(ctx).getString("lastErr", null)

    /** Bir qo'ng'iroqni ikki marta jiringlatmaslik uchun ko'rilgan ID lar (oxirgi 60 tasi). */
    fun seen(ctx: Context, id: Long): Boolean = prefs(ctx).getString("seen", "")!!.split(",").contains(id.toString())

    fun markSeen(ctx: Context, id: Long) {
        val l = prefs(ctx).getString("seen", "")!!.split(",").filter { it.isNotEmpty() }.toMutableList()
        if (!l.contains(id.toString())) l.add(id.toString())
        prefs(ctx).edit().putString("seen", l.takeLast(60).joinToString(",")).apply()
    }
}
