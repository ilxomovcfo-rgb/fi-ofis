package uz.fiagents.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent

/**
 * FI ilovasini (PWA) Chrome ichida ochadi — Chrome'ning ovozni tanishi (mikrofon) ishlaydi.
 * APK tokeni manzilning «#apk=» qismida beriladi: ilova uni o'zi saqlab, manzildan o'chiradi
 * (serverga yuborilmaydi), shuning uchun kodni ikkinchi marta kiritish shart emas.
 */
object Web {
    fun url(ctx: Context, ring: Long = 0, tab: String? = null): Uri {
        val q = when {
            ring > 0 -> "?ring=$ring"
            tab != null -> "?t=$tab"
            else -> ""
        }
        val tok = Store.token(ctx)
        val h = if (tok != null) "#apk=" + Uri.encode(tok) else ""
        return Uri.parse(Api.APP_URL + q + h)
    }

    fun open(ctx: Context, ring: Long = 0, tab: String? = null) {
        val uri = url(ctx, ring, tab)
        try {
            val colors = CustomTabColorSchemeParams.Builder()
                .setToolbarColor(Ui.BG)
                .setNavigationBarColor(Ui.BG)
                .build()
            val ct = CustomTabsIntent.Builder()
                .setDefaultColorSchemeParams(colors)
                .setShowTitle(false)
                .setUrlBarHidingEnabled(true)
                .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                .build()
            if (ctx !is Activity) ct.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ct.launchUrl(ctx, uri)
        } catch (e: Exception) {
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e2: Exception) { }
        }
    }
}
