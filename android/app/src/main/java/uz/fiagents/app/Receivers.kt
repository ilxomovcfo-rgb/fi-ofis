package uz.fiagents.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Bildirishnomadagi «⏰ Keyinroq» — ilovani ochmasdan. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Calls.ACT_LATER) return
        val id = intent.getLongExtra(Calls.EXTRA_ID, 0)
        val pending = goAsync()
        Calls.later(context, id) { pending.finish() }
    }
}

/** Telefon qayta yoqilganda (yoki ilova yangilanganda) kutish xizmati o'zi ishga tushadi. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val a = intent.action
        if (a == Intent.ACTION_BOOT_COMPLETED || a == Intent.ACTION_MY_PACKAGE_REPLACED) RingService.start(context)
    }
}
