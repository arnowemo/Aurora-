package com.aurora.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED &&
            intent?.action != "android.intent.action.MY_PACKAGE_REPLACED") return
        val store = AlarmStore(context)
        if (store.enabled) AlarmScheduler(context).schedule(store.hour, store.minute, store.repeatDaysMask)
    }
}
