package uz.fiagents.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Kirish (botdagi 6 belgili kod) va holat: ruxsatlar, sinov qo'ng'iroq, FI ilovasini ochish. */
class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Calls.channels(this)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        if (Store.token(this) == null) showLogin(null) else showStatus()
    }

    private fun page(): LinearLayout {
        val col = Ui.column(this)
        val sv = ScrollView(this)
        sv.setBackgroundColor(Ui.BG)
        sv.isFillViewport = true
        sv.addView(col)
        setContentView(sv)
        col.addView(Ui.text(this, "FI AGENTS", 28f, Ui.GOLD, true), Ui.lp(this, 36))
        return col
    }

    private fun showLogin(err: String?) {
        val col = page()
        col.addView(
            Ui.text(this, "Telegram botdagi «📱 Ilova» tugmasi bergan 6 belgili kodni kiriting.", 16f, Ui.HINT),
            Ui.lp(this, 24)
        )
        val input = EditText(this)
        input.hint = "masalan: K7P2MX"
        input.setHintTextColor(Ui.HINT)
        input.setTextColor(Ui.TEXT)
        input.textSize = 24f
        input.gravity = Gravity.CENTER
        input.isSingleLine = true
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        col.addView(input, Ui.lp(this, 20))
        val msg = Ui.text(this, err ?: "", 14f, Ui.RED)
        col.addView(msg, Ui.lp(this, 8))
        val go = Ui.button(this, "Ulanish")
        col.addView(go, Ui.lp(this, 16))
        go.setOnClickListener {
            val code = input.text.toString().trim().replace(" ", "")
            if (!Regex("^[0-9A-Za-z]{6}$").matches(code) && !Regex("^[0-9a-fA-F]{32,128}$").matches(code)) {
                msg.text = "Kod 6 belgi bo'lishi kerak: harf va raqamlar."
                return@setOnClickListener
            }
            go.isEnabled = false
            msg.setTextColor(Ui.HINT)
            msg.text = "Ulanmoqda…"
            Thread {
                try {
                    val t = Api.login(code)
                    Store.setToken(this, t)
                    h.post {
                        RingService.start(this)
                        askNotifications()
                        render()
                    }
                } catch (e: Exception) {
                    h.post { showLogin(e.message ?: "Kirib bo'lmadi") }
                }
            }.start()
        }
    }

    private fun showStatus() {
        RingService.start(this)
        val col = page()
        col.addView(Ui.text(this, "✅ Ulangan — Claude qo'ng'iroq qilsa, telefon jiringlaydi", 16f, Ui.TEXT), Ui.lp(this, 20))
        col.addView(Ui.text(this, "23:00–07:00 da jiringlamaydi.", 14f, Ui.HINT), Ui.lp(this, 6))

        // Ruxsatlar — har biri ishlashi uchun kerak
        val nm = getSystemService(NotificationManager::class.java)
        val notifOk = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val fullOk = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent()
        val pm = getSystemService(PowerManager::class.java)
        val battOk = pm.isIgnoringBatteryOptimizations(packageName)

        col.addView(Ui.text(this, "Sozlamalar", 18f, Ui.GOLD, true), Ui.lp(this, 28))
        check(col, notifOk, "🔔 Bildirishnomalar") { askNotifications() }
        check(col, fullOk, "📱 Qulflangan ekranda to'liq oyna") {
            if (Build.VERSION.SDK_INT >= 34) {
                open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            }
        }
        check(col, battOk, "🔋 Batareya tejash cheklovidan chiqarish") {
            open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }

        val app = Ui.button(this, "📱 FI ilovasini ochish")
        app.setOnClickListener { open(Calls.appIntent()) }
        col.addView(app, Ui.lp(this, 28))

        val test = Ui.button(this, "🔔 Sinov: telefon jiringlasin", false)
        test.setOnClickListener {
            Calls.start(this, Ring(-System.currentTimeMillis() / 1000, "miya", "Sinov — bu faqat telefondagi tekshiruv"))
        }
        col.addView(test, Ui.lp(this, 12))

        val out = Ui.button(this, "Chiqish", false)
        out.setOnClickListener {
            Calls.stop(this)
            Store.setToken(this, null)
            RingService.stop(this)
            render()
        }
        col.addView(out, Ui.lp(this, 12))

        val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
        col.addView(Ui.text(this, "Versiya $v", 12f, Ui.HINT), Ui.lp(this, 24))
    }

    private fun check(col: LinearLayout, ok: Boolean, label: String, fix: () -> Unit) {
        val t: TextView = Ui.text(this, (if (ok) "✅ " else "⚠️ ") + label + (if (ok) "" else " — bosing"), 15f, if (ok) Ui.TEXT else Ui.GOLD)
        t.gravity = Gravity.START
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10))
        t.setBackgroundColor(Ui.CARD)
        if (!ok) t.setOnClickListener { fix() }
        col.addView(t, Ui.lp(this, 8))
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    private fun open(i: Intent) {
        try {
            startActivity(i)
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            } catch (e2: Exception) { }
        }
    }
}
