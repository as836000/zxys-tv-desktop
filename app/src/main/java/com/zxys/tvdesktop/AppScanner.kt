package com.zxys.tvdesktop

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

data class TvApp(
    val label: String,
    val packageName: String,
    val className: String,
    val icon: Bitmap?,
    val isSystem: Boolean,
) {
    val component: ComponentName get() = ComponentName(packageName, className)
    fun launchIntent(): Intent =
        Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(packageName, className)
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
}

/** Scans genuinely installed, launchable apps (LAUNCHER + LEANBACK_LAUNCHER), de-duplicated. */
object AppScanner {

    fun scan(context: Context): List<TvApp> {
        val pm = context.packageManager
        val ownPackage = context.packageName
        val byComponent = LinkedHashMap<String, TvApp>()

        fun collect(category: String) {
            val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(category) }
            val infos = try {
                pm.queryIntentActivities(intent, 0)
            } catch (t: Throwable) {
                emptyList()
            }
            for (info in infos) {
                val pkg = info.activityInfo.packageName
                val cls = info.activityInfo.name
                if (pkg == ownPackage) continue
                val key = "$pkg/$cls"
                if (byComponent.containsKey(key)) continue
                val label = try {
                    info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
                        ?: info.activityInfo.loadLabel(pm)?.toString()
                        ?: pkg
                } catch (t: Throwable) {
                    pkg
                }
                val appFlags = info.activityInfo.applicationInfo.flags
                val isSystem = (appFlags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                val icon = try {
                    drawableToBitmap(info.loadIcon(pm), 144)
                } catch (t: Throwable) {
                    null
                }
                byComponent[key] = TvApp(label, pkg, cls, icon, isSystem)
            }
        }

        collect(Intent.CATEGORY_LEANBACK_LAUNCHER)
        collect(Intent.CATEGORY_LAUNCHER)

        return byComponent.values.sortedWith(
            compareBy<TvApp>({ it.isSystem }, { it.label.lowercase() })
        )
    }

    fun launch(context: Context, app: TvApp): Boolean {
        val pm = context.packageManager
        val intent = app.launchIntent()
        return try {
            if (intent.resolveActivity(pm) != null) {
                context.startActivity(intent)
                true
            } else {
                val fallback = pm.getLaunchIntentForPackage(app.packageName)
                if (fallback != null) {
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(fallback)
                    true
                } else false
            }
        } catch (t: Throwable) {
            false
        }
    }

    private fun drawableToBitmap(drawable: Drawable?, sizePx: Int): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width == sizePx && src.height == sizePx) return src
            // fall through to scaled draw for consistent size
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val oldBounds = drawable.bounds
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        drawable.bounds = oldBounds
        return bitmap
    }
}
