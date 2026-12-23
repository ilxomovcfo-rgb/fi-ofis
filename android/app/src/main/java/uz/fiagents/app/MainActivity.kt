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
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ilova belgisi bosilganda: kirilgan va ruxsatlar joyida bo'lsa — darhol FI ilovasi ochiladi.
 * Aks holda: kirish (botdagi 6 belgili kod) yoki sozlamalar/holat ekrani.
 */
class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private var onStatus = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Calls.channels(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        onStatus = false
    }

    override fun onResume() {
        super.onResume()
        route()
    }

    private fun route() {
        if (Store.token(this) == null) {
            onStatus = false
            showLogin(null)
            return
        }
        RingService.start(this)
        val i = intent
        val tab = i?.getStringExtra(EXTRA_TAB) ?: if (i?.action == ACT_CALLS) "qongiroq" else null
        if (tab != null) {
            setIntent(Intent(this, MainActivity::class.java))
            Web.open(this, tab = tab)
            finish()
            return
        }
        val wantSettings = onStatus || i?.getBooleanExtra(EXTRA_SETTINGS, false) == true || i?.action == ACT_SETTINGS
        if (wantSettings || !notifOk() || !fullOk()) {
            onStatus = true
            showStatus()
            return
        }
        Web.open(this)
        finish()
    }

    private fun notifOk() = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun fullOk() = Build.VERSION.SDK_INT < 34 ||
        getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    private fun battOk() = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    private fun page(): LinearLayout {
        val col = Ui.column(this)
        val sv = ScrollView(this)
        sv.setBackgroundColor(Ui.BG)
        sv.isFillViewport = true
        sv.fitsSystemWindows = true
        sv.addView(col)
        setContentView(sv)
        col.addView(Ui.text(this, "✦ FI AGENTS", 28f, Ui.GOLD, true), Ui.lp(this, 28))
        return col
    }

    // ---------- Kirish ----------
    private fun showLogin(err: String?) {
        val col = page()
        col.addView(Ui.text(this, "Xush kelibsiz!", 20f, Ui.TEXT, true), Ui.lp(this, 20))
        col.addView(
            Ui.text(this, "Telegram botda «📱 Ilova» tugmasini bosing va bergan 6 belgili kodni shu yerga kiriting.", 16f, Ui.HINT),
            Ui.lp(this, 10)
        )
        val input = EditText(this)
        input.hint = "K7P2MX"
        input.setHintTextColor(0xFF4A5168.toInt())
        input.setTextColor(Ui.TEXT)
        input.textSize = 28f
        input.letterSpacing = 0.25f
        input.gravity = Gravity.CENTER
        input.isSingleLine = true
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        col.addView(input, Ui.lp(this, 24))
        val msg = Ui.text(this, err ?: "", 14f, Ui.RED)
        col.addView(msg, Ui.lp(this, 8))
        val go = Ui.button(this, "Ulanish")
        col.addView(go, Ui.lp(this, 16))
        col.addView(Ui.text(this, "Kod bir marta kiritiladi. FI ilovasiga ham o'zi o'tadi.", 13f, Ui.HINT), Ui.lp(this, 16))
        go.setOnClickListener {
            val code = input.text.toString().trim().replace(" ", "")
            if (!Regex("^[0-9A-Za-z]{6}$").matches(code)) {
                msg.setTextColor(Ui.RED)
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
                        onStatus = true            // birinchi marta — sozlamalarni ko'rsatamiz
                        askNotifications()
                        route()
                    }
                } catch (e: Exception) {
                    h.post { showLogin(e.message ?: "Kirib bo'lmadi") }
                }
            }.start()
        }
    }

    // ---------- Holat va sozlamalar ----------
    private fun showStatus() {
        val col = page()
        val n = notifOk()
        val f = fullOk()
        val b = battOk()
        val ready = n && f

        col.addView(
            Ui.text(
                this,
                if (ready) "✅ Tayyor — Claude qo'ng'iroq qilsa, telefon jiringlaydi" else "Qo'ng'iroqlar kelishi uchun quyidagilarni yoqing",
                16f, if (ready) Ui.TEXT else Ui.GOLD
            ),
            Ui.lp(this, 16)
        )

        val last = Store.lastOk(this)
        val err = Store.lastErr(this)
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
        val conn = when {
            err != null && (last == 0L || System.currentTimeMillis() - last > 60_000) -> "⚠️ Server bilan aloqa yo'q: $err"
            last > 0 -> "🟢 Server bilan aloqa: ${fmt.format(Date(last))}"
            else -> "⏳ Server bilan ulanmoqda…"
        }
        col.addView(Ui.text(this, conn, 14f, Ui.HINT), Ui.lp(this, 6))

        col.addView(Ui.text(this, "Sozlamalar", 18f, Ui.GOLD, true), Ui.lp(this, 24))
        check(col, n, "🔔 Bildirishnomalar", "majburiy") { askNotifications() }
        check(col, f, "📱 Qulflangan ekranda to'liq oyna", "majburiy") {
            if (Build.VERSION.SDK_INT >= 34) {
                open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            }
        }
        check(col, b, "🔋 Batareya tejash: «Cheklanmagan»", "tavsiya: ro'yxatdan FI Agents ni toping") {
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        val maker = Build.MANUFACTURER.lowercase(Locale.ROOT)
        if (maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco")) {
            val t = Ui.text(this, "Xiaomi: Sozlamalar → Ilovalar → FI Agents → «Avtozapusk» ni yoqing, «Batareya» → «Cheklovsiz».", 13f, Ui.HINT)
            t.gravity = Gravity.START
            col.addView(t, Ui.lp(this, 8))
        }

        val app = Ui.button(this, "📱 FI ilovasini ochish")
        app.setOnClickListener {
            onStatus = false
            Web.open(this)
            finish()
        }
        col.addView(app, Ui.lp(this, 24))

        val test = Ui.button(this, "🔔 Sinov: telefon jiringlasin", false)
        test.setOnClickListener {
            Calls.start(this, Ring(-(System.currentTimeMillis() / 1000), "miya", "Sinov — bu faqat telefondagi tekshiruv"))
        }
        col.addView(test, Ui.lp(this, 12))

        val upd = Ui.button(this, "", true)
        upd.visibility = android.view.View.GONE
        col.addView(upd, Ui.lp(this, 12))
        checkUpdate(upd)

        val out = Ui.button(this, "Chiqish", false)
        out.setOnClickListener {
            Calls.stop(this)
            Store.setToken(this, null)
            RingService.stop(this)
            route()
        }
        col.addView(out, Ui.lp(this, 12))

        col.addView(Ui.text(this, "Versiya ${versionName()} · 23:00–07:00 da jiringlamaydi", 12f, Ui.HINT), Ui.lp(this, 20))
    }

    private fun check(col: LinearLayout, ok: Boolean, label: String, note: String, fix: () -> Unit) {
        val t: TextView = Ui.text(
            this,
            (if (ok) "✅ " else "⚠️ ") + label + (if (ok) "" else "\n     bosing — $note"),
            15f, if (ok) Ui.TEXT else Ui.GOLD
        )
        t.gravity = Gravity.START
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12))
        t.setBackgroundColor(Ui.CARD)
        if (!ok) t.setOnClickListener { fix() }
        col.addView(t, Ui.lp(this, 8))
    }

    @Suppress("DEPRECATION")
    private fun versionCode(): Long = try {
        val p = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    } catch (e: Exception) { 0L }

    @Suppress("DEPRECATION")
    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }

    /** GitHub'dagi eng yangi APK — yangisi bo'lsa tugma chiqadi. */
    private fun checkUpdate(btn: android.widget.Button) {
        val mine = versionCode()
        Thread {
            try {
                val c = URL(RELEASES_API).openConnection() as HttpURLConnection
                c.connectTimeout = 8_000
                c.readTimeout = 8_000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("User-Agent", "FI-Agents-Android")
                val txt = c.inputStream.bufferedReader().use { it.readText() }
                c.disconnect()
                val tag = JSONObject(txt).optString("tag_name", "")
                val n = tag.removePrefix("apk-").toLongOrNull() ?: 0L
                if (n > mine) h.post {
                    btn.text = "⬇️ Yangi versiya bor (1.0.$n) — yuklab olish"
                    btn.visibility = android.view.View.VISIBLE
                    btn.setOnClickListener { open(Intent(Intent.ACTION_VIEW, Uri.parse(APK_URL))) }
                }
            } catch (e: Exception) { }
        }.start()
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !notifOk()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        } else if (!notifOk()) {
            open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (!notifOk() && Build.VERSION.SDK_INT >= 33 && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
        route()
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

    companion object {
        const val EXTRA_SETTINGS = "settings"
        const val EXTRA_TAB = "tab"
        const val ACT_SETTINGS = "uz.fiagents.app.SETTINGS"
        const val ACT_CALLS = "uz.fiagents.app.CALLS"
        const val RELEASES_API = "https://api.github.com/repos/ilxomovcfo-rgb/fi-ofis/releases/latest"
        const val APK_URL = "https://github.com/ilxomovcfo-rgb/fi-ofis/releases/latest/download/FI-Agents.apk"
    }
}
