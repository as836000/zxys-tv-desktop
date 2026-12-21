package com.zxys.tvdesktop

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import android.provider.Settings

/**
 * Records the default HOME desktop before this app takes over, and provides a genuine
 * restore path. Never disables any launcher; only default-preference is touched.
 */
object HomeManager {

    fun currentHomeComponent(context: Context): ComponentName? {
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
        val resolved = try {
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (t: Throwable) {
            null
        }
        val ai = resolved?.activityInfo ?: return null
        if (isResolver(ai.packageName, ai.name)) return null
        return ComponentName(ai.packageName, ai.name)
    }


    /** True when this app is currently the default HOME handler (any API level). */
    fun isDefaultHome(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isHomeRoleHeld(context)) return true
        val current = currentHomeComponent(context) ?: return false
        return current.packageName == context.packageName
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    fun isHomeRoleHeld(context: Context): Boolean {
        return try {
            val rm = context.getSystemService(RoleManager::class.java) ?: return false
            rm.isRoleAvailable(RoleManager.ROLE_HOME) && rm.isRoleHeld(RoleManager.ROLE_HOME)
        } catch (t: Throwable) {
            false
        }
    }

    /** System role-request intent for ROLE_HOME (API 29+), or null when unavailable. */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun createHomeRoleIntent(context: Context): Intent? {
        return try {
            val rm = context.getSystemService(RoleManager::class.java) ?: return null
            if (!rm.isRoleAvailable(RoleManager.ROLE_HOME)) return null
            rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
        } catch (t: Throwable) {
            null
        }
    }

    fun recordOriginalIfNeeded(context: Context, prefs: Prefs) {
        if (!prefs.originalHomeComponent.isNullOrBlank()) return
        val current = currentHomeComponent(context) ?: return
        if (current.packageName == context.packageName) return
        prefs.originalHomeComponent = current.flattenToString()
    }

    /**
     * Restore path:
     * 1) launch the recorded original desktop explicitly,
     * 2) clear this package's preferred HOME activity so the system default chooser can take over,
     * 3) caller can also offer system HOME settings as an always-available fallback.
     * Returns a user-facing result line.
     */
    fun restoreOriginal(context: Context, prefs: Prefs): String {
        val saved = prefs.originalHomeComponent
        var launched = false
        if (!saved.isNullOrBlank()) {
            val cn = ComponentName.unflattenFromString(saved)
            if (cn != null && cn.packageName != context.packageName) {
                try {
                    val intent = Intent(Intent.ACTION_MAIN).apply {
                        component = cn
                        addCategory(Intent.CATEGORY_HOME)
                        addCategory(Intent.CATEGORY_DEFAULT)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        launched = true
                    }
                } catch (t: Throwable) {
                    launched = false
                }
            }
        }
        try {
            context.packageManager.clearPackagePreferredActivities(context.packageName)
        } catch (t: Throwable) {
            // May be refused on some OEM/Android versions; the HOME-settings fallback still works.
        }
        return if (launched) {
            "已启动原桌面。如需固定，请在系统「默认桌面」里再确认一次。"
        } else if (!saved.isNullOrBlank()) {
            "原桌面暂时打不开，可到系统「默认桌面」设置里选回原桌面。"
        } else {
            "还没有记录到原桌面，可到系统「默认桌面」设置里选择。"
        }
    }

    fun openHomeSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (t: Throwable) {
                // try next
            }
        }
        return false
    }

    private fun isResolver(pkg: String, cls: String): Boolean =
        cls.contains("ResolverActivity") || cls.contains("Resolver") && pkg.startsWith("android")
}

/**
 * Opens the separately installed ZXYS player shell if present. Confirmed read-only from the
 * existing shell's manifest: package com.linas.tvplayer.next, entry .MainActivity
 * (LEANBACK_LAUNCHER). Falls back to launch intent for that package, then the legacy package;
 * never pretends it opened when it is not installed.
 */
object PlayerShell {

    private val candidates = listOf(
        "com.linas.tvplayer.next" to "com.linas.tvplayer.next.MainActivity",
        "com.linas.tvplayer.next" to null,
        "com.linas.tvplayer" to null,
    )

    fun open(context: Context): Boolean {
        val pm = context.packageManager
        for ((pkg, cls) in candidates) {
            try {
                if (cls != null) {
                    val intent = Intent(Intent.ACTION_MAIN).apply {
                        component = ComponentName(pkg, cls)
                        addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (intent.resolveActivity(pm) != null) {
                        context.startActivity(intent)
                        return true
                    }
                } else {
                    val launch = pm.getLaunchIntentForPackage(pkg)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launch)
                        return true
                    }
                }
            } catch (t: Throwable) {
                // try next candidate
            }
        }
        return false
    }
}

/**
 * Opens the separately installed desktop-freeze helper (com.zxys.homeowner).
 * This desktop is only the host/entry: it never freezes anything itself, and
 * com.zxys.tvdesktop is never a freeze target. The helper stays the device
 * owner (activated from a computer via `dpm set-device-owner`), so the actual
 * freeze/unfreeze runs there under its original package and signature; the
 * "action" extra presets the helper to the requested ad operation.
 */
object FreezeAdvert {

    private const val PKG = "com.zxys.homeowner"
    private const val CLS = "com.zxys.homeowner.MainActivity"

    fun open(context: Context, action: String?): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(PKG, CLS)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (action != null) putExtra("action", action)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (t: Throwable) {
            false
        }
    }
}
