package com.zxys.tvdesktop

import android.content.Context
import android.content.SharedPreferences

/** Persisted desktop settings. v0.1.2: static wallpapers only, carousel off by default. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("tv_desktop", Context.MODE_PRIVATE)

    enum class BgGroup { DYNAMIC, STATIC }

    var bgGroup: BgGroup
        get() = if (sp.getString(KEY_GROUP, BgGroup.DYNAMIC.name) == BgGroup.STATIC.name) BgGroup.STATIC else BgGroup.DYNAMIC
        set(v) { sp.edit().putString(KEY_GROUP, v.name).apply() }

    // New key on purpose: the old auto_play key (default-on in <=0.1.1) is ignored,
    // so upgraded installs also start with the carousel off.
    var autoPlay: Boolean
        get() = sp.getBoolean(KEY_AUTOPLAY_STATIC, false)
        set(v) { sp.edit().putBoolean(KEY_AUTOPLAY_STATIC, v).apply() }

    var smoothMode: Boolean
        get() = sp.getBoolean(KEY_SMOOTH, false)
        set(v) { sp.edit().putBoolean(KEY_SMOOTH, v).apply() }

    var wallpaperIndex: Int
        get() = sp.getInt(KEY_INDEX, 0)
        set(v) { sp.edit().putInt(KEY_INDEX, v).apply() }

    var originalHomeComponent: String?
        get() = sp.getString(KEY_ORIGINAL_HOME, null)
        set(v) {
            val e = sp.edit()
            if (v == null) e.remove(KEY_ORIGINAL_HOME) else e.putString(KEY_ORIGINAL_HOME, v)
            e.apply()
        }

    companion object {
        private const val KEY_GROUP = "bg_group"
        private const val KEY_AUTOPLAY_STATIC = "auto_play_static"
        private const val KEY_SMOOTH = "smooth_mode"
        private const val KEY_INDEX = "wallpaper_index"
        private const val KEY_ORIGINAL_HOME = "original_home_component"
    }
}
