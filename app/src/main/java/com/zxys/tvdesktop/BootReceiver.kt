package com.zxys.tvdesktop

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Best-effort autostart after boot/power-on. The primary mechanism is being the
 * confirmed default HOME desktop (see Settings); Android's background-activity
 * restrictions may refuse a direct launch on newer versions, in which case the
 * HOME mechanism still opens this desktop. Never crashes anything: every
 * failure is swallowed so boot can never be blocked or crash-looped by us.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        try {
            val ctx = context ?: return
            val action = intent?.action ?: return
            if (action != Intent.ACTION_BOOT_COMPLETED && action != "android.intent.action.QUICKBOOT_POWERON") {
                return
            }
            val launch = Intent(ctx, DesktopActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            ctx.startActivity(launch)
        } catch (t: Throwable) {
            // Background-start limits / OEM quirks: stay silent, HOME default still applies.
        }
    }
}
