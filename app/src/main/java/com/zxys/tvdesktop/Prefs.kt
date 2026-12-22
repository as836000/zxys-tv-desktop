package com.zxys.tvdesktop

import android.content.Context
import android.content.SharedPreferences

/** Persisted desktop settings. v0.1.7: static wallpapers plus three built-in dynamic video wallpapers; default stays the first static frame. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("tv_desktop", Context.MODE_PRIVATE)

    enum class BgGroup { DYNAMIC, STATIC }
    enum class BgKind { FRAMES, STATIC, CUSTOM, VIDEO, CUSTOM_VIDEO, ONLINE }

    var bgGroup: BgGroup
        get() = if (sp.getString(KEY_GROUP, BgGroup.DYNAMIC.name) == BgGroup.STATIC.name) BgGroup.STATIC else BgGroup.DYNAMIC
        set(v) { sp.edit().putString(KEY_GROUP, v.name).apply() }

    /** Current wallpaper kind. New key; derives from legacy bg_group on first read. */
    var bgKind: BgKind
        get() {
            val raw = sp.getString(KEY_KIND, null)
            if (raw != null) {
                return runCatching { BgKind.valueOf(raw) }.getOrElse { BgKind.FRAMES }
            }
            return if (bgGroup == BgGroup.STATIC) BgKind.STATIC else BgKind.FRAMES
        }
        set(v) {
            sp.edit().putString(KEY_KIND, v.name).apply()
            bgGroup = if (v == BgKind.STATIC) BgGroup.STATIC else BgGroup.DYNAMIC
        }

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

    /** v0.1.9 online wallpaper file name in the local cache (kitsunebishi/Wallpapers). */
    var onlineWallpaperName: String
        get() = sp.getString(KEY_ONLINE_NAME, "") ?: ""
        set(v) { sp.edit().putString(KEY_ONLINE_NAME, v).apply() }

    /** User-picked local video wallpaper (SAF uri string, persisted permission). Null = none picked yet. */
    var customVideoUri: String?
        get() = sp.getString(KEY_CUSTOM_VIDEO_URI, null)
        set(v) {
            val e = sp.edit()
            if (v.isNullOrBlank()) e.remove(KEY_CUSTOM_VIDEO_URI) else e.putString(KEY_CUSTOM_VIDEO_URI, v)
            e.apply()
        }

    /** Display name of the user-picked video, for labels; may be blank if unknown. */
    var customVideoName: String
        get() = sp.getString(KEY_CUSTOM_VIDEO_NAME, "") ?: ""
        set(v) { sp.edit().putString(KEY_CUSTOM_VIDEO_NAME, v).apply() }

    /** Which built-in dynamic video wallpaper is selected (0 = abi frog river, 1 = azure beach, 2 = treehouse). */
    var videoIndex: Int
        get() = sp.getInt(KEY_VIDEO_INDEX, 0).coerceIn(0, 2)
        set(v) { sp.edit().putInt(KEY_VIDEO_INDEX, v.coerceIn(0, 2)).apply() }

    /** Home-icon customization: pinned keys "package/class", comma-joined, order matters. */
    var homeCustomized: Boolean
        get() = sp.getBoolean(KEY_HOME_CUSTOMIZED, false)
        set(v) { sp.edit().putBoolean(KEY_HOME_CUSTOMIZED, v).apply() }

    var homePins: List<String>
        get() = sp.getString(KEY_HOME_PINS, "")
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        set(v) { sp.edit().putString(KEY_HOME_PINS, v.joinToString(",")).apply() }

    enum class ClockSize { LARGE, MEDIUM, SMALL }

    /** Home clock size (v0.1.6). Default MEDIUM is exactly the 0.1.5 home clock size. */
    var clockSize: ClockSize
        get() = runCatching {
            ClockSize.valueOf(sp.getString(KEY_CLOCK_SIZE, ClockSize.MEDIUM.name) ?: ClockSize.MEDIUM.name)
        }.getOrElse { ClockSize.MEDIUM }
        set(v) { sp.edit().putString(KEY_CLOCK_SIZE, v.name).apply() }

    /** Month-calendar widget on home (v0.1.6). Default off: home stays as in 0.1.5. */
    var calendarOn: Boolean
        get() = sp.getBoolean(KEY_CALENDAR_ON, false)
        set(v) { sp.edit().putBoolean(KEY_CALENDAR_ON, v).apply() }

    /** Idle screensaver minutes; 0 = off. */
    var saverMinutes: Int
        get() = sp.getInt(KEY_SAVER_MINUTES, 0)
        set(v) { sp.edit().putInt(KEY_SAVER_MINUTES, v).apply() }

    /** Real-weather opt-in. Off (default) shows the labeled sample weather. */
    var weatherEnabled: Boolean
        get() = sp.getBoolean(KEY_WEATHER_ON, false)
        set(v) { sp.edit().putBoolean(KEY_WEATHER_ON, v).apply() }

    /** Last successful real-weather payload, encoded by the caller as JSON. */
    var weatherCacheJson: String?
        get() = sp.getString(KEY_WEATHER_CACHE, null)
        set(v) {
            val e = sp.edit()
            if (v.isNullOrBlank()) e.remove(KEY_WEATHER_CACHE) else e.putString(KEY_WEATHER_CACHE, v)
            e.apply()
        }

    /** First-run default-HOME prompt was shown (or deferred); never nag again. */
    var homePromptShown: Boolean
        get() = sp.getBoolean(KEY_HOME_PROMPT_SHOWN, false)
        set(v) { sp.edit().putBoolean(KEY_HOME_PROMPT_SHOWN, v).apply() }

    var originalHomeComponent: String?
        get() = sp.getString(KEY_ORIGINAL_HOME, null)
        set(v) {
            val e = sp.edit()
            if (v == null) e.remove(KEY_ORIGINAL_HOME) else e.putString(KEY_ORIGINAL_HOME, v)
            e.apply()
        }

    companion object {
        private const val KEY_GROUP = "bg_group"
        private const val KEY_KIND = "bg_kind"
        private const val KEY_AUTOPLAY_STATIC = "auto_play_static"
        private const val KEY_SMOOTH = "smooth_mode"
        private const val KEY_INDEX = "wallpaper_index"
        private const val KEY_VIDEO_INDEX = "video_index"
        private const val KEY_ONLINE_NAME = "online_wallpaper_name"
        private const val KEY_CUSTOM_VIDEO_URI = "custom_video_uri"
        private const val KEY_CUSTOM_VIDEO_NAME = "custom_video_name"
        private const val KEY_HOME_CUSTOMIZED = "home_customized"
        private const val KEY_HOME_PINS = "home_pins"
        private const val KEY_SAVER_MINUTES = "saver_minutes"
        private const val KEY_WEATHER_ON = "weather_on"
        private const val KEY_WEATHER_CACHE = "weather_cache"
        private const val KEY_HOME_PROMPT_SHOWN = "home_prompt_shown"
        private const val KEY_ORIGINAL_HOME = "original_home_component"
        private const val KEY_CLOCK_SIZE = "clock_size"
        private const val KEY_CALENDAR_ON = "calendar_on"
    }
}
