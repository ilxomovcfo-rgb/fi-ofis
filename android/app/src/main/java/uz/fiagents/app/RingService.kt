package uz.fiagents.app

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import org.json.JSONArray
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Doimiy kichik bildirishnoma «FI Agents ulangan» bilan ishlaydigan xizmat.
 * Har 10 soniyada fi-ring dan qo'ng'iroqlar ro'yxatini so'raydi (Firebase'siz, bepul);
 * holati «jiringlamoqda» bo'lgan yangi qo'ng'iroq chiqsa — telefon jiringlaydi.
 */
class RingService : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var exec: ExecutorService? = null
    private var running = false
    @Volatile private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Calls.channels(this)
        exec = Executors.newSingleThreadExecutor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_SETTINGS, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, Calls.CH_SVC)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setColor(0xFFD4AF37.toInt())
            .setContentTitle("FI Agents ulangan")
            .setContentText("Qo'ng'iroqlarni kutyapti")
            .setOngoing(true)
            .setContentIntent(open)
            .setShowWhen(false)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Calls.NID_SVC, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Calls.NID_SVC, n)
        }
        if (Store.token(this) == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            h.post(tick)
        } else {
            h.post { poll() }
        }
        return START_STICKY
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            poll()
            h.postDelayed(this, if (Calls.ringing != null) 4_000L else 10_000L)
        }
    }

    private fun poll() {
        if (busy) return
        val tok = Store.token(this)
        if (tok == null) {
            stopSelf()
            return
        }
        busy = true
        val ex = exec ?: return
        ex.execute {
            try {
                val arr = Api.rings(tok)
                Store.setStatus(this, true)
                h.post { handle(arr) }
            } catch (e: Api.Relogin) {
                Store.setToken(this, null)
                h.post {
                    Calls.stop(this)
                    stopSelf()
                }
            } catch (e: Exception) {
                Store.setStatus(this, false, e.message)   // tarmoq yo'q — keyingi safar yana urinadi
            } finally {
                busy = false
            }
        }
    }

    private fun handle(arr: JSONArray) {
        val cur = Calls.ringing
        var found: Ring? = null
        for (k in 0 until arr.length()) {
            val o = arr.optJSONObject(k) ?: continue
            val id = o.optLong("id", 0)
            if (id <= 0) continue
            val holat = o.optString("holat", "")
            // boshqa joyda (ilovada) javob berilgan yoki server o'tkazib yuborgan — jiringlash to'xtaydi
            if (cur != null && cur.id == id && holat != "jiringlamoqda") Calls.stop(this)
            if (holat == "jiringlamoqda" && !Store.seen(this, id) && fresh(o.optString("vaqt", ""))) {
                if (found == null || id > found.id) found = Ring(id, o.optString("agent", "miya"), Calls.mavzu(o.optString("matn", "")))
            }
        }
        val f = found ?: return
        Store.markSeen(this, f.id)
        if (night()) return                       // 23:00–07:00 jiringlamaydi (baza qoidasi bilan bir xil)
        if (Calls.ringing == null) Calls.start(this, f)
    }

    /** Faqat yangi (3 daqiqadan yosh) qo'ng'iroqlar; vaqtni o'qib bo'lmasa — yangi deb hisoblanadi. */
    private fun fresh(vaqt: String): Boolean {
        if (vaqt.isEmpty()) return true
        return try {
            val t = OffsetDateTime.parse(vaqt.replace(' ', 'T')).toInstant().toEpochMilli()
            System.currentTimeMillis() - t < 3 * 60_000L
        } catch (e: Exception) {
            true
        }
    }

    private fun night(): Boolean {
        val hr = ZonedDateTime.now(ZoneId.of("Asia/Tashkent")).hour
        return hr >= 23 || hr < 7
    }

    override fun onDestroy() {
        running = false
        h.removeCallbacksAndMessages(null)
        exec?.shutdownNow()
        exec = null
        super.onDestroy()
    }

    companion object {
        fun start(ctx: Context) {
            if (Store.token(ctx) == null) return
            try {
                ctx.startForegroundService(Intent(ctx, RingService::class.java))
            } catch (e: Exception) { /* fon cheklovi — ilova ochilganda qayta ishga tushadi */ }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, RingService::class.java))
        }
    }
}
