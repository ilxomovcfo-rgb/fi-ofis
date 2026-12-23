package uz.fiagents.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

data class Ring(val id: Long, val agent: String, val mavzu: String)

/** Qo'ng'iroq ko'rsatish: to'liq ekran oynasi, CallStyle bildirishnoma, takrorlanuvchi ohang va tebranish. */
object Calls {
    const val CH_CALL = "qongiroq_v1"
    const val CH_SVC = "xizmat_v1"
    const val CH_MISS = "otkazib_v1"
    const val NID_SVC = 1
    const val ACT_ANSWER = "uz.fiagents.app.ANSWER"
    const val ACT_LATER = "uz.fiagents.app.LATER"
    const val EXTRA_ID = "id"
    private const val RING_MS = 45_000L

    val NAME = mapOf(
        "miya" to "Claude", "timur" to "Timur", "ustoz" to "Ustoz", "kamila" to "Kamila", "nozima" to "Nozima",
        "odil" to "Odil", "amin" to "Amin", "hakim" to "Hakim", "sardor" to "Sardor", "malika" to "Malika", "doniyor" to "Doniyor"
    )

    fun who(agent: String) = NAME[agent] ?: "Agent"

    @Volatile
    var ringing: Ring? = null
        private set
    private var tone: Ringtone? = null
    private var vib: Vibrator? = null
    private val h = Handler(Looper.getMainLooper())
    private var timeout: Runnable? = null

    fun nid(id: Long): Int = 1000 + ((id % 100000 + 100000) % 100000).toInt()

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    fun channels(ctx: Context) {
        val m = nm(ctx)
        val call = NotificationChannel(CH_CALL, "Kiruvchi qo'ng'iroqlar", NotificationManager.IMPORTANCE_HIGH)
        call.description = "Claude va agentlar qo'ng'iroq qilganda"
        call.setSound(null, null)          // ohangni o'zimiz takrorlab chalamiz
        call.enableVibration(false)        // tebranishni ham o'zimiz
        call.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        m.createNotificationChannel(call)
        val svc = NotificationChannel(CH_SVC, "Ulanish holati", NotificationManager.IMPORTANCE_MIN)
        svc.setShowBadge(false)
        m.createNotificationChannel(svc)
        val miss = NotificationChannel(CH_MISS, "O'tkazib yuborilgan qo'ng'iroqlar", NotificationManager.IMPORTANCE_DEFAULT)
        m.createNotificationChannel(miss)
    }

    private fun flags() = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun appIntent(ring: Long = 0, tab: String? = null): Intent {
        val url = when {
            ring > 0 -> Api.APP_URL + "?ring=" + ring
            tab != null -> Api.APP_URL + "?t=" + tab
            else -> Api.APP_URL
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun start(ctx: Context, r: Ring) {
        val app = ctx.applicationContext
        if (ringing?.id == r.id) return
        stop(app)
        ringing = r
        channels(app)
        val req = nid(r.id)
        val full = PendingIntent.getActivity(
            app, req,
            Intent(app, IncomingActivity::class.java).putExtra(EXTRA_ID, r.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            flags()
        )
        val answer = PendingIntent.getActivity(
            app, req + 200_000,
            Intent(app, IncomingActivity::class.java).setAction(ACT_ANSWER).putExtra(EXTRA_ID, r.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            flags()
        )
        val later = PendingIntent.getBroadcast(
            app, req + 400_000,
            Intent(app, ActionReceiver::class.java).setAction(ACT_LATER).putExtra(EXTRA_ID, r.id),
            flags()
        )
        val b = Notification.Builder(app, CH_CALL)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setColor(0xFFD4AF37.toInt())
            .setContentTitle("${who(r.agent)} qo'ng'iroq qilyapti…")
            .setContentText("Mavzu: ${r.mavzu}")
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
        var posted = false
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                val p = Person.Builder().setName(who(r.agent)).setImportant(true).build()
                b.setStyle(Notification.CallStyle.forIncomingCall(p, later, answer))
                nm(app).notify(req, b.build())
                posted = true
            } catch (e: Exception) {
                b.setStyle(null)
            }
        }
        if (!posted) {
            b.addAction(Notification.Action.Builder(null, "⏰ Keyinroq", later).build())
            b.addAction(Notification.Action.Builder(null, "📞 Javob berish", answer).build())
            try {
                nm(app).notify(req, b.build())
            } catch (e: Exception) { /* bildirishnoma ruxsati yo'q — ohang baribir chaladi */ }
        }
        playTone(app)
        val t = Runnable { missed(app, r) }
        timeout = t
        h.postDelayed(t, RING_MS)
    }

    private fun playTone(ctx: Context) {
        try {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val rt = RingtoneManager.getRingtone(ctx, uri)
            if (rt != null) {
                rt.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= 28) rt.setLooping(true)
                rt.play()
                tone = rt
            }
        } catch (e: Exception) { /* ohangsiz bo'lsa ham tebranadi */ }
        try {
            val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
                ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                ctx.getSystemService(Vibrator::class.java)
            }
            if (v != null && v.hasVibrator()) {
                val aa = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
                @Suppress("DEPRECATION")
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 900, 700), 0), aa)
                vib = v
            }
        } catch (e: Exception) { /* */ }
    }

    /** Jiringlashni to'xtatadi (ohang, tebranish, qo'ng'iroq bildirishnomasi). */
    fun stop(ctx: Context) {
        timeout?.let { h.removeCallbacks(it) }
        timeout = null
        try { tone?.stop() } catch (e: Exception) { }
        tone = null
        try { vib?.cancel() } catch (e: Exception) { }
        vib = null
        val r = ringing
        ringing = null
        if (r != null) {
            try { nm(ctx.applicationContext).cancel(nid(r.id)) } catch (e: Exception) { }
        }
    }

    /** «⏰ Keyinroq»: jiringlash to'xtaydi, serverda holat = keyin (ilovadagi «📞 Qo'ng'iroqlar» da turadi). */
    fun later(ctx: Context, id: Long, done: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        stop(app)
        val tok = Store.token(app)
        if (id <= 0 || tok == null) { done?.invoke(); return }
        Thread {
            try { Api.ringSet(tok, id, "keyin") } catch (e: Exception) { }
            done?.invoke()
        }.start()
    }

    private fun missed(ctx: Context, r: Ring) {
        if (ringing?.id != r.id) return
        stop(ctx)
        if (r.id <= 0) return
        val pi = PendingIntent.getActivity(ctx, nid(r.id) + 600_000, appIntent(tab = "qongiroq"), flags())
        val n = Notification.Builder(ctx, CH_MISS)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setColor(0xFFD4AF37.toInt())
            .setContentTitle("📵 O'tkazib yuborilgan qo'ng'iroq · ${who(r.agent)}")
            .setContentText("Mavzu: ${r.mavzu}")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { nm(ctx).notify(nid(r.id) + 1, n) } catch (e: Exception) { }
    }

    /** Matnning birinchi qatoridan qisqa mavzu: «💡 Tavsiyalar · …» → «…». */
    fun mavzu(matn: String): String {
        val first = matn.split("\n").map { it.replace("**", "").trim() }.firstOrNull { it.isNotEmpty() } ?: ""
        val m = first.replace(Regex("^\\S*\\s*Tavsiyalar\\s*·?\\s*", RegexOption.IGNORE_CASE), "").trim()
        val s = if (m.isEmpty()) "Kunlik tavsiyalar" else m
        return if (s.length > 120) s.substring(0, 120) + "…" else s
    }
}
