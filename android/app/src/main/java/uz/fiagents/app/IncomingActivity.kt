package uz.fiagents.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout

/** To'liq ekran «Claude qo'ng'iroq qilyapti…» — qulflangan ekranda ham chiqadi. */
class IncomingActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent) {
        val id = i.getLongExtra(Calls.EXTRA_ID, 0)
        if (i.action == Calls.ACT_ANSWER) {
            answer(id)
            return
        }
        val r = Calls.ringing
        if (r == null || r.id != id) {
            finish()
            return
        }
        show(r)
    }

    private fun show(r: Ring) {
        val root = Ui.column(this)
        root.gravity = Gravity.CENTER_HORIZONTAL

        val avatar = Ui.round(this, if (r.agent == "miya") "✦" else Calls.who(r.agent).take(1), Ui.CARD)
        avatar.setTextColor(Ui.GOLD)
        val ap = LinearLayout.LayoutParams(Ui.dp(this, 110), Ui.dp(this, 110))
        ap.topMargin = Ui.dp(this, 70)
        root.addView(avatar, ap)

        root.addView(Ui.text(this, Calls.who(r.agent), 30f, Ui.TEXT, true), Ui.lp(this, 18))
        root.addView(Ui.text(this, "qo'ng'iroq qilyapti…", 18f, Ui.HINT), Ui.lp(this, 6))

        val note = Ui.text(this, "📋 ${r.mavzu}", 17f, Ui.TEXT)
        note.setBackgroundColor(Ui.CARD)
        note.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14))
        root.addView(note, Ui.lp(this, 28))

        val spacer = View(this)
        root.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.addView(button("⏰", "Keyinroq", Ui.RED) { later(r.id) })
        val gap = View(this)
        row.addView(gap, LinearLayout.LayoutParams(Ui.dp(this, 70), 1))
        row.addView(button("📞", "Javob berish", Ui.GREEN) { answer(r.id) })
        root.addView(row, Ui.lp(this, 0))

        setContentView(root)
    }

    private fun button(icon: String, label: String, color: Int, onClick: () -> Unit): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        val b = Ui.round(this, icon, color)
        b.setOnClickListener { onClick() }
        col.addView(b, LinearLayout.LayoutParams(Ui.dp(this, 78), Ui.dp(this, 78)))
        col.addView(Ui.text(this, label, 14f, Ui.HINT), Ui.lp(this, 8, LinearLayout.LayoutParams.WRAP_CONTENT))
        return col
    }

    private fun later(id: Long) {
        Calls.later(this, id)
        finish()
    }

    /** «📞 Javob berish» → serverda holat = javob, FI ilovasi qo'ng'iroq ekrani bilan ochiladi (Claude ovozda gapiradi). */
    private fun answer(id: Long) {
        Calls.stop(this)
        val tok = Store.token(this)
        if (id > 0 && tok != null) {
            Thread {
                try { Api.ringSet(tok, id, "javob") } catch (e: Exception) { }
            }.start()
        }
        val km = getSystemService(KeyguardManager::class.java)
        if (km != null && km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    openApp(id)
                }
                override fun onDismissCancelled() {
                    finish()
                }
                override fun onDismissError() {
                    openApp(id)
                }
            })
        } else {
            openApp(id)
        }
    }

    private fun openApp(id: Long) {
        try {
            startActivity(Calls.appIntent(ring = if (id > 0) id else 0))
        } catch (e: Exception) { }
        finish()
    }
}
