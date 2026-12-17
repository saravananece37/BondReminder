package com.bondreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Alarms are wiped by a reboot and by an app update, so set them again for both.
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            Store.rescheduleAll(context)
            DebitStore.rescheduleAll(context)
        }
    }
}
