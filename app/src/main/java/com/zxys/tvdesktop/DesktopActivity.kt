package com.zxys.tvdesktop

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.Settings
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.math.roundToInt
import org.json.JSONObject

private data class Frame(val name: String, val resId: Int)

// v0.1.9: online wallpapers from kitsunebishi/Wallpapers sit alongside the
// bundled set Lin asked to keep: the 11 static frames stay built in.
private val frames = listOf(
    Frame("水下城市入口", R.drawable.f01),
    Frame("峡谷海岸小镇", R.drawable.f02),
    Frame("白色街道红顶棚", R.drawable.f03),
    Frame("蓝色酒吧内景", R.drawable.f04),
    Frame("峡谷残骸日落", R.drawable.f05),
    Frame("日落小镇高塔", R.drawable.f06),
    Frame("瀑布峡谷吊桥", R.drawable.f07),
    Frame("阳光建筑群", R.drawable.f08),
    Frame("棕榈树广告牌小镇", R.drawable.f09),
    Frame("粉色云峡谷", R.drawable.f10),
    Frame("鲸骨飞船天空", R.drawable.f11),
)

private data class DynVideo(val name: String, val resId: Int, val posterResId: Int)

// Built-in dynamic wallpapers (v0.1.7 replaces the v0.1.3 pair): three
// user-supplied 1080p loops re-encoded as 12s seamless 1280x720 H.264 Main,
// 24fps constant, silent, ~1.9Mbps cap so old boxes decode them smoothly.
// The last second cross-dissolves back to the segment's first frame (which
// is then held for the final frames), so the last frame equals the first
// and looping does not jump or flash. Poster is the still used by
// thumbnails, by smooth mode (dynamic off) and as video-fail fallback.
// v0.1.9: Lin kept the frog loop built in; the other two bundled dynamics
// were dropped for size. Custom/pushed mp4 remain available.
private val dynVideos = listOf(
    DynVideo("河面漂漂小青蛙", R.raw.dyn_abi, R.drawable.dyn_abi_poster),
)

private val PurpleFocus = Color(0xFFA78BFA)
// v0.1.5: near-black blue panel so white text stays readable on any wallpaper.
private val PanelGray = Color(0xFF12161E)
private val PanelGrayTile = Color(0xFF212936)
private val PanelGrayTileFocused = Color(0xFF2E3A4F)
private val PanelGrayTab = Color(0xFF212936)

private enum class SettingsCategory(val label: String) {
    DESKTOP("桌面设置"),
    THIRD_PARTY("第三方应用"),
    SYSTEM("系统应用"),
    ALL("全部应用"),
}

private enum class WallpaperPage { NONE, HUB, STATIC, DYNAMIC, ONLINE }

private enum class TileGlyph {
    WALLPAPER, IMAGE, VIDEO, TRASH, PREV, NEXT, LOOP, HOME, MOON, SUN, REFRESH,
    GAUGE, PLAY, FREEZE, UNFREEZE, RESTORE, DEFAULT_HOME, CLOCK, CALENDAR, MORE,
}

private data class DesktopTile(
    val icon: TileGlyph,
    val title: String,
    val value: String,
    val onClick: () -> Unit,
)

class DesktopActivity : ComponentActivity() {
    private val prefs by lazy { Prefs(this) }
    private var apps by mutableStateOf<List<TvApp>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
        )
        HomeManager.recordOriginalIfNeeded(this, prefs)
        setContent {
            TvDesktopApp(prefs = prefs, apps = apps)
        }
    }

    override fun onResume() {
        super.onResume()
        HomeManager.recordOriginalIfNeeded(this, prefs)
        lifecycleScope.launch {
            val scanned = withContext(Dispatchers.IO) { AppScanner.scan(this@DesktopActivity) }
            apps = scanned
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}


@Composable
private fun TvText(
    text: String,
    sizeSp: Int,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    color: Color = Color.White,
    alpha: Float = 1f,
    shadowAlpha: Float = 0.65f,
    shadowBlur: Float = 8f,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color.copy(alpha = alpha),
            fontSize = sizeSp.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = FontFamily.SansSerif,
            shadow = Shadow(Color.Black.copy(alpha = shadowAlpha), Offset(0f, 3f), shadowBlur),
            textAlign = align,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun decodeSampledBitmap(context: Context, resId: Int, reqWidth: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(context.resources, resId, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= reqWidth) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return try {
        BitmapFactory.decodeResource(context.resources, resId, opts)
    } catch (t: Throwable) {
        null
    }
}


// ---------- Custom wallpaper (SAF-picked image, processed to a 1920x1080 JPEG) ----------

private fun customWallpaperFile(context: Context): File = File(context.filesDir, "custom_wallpaper.jpg")

private fun decodeSampledBitmapFromFile(path: String, reqWidth: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= reqWidth) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return try {
        BitmapFactory.decodeFile(path, opts)
    } catch (t: Throwable) {
        null
    }
}

/**
 * Copies a SAF-picked image into internal storage as a 1920x1080 16:9 JPEG:
 * EXIF rotation applied, center-cropped (cover, never stretched), sampled decode
 * so only one manageable bitmap is alive. Returns false on any failure; the
 * previously selected wallpaper is left untouched by the caller in that case.
 */
private fun saveCustomWallpaper(context: Context, uri: Uri): Boolean {
    return try {
        val resolver = context.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) } ?: return false
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return false

        var degrees = 0
        try {
            resolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                degrees = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        } catch (t: Throwable) {
            degrees = 0
        }

        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sample = 1
        while (maxDim / (sample * 2) >= 2048) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return false

        if (degrees != 0) {
            val m = Matrix().apply { postRotate(degrees.toFloat()) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (rotated !== bmp) bmp.recycle()
            bmp = rotated
        }

        val targetW = 1920
        val targetH = 1080
        var cropW = bmp.width
        var cropH = bmp.width * 9 / 16
        if (cropH > bmp.height || cropH <= 0) {
            cropH = bmp.height
            cropW = bmp.height * 16 / 9
        }
        if (cropW <= 0 || cropH <= 0) {
            bmp.recycle()
            return false
        }
        val cx = ((bmp.width - cropW) / 2).coerceAtLeast(0)
        val cy = ((bmp.height - cropH) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(bmp, cx, cy, cropW, cropH)
        if (cropped !== bmp) bmp.recycle()
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (scaled !== cropped) cropped.recycle()

        val tmp = File(context.filesDir, "custom_wallpaper.jpg.tmp")
        val ok = FileOutputStream(tmp).use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 88, out) }
        scaled.recycle()
        if (!ok) {
            tmp.delete()
            return false
        }
        val outFile = customWallpaperFile(context)
        if (outFile.exists()) outFile.delete()
        tmp.renameTo(outFile)
    } catch (t: Throwable) {
        false
    }
}


private data class PushScan(val files: List<File>, val error: String?)

/** True when this app may read the shared storage dirs (install-time grant below API 23). */
private fun hasStorageReadPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    return ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_EXTERNAL_STORAGE,
    ) == PackageManager.PERMISSION_GRANTED
}

/**
 * Lists wallpapers pushed by the player toolbox into the shared convention
 * directories (/sdcard/ZXYS/wallpapers/static|dynamic). A genuinely missing
 * folder is "no pushed wallpapers yet" (no error); a folder that exists but
 * cannot be read (no storage permission, unreadable dir, scan failure)
 * returns a concrete error so the wallpaper page can say why the list is
 * empty instead of silently pretending nothing was pushed.
 */
private fun scanPushWallpapers(context: Context, subdir: String, exts: Set<String>): PushScan {
    val kindLabel = if (subdir == "static") "静态图片" else "视频"
    return try {
        val roots = listOfNotNull(
            runCatching { Environment.getExternalStorageDirectory() }.getOrNull(),
            File("/sdcard"),
        ).distinctBy { it.absolutePath }
        val seen = mutableSetOf<String>()
        val out = mutableListOf<File>()
        var sawDir = false
        var readError: String? = null
        for (root in roots) {
            val dir = File(root, "ZXYS/wallpapers/$subdir")
            if (!dir.exists()) continue
            sawDir = true
            val files = try {
                dir.listFiles()
            } catch (t: Throwable) {
                readError = "读不到推送文件夹 ${dir.absolutePath}：${t.message ?: t.javaClass.simpleName}"
                null
            }
            if (files == null) {
                if (readError == null) {
                    readError = "读不到推送文件夹 ${dir.absolutePath}（权限不足或文件夹不可读）"
                }
                continue
            }
            for (f in files.sortedBy { it.name.lowercase() }) {
                try {
                    if (!f.isFile) continue
                    if (f.extension.lowercase() !in exts) continue
                    val key = f.name.lowercase() + "|" + f.length()
                    if (!seen.add(key)) continue
                    out.add(f)
                    if (out.size >= 24) break
                } catch (t: Throwable) { }
            }
            if (out.size >= 24) break
        }
        val error = when {
            out.isNotEmpty() -> null
            !sawDir -> null
            !hasStorageReadPermission(context) ->
                "未获得存储读取权限，读不到 /sdcard/ZXYS/wallpapers/$subdir，请在弹出的授权里允许后再进这一页"
            readError != null -> readError
            else -> "/sdcard/ZXYS/wallpapers/$subdir 里没有可用的$kindLabel 文件"
        }
        PushScan(out, error)
    } catch (t: Throwable) {
        PushScan(emptyList(), "扫描推送文件夹失败：${t.message ?: t.javaClass.simpleName}")
    }
}

// ---------- Real weather (Open-Meteo, opt-in; coarse location only) ----------

private enum class WxKind { SUN, CLOUD_SUN, CLOUD, FOG, RAIN, SNOW, THUNDER }

private data class WeatherData(
    val city: String,
    val temp: Int,
    val code: Int,
    val high: Int,
    val low: Int,
    val tomorrowCode: Int,
    val tomorrowHigh: Int,
    val tomorrowLow: Int,
    val updatedAt: Long,
)

private fun wxKind(code: Int): WxKind = when (code) {
    0 -> WxKind.SUN
    1 -> WxKind.CLOUD_SUN
    2, 3 -> WxKind.CLOUD
    45, 48 -> WxKind.FOG
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> WxKind.RAIN
    71, 73, 75, 77, 85, 86 -> WxKind.SNOW
    95, 96, 99 -> WxKind.THUNDER
    else -> WxKind.CLOUD
}

private fun wxLabel(code: Int): String = when (wxKind(code)) {
    WxKind.SUN -> "晴"
    WxKind.CLOUD_SUN -> "多云"
    WxKind.CLOUD -> if (code == 3) "阴" else "多云"
    WxKind.FOG -> "雾"
    WxKind.RAIN -> if (code in listOf(51, 53, 55, 56, 57)) "毛毛雨" else "雨"
    WxKind.SNOW -> "雪"
    WxKind.THUNDER -> "雷雨"
}

private fun weatherToJson(w: WeatherData): String = JSONObject().apply {
    put("city", w.city)
    put("temp", w.temp)
    put("code", w.code)
    put("high", w.high)
    put("low", w.low)
    put("tomorrowCode", w.tomorrowCode)
    put("tomorrowHigh", w.tomorrowHigh)
    put("tomorrowLow", w.tomorrowLow)
    put("updatedAt", w.updatedAt)
}.toString()

private fun weatherFromJson(raw: String?): WeatherData? {
    if (raw.isNullOrBlank()) return null
    return try {
        val o = JSONObject(raw)
        WeatherData(
            city = o.optString("city", "当前位置"),
            temp = o.getInt("temp"),
            code = o.getInt("code"),
            high = o.getInt("high"),
            low = o.getInt("low"),
            tomorrowCode = o.optInt("tomorrowCode", o.getInt("code")),
            tomorrowHigh = o.optInt("tomorrowHigh", o.getInt("high")),
            tomorrowLow = o.optInt("tomorrowLow", o.getInt("low")),
            updatedAt = o.getLong("updatedAt"),
        )
    } catch (t: Throwable) {
        null
    }
}

private suspend fun locateOnce(context: Context): Location? = suspendCancellableCoroutine { cont ->
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    var best: Location? = null
    for (provider in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)) {
        try {
            val l = lm.getLastKnownLocation(provider)
            if (l != null && (best == null || l.time > best!!.time)) best = l
        } catch (t: Throwable) {
            // permission/provider race: ignore, single-update below may still work
        }
    }
    if (best != null) {
        cont.resume(best)
        return@suspendCancellableCoroutine
    }
    var done = false
    val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (!done) {
                done = true
                if (cont.isActive) cont.resume(location)
            }
        }

        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }
    var requested = false
    for (provider in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
        try {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(provider, listener, android.os.Looper.getMainLooper())
            requested = true
        } catch (t: Throwable) {
            // try next provider
        }
    }
    if (!requested) {
        done = true
        if (cont.isActive) cont.resume(null)
        return@suspendCancellableCoroutine
    }
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        if (!done) {
            done = true
            if (cont.isActive) cont.resume(null)
        }
    }, 8000)
    cont.invokeOnCancellation {
        try {
            lm.removeUpdates(listener)
        } catch (t: Throwable) {
            // already gone
        }
    }
}

private suspend fun fetchRealWeather(context: Context): WeatherData = withContext(Dispatchers.IO) {
    val loc = locateOnce(context) ?: throw IllegalStateException("定位未取到")
    var city: String? = null
    try {
        @Suppress("DEPRECATION")
        val list = Geocoder(context, Locale.getDefault()).getFromLocation(loc.latitude, loc.longitude, 1)
        val a = list?.firstOrNull()
        city = a?.locality?.takeIf { it.isNotBlank() }
            ?: a?.subAdminArea?.takeIf { it.isNotBlank() }
            ?: a?.adminArea?.takeIf { it.isNotBlank() }
    } catch (t: Throwable) {
        city = null
    }
    val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}" +
        "&current_weather=true&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=3"
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 15000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "zxys-tv-desktop/0.1.3")
    }
    val text = conn.inputStream.bufferedReader().use { it.readText() }
    if (conn.responseCode != 200) throw IllegalStateException("天气服务返回 ${conn.responseCode}")
    val root = JSONObject(text)
    val cur = root.optJSONObject("current_weather") ?: throw IllegalStateException("天气数据不完整")
    val temp = cur.getDouble("temperature").roundToInt()
    val code = if (cur.has("weather_code")) cur.getInt("weather_code") else cur.optInt("weathercode", 3)
    val daily = root.optJSONObject("daily") ?: throw IllegalStateException("天气预报不完整")
    fun dailyInt(name: String, idx: Int, fallback: Int): Int {
        val arr = daily.optJSONArray(name) ?: return fallback
        return if (idx < arr.length() && !arr.isNull(idx)) arr.optDouble(idx).roundToInt() else fallback
    }
    fun dailyCode(idx: Int, fallback: Int): Int {
        val arr = daily.optJSONArray("weather_code") ?: return fallback
        return if (idx < arr.length() && !arr.isNull(idx)) arr.optInt(idx) else fallback
    }
    WeatherData(
        city = city ?: "当前位置",
        temp = temp,
        code = code,
        high = dailyInt("temperature_2m_max", 0, temp),
        low = dailyInt("temperature_2m_min", 0, temp),
        tomorrowCode = dailyCode(1, code),
        tomorrowHigh = dailyInt("temperature_2m_max", 1, dailyInt("temperature_2m_max", 0, temp)),
        tomorrowLow = dailyInt("temperature_2m_min", 1, dailyInt("temperature_2m_min", 0, temp)),
        updatedAt = System.currentTimeMillis(),
    )
}

@Composable
private fun TvDesktopApp(prefs: Prefs, apps: List<TvApp>) {
    val context = LocalContext.current
    // v0.1.9 migration: bundled static frames / dynamic videos are gone.
    // A previously selected built-in (or an online pick whose cache file is
    // missing) falls back to the single bundled image, never black.
    var kind by remember {
        mutableStateOf(
            when {
                prefs.bgKind == Prefs.BgKind.STATIC ||
                    (prefs.bgKind == Prefs.BgKind.VIDEO && prefs.videoIndex !in dynVideos.indices) ->
                    Prefs.BgKind.FRAMES
                prefs.bgKind == Prefs.BgKind.ONLINE &&
                    !OnlineWallpaperStore.isCached(context, prefs.onlineWallpaperName) ->
                    Prefs.BgKind.FRAMES
                else -> prefs.bgKind
            }
        )
    }
    var onlineName by remember { mutableStateOf(prefs.onlineWallpaperName) }
    var onlineVersion by remember { mutableIntStateOf(0) }
    var onlineItems by remember { mutableStateOf<List<OnlineWallpaper>>(emptyList()) }
    var onlineLoading by remember { mutableStateOf(false) }
    var onlineError by remember { mutableStateOf<String?>(null) }
    var onlineDownloading by remember { mutableStateOf<String?>(null) }
    var onlineCached by remember { mutableStateOf<Set<String>>(emptySet()) }
    var onlineDynItems by remember { mutableStateOf<List<OnlineDynamic>>(emptyList()) }
    var onlineDynDownloading by remember { mutableStateOf<String?>(null) }
    var onlineDynLoading by remember { mutableStateOf(false) }
    var onlineDynError by remember { mutableStateOf<String?>(null) }
    // Online dynamics shown in the grid; the frog is built in, dedupe it out.
    val onlineDynVisible = onlineDynItems.filter { it.name != "dyn_abi.mp4" }
    var cacheBytes by remember { mutableStateOf(0L) }
    var autoPlay by remember { mutableStateOf(prefs.autoPlay) }
    var smooth by remember { mutableStateOf(prefs.smoothMode) }
    var customExists by remember { mutableStateOf(customWallpaperFile(context).exists()) }
    var videoIndex by remember { mutableIntStateOf(prefs.videoIndex) }
    var videoView by remember { mutableStateOf<LoopVideoView?>(null) }
    var videoRevealed by remember { mutableStateOf(false) }
    var videoFailed by remember { mutableStateOf(false) }
    var customVideoUriStr by remember { mutableStateOf(prefs.customVideoUri) }
    var customVideoDisplayName by remember { mutableStateOf(prefs.customVideoName) }
    var customVersion by remember { mutableIntStateOf(0) }
    var index by remember {
        mutableIntStateOf(
            if (prefs.bgKind == Prefs.BgKind.CUSTOM && customWallpaperFile(context).exists()) {
                frames.size
            } else {
                prefs.wallpaperIndex.coerceIn(0, frames.lastIndex)
            }
        )
    }

    var showSettings by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(SettingsCategory.DESKTOP) }
    var wallpaperPage by remember { mutableStateOf(WallpaperPage.NONE) }
    val wallpaperHubFr = remember { FocusRequester() }
    val wallpaperStaticFr = remember { FocusRequester() }
    val wallpaperDynamicFr = remember { FocusRequester() }
    val wallpaperOnlineFr = remember { FocusRequester() }
    var pushedStaticCurrentName by remember { mutableStateOf("") }
    var pushedStaticScanError by remember { mutableStateOf<String?>(null) }
    var pushedDynamicScanError by remember { mutableStateOf<String?>(null) }
    var storageRescan by remember { mutableIntStateOf(0) }
    var hasOpenedSettings by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var panelMessage by remember { mutableStateOf<String?>(null) }
    var showManageHome by remember { mutableStateOf(false) }
    var showMoreSettings by remember { mutableStateOf(false) }
    var actionApp by remember { mutableStateOf<TvApp?>(null) }
    var actionFromHome by remember { mutableStateOf(false) }
    var wasAction by remember { mutableStateOf(false) }
    var saverMinutes by remember { mutableIntStateOf(prefs.saverMinutes) }
    var clockSize by remember { mutableStateOf(prefs.clockSize) }
    var calendarOn by remember { mutableStateOf(prefs.calendarOn) }
    // v0.1.6 big-preview candidates in the wallpaper sub-pages. Switching only
    // moves these; OK/confirm persists the candidate as the current wallpaper.
    var staticPreviewIdx by remember { mutableIntStateOf(0) }
    var dynamicPreviewIdx by remember { mutableIntStateOf(0) }
    var saverOn by remember { mutableStateOf(false) }
    var lastInteract by remember { mutableStateOf(SystemClock.uptimeMillis()) }
    var weatherEnabled by remember { mutableStateOf(prefs.weatherEnabled) }
    var weatherData by remember { mutableStateOf(weatherFromJson(prefs.weatherCacheJson)) }
    var weatherBusy by remember { mutableStateOf(false) }
    var homeCustomized by remember { mutableStateOf(prefs.homeCustomized) }
    var homePins by remember { mutableStateOf(prefs.homePins) }
    var isDefaultHome by remember { mutableStateOf(false) }
    var showHomePrompt by remember { mutableStateOf(false) }
    val homePromptConfirmFr = remember { FocusRequester() }
    var promptFocused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Wallpapers pushed by the player toolbox (static to static dir, dynamic to dynamic dir).
    val pushedStaticFilesRaw by produceState<List<File>>(emptyList(), showSettings, wallpaperPage, storageRescan) {
        if (showSettings && wallpaperPage == WallpaperPage.STATIC) {
            val scan = withContext(Dispatchers.IO) {
                scanPushWallpapers(context, "static", setOf("jpg", "jpeg", "png", "webp", "bmp"))
            }
            pushedStaticScanError = scan.error
            value = scan.files
        } else {
            pushedStaticScanError = null
            value = emptyList()
        }
    }
    val pushedDynamicFilesRaw by produceState<List<File>>(emptyList(), showSettings, wallpaperPage, storageRescan) {
        if (showSettings && wallpaperPage == WallpaperPage.DYNAMIC) {
            val scan = withContext(Dispatchers.IO) {
                scanPushWallpapers(context, "dynamic", setOf("mp4"))
            }
            pushedDynamicScanError = scan.error
            value = scan.files
        } else {
            pushedDynamicScanError = null
            value = emptyList()
        }
    }

    // v0.1.9 dedupe (Lin: duplicates out). The same video/image must appear
    // once: built-in and current/custom entries win, pushed copies of them
    // are dropped. Matching is by normalized file stem, plus exact uri for
    // the custom video and the remembered pushed-static name.
    fun stemOf(name: String): String =
        name.substringBeforeLast('.').lowercase().filter { it.isLetterOrDigit() }
    val pushedDynamicFiles = remember(
        pushedDynamicFilesRaw, customVideoUriStr, customVideoDisplayName,
    ) {
        val builtInStems = setOf("dynabi", "abi", stemOf("河面漂漂小青蛙"))
        val customStem = stemOf(customVideoDisplayName)
        val seen = mutableSetOf<String>()
        pushedDynamicFilesRaw.filter { file ->
            val stem = stemOf(file.name)
            when {
                stem in builtInStems -> false
                customVideoUriStr != null &&
                    Uri.fromFile(file).toString() == customVideoUriStr -> false
                customStem.isNotBlank() && stem == customStem -> false
                !seen.add(stem) -> false
                else -> true
            }
        }
    }
    val pushedStaticFiles = remember(
        pushedStaticFilesRaw, customExists, pushedStaticCurrentName, onlineName,
    ) {
        val frameStems = frames.map { stemOf(it.name) }.toSet()
        val seen = mutableSetOf<String>()
        pushedStaticFilesRaw.filter { file ->
            val stem = stemOf(file.name)
            when {
                stem in frameStems -> false
                customExists && pushedStaticCurrentName.isNotBlank() &&
                    file.name == pushedStaticCurrentName -> false
                onlineName.isNotBlank() && file.name == onlineName -> false
                !seen.add(stem) -> false
                else -> true
            }
        }
    }

    fun appKeyOf(app: TvApp): String = "${app.packageName}/${app.className}"
    fun hasLocationPerm(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasStoragePerm(): Boolean = hasStorageReadPermission(context)

    fun fetchWeatherNow() {
        if (weatherBusy) return
        weatherBusy = true
        scope.launch {
            try {
                val data = withTimeoutOrNull(35_000) {
                    withContext(Dispatchers.IO) { fetchRealWeather(context) }
                } ?: throw IllegalStateException("定位或网络超时，继续显示上次结果")
                weatherData = data
                prefs.weatherCacheJson = weatherToJson(data)
                panelMessage = "天气已更新：${data.city} ${data.temp}° ${wxLabel(data.code)}"
            } catch (t: Throwable) {
                panelMessage = "天气更新失败：${t.message ?: "网络或定位异常"}，${if (weatherData != null) "继续显示上次缓存" else "仍显示示意天气"}"
            } finally {
                weatherBusy = false
            }
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            weatherEnabled = true
            prefs.weatherEnabled = true
            fetchWeatherNow()
        } else {
            weatherEnabled = false
            prefs.weatherEnabled = false
            panelMessage = "未获得定位权限，已退回示意天气"
        }
    }

    // Pushed wallpapers live in shared storage: on Android 6+ the desktop
    // needs runtime read permission to list them (v0.1.7). Requested only
    // when a wallpaper sub-page is opened; the grant bumps storageRescan
    // so the already-open page re-lists immediately.
    val storagePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        storageRescan++
        if (!granted) {
            panelMessage = "未获得存储读取权限，推送到电视的壁纸列不出来；自定义壁纸仍可从相册/U盘选"
        }
    }

    fun ensureWeatherOn() {
        if (hasLocationPerm()) {
            weatherEnabled = true
            prefs.weatherEnabled = true
            fetchWeatherNow()
        } else {
            locationPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    val customPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && uri != null) {
            scope.launch {
                panelMessage = "正在处理壁纸…"
                val ok = withContext(Dispatchers.IO) { saveCustomWallpaper(context, uri) }
                if (ok) {
                    customExists = true
                    customVersion++
                    kind = Prefs.BgKind.CUSTOM
                    prefs.bgKind = Prefs.BgKind.CUSTOM
                    index = frames.size
                    pushedStaticCurrentName = ""
                    staticPreviewIdx = frames.size
                    panelMessage = "我的壁纸已设置（中心裁剪 16:9）"
                    delay(220)
                    runCatching { wallpaperStaticFr.requestFocus() }
                } else {
                    panelMessage = "图片无法使用（格式不支持或文件损坏），已保持当前壁纸不变"
                }
            }
        } else {
            panelMessage = "未选择图片，壁纸未变化"
        }
    }

    val customVideoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && uri != null) {
            scope.launch {
                panelMessage = "正在处理视频…"
                val persisted = runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }.isSuccess
                var dispName = ""
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) dispName = c.getString(0) ?: ""
                    }
                }
                if (dispName.isBlank()) dispName = "自定义视频"
                val playable = withContext(Dispatchers.IO) {
                    runCatching {
                        val r = MediaMetadataRetriever()
                        r.setDataSource(context, uri)
                        val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        r.release()
                        !d.isNullOrBlank() && (d.toLongOrNull() ?: 0L) > 0L
                    }.getOrDefault(false)
                }
                if (playable) {
                    customVideoUriStr = uri.toString()
                    customVideoDisplayName = dispName
                    prefs.customVideoUri = uri.toString()
                    prefs.customVideoName = dispName
                    kind = Prefs.BgKind.CUSTOM_VIDEO
                    prefs.bgKind = Prefs.BgKind.CUSTOM_VIDEO
                    videoFailed = false
                    dynamicPreviewIdx = dynVideos.size + onlineDynVisible.size
                    panelMessage = "自定义动态壁纸已设置：$dispName（循环播放）" +
                        if (!persisted) "；没有长期读取权限，重启后可能要重新选一次" else "" +
                        if (smooth) "；流畅模式开着，现在先显示默认画面" else ""
                    delay(220)
                    runCatching { wallpaperDynamicFr.requestFocus() }
                } else {
                    panelMessage = "这个视频打不开（格式不支持或文件损坏），已保持当前壁纸不变"
                }
            }
        } else {
            panelMessage = "未选择视频，壁纸未变化"
        }
    }

    fun launchCustomVideoPicker() {
        val primary = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "video/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            customVideoPickerLauncher.launch(primary)
        } catch (t: Throwable) {
            try {
                val fb = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "video/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }
                customVideoPickerLauncher.launch(fb)
            } catch (t2: Throwable) {
                panelMessage = "打不开文件选择器，无法设置自定义动态壁纸"
            }
        }
    }

    fun launchCustomPicker() {
        val primary = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            customPickerLauncher.launch(primary)
        } catch (t: Throwable) {
            try {
                val fb = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }
                customPickerLauncher.launch(fb)
            } catch (t2: Throwable) {
                panelMessage = "打不开图片选择器，无法设置自定义壁纸"
            }
        }
    }

    val homeRoleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { _ ->
        isDefaultHome = HomeManager.isDefaultHome(context)
        showHomePrompt = false
        message = if (isDefaultHome) {
            "已设为默认桌面：开机、按主页键直接打开这里"
        } else {
            "未设为默认桌面，可在设置里随时再设"
        }
    }

    fun requestDefaultHome(fromPrompt: Boolean) {
        prefs.homePromptShown = true
        showHomePrompt = false
        if (HomeManager.isDefaultHome(context)) {
            isDefaultHome = true
            val doneMsg = "已经是默认桌面了：开机、按主页键直接打开这里"
            if (fromPrompt) message = doneMsg else panelMessage = doneMsg
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleIntent = HomeManager.createHomeRoleIntent(context)
            if (roleIntent != null) {
                try {
                    homeRoleLauncher.launch(roleIntent)
                    return
                } catch (t: Throwable) {
                    // fall through to system HOME settings
                }
            }
        }
        val ok = HomeManager.openHomeSettings(context)
        if (!ok) {
            val failMsg = "打不开系统默认桌面设置，请到系统设置里选择本桌面"
            if (fromPrompt) message = failMsg else panelMessage = failMsg
        }
    }

    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            nowMillis = System.currentTimeMillis()
        }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(4500)
            message = null
        }
    }
    LaunchedEffect(panelMessage) {
        if (panelMessage != null) {
            delay(6000)
            panelMessage = null
        }
    }

    // Fixed wallpaper by default; carousel only when the Settings switch is
    // on (default off). Smooth mode stops it. The custom wallpaper (sentinel
    // index == frames.size) joins the rotation when present. Dynamic video
    // wallpapers never join the carousel.
    LaunchedEffect(kind, autoPlay, smooth, customExists) {
        if ((kind == Prefs.BgKind.FRAMES || kind == Prefs.BgKind.CUSTOM) && autoPlay && !smooth) {
            while (true) {
                delay(6000)
                val total = frames.size + if (customExists) 1 else 0
                index = (index + 1) % total
                if (index < frames.size) prefs.wallpaperIndex = index
            }
        }
    }

    // Dynamic video: play only while it is the selected wallpaper, smooth
    // mode is off, and neither Settings nor the screensaver is covering it.
    val dynPos = if (dynVideos.isEmpty()) 0 else videoIndex.coerceIn(0, dynVideos.lastIndex)
    val customVideoUriParsed = customVideoUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() }
    val dynSourceKey = if (kind == Prefs.BgKind.VIDEO) "b$dynPos" else "c$customVideoUriStr"
    val dynamicPlaying = (kind == Prefs.BgKind.VIDEO || kind == Prefs.BgKind.CUSTOM_VIDEO) &&
        !smooth && !showSettings && !saverOn
    LaunchedEffect(dynSourceKey) { videoFailed = false; videoRevealed = false }
    LaunchedEffect(dynamicPlaying, videoFailed, dynSourceKey) {
        if (!dynamicPlaying) videoRevealed = false
        val vv = videoView ?: return@LaunchedEffect
        if (dynamicPlaying && !videoFailed) {
            vv.startPlayback()
            // Some OEM players never send VIDEO_RENDERING_START on resume;
            // reveal anyway shortly after start so the poster cannot stick.
            delay(1500)
            if (dynamicPlaying) videoRevealed = true
        } else {
            vv.pausePlayback()
        }
    }
    // A selected dynamic wallpaper that cannot play (file deleted, USB pulled,
    // unsupported format) falls back to the default frame instead of a black screen.
    // v0.1.11: a playback error must not throw the wallpaper away. The
    // player already retried internally; keep the selection and show the
    // poster, the user can re-pick or it recovers on next start.
    LaunchedEffect(videoFailed) {
        if (videoFailed && (kind == Prefs.BgKind.VIDEO || kind == Prefs.BgKind.CUSTOM_VIDEO)) {
            panelMessage = "动态壁纸暂时播不了，先显示海报，可重新选择"
        }
    }
    // Remembered custom video from a previous session: verify it is still readable.
    LaunchedEffect(customVideoUriStr) {
        if (kind == Prefs.BgKind.CUSTOM_VIDEO) {
            val uri = customVideoUriParsed
            val ok = uri != null && withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
                }.getOrDefault(false)
            }
            if (!ok) {
                kind = Prefs.BgKind.FRAMES
                prefs.bgKind = Prefs.BgKind.FRAMES
                panelMessage = "找不到已保存的自定义视频（文件被删或U盘不在），已恢复默认壁纸，请重新选择"
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { videoView?.releasePlayers() } }
    }

    // Idle screensaver: checked every second, home only (never over Settings).
    LaunchedEffect(saverMinutes, showSettings) {
        while (true) {
            delay(1000)
            if (saverMinutes > 0 && !showSettings && !saverOn &&
                SystemClock.uptimeMillis() - lastInteract >= saverMinutes * 60000L
            ) {
                saverOn = true
            }
        }
    }

    // Startup: refresh real weather in the background only when enabled and stale (>1h).
    LaunchedEffect(Unit) {
        if (weatherEnabled) {
            val wd = weatherData
            if ((wd == null || System.currentTimeMillis() - wd.updatedAt > 3600000L) && hasLocationPerm()) {
                fetchWeatherNow()
            }
        }
    }

    // Online wallpaper: decoded from the local cache, downsampled to the
    // screen so a 4K original never blows up memory on the old box.
    val onlineBitmap by produceState<Bitmap?>(null, smooth, onlineName, onlineVersion) {
        value = if (onlineName.isNotBlank()) {
            withContext(Dispatchers.IO) {
                decodeSampledBitmapFromFile(
                    OnlineWallpaperStore.cachedFile(context, onlineName).absolutePath,
                    if (smooth) 1280 else 1920,
                )
            }
        } else {
            null
        }
    }
    val customBitmap by produceState<Bitmap?>(null, customVersion, smooth, customExists) {
        value = if (customExists) {
            withContext(Dispatchers.IO) {
                decodeSampledBitmapFromFile(customWallpaperFile(context).absolutePath, if (smooth) 1280 else 1920)
            }
        } else {
            null
        }
    }

    // Home shows at most 5 app icons. Default (never customized): the installed
    // player shell (com.linas.tvplayer.next, detected only — never bundled) is
    // pinned first, then third-party apps by name, then system apps fill gaps.
    // Once the user pins/orders icons, their order wins exactly (max 5).
    val thirdPartyApps = remember(apps) { apps.filter { !it.isSystem } }
    val systemApps = remember(apps) { apps.filter { it.isSystem } }
    val appByKey = remember(apps) { apps.associateBy { appKeyOf(it) } }
    val defaultHomeApps = remember(apps) {
        val shell = apps.firstOrNull { it.packageName == "com.linas.tvplayer.next" }
        val rest = apps.filter { it.packageName != "com.linas.tvplayer.next" }
        buildList<TvApp> {
            shell?.let { add(it) }
            addAll(rest)
        }.take(5)
    }
    val homeApps = remember(apps, homeCustomized, homePins) {
        if (homeCustomized) homePins.mapNotNull { appByKey[it] }.take(5) else defaultHomeApps
    }
    fun effectiveHomeKeys(): List<String> = homeApps.map { appKeyOf(it) }
    fun resolvedPinCount(): Int = homePins.count { appByKey.containsKey(it) }
    fun persistHomePins(keys: List<String>) {
        val cleaned = keys.take(5)
        homeCustomized = true
        homePins = cleaned
        prefs.homeCustomized = true
        prefs.homePins = cleaned
    }
    fun pinToggle(app: TvApp): String {
        val key = appKeyOf(app)
        val keys = effectiveHomeKeys().toMutableList()
        return if (keys.contains(key)) {
            keys.remove(key)
            persistHomePins(keys)
            "已从首页移除「${app.label}」"
        } else if (keys.size >= 5) {
            "首页最多放 5 个应用，请先移除一个"
        } else {
            keys.add(key)
            persistHomePins(keys)
            "已固定「${app.label}」到首页"
        }
    }
    fun moveHomeApp(app: TvApp, dir: Int): String {
        val key = appKeyOf(app)
        val keys = effectiveHomeKeys().toMutableList()
        val idx = keys.indexOf(key)
        if (idx < 0) return "该应用不在首页"
        val target = (idx + dir).coerceIn(0, keys.lastIndex)
        if (target == idx) return if (dir < 0) "已经在最前面了" else "已经在最后面了"
        keys.removeAt(idx)
        keys.add(target, key)
        persistHomePins(keys)
        return "已移动「${app.label}」"
    }

    val firstAppFr = remember { FocusRequester() }
    val settingsBtnFr = remember { FocusRequester() }
    val tabRequesters = remember { List(4) { FocusRequester() } }
    val firstTileFr = remember { FocusRequester() }
    val moreTileFr = remember { FocusRequester() }
    val moreFirstFr = remember { FocusRequester() }
    val pickerFirstFr = remember { FocusRequester() }
    val manageFirstFr = remember { FocusRequester() }
    var wasWallpaper by remember { mutableStateOf(false) }

    LaunchedEffect(showSettings) {
        if (showSettings) {
            isDefaultHome = HomeManager.isDefaultHome(context)
            hasOpenedSettings = true
            panelMessage = null
            delay(140)
            runCatching { tabRequesters[category.ordinal].requestFocus() }
        } else {
            wallpaperPage = WallpaperPage.NONE
            showMoreSettings = false
            if (hasOpenedSettings) {
                delay(90)
                if (homeApps.isNotEmpty()) runCatching { firstAppFr.requestFocus() }
                else runCatching { settingsBtnFr.requestFocus() }
            }
        }
    }
    LaunchedEffect(homeApps.isNotEmpty(), showSettings, showHomePrompt) {
        if (!showSettings && !showHomePrompt && homeApps.isNotEmpty()) {
            delay(150)
            runCatching { firstAppFr.requestFocus() }
        }
    }
    LaunchedEffect(wallpaperPage) {
        when (wallpaperPage) {
            WallpaperPage.HUB -> {
                delay(120)
                runCatching { wallpaperHubFr.requestFocus() }
            }
            WallpaperPage.STATIC -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !hasStoragePerm()) {
                    storagePermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                val pushedPos = if (pushedStaticCurrentName.isNotBlank()) {
                    pushedStaticFiles.indexOfFirst { it.name == pushedStaticCurrentName }
                } else -1
                staticPreviewIdx = when {
                    pushedPos >= 0 -> frames.size + (if (customExists) 1 else 0) + pushedPos
                    kind == Prefs.BgKind.CUSTOM && index >= frames.size && customExists -> frames.size
                    else -> index.coerceIn(0, frames.lastIndex)
                }
                delay(120)
                runCatching { wallpaperStaticFr.requestFocus() }
            }
            WallpaperPage.DYNAMIC -> {
                if (onlineDynItems.isEmpty() && !onlineDynLoading) {
                    onlineDynLoading = true
                    onlineDynError = null
                    val items = withContext(Dispatchers.IO) {
                        OnlineWallpaperStore.fetchDynamicList(context)
                    }
                    onlineDynItems = items
                    onlineDynLoading = false
                    if (items.isEmpty()) {
                        onlineDynError = "在线动态列表拉不到（网络不通），内置和推送的仍可用，返回再进会重试"
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !hasStoragePerm()) {
                    storagePermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                dynamicPreviewIdx = when {
                    kind == Prefs.BgKind.VIDEO -> dynPos
                    kind == Prefs.BgKind.CUSTOM_VIDEO -> dynVideos.size + onlineDynVisible.size
                    else -> 0
                }
                delay(120)
                runCatching { wallpaperDynamicFr.requestFocus() }
            }
            WallpaperPage.ONLINE -> {
                onlineCached = withContext(Dispatchers.IO) {
                    OnlineWallpaperStore.cachedNames(context)
                }
                if (onlineItems.isEmpty() && !onlineLoading) {
                    onlineLoading = true
                    onlineError = null
                    try {
                        onlineItems = withContext(Dispatchers.IO) {
                            OnlineWallpaperStore.fetchList(context)
                        }
                    } catch (t: Throwable) {
                        onlineError = "在线壁纸列表拉不到（网络或 GitHub 不通），已下载的壁纸仍可用"
                    } finally {
                        onlineLoading = false
                    }
                }
                delay(120)
                runCatching { wallpaperOnlineFr.requestFocus() }
            }
            WallpaperPage.NONE -> {
                if (showSettings && wasWallpaper) {
                    delay(90)
                    runCatching { firstTileFr.requestFocus() }
                }
            }
        }
        wasWallpaper = wallpaperPage != WallpaperPage.NONE
    }

    // Checked just after the first frame so the desktop itself opens instantly.
    // Shown once ever; deferring never nags again (the Settings entry remains).
    LaunchedEffect(Unit) {
        delay(450)
        val def = HomeManager.isDefaultHome(context)
        isDefaultHome = def
        if (!def && !prefs.homePromptShown) showHomePrompt = true
    }
    LaunchedEffect(showHomePrompt) {
        if (showHomePrompt) {
            delay(140)
            runCatching { homePromptConfirmFr.requestFocus() }
        } else if (!showSettings) {
            delay(90)
            if (homeApps.isNotEmpty()) runCatching { firstAppFr.requestFocus() }
        }
    }

    LaunchedEffect(actionApp) {
        if (actionApp == null && wasAction) {
            delay(90)
            if (actionFromHome) {
                if (homeApps.isNotEmpty()) runCatching { firstAppFr.requestFocus() }
                else runCatching { settingsBtnFr.requestFocus() }
            } else {
                runCatching { tabRequesters[category.ordinal].requestFocus() }
            }
        }
        wasAction = actionApp != null
    }

    var wasMoreSettings by remember { mutableStateOf(false) }
    LaunchedEffect(showMoreSettings) {
        if (showMoreSettings) {
            cacheBytes = withContext(Dispatchers.IO) { OnlineWallpaperStore.cacheBytes(context) }
            delay(120)
            runCatching { moreFirstFr.requestFocus() }
        } else if (showSettings && wasMoreSettings) {
            delay(90)
            runCatching { moreTileFr.requestFocus() }
        }
        wasMoreSettings = showMoreSettings
    }

    BackHandler(enabled = showSettings) {
        when {
            showMoreSettings -> showMoreSettings = false
            showManageHome -> showManageHome = false
            wallpaperPage == WallpaperPage.STATIC || wallpaperPage == WallpaperPage.DYNAMIC ||
                wallpaperPage == WallpaperPage.ONLINE ->
                wallpaperPage = WallpaperPage.HUB
            wallpaperPage == WallpaperPage.HUB -> wallpaperPage = WallpaperPage.NONE
            else -> showSettings = false
        }
    }
    BackHandler(enabled = actionApp != null) {
        actionApp = null
    }
    BackHandler(enabled = showHomePrompt && !showSettings) {
        prefs.homePromptShown = true
        showHomePrompt = false
    }

    fun setKind(v: Prefs.BgKind) { kind = v; prefs.bgKind = v }
    fun setAutoPlay(v: Boolean) { autoPlay = v; prefs.autoPlay = v }
    fun setSmooth(v: Boolean) { smooth = v; prefs.smoothMode = v }
    fun setIndex(v: Int) {
        val nv = ((v % frames.size) + frames.size) % frames.size
        index = nv; prefs.wallpaperIndex = nv
    }
    fun setVideoIndex(v: Int) {
        val nv = if (dynVideos.isEmpty()) 0 else v.coerceIn(0, dynVideos.lastIndex)
        videoIndex = nv; prefs.videoIndex = nv
    }

    // ---- v0.1.6 wallpaper big-preview candidates ----
    // Static order: 11 frames, built-in static, custom (if saved), pushed files.
    // Dynamic order: 2 built-ins, custom video (if saved), pushed files.
    fun staticCandidateCount(): Int =
        frames.size + (if (customExists) 1 else 0) + pushedStaticFiles.size
    fun dynamicCandidateCount(): Int =
        dynVideos.size + onlineDynVisible.size +
            (if (customVideoUriStr != null) 1 else 0) + pushedDynamicFiles.size
    fun currentStaticCandidateIdx(): Int {
        if (pushedStaticCurrentName.isNotBlank()) {
            val pi = pushedStaticFiles.indexOfFirst { it.name == pushedStaticCurrentName }
            if (pi >= 0) return frames.size + (if (customExists) 1 else 0) + pi
        }
        return when {
            kind == Prefs.BgKind.CUSTOM && index >= frames.size && customExists -> frames.size
            else -> index.coerceIn(0, frames.lastIndex)
        }
    }
    fun currentDynamicCandidateIdx(): Int {
        if (kind == Prefs.BgKind.CUSTOM_VIDEO && customVideoUriStr != null) {
            val oi = onlineDynVisible.indexOfFirst {
                Uri.fromFile(OnlineWallpaperStore.dynamicCachedFile(context, it.name)).toString() == customVideoUriStr ||
                    (it.name4k.isNotBlank() &&
                        Uri.fromFile(OnlineWallpaperStore.dynamicCachedFile(context, it.name4k)).toString() == customVideoUriStr)
            }
            if (oi >= 0) return dynVideos.size + oi
            val pi = pushedDynamicFiles.indexOfFirst { Uri.fromFile(it).toString() == customVideoUriStr }
            if (pi >= 0) return dynVideos.size + onlineDynVisible.size + 1 + pi
            return dynVideos.size + onlineDynVisible.size
        }
        return if (kind == Prefs.BgKind.VIDEO) dynPos else 0
    }
    fun moveStaticPreview(dir: Int) {
        val total = staticCandidateCount().coerceAtLeast(1)
        staticPreviewIdx = ((staticPreviewIdx + dir) % total + total) % total
    }
    fun moveDynamicPreview(dir: Int) {
        val total = dynamicCandidateCount().coerceAtLeast(1)
        dynamicPreviewIdx = ((dynamicPreviewIdx + dir) % total + total) % total
    }
    fun pickPushedStatic(file: File) {
        scope.launch {
            panelMessage = "正在处理壁纸…"
            val ok = withContext(Dispatchers.IO) { saveCustomWallpaper(context, Uri.fromFile(file)) }
            if (ok) {
                customExists = true
                customVersion++
                kind = Prefs.BgKind.CUSTOM
                prefs.bgKind = Prefs.BgKind.CUSTOM
                index = frames.size
                pushedStaticCurrentName = file.name
                val pi = pushedStaticFiles.indexOfFirst { it.name == file.name }
                staticPreviewIdx = if (pi >= 0) frames.size + 1 + pi else frames.size
                panelMessage = "已切换为推送的静态壁纸：${file.name}"
            } else {
                panelMessage = "这个图片打不开，已保持当前壁纸不变"
            }
            delay(220)
            runCatching { wallpaperStaticFr.requestFocus() }
        }
    }
    fun pickPushedDynamic(file: File) {
        scope.launch {
            panelMessage = "正在处理视频…"
            val uri = Uri.fromFile(file)
            val playable = withContext(Dispatchers.IO) {
                runCatching {
                    val r = MediaMetadataRetriever()
                    r.setDataSource(context, uri)
                    val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    r.release()
                    !d.isNullOrBlank() && (d.toLongOrNull() ?: 0L) > 0L
                }.getOrDefault(false)
            }
            if (playable) {
                customVideoUriStr = uri.toString()
                customVideoDisplayName = file.name
                prefs.customVideoUri = uri.toString()
                prefs.customVideoName = file.name
                setKind(Prefs.BgKind.CUSTOM_VIDEO)
                videoFailed = false
                val pi = pushedDynamicFiles.indexOfFirst { it.name == file.name }
                dynamicPreviewIdx = if (pi >= 0) dynVideos.size + onlineDynVisible.size + 1 + pi
                    else dynVideos.size + onlineDynVisible.size
                panelMessage = "已切换为推送的动态壁纸：${file.name}（循环播放）" +
                    if (smooth) "；流畅模式开着，现在先显示默认画面" else ""
            } else {
                panelMessage = "这个视频打不开，已保持当前壁纸不变"
            }
            delay(220)
            runCatching { wallpaperDynamicFr.requestFocus() }
        }
    }
    // Confirm = the only preview action that persists a wallpaper (OK on the
    // preview or on a thumbnail). Left/right and thumbnail focus only preview.
    fun confirmStaticPreview() {
        val idx = staticPreviewIdx.coerceIn(0, (staticCandidateCount() - 1).coerceAtLeast(0))
        when {
            idx < frames.size -> {
                setKind(Prefs.BgKind.FRAMES)
                setIndex(idx)
                panelMessage = "已切换壁纸：%02d %s".format(idx + 1, frames[idx].name)
            }
            customExists && idx == frames.size -> {
                kind = Prefs.BgKind.CUSTOM
                prefs.bgKind = Prefs.BgKind.CUSTOM
                index = frames.size
                pushedStaticCurrentName = ""
                panelMessage = "已切换为我的壁纸"
            }
            else -> {
                val file = pushedStaticFiles.getOrNull(idx - (frames.size + (if (customExists) 1 else 0)))
                if (file != null) pickPushedStatic(file)
            }
        }
    }
    fun pickOnlineDynamic(item: OnlineDynamic) {
        if (onlineDynDownloading != null) return
        scope.launch {
            onlineDynDownloading = item.name
            panelMessage = if (OnlineWallpaperStore.isDynamicCached(context, item.name)) {
                "正在切换动态壁纸…"
            } else {
                "正在下载动态壁纸 ${item.title}（约 ${item.size / 1024 / 1024}MB，屏幕自动选档）…"
            }
            try {
                val use4k = item.name4k.isNotBlank() &&
                    context.resources.displayMetrics.widthPixels >= 2560
                val file = withContext(Dispatchers.IO) {
                    OnlineWallpaperStore.downloadDynamic(context, item, use4k)
                }
                customVideoUriStr = Uri.fromFile(file).toString()
                customVideoDisplayName = item.title
                prefs.customVideoUri = customVideoUriStr
                prefs.customVideoName = item.title
                setKind(Prefs.BgKind.CUSTOM_VIDEO)
                videoFailed = false
                panelMessage = "已切换为在线动态壁纸：${item.title}（循环播放）"
            } catch (t: Throwable) {
                panelMessage = "动态壁纸下载失败（网络不通），当前壁纸不变"
            } finally {
                onlineDynDownloading = null
            }
        }
    }

    fun confirmDynamicPreview() {
        val idx = dynamicPreviewIdx.coerceIn(0, (dynamicCandidateCount() - 1).coerceAtLeast(0))
        when {
            idx < dynVideos.size -> {
                setKind(Prefs.BgKind.VIDEO)
                setVideoIndex(idx)
                videoFailed = false
                panelMessage = if (smooth) {
                    "已切换动态壁纸（流畅模式开着，先显示海报）"
                } else {
                    "已切换为动态壁纸：${dynVideos[idx].name}（循环播放）"
                }
            }
            idx in dynVideos.size until dynVideos.size + onlineDynVisible.size -> {
                pickOnlineDynamic(onlineDynVisible[idx - dynVideos.size])
            }
            customVideoUriStr != null && idx == dynVideos.size + onlineDynVisible.size -> {
                setKind(Prefs.BgKind.CUSTOM_VIDEO)
                videoFailed = false
                panelMessage = if (smooth) {
                    "已切换为自定义动态壁纸（流畅模式开着，先显示默认画面）"
                } else {
                    "已切换为自定义动态壁纸：${customVideoDisplayName.ifBlank { "本地视频" }}（循环播放）"
                }
            }
            else -> {
                val file = pushedDynamicFiles.getOrNull(
                    idx - (dynVideos.size + onlineDynVisible.size + 1)
                )
                if (file != null) pickPushedDynamic(file)
            }
        }
    }

    val framePos = index.coerceIn(0, frames.lastIndex)
    val switchValue = when {
        kind == Prefs.BgKind.VIDEO -> "动态 · ${dynVideos[dynPos].name}"
        kind == Prefs.BgKind.ONLINE -> "在线 · $onlineName"
        kind == Prefs.BgKind.CUSTOM_VIDEO -> "自定义动态 · ${customVideoDisplayName.ifBlank { "本地视频" }}"
        kind == Prefs.BgKind.CUSTOM && index >= frames.size -> "我的壁纸"
        else -> "内置 · %02d %s".format(framePos + 1, frames[framePos].name)
    }

    fun pickOnline(item: OnlineWallpaper) {
        if (onlineDownloading != null) return
        scope.launch {
            onlineDownloading = item.name
            panelMessage = if (OnlineWallpaperStore.isCached(context, item.name)) {
                "正在切换壁纸…"
            } else {
                "正在下载壁纸 ${item.name}（约 ${item.size / 1024 / 1024}MB）…"
            }
            try {
                withContext(Dispatchers.IO) { OnlineWallpaperStore.download(context, item) }
                onlineName = item.name
                prefs.onlineWallpaperName = item.name
                onlineVersion++
                setKind(Prefs.BgKind.ONLINE)
                onlineCached = OnlineWallpaperStore.cachedNames(context)
                panelMessage = "已切换为在线壁纸：${item.name}"
            } catch (t: Throwable) {
                panelMessage = "壁纸下载失败（网络不通或文件过大），当前壁纸不变"
            } finally {
                onlineDownloading = null
            }
        }
    }
    // v0.1.8 settings declutter: main page keeps only the six common entries;
    // everything else lives in the More page. No feature is removed.
    val desktopTiles = listOf(
        DesktopTile(TileGlyph.WALLPAPER, "壁纸", switchValue) {
            wallpaperPage = WallpaperPage.HUB
        },
        DesktopTile(TileGlyph.HOME, "首页图标", if (homeCustomized) "已自定义 · ${resolvedPinCount()}/5" else "默认顺序") {
            showManageHome = true
            wallpaperPage = WallpaperPage.NONE
        },
        DesktopTile(TileGlyph.SUN, "天气", when {
            !weatherEnabled -> "关 · 点此开启"
            weatherBusy -> "更新中…"
            weatherData != null -> "${weatherData!!.city} ${weatherData!!.temp}° ${wxLabel(weatherData!!.code)} · 点此刷新"
            else -> "已开启 · 点此刷新"
        }) {
            if (!weatherEnabled) {
                ensureWeatherOn()
            } else if (hasLocationPerm()) {
                fetchWeatherNow()
            } else {
                locationPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        },
        DesktopTile(
            TileGlyph.DEFAULT_HOME, "默认桌面",
            if (isDefaultHome) "已是默认 · 点此恢复原桌面" else "未默认 · 点此设为默认",
        ) {
            if (isDefaultHome) {
                panelMessage = HomeManager.restoreOriginal(context, prefs)
                isDefaultHome = HomeManager.isDefaultHome(context)
            } else {
                requestDefaultHome(false)
            }
        },
        DesktopTile(TileGlyph.FREEZE, "开机广告", "点此打开助手冻结") {
            val ok = FreezeAdvert.open(context, "hide_ad")
            panelMessage = if (ok) null else "未安装桌面冻结助手，无法冻结开机广告"
        },
        DesktopTile(TileGlyph.MORE, "更多设置", "时钟 · 屏保 · 流畅模式等") {
            showMoreSettings = true
        },
    )

    val moreTiles = listOf(
        DesktopTile(TileGlyph.CLOCK, "时钟大小", when (clockSize) {
            Prefs.ClockSize.LARGE -> "大"
            Prefs.ClockSize.MEDIUM -> "中（默认）"
            Prefs.ClockSize.SMALL -> "小"
        }) {
            val next = when (clockSize) {
                Prefs.ClockSize.LARGE -> Prefs.ClockSize.MEDIUM
                Prefs.ClockSize.MEDIUM -> Prefs.ClockSize.SMALL
                Prefs.ClockSize.SMALL -> Prefs.ClockSize.LARGE
            }
            clockSize = next
            prefs.clockSize = next
            panelMessage = "时钟大小已设为：" + when (next) {
                Prefs.ClockSize.LARGE -> "大"
                Prefs.ClockSize.MEDIUM -> "中（默认）"
                Prefs.ClockSize.SMALL -> "小"
            }
        },
        DesktopTile(TileGlyph.CALENDAR, "月历挂件", if (calendarOn) "开" else "关（默认）") {
            calendarOn = !calendarOn
            prefs.calendarOn = calendarOn
            panelMessage = if (calendarOn) "月历挂件已开：显示在右上角" else "月历挂件已关"
        },
        DesktopTile(TileGlyph.MOON, "闲置屏保", if (saverMinutes == 0) "关" else "${saverMinutes}分钟无操作") {
            val options = listOf(0, 2, 5, 10)
            val next = options[(options.indexOf(saverMinutes).coerceAtLeast(0) + 1) % options.size]
            saverMinutes = next
            prefs.saverMinutes = next
            lastInteract = SystemClock.uptimeMillis()
            panelMessage = if (next == 0) "闲置屏保已关" else "闲置屏保已开：${next}分钟无操作进入，按任意键退出"
        },
        DesktopTile(TileGlyph.GAUGE, "老电视流畅模式", if (smooth) "开" else "关") {
            setSmooth(!smooth)
            panelMessage = if (smooth) "流畅模式已开：停轮播，动态壁纸只显示海报，焦点框加粗" else "流畅模式已关"
        },
        DesktopTile(TileGlyph.PLAY, "播放器壳", "打开") {
            val ok = PlayerShell.open(context)
            panelMessage = if (ok) null else "未安装播放器壳，无法打开"
        },
        DesktopTile(TileGlyph.SUN, "真实天气", if (weatherEnabled) "开 · 点此关闭" else "已关") {
            if (weatherEnabled) {
                weatherEnabled = false
                prefs.weatherEnabled = false
                panelMessage = "真实天气已关，显示示意天气"
            } else {
                panelMessage = "天气已关，回上一页点「天气」开启"
            }
        },
        DesktopTile(
            TileGlyph.TRASH, "清壁纸缓存",
            if (cacheBytes > 0) "已缓存 ${cacheBytes / 1024 / 1024}MB · 点此清理" else "点此清理已下载壁纸",
        ) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    OnlineWallpaperStore.clearCache(
                        context,
                        if (kind == Prefs.BgKind.ONLINE) onlineName else null,
                    )
                }
                onlineCached = OnlineWallpaperStore.cachedNames(context)
                cacheBytes = withContext(Dispatchers.IO) {
                    OnlineWallpaperStore.cacheBytes(context)
                }
                panelMessage = "壁纸缓存已清（当前壁纸保留）"
            }
        },
        DesktopTile(TileGlyph.UNFREEZE, "解冻开机广告", "恢复开机广告") {
            val ok = FreezeAdvert.open(context, "show_ad")
            panelMessage = if (ok) null else "未安装桌面冻结助手，无法解冻开机广告"
        },
    )

    val staticTiles = mutableListOf(
        DesktopTile(TileGlyph.LOOP, "自动轮播", if (autoPlay) "开" else "关") {
            setAutoPlay(!autoPlay)
            panelMessage = if (autoPlay) "自动轮播已开（每6秒换一张）" else "自动轮播已关"
        },
        DesktopTile(TileGlyph.IMAGE, "自定义静态壁纸", when {
            !customExists -> "从相册/U盘选择"
            kind == Prefs.BgKind.CUSTOM && index >= frames.size -> "使用中，点击更换"
            else -> "已保存，点击更换"
        }) {
            launchCustomPicker()
        },
    ).apply {
        if (customExists) {
            add(DesktopTile(TileGlyph.TRASH, "删除我的壁纸", "恢复内置壁纸") {
                try { customWallpaperFile(context).delete() } catch (t: Throwable) { }
                customExists = false
                customVersion++
                pushedStaticCurrentName = ""
                if (kind == Prefs.BgKind.CUSTOM) {
                    setKind(Prefs.BgKind.FRAMES)
                    setIndex(prefs.wallpaperIndex.coerceIn(0, frames.lastIndex))
                }
                staticPreviewIdx = index.coerceIn(0, frames.lastIndex)
                panelMessage = "我的壁纸已删除，已恢复内置壁纸"
            })
        }
    }

    // v0.1.11: online dynamics live in the thumbnail grid with posters;
    // this tile row only keeps the custom-video entry (no duplicates).
    val dynamicTiles = listOf(
        DesktopTile(TileGlyph.VIDEO, "自定义动态壁纸", when {
            customVideoUriStr == null -> "从本地/U盘选mp4循环播放"
            kind == Prefs.BgKind.CUSTOM_VIDEO -> "使用中，点击更换"
            else -> "已保存 · ${customVideoDisplayName.ifBlank { "本地视频" }}"
        }) {
            launchCustomVideoPicker()
        },
    )

    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val timeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val weekDays = listOf("日", "一", "二", "三", "四", "五", "六")
    val dateText = "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 星期${weekDays[cal.get(Calendar.DAY_OF_WEEK) - 1]}"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1026))
            .onPreviewKeyEvent { ev ->
                lastInteract = SystemClock.uptimeMillis()
                if (saverOn) {
                    saverOn = false
                    true
                } else {
                    false
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                        lastInteract = SystemClock.uptimeMillis()
                    }
                }
            },
    ) {
        // ---- Fullscreen wallpaper stage (16:9 TV). Dynamic video loops sit on
        // top of their poster (or the current frame for a custom video); smooth
        // mode and playback failure show the still underneath, never black. ----
        if (kind == Prefs.BgKind.VIDEO || kind == Prefs.BgKind.CUSTOM_VIDEO) {
            // Poster under the video: frog poster, the fallback image, or the online
            // wallpaper when one is cached.
            val posterBmp = onlineBitmap
            if (kind == Prefs.BgKind.VIDEO) {
                Image(
                    painter = painterResource(dynVideos[dynPos].posterResId),
                    contentDescription = dynVideos[dynPos].name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else if (posterBmp != null) {
                Image(
                    bitmap = posterBmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Image(
                    painter = painterResource(frames[framePos].resId),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            if (!smooth && !videoFailed && (kind == Prefs.BgKind.VIDEO || customVideoUriParsed != null)) {
                key(dynSourceKey) {
                    AndroidView(
                        factory = { ctx ->
                            LoopVideoView(ctx).apply {
                                // Poster stays on top until the first frame is
                                // actually rendering, then fades out; the relay
                                // player makes loop points seamless, and the
                                // fallback path fades the poster back in over
                                // the rewind. Black never shows.
                                onFirstFrame = { videoRevealed = true }
                                onBeforeLoop = { videoRevealed = false }
                                onError = { videoFailed = true }
                                if (kind == Prefs.BgKind.VIDEO) {
                                    setSource(Uri.parse("android.resource://${ctx.packageName}/${dynVideos[dynPos].resId}"))
                                } else {
                                    customVideoUriParsed?.let { setSource(it) }
                                }
                                if (dynamicPlaying) startPlayback()
                                videoView = this
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                val posterAlpha by animateFloatAsState(
                    targetValue = if (videoRevealed) 0f else 1f,
                    animationSpec = tween(if (smooth) 0 else 350),
                    label = "posterFade",
                )
                if (posterAlpha > 0.01f) {
                    val posterBmp = onlineBitmap
                    if (kind == Prefs.BgKind.VIDEO) {
                        Image(
                            painter = painterResource(dynVideos[dynPos].posterResId),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = posterAlpha },
                            contentScale = ContentScale.Crop,
                        )
                    } else if (posterBmp != null) {
                        Image(
                            bitmap = posterBmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = posterAlpha },
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Image(
                            painter = painterResource(frames[framePos].resId),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = posterAlpha },
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
        } else if (kind == Prefs.BgKind.ONLINE) {
            val bmp = onlineBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Image(
                    painter = painterResource(frames[framePos].resId),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        } else if (index >= frames.size && customBitmap != null) {
            Image(
                bitmap = customBitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                painter = painterResource(frames[framePos].resId),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }

        // Faint deep-blue radial wash from the top-left corner (over wallpaper,
        // behind text). Full-screen draw, so it has no rectangle edges; it fades
        // to transparent well before mid-screen. Keeps the weather readable
        // even on the brightest frame without bringing back any frame/box.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val deep = Color(0xFF0A1E4E)
                    // Bottom scrim keeps the icon row readable on bright
                    // wallpapers (Projectivy-style wallpaper dimming, restrained).
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.62f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.38f),
                            ),
                            startY = 0f,
                            endY = size.height,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to deep.copy(alpha = 0.46f),
                                0.55f to deep.copy(alpha = 0.28f),
                                1f to Color.Transparent,
                            ),
                            center = Offset(0f, 0f),
                            radius = size.width * 0.55f,
                        ),
                    )
                },
        )

        // ---- Home content: bare text + bare icons on the wallpaper, no card frames, no pill ----
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 56.dp, vertical = 44.dp),
        ) {
            // Top-left clock / date / sample weather: still frameless text, but the
            // weather lines get warm-gold emphasis, deeper shadows and a very faint
            // deep-blue gradient wash behind the whole text cluster that fades out
            // (no border, no rounded box) so white-on-bright-cyan stays readable.
            // Clock and date stay plain white as before.
            Box(modifier = Modifier.padding(start = 4.dp)) {
                Column {
                    // v0.1.6 clock three-stop. MEDIUM is byte-for-byte the 0.1.5
                    // size (72 smooth / 64 normal, date 27/24); weather sizes
                    // below are untouched in every stop (readable minimum).
                    val clockTimeSize = when (clockSize) {
                        Prefs.ClockSize.LARGE -> if (smooth) 88 else 80
                        Prefs.ClockSize.SMALL -> if (smooth) 56 else 50
                        Prefs.ClockSize.MEDIUM -> if (smooth) 72 else 64
                    }
                    val clockDateSize = when (clockSize) {
                        Prefs.ClockSize.LARGE -> if (smooth) 30 else 27
                        Prefs.ClockSize.SMALL -> if (smooth) 23 else 21
                        Prefs.ClockSize.MEDIUM -> if (smooth) 27 else 24
                    }
                    TvText(timeText, clockTimeSize, bold = true)
                    Spacer(modifier = Modifier.height(4.dp))
                    TvText(dateText, clockDateSize, alpha = 0.92f)
                    Spacer(modifier = Modifier.height(8.dp))
                    val wd = weatherData
                    if (weatherEnabled && wd != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WeatherIcon(code = wd.code, modifier = Modifier.size(38.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            TvText(wd.city, if (smooth) 24 else 21, shadowAlpha = 0.85f, shadowBlur = 12f)
                            Spacer(modifier = Modifier.width(12.dp))
                            TvText("${wd.temp}°", if (smooth) 38 else 33, bold = true, color = Color(0xFFFFD166), shadowAlpha = 0.85f, shadowBlur = 12f)
                            Spacer(modifier = Modifier.width(10.dp))
                            TvText(wxLabel(wd.code), if (smooth) 25 else 22, bold = true, color = Color(0xFFFFE3A3), shadowAlpha = 0.85f, shadowBlur = 12f)
                            Spacer(modifier = Modifier.width(14.dp))
                            TvText("最高", if (smooth) 21 else 18, color = Color(0xFFFFC9A3), shadowAlpha = 0.85f, shadowBlur = 12f)
                            Spacer(modifier = Modifier.width(4.dp))
                            TvText("${wd.high}°", if (smooth) 24 else 21, bold = true, color = Color(0xFFFFB37C), shadowAlpha = 0.85f, shadowBlur = 12f)
                            Spacer(modifier = Modifier.width(12.dp))
                            TvText("最低", if (smooth) 21 else 18, color = Color(0xFFCFE8FF), shadowAlpha = 0.85f, shadowBlur = 12f)
                            Spacer(modifier = Modifier.width(4.dp))
                            TvText("${wd.low}°", if (smooth) 24 else 21, bold = true, color = Color(0xFFA5D8FF), shadowAlpha = 0.85f, shadowBlur = 12f)
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        TvText(
                            "明日${wxLabel(wd.tomorrowCode)} ${wd.tomorrowLow}-${wd.tomorrowHigh}° · 更新于 " +
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(wd.updatedAt)),
                            if (smooth) 22 else 19,
                            color = Color(0xFFEAF6FF),
                            shadowAlpha = 0.85f,
                            shadowBlur = 12f,
                        )
                    } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SunIcon(modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        TvText("示例城市", if (smooth) 24 else 21, shadowAlpha = 0.85f, shadowBlur = 12f)
                        Spacer(modifier = Modifier.width(12.dp))
                        TvText("24°", if (smooth) 38 else 33, bold = true, color = Color(0xFFFFD166), shadowAlpha = 0.85f, shadowBlur = 12f)
                        Spacer(modifier = Modifier.width(10.dp))
                        TvText("晴", if (smooth) 25 else 22, bold = true, color = Color(0xFFFFE3A3), shadowAlpha = 0.85f, shadowBlur = 12f)
                        Spacer(modifier = Modifier.width(14.dp))
                        TvText("最高", if (smooth) 21 else 18, color = Color(0xFFFFC9A3), shadowAlpha = 0.85f, shadowBlur = 12f)
                        Spacer(modifier = Modifier.width(4.dp))
                        TvText("26°", if (smooth) 24 else 21, bold = true, color = Color(0xFFFFB37C), shadowAlpha = 0.85f, shadowBlur = 12f)
                        Spacer(modifier = Modifier.width(12.dp))
                        TvText("最低", if (smooth) 21 else 18, color = Color(0xFFCFE8FF), shadowAlpha = 0.85f, shadowBlur = 12f)
                        Spacer(modifier = Modifier.width(4.dp))
                        TvText("18°", if (smooth) 24 else 21, bold = true, color = Color(0xFFA5D8FF), shadowAlpha = 0.85f, shadowBlur = 12f)
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    TvText(
                        "明日多云 19-24° · 示意天气 · 非真实数据",
                        if (smooth) 22 else 19,
                        color = Color(0xFFEAF6FF),
                        shadowAlpha = 0.85f,
                        shadowBlur = 12f,
                    )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            if (message != null) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    TvText(message ?: "", 22, bold = true, shadowAlpha = 0.4f, shadowBlur = 4f)
                }
            }

            // Bottom row: at most 5 bare app icons (left) + dark-chassis Settings entry (right, separate).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(30.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (homeApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        TvText(
                            if (apps.isEmpty()) "正在扫描已安装应用…" else "还没有固定到首页的应用（去设置里固定）",
                            20,
                            shadowAlpha = 0.4f,
                            shadowBlur = 4f,
                        )
                    }
                } else {
                    homeApps.forEachIndexed { idx, app ->
                        HomeAppIcon(
                            app = app,
                            smooth = smooth,
                            firstRequester = if (idx == 0) firstAppFr else null,
                            onLaunch = {
                                val ok = AppScanner.launch(context, app)
                                message = if (ok) null else "「${app.label}」暂时打不开"
                            },
                            onMenu = {
                                actionApp = app
                                actionFromHome = true
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                HomeSettingsIcon(
                    smooth = smooth,
                    requester = settingsBtnFr,
                    onClick = { showSettings = true },
                )
            }
        }

        // ---- v0.1.6 month-calendar widget (display only, no focus) ----
        // Top-right, clear of the top-left clock group and the bottom row.
        // Dark translucent backing keeps dates readable on bright snow.
        if (calendarOn) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 44.dp, end = 56.dp),
            ) {
                MonthCalendar(
                    year = cal.get(Calendar.YEAR),
                    month = cal.get(Calendar.MONTH) + 1,
                    todayDay = cal.get(Calendar.DAY_OF_MONTH),
                )
            }
        }

        // ---- Gray categorized settings popup ----
        if (showSettings) {
            SettingsPopup(
                smooth = smooth,
                category = category,
                onCategory = { c ->
                    category = c
                    wallpaperPage = WallpaperPage.NONE
                    showManageHome = false
                    showMoreSettings = false
                },
                wallpaperPage = wallpaperPage,
                onWallpaperPage = { wallpaperPage = it },
                showManageHome = showManageHome,
                showMoreSettings = showMoreSettings,
                desktopTiles = desktopTiles,
                moreTiles = moreTiles,
                staticTiles = staticTiles,
                dynamicTiles = dynamicTiles,
                currentWallpaperValue = switchValue,
                pushedStaticFiles = pushedStaticFiles,
                pushedDynamicFiles = pushedDynamicFiles,
                pushedStaticCurrentName = pushedStaticCurrentName,
                pushedStaticScanError = pushedStaticScanError,
                pushedDynamicScanError = pushedDynamicScanError,
                thirdPartyApps = thirdPartyApps,
                systemApps = systemApps,
                allApps = apps,
                manageApps = homeApps,
                panelMessage = panelMessage,
                isStaticSelected = kind == Prefs.BgKind.FRAMES,
                isCustomSelected = kind == Prefs.BgKind.CUSTOM && index >= frames.size,
                hasCustom = customExists,
                customVersion = customVersion,
                hasCustomVideo = customVideoUriStr != null,
                customVideoUriStr = customVideoUriStr,
                customVideoName = customVideoDisplayName,
                isCustomVideoSelected = kind == Prefs.BgKind.CUSTOM_VIDEO,
                selectedVideoIndex = if (kind == Prefs.BgKind.VIDEO) dynPos else -1,
                selectedFrameIndex = if (index < frames.size) index else -1,
                staticPreviewIdx = staticPreviewIdx,
                dynamicPreviewIdx = dynamicPreviewIdx,
                staticCurrentIdx = currentStaticCandidateIdx()
                    .coerceIn(0, (staticCandidateCount() - 1).coerceAtLeast(0)),
                dynamicCurrentIdx = currentDynamicCandidateIdx()
                    .coerceIn(0, (dynamicCandidateCount() - 1).coerceAtLeast(0)),
                onStaticPreviewChange = { staticPreviewIdx = it },
                onDynamicPreviewChange = { dynamicPreviewIdx = it },
                onStaticPreviewMove = { moveStaticPreview(it) },
                onDynamicPreviewMove = { moveDynamicPreview(it) },
                onConfirmStaticPreview = { confirmStaticPreview() },
                onConfirmDynamicPreview = { confirmDynamicPreview() },
                tabRequesters = tabRequesters,
                firstTileRequester = firstTileFr,
                moreTileRequester = moreTileFr,
                moreFirstRequester = moreFirstFr,
                pickerFirstRequester = pickerFirstFr,
                manageFirstRequester = manageFirstFr,
                wallpaperHubRequester = wallpaperHubFr,
                wallpaperStaticRequester = wallpaperStaticFr,
                wallpaperDynamicRequester = wallpaperDynamicFr,
                wallpaperOnlineRequester = wallpaperOnlineFr,
                onlineItems = onlineItems,
                onlineLoading = onlineLoading,
                onlineError = onlineError,
                onlineDownloading = onlineDownloading,
                onlineCached = onlineCached,
                onlineCurrentName = if (kind == Prefs.BgKind.ONLINE) onlineName else "",
                onPickOnline = { pickOnline(it) },
                onlineDynItems = onlineDynVisible,
                onlineDynLoading = onlineDynLoading,
                onlineDynError = onlineDynError,
                onlineDynDownloading = onlineDynDownloading,
                onPickFrame = { i ->
                    staticPreviewIdx = i
                    setKind(Prefs.BgKind.FRAMES)
                    setIndex(i)
                    panelMessage = "已切换壁纸：%02d %s".format(i + 1, frames[i].name)
                },
                onPickStatic = {
                    staticPreviewIdx = 0
                    setKind(Prefs.BgKind.FRAMES)
                    panelMessage = "已切换为默认壁纸"
                },
                onPickCustom = {
                    staticPreviewIdx = frames.size
                    kind = Prefs.BgKind.CUSTOM
                    prefs.bgKind = Prefs.BgKind.CUSTOM
                    index = frames.size
                    panelMessage = "已切换为我的壁纸"
                },
                onPickVideo = { vi ->
                    dynamicPreviewIdx = vi
                    setKind(Prefs.BgKind.VIDEO)
                    setVideoIndex(vi)
                    videoFailed = false
                    panelMessage = if (smooth) {
                        "已切换动态壁纸（流畅模式开着，先显示海报）"
                    } else {
                        "已切换为动态壁纸：${dynVideos[vi].name}（循环播放）"
                    }
                },
                onPickCustomVideo = {
                    if (customVideoUriStr == null) {
                        panelMessage = "还没有自定义视频，先点上面「自定义动态壁纸」选一个 mp4"
                    } else {
                        dynamicPreviewIdx = dynVideos.size + onlineDynVisible.size
                        setKind(Prefs.BgKind.CUSTOM_VIDEO)
                        videoFailed = false
                            panelMessage = if (smooth) {
                            "已切换为自定义动态壁纸（流畅模式开着，先显示默认画面）"
                        } else {
                            "已切换为自定义动态壁纸：${customVideoDisplayName.ifBlank { "本地视频" }}（循环播放）"
                        }
                    }
                },
                onPickPushedStatic = { file -> pickPushedStatic(file) },
                onPickPushedDynamic = { file -> pickPushedDynamic(file) },
                onLaunchApp = { app ->
                    val ok = AppScanner.launch(context, app)
                    if (!ok) panelMessage = "「${app.label}」暂时打不开"
                },
                onAppMenu = { app ->
                    actionApp = app
                    actionFromHome = false
                },
            )
        }

        // ---- App action panel (Menu key on a focused app; home or settings grids) ----
        if (actionApp != null) {
            val app = actionApp!!
            val keysNow = effectiveHomeKeys()
            val posNow = keysNow.indexOf(appKeyOf(app))
            AppActionPanel(
                app = app,
                pinned = posNow >= 0,
                canUp = posNow > 0,
                canDown = posNow >= 0 && posNow < keysNow.lastIndex,
                smooth = smooth,
                onDismiss = { actionApp = null },
                onOpen = {
                    val fromHome = actionFromHome
                    actionApp = null
                    val ok = AppScanner.launch(context, app)
                    val m = if (ok) null else "「${app.label}」暂时打不开"
                    if (fromHome) message = m else if (m != null) panelMessage = m
                },
                onTogglePin = {
                    val fromHome = actionFromHome
                    val m = pinToggle(app)
                    actionApp = null
                    if (fromHome) message = m else panelMessage = m
                },
                onMoveUp = {
                    val fromHome = actionFromHome
                    val m = moveHomeApp(app, -1)
                    actionApp = null
                    if (fromHome) message = m else panelMessage = m
                },
                onMoveDown = {
                    val fromHome = actionFromHome
                    val m = moveHomeApp(app, 1)
                    actionApp = null
                    if (fromHome) message = m else panelMessage = m
                },
                onInfo = {
                    val fromHome = actionFromHome
                    actionApp = null
                    val ok = try {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        true
                    } catch (t: Throwable) {
                        false
                    }
                    val m = if (ok) null else "打不开应用信息页"
                    if (fromHome) message = m else if (m != null) panelMessage = m
                },
                onUninstall = {
                    val fromHome = actionFromHome
                    actionApp = null
                    val m: String? = if (app.isSystem) {
                        "系统应用无法卸载"
                    } else {
                        val ok = try {
                            context.startActivity(
                                Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                            true
                        } catch (t: Throwable) {
                            false
                        }
                        if (ok) null else "打不开系统卸载确认"
                    }
                    if (fromHome) message = m else if (m != null) panelMessage = m
                },
            )
        }

        // ---- Idle screensaver: dimmed wallpaper, big clock, static; any key/tap exits ----
        if (saverOn) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable {
                        saverOn = false
                        lastInteract = SystemClock.uptimeMillis()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TvText(timeText, if (smooth) 112 else 96, bold = true)
                    Spacer(modifier = Modifier.height(10.dp))
                    TvText(dateText, if (smooth) 32 else 28)
                }
            }
        }

        // ---- First-run default-HOME prompt: one big button, one OK press to the
        // system confirmation. Shown once ever; deferring is quiet and final. ----
        if (showHomePrompt && !showSettings) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .width(660.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(PanelGray)
                        .border(2.dp, PurpleFocus.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                        .padding(horizontal = 40.dp, vertical = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TvText("设为默认桌面？", 42, bold = true, align = TextAlign.Center)
                    Spacer(modifier = Modifier.height(16.dp))
                    TvText(
                        "确认一次，以后开机、按主页键就直接进这个桌面，不用每次选。原来的系统桌面不会被删除，随时能在设置里恢复。",
                        24,
                        align = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(30.dp))
                    Box(
                        modifier = Modifier
                            .width(440.dp)
                            .height(88.dp)
                            .focusRequester(homePromptConfirmFr)
                            .onFocusChanged { promptFocused = it.isFocused }
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (promptFocused) Color(0xFF7C3AED) else Color(0xFF5B21B6))
                            .border(
                                if (promptFocused) (if (smooth) 6.dp else 4.dp) else 1.dp,
                                if (promptFocused) PurpleFocus else Color.White.copy(alpha = 0.35f),
                                RoundedCornerShape(20.dp),
                            )
                            .clickable { requestDefaultHome(true) },
                        contentAlignment = Alignment.Center,
                    ) {
                        TvText("确认设为默认桌面", 29, bold = true)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .width(440.dp)
                            .height(66.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(PanelGrayTile)
                            .clickable {
                                prefs.homePromptShown = true
                                showHomePrompt = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        TvText("以后再说", 22)
                    }
                }
            }
        }
    }
}

@Composable
private fun SunIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val c = center
        val r = size.minDimension / 2f
        val ray = Color(0xFFFFC94D)
        for (i in 0 until 8) {
            withTransform({ rotate(degrees = i * 45f, pivot = c) }) {
                drawRoundRect(
                    color = ray,
                    topLeft = Offset(c.x - r * 0.09f, c.y - r * 1.02f),
                    size = Size(r * 0.18f, r * 0.40f),
                    cornerRadius = CornerRadius(r * 0.09f, r * 0.09f),
                )
            }
        }
        drawCircle(color = Color(0xFFFFD166), radius = r * 0.54f, center = c)
        drawCircle(color = Color(0xFFFFE08A), radius = r * 0.36f, center = c)
    }
}

@Composable
private fun GearIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val c = center
        val r = size.minDimension / 2f
        for (i in 0 until 8) {
            withTransform({ rotate(degrees = i * 45f, pivot = c) }) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(c.x - r * 0.17f, c.y - r * 1.04f),
                    size = Size(r * 0.34f, r * 0.55f),
                    cornerRadius = CornerRadius(r * 0.09f, r * 0.09f),
                )
            }
        }
        drawCircle(color = color, radius = r * 0.60f, center = c, style = Stroke(width = r * 0.36f))
    }
}

@Composable
private fun HomeAppIcon(
    app: TvApp,
    smooth: Boolean,
    firstRequester: FocusRequester?,
    onLaunch: () -> Unit,
    onMenu: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val iconScale by animateFloatAsState(
        targetValue = if (focused) 1.18f else 1f,
        animationSpec = tween(if (smooth) 0 else 160),
        label = "homeIconScale",
    )
    val shape = RoundedCornerShape(22.dp)
    val liftPx = with(LocalDensity.current) { 8.dp.toPx() }
    Column(
        modifier = Modifier
            .width(112.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer { translationY = if (focused) -liftPx else 0f }
            .onPreviewKeyEvent { ev ->
                if (onMenu != null && ev.key == Key.Menu && ev.type == KeyEventType.KeyDown) {
                    onMenu.invoke()
                    true
                } else false
            }
            .clickable { onLaunch() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .graphicsLayer {
                    scaleX = iconScale; scaleY = iconScale
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(shape)
                .then(
                    if (focused) Modifier
                        .background(PurpleFocus.copy(alpha = 0.22f))
                        .border(if (smooth) 5.dp else 3.dp, PurpleFocus, shape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = app.icon
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = app.label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                TvText(app.label.take(1), 34, bold = true)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // v0.1.5: faint dark capsule behind the label only (no big frame), so
        // white text stays readable on bright wallpapers like snow.
        Box(
            modifier = Modifier
                .width(104.dp)
                .clip(RoundedCornerShape(50))
                .background(if (focused) Color(0xFF3B2A63).copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.58f))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            TvText(app.label, 18, bold = focused, maxLines = 1, align = TextAlign.Center, shadowAlpha = 0.4f, shadowBlur = 4f)
        }
    }
}

@Composable
private fun HomeSettingsIcon(
    smooth: Boolean,
    requester: FocusRequester,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val gearScale by animateFloatAsState(
        targetValue = if (focused) 1.12f else 1f,
        animationSpec = tween(if (smooth) 0 else 160),
        label = "gearScale",
    )
    val shape = RoundedCornerShape(28.dp)
    val liftPx = with(LocalDensity.current) { 8.dp.toPx() }
    Column(
        modifier = Modifier
            .width(132.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer { translationY = if (focused) -liftPx else 0f }
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // v0.1.5: gear sits on an opaque dark chassis so it stays visible on the
        // brightest (snow) wallpaper; focus fills purple-dark + thick border.
        Box(
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer {
                    scaleX = gearScale; scaleY = gearScale
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(shape)
                .background(if (focused) Color(0xFF3B2A63) else Color(0xF01A2233))
                .border(
                    if (focused) (if (smooth) 6.dp else 4.dp) else 1.5.dp,
                    if (focused) PurpleFocus else Color.White.copy(alpha = 0.45f),
                    shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            GearIcon(
                color = Color.White,
                modifier = Modifier.size(80.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (focused) Color(0xFF3B2A63) else Color(0xF01A2233))
                .border(
                    1.dp,
                    if (focused) PurpleFocus else Color.White.copy(alpha = 0.35f),
                    RoundedCornerShape(50),
                )
                .padding(horizontal = 20.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            TvText("设置", 21, bold = true, shadowAlpha = 0.3f, shadowBlur = 4f)
        }
    }
}


@Composable
private fun WeatherIcon(code: Int, modifier: Modifier = Modifier) {
    val kind = wxKind(code)
    Canvas(modifier = modifier) {
        val c = center
        val r = size.minDimension / 2f
        val cloud = Color(0xFFE8F4FF)
        fun cloudShape(cx: Float, cy: Float, rad: Float) {
            drawCircle(cloud, rad * 0.85f, Offset(cx - rad * 0.62f, cy + rad * 0.08f))
            drawCircle(cloud, rad * 1.18f, Offset(cx, cy - rad * 0.38f))
            drawCircle(cloud, rad * 0.78f, Offset(cx + rad * 0.68f, cy + rad * 0.10f))
            drawRoundRect(
                color = cloud,
                topLeft = Offset(cx - rad * 1.28f, cy - rad * 0.10f),
                size = Size(rad * 2.62f, rad * 0.78f),
                cornerRadius = CornerRadius(rad * 0.36f, rad * 0.36f),
            )
        }
        when (kind) {
            WxKind.SUN -> {
                val ray = Color(0xFFFFC94D)
                for (i in 0 until 8) {
                    withTransform({ rotate(degrees = i * 45f, pivot = c) }) {
                        drawRoundRect(
                            color = ray,
                            topLeft = Offset(c.x - r * 0.09f, c.y - r * 1.02f),
                            size = Size(r * 0.18f, r * 0.40f),
                            cornerRadius = CornerRadius(r * 0.09f, r * 0.09f),
                        )
                    }
                }
                drawCircle(color = Color(0xFFFFD166), radius = r * 0.54f, center = c)
                drawCircle(color = Color(0xFFFFE08A), radius = r * 0.36f, center = c)
            }
            WxKind.CLOUD_SUN -> {
                drawCircle(color = Color(0xFFFFD166), radius = r * 0.30f, center = Offset(c.x + r * 0.42f, c.y - r * 0.48f))
                cloudShape(c.x - r * 0.12f, c.y + r * 0.28f, r * 0.44f)
            }
            WxKind.CLOUD -> cloudShape(c.x, c.y - r * 0.08f, r * 0.52f)
            WxKind.FOG -> {
                cloudShape(c.x, c.y - r * 0.38f, r * 0.44f)
                val line = Color(0xFFBFDBFE)
                for (i in 0 until 3) {
                    drawRoundRect(
                        color = line,
                        topLeft = Offset(c.x - r * (0.55f + 0.12f * i), c.y + r * (0.22f + 0.30f * i)),
                        size = Size(r * (1.1f + 0.24f * i), r * 0.12f),
                        cornerRadius = CornerRadius(r * 0.06f, r * 0.06f),
                    )
                }
            }
            WxKind.RAIN -> {
                cloudShape(c.x, c.y - r * 0.30f, r * 0.46f)
                val drop = Color(0xFF7DD3FC)
                for (dx in listOf(-0.42f, 0f, 0.42f)) {
                    withTransform({ rotate(degrees = 18f, pivot = Offset(c.x + dx * r * 1.5f, c.y + r * 0.45f)) }) {
                        drawRoundRect(
                            color = drop,
                            topLeft = Offset(c.x + dx * r * 1.5f - r * 0.05f, c.y + r * 0.30f),
                            size = Size(r * 0.10f, r * 0.36f),
                            cornerRadius = CornerRadius(r * 0.05f, r * 0.05f),
                        )
                    }
                }
            }
            WxKind.SNOW -> {
                cloudShape(c.x, c.y - r * 0.30f, r * 0.46f)
                val flake = Color(0xFFFFFFFF)
                for ((dx, dy) in listOf(-0.45f to 0.45f, 0f to 0.62f, 0.45f to 0.45f, -0.22f to 0.80f, 0.24f to 0.82f)) {
                    drawCircle(color = flake, radius = r * 0.09f, center = Offset(c.x + dx * r * 1.5f, c.y + dy * r))
                }
            }
            WxKind.THUNDER -> {
                cloudShape(c.x, c.y - r * 0.34f, r * 0.46f)
                val bolt = Path().apply {
                    moveTo(c.x + r * 0.12f, c.y + r * 0.08f)
                    lineTo(c.x - r * 0.28f, c.y + r * 0.62f)
                    lineTo(c.x + r * 0.02f, c.y + r * 0.62f)
                    lineTo(c.x - r * 0.18f, c.y + r * 1.02f)
                    lineTo(c.x + r * 0.38f, c.y + r * 0.42f)
                    lineTo(c.x + r * 0.10f, c.y + r * 0.42f)
                    close()
                }
                drawPath(bolt, color = Color(0xFFFFD166))
            }
        }
    }
}

@Composable
private fun ActionPanelRow(label: String, smooth: Boolean, requester: FocusRequester?, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) PanelGrayTileFocused else PanelGrayTile)
            .border(
                if (focused) (if (smooth) 5.dp else 3.dp) else 1.dp,
                if (focused) PurpleFocus else Color.White.copy(alpha = 0.14f),
                shape,
            )
            .clickable { onClick() }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        TvText(label, 23, bold = focused)
    }
}

@Composable
private fun AppActionPanel(
    app: TvApp,
    pinned: Boolean,
    canUp: Boolean,
    canDown: Boolean,
    smooth: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit,
) {
    val firstFr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstFr.requestFocus() }
    }
    val items = buildList<Pair<String, () -> Unit>> {
        add("打开" to onOpen)
        add((if (pinned) "从首页移除" else "固定到首页") to onTogglePin)
        if (pinned && canUp) add("上移" to onMoveUp)
        if (pinned && canDown) add("下移" to onMoveDown)
        add("应用信息" to onInfo)
        add("卸载" to onUninstall)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(PanelGray)
                .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(24.dp))
                .padding(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = app.icon
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = app.label,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        TvText(app.label.take(1), 30, bold = true)
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    TvText(app.label, 26, bold = true, maxLines = 1)
                    TvText(app.packageName, 16, alpha = 0.7f, maxLines = 1)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            items.forEachIndexed { i, (label, action) ->
                ActionPanelRow(
                    label = label,
                    smooth = smooth,
                    requester = if (i == 0) firstFr else null,
                    onClick = action,
                )
                if (i < items.lastIndex) Spacer(modifier = Modifier.height(10.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            TvText("方向键移动 · 确定选择 · 返回关闭（清缓存请在应用信息页操作）", 16, alpha = 0.7f)
        }
    }
}

@Composable
private fun ManageHomeRow(
    app: TvApp,
    position: Int,
    smooth: Boolean,
    firstRequester: FocusRequester?,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { ev ->
                if (ev.key == Key.Menu && ev.type == KeyEventType.KeyDown) {
                    onMenu()
                    true
                } else false
            }
            .clip(shape)
            .background(if (focused) PanelGrayTileFocused else PanelGrayTile)
            .border(
                if (focused) (if (smooth) 5.dp else 3.dp) else 1.dp,
                if (focused) PurpleFocus else Color.White.copy(alpha = 0.14f),
                shape,
            )
            .clickable { onClick() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvText("$position", 22, bold = true, color = Color(0xFFC4B5FD))
        Spacer(modifier = Modifier.width(14.dp))
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = app.icon
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = app.label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                TvText(app.label.take(1), 24, bold = true)
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            TvText(app.label, 23, bold = focused, maxLines = 1)
            TvText(app.packageName, 15, alpha = 0.7f, maxLines = 1)
        }
        TvText("菜单键···", 17, alpha = 0.8f)
    }
}

@Composable
private fun MonthCalendar(year: Int, month: Int, todayDay: Int) {
    val cal = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val firstDow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1 .. Sat=7
    val offset = (firstDow + 5) % 7 // Monday-first column (Mon=0 .. Sun=6)
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val rows = (offset + daysInMonth + 6) / 7
    Column(
        modifier = Modifier
            .width(272.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xD9101622))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        TvText("$year 年 $month 月", 20, bold = true, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { d ->
                TvText(d, 16, bold = true, alpha = 0.85f, align = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        for (r in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (c in 0..6) {
                    val dayNum = r * 7 + c - offset + 1
                    Box(
                        modifier = Modifier.weight(1f).height(30.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (dayNum in 1..daysInMonth) {
                            if (dayNum == todayDay) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0xFF7C3AED)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TvText("$dayNum", 17, bold = true, shadowAlpha = 0.3f, shadowBlur = 3f)
                                }
                            } else {
                                TvText("$dayNum", 17, alpha = 0.95f)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewDots(total: Int, current: Int) {
    if (total <= 0) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until total) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .size(if (i == current) 10.dp else 7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (i == current) Color(0xFFA78BFA) else Color.White.copy(alpha = 0.45f)),
            )
        }
    }
}

/** v0.1.6 wallpaper big preview: 16:9 poster/image on the left (the focusable
 *  operable item: Left/Right switch candidate, OK confirms), name, resolution,
 *  counter and dots on the right / below. Switching here never persists. */
@Composable
private fun WallpaperPreviewPane(
    previewIdx: Int,
    total: Int,
    currentIdx: Int,
    name: String,
    resLine: String,
    firstRequester: FocusRequester?,
    onMove: (Int) -> Unit,
    onConfirm: () -> Unit,
    imageContent: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val idx = previewIdx.coerceIn(0, (total - 1).coerceAtLeast(0))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(modifier = Modifier.width(480.dp)) {
            Box(
                modifier = Modifier
                    .width(480.dp)
                    .height(270.dp)
                    .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown) {
                            when (ev.key) {
                                Key.DirectionLeft -> { onMove(-1); true }
                                Key.DirectionRight -> { onMove(1); true }
                                else -> false
                            }
                        } else false
                    }
                    .clip(shape)
                    .background(PanelGrayTile)
                    .border(if (focused) 4.dp else 1.5.dp, if (focused) PurpleFocus else Color.White.copy(alpha = 0.3f), shape)
                    .clickable { onConfirm() },
            ) {
                imageContent()
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    TvText("${idx + 1} / $total", 17, bold = true, shadowAlpha = 0.3f, shadowBlur = 3f)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    TvText(if (idx == currentIdx) "当前壁纸" else "预览 · 按确定设为当前", 16, bold = true, shadowAlpha = 0.3f, shadowBlur = 3f)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            PreviewDots(total = total, current = idx)
        }
        Column(modifier = Modifier.weight(1f)) {
            TvText(name, 24, bold = true, maxLines = 2)
            Spacer(modifier = Modifier.height(6.dp))
            TvText(resLine, 19, alpha = 0.95f, maxLines = 2)
            Spacer(modifier = Modifier.height(10.dp))
            TvText(
                if (idx == currentIdx) "这张已是当前壁纸" else "预览中，还不是当前壁纸",
                19, color = Color(0xFFC4B5FD), maxLines = 1,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (focused) Color(0xFF3B2A63) else PanelGrayTile)
                    .border(if (focused) 3.dp else 1.dp, if (focused) PurpleFocus else Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                TvText("确定：设为当前壁纸", 20, bold = true, shadowAlpha = 0.3f, shadowBlur = 3f)
            }
            Spacer(modifier = Modifier.height(10.dp))
            TvText("左右键切换候选 · 返回不改动", 17, alpha = 0.9f, maxLines = 1)
        }
    }
}

@Composable
private fun SettingsPopup(
    smooth: Boolean,
    category: SettingsCategory,
    onCategory: (SettingsCategory) -> Unit,
    wallpaperPage: WallpaperPage,
    onWallpaperPage: (WallpaperPage) -> Unit,
    showManageHome: Boolean,
    showMoreSettings: Boolean,
    desktopTiles: List<DesktopTile>,
    moreTiles: List<DesktopTile>,
    staticTiles: List<DesktopTile>,
    dynamicTiles: List<DesktopTile>,
    currentWallpaperValue: String,
    pushedStaticFiles: List<File>,
    pushedDynamicFiles: List<File>,
    pushedStaticCurrentName: String,
    pushedStaticScanError: String?,
    pushedDynamicScanError: String?,
    thirdPartyApps: List<TvApp>,
    systemApps: List<TvApp>,
    allApps: List<TvApp>,
    manageApps: List<TvApp>,
    panelMessage: String?,
    isStaticSelected: Boolean,
    isCustomSelected: Boolean,
    hasCustom: Boolean,
    customVersion: Int,
    hasCustomVideo: Boolean,
    customVideoUriStr: String?,
    customVideoName: String,
    isCustomVideoSelected: Boolean,
    selectedVideoIndex: Int,
    selectedFrameIndex: Int,
    staticPreviewIdx: Int,
    dynamicPreviewIdx: Int,
    staticCurrentIdx: Int,
    dynamicCurrentIdx: Int,
    onStaticPreviewChange: (Int) -> Unit,
    onDynamicPreviewChange: (Int) -> Unit,
    onStaticPreviewMove: (Int) -> Unit,
    onDynamicPreviewMove: (Int) -> Unit,
    onConfirmStaticPreview: () -> Unit,
    onConfirmDynamicPreview: () -> Unit,
    tabRequesters: List<FocusRequester>,
    firstTileRequester: FocusRequester,
    moreTileRequester: FocusRequester,
    moreFirstRequester: FocusRequester,
    pickerFirstRequester: FocusRequester,
    manageFirstRequester: FocusRequester,
    wallpaperHubRequester: FocusRequester,
    wallpaperStaticRequester: FocusRequester,
    wallpaperDynamicRequester: FocusRequester,
    wallpaperOnlineRequester: FocusRequester,
    onlineItems: List<OnlineWallpaper>,
    onlineLoading: Boolean,
    onlineError: String?,
    onlineDownloading: String?,
    onlineCached: Set<String>,
    onlineCurrentName: String,
    onPickOnline: (OnlineWallpaper) -> Unit,
    onlineDynItems: List<OnlineDynamic>,
    onlineDynLoading: Boolean,
    onlineDynError: String?,
    onlineDynDownloading: String?,
    onPickFrame: (Int) -> Unit,
    onPickStatic: () -> Unit,
    onPickCustom: () -> Unit,
    onPickVideo: (Int) -> Unit,
    onPickCustomVideo: () -> Unit,
    onPickPushedStatic: (File) -> Unit,
    onPickPushedDynamic: (File) -> Unit,
    onLaunchApp: (TvApp) -> Unit,
    onAppMenu: (TvApp) -> Unit,
) {
    val context = LocalContext.current
    val customThumb by produceState<Bitmap?>(null, customVersion, hasCustom) {
        value = if (hasCustom) {
            withContext(Dispatchers.IO) {
                decodeSampledBitmapFromFile(customWallpaperFile(context).absolutePath, 480)
            }
        } else {
            null
        }
    }
    val customVideoThumb by produceState<Bitmap?>(null, customVideoUriStr) {
        value = if (hasCustomVideo && customVideoUriStr != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val r = MediaMetadataRetriever()
                    r.setDataSource(context, Uri.parse(customVideoUriStr!!))
                    val bmp = r.getFrameAtTime(0)
                    r.release()
                    bmp?.let { Bitmap.createScaledBitmap(it, 480, 270, true) }
                }.getOrNull()
            }
        } else {
            null
        }
    }
    // v0.1.6 preview data: candidate totals, pushed-file resolution / big stills.
    // Dynamic candidates only ever load a poster frame here (no video decode).
    val staticBasePlusCustom = frames.size + (if (hasCustom) 1 else 0)
    val staticTotal = staticBasePlusCustom + pushedStaticFiles.size
    val dynTotal = dynVideos.size + onlineDynItems.size +
        (if (hasCustomVideo) 1 else 0) + pushedDynamicFiles.size

    val sPreview = staticPreviewIdx.coerceIn(0, (staticTotal - 1).coerceAtLeast(0))
    val dPreview = dynamicPreviewIdx.coerceIn(0, (dynTotal - 1).coerceAtLeast(0))
    val pushedStaticPreviewFile: File? =
        if (sPreview >= staticBasePlusCustom) pushedStaticFiles.getOrNull(sPreview - staticBasePlusCustom) else null
    val onlineDynPreviewItem: OnlineDynamic? =
        onlineDynItems.getOrNull(dPreview - dynVideos.size)
    val pushedDynPreviewFile: File? =
        if (dPreview >= dynVideos.size + onlineDynItems.size + 1)
            pushedDynamicFiles.getOrNull(dPreview - (dynVideos.size + onlineDynItems.size + 1)) else null
    val customBigThumb by produceState<Bitmap?>(null, customVersion, hasCustom) {
        value = if (hasCustom) {
            withContext(Dispatchers.IO) {
                decodeSampledBitmapFromFile(customWallpaperFile(context).absolutePath, 1280)
            }
        } else null
    }
    val pushedStaticBig by produceState<Bitmap?>(null, pushedStaticPreviewFile?.absolutePath) {
        val f = pushedStaticPreviewFile
        value = if (f != null) {
            withContext(Dispatchers.IO) { decodeSampledBitmapFromFile(f.absolutePath, 1280) }
        } else null
    }
    val pushedStaticRes by produceState("", pushedStaticPreviewFile?.absolutePath) {
        val f = pushedStaticPreviewFile
        value = if (f != null) {
            withContext(Dispatchers.IO) {
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, b)
                if (b.outWidth > 0 && b.outHeight > 0) "${b.outWidth}×${b.outHeight}" else ""
            }
        } else ""
    }
    val pushedDynBig by produceState<Bitmap?>(null, pushedDynPreviewFile?.absolutePath) {
        val f = pushedDynPreviewFile
        value = if (f != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val r = MediaMetadataRetriever()
                    r.setDataSource(context, Uri.fromFile(f))
                    val b = r.getFrameAtTime(0)
                    r.release()
                    b?.let { Bitmap.createScaledBitmap(it, 854, 480, true) }
                }.getOrNull()
            }
        } else null
    }
    val dynPreviewRes by produceState("", dPreview, customVideoUriStr, pushedDynPreviewFile?.absolutePath) {
        value = withContext(Dispatchers.IO) {
            fun videoRes(retriever: MediaMetadataRetriever): String {
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                return if (w > 0 && h > 0) "${w}×${h}" else ""
            }
            when {
                hasCustomVideo && dPreview == dynVideos.size + onlineDynItems.size && !customVideoUriStr.isNullOrBlank() -> {
                    runCatching {
                        val r = MediaMetadataRetriever()
                        r.setDataSource(context, Uri.parse(customVideoUriStr!!))
                        val s = videoRes(r)
                        r.release()
                        s
                    }.getOrDefault("")
                }
                pushedDynPreviewFile != null -> {
                    runCatching {
                        val r = MediaMetadataRetriever()
                        r.setDataSource(context, Uri.fromFile(pushedDynPreviewFile))
                        val s = videoRes(r)
                        r.release()
                        s
                    }.getOrDefault("")
                }
                else -> ""
            }
        }
    }
    val staticPreviewNameRes: Pair<String, String> = when {
        sPreview < frames.size -> frames[sPreview].name to "内置静态壁纸"
        hasCustom && sPreview == frames.size -> "我的壁纸" to "1920×1080 · 我的图片（中心裁剪16:9）"
        else -> (pushedStaticPreviewFile?.name ?: "推送图片") to
            if (pushedStaticRes.isBlank()) "推送 · 静态图片" else "推送 · $pushedStaticRes"
    }
    val dynamicPreviewNameRes: Pair<String, String> = when {
        dPreview < dynVideos.size -> "动态 · ${dynVideos[dPreview].name}" to "内置循环 · 1280×720"
        onlineDynPreviewItem != null -> "在线 · ${onlineDynPreviewItem.title}" to
            when {
                onlineDynDownloading == onlineDynPreviewItem.name -> "下载中…"
                OnlineWallpaperStore.isDynamicCached(context, onlineDynPreviewItem.name) -> "已下载 · 确定使用"
                else -> "确定下载并使用（约 ${onlineDynPreviewItem.size / 1024 / 1024}MB）"
            }
        hasCustomVideo && dPreview == dynVideos.size + onlineDynItems.size -> customVideoName.ifBlank { "自定义动态壁纸" } to
            if (dynPreviewRes.isBlank()) "自定义 · 本地视频" else "自定义 · $dynPreviewRes"
        else -> (pushedDynPreviewFile?.name ?: "推送视频") to
            if (dynPreviewRes.isBlank()) "推送 · mp4循环" else "推送 · $dynPreviewRes"
    }
    LaunchedEffect(showManageHome) {
        if (showManageHome) {
            delay(140)
            runCatching { manageFirstRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(28.dp))
                .background(PanelGray)
                .border(1.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(28.dp))
                .padding(horizontal = 28.dp, vertical = 22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TvText("设置", 34, bold = true)
                Spacer(modifier = Modifier.width(20.dp))
                Box(modifier = Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.CenterStart) {
                    if (panelMessage != null) {
                        TvText(panelMessage, 20, bold = true, color = Color(0xFFDDD6FE), maxLines = 1)
                    }
                }
                TvText("上方切换分类 · 菜单键打开应用动作 · 返回关闭", 17, alpha = 0.92f)
            }
            Spacer(modifier = Modifier.height(14.dp))

            // Category tabs
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SettingsCategory.entries.forEachIndexed { i, cat ->
                    SettingsTab(
                        label = cat.label,
                        selected = category == cat && wallpaperPage == WallpaperPage.NONE && !showManageHome && !showMoreSettings,
                        requester = tabRequesters.getOrNull(i),
                        smooth = smooth,
                        onClick = { onCategory(cat) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (wallpaperPage == WallpaperPage.HUB) {
                TvText("壁纸", 28, bold = true)
                Spacer(modifier = Modifier.height(6.dp))
                TvText("当前：$currentWallpaperValue", 19, alpha = 0.95f)
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    WallpaperHubCard(
                        icon = TileGlyph.IMAGE,
                        title = "在线壁纸",
                        subtitle = "GitHub 4K 大仓 · 点选下载缓存",
                        firstRequester = wallpaperHubRequester,
                        onClick = { onWallpaperPage(WallpaperPage.ONLINE) },
                    )
                    WallpaperHubCard(
                        icon = TileGlyph.IMAGE,
                        title = "内置静态",
                        subtitle = "内置 11 张 · 我的图片 · 推送图片",
                        firstRequester = null,
                        onClick = { onWallpaperPage(WallpaperPage.STATIC) },
                    )
                    WallpaperHubCard(
                        icon = TileGlyph.VIDEO,
                        title = "动态壁纸",
                        subtitle = "小青蛙 · 自定义 mp4 · 推送视频",
                        firstRequester = null,
                        onClick = { onWallpaperPage(WallpaperPage.DYNAMIC) },
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                TvText("推送目录：/sdcard/ZXYS/wallpapers/static|dynamic/", 17, alpha = 0.9f)
            } else if (wallpaperPage == WallpaperPage.ONLINE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TvText("在线壁纸", 28, bold = true)
                    Spacer(modifier = Modifier.width(18.dp))
                    TvText(
                        when {
                            onlineLoading -> "正在拉壁纸列表…"
                            onlineError != null -> onlineError
                            else -> "共 ${onlineItems.size} 张 · 点选下载并设为壁纸 · 已下载的离线可用"
                        },
                        17, alpha = 0.92f,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (onlineItems.isEmpty()) {
                    TvText(
                        if (onlineLoading) "加载中…" else "列表为空，检查网络后返回重进",
                        20, alpha = 0.9f,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(onlineItems, key = { _, item -> item.name }) { itemIdx, item ->
                            val bmp by produceState<Bitmap?>(null, item.name) {
                                value = withContext(Dispatchers.IO) {
                                    OnlineWallpaperStore.loadThumb(context, item)
                                }
                            }
                            WallpaperThumb(
                                title = if (item.featured) "精选 · ${item.title.ifBlank { item.name }}" else item.name,
                                subtitle = when {
                                    onlineDownloading == item.name -> "下载中…"
                                    onlineCurrentName == item.name -> "使用中 · 已下载"
                                    onlineCached.contains(item.name) -> "已下载 · ${item.size / 1024 / 1024}MB"
                                    else -> "在线 · ${item.size / 1024 / 1024}MB"
                                },
                                isSelected = onlineCurrentName == item.name,
                                firstRequester = if (itemIdx == 0) wallpaperOnlineRequester else null,
                                onFocused = { },
                                onClick = { onPickOnline(item) },
                            ) {
                                val b = bmp
                                if (b != null) {
                                    Image(
                                        bitmap = b.asImageBitmap(),
                                        contentDescription = item.name,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TvText(item.name, 16, bold = true, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (wallpaperPage == WallpaperPage.STATIC) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TvText("内置静态", 28, bold = true)
                    Spacer(modifier = Modifier.width(18.dp))
                    TvText("返回回到壁纸选择", 17, alpha = 0.92f)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                ) {
                WallpaperPreviewPane(
                    previewIdx = sPreview,
                    total = staticTotal,
                    currentIdx = staticCurrentIdx,
                    name = staticPreviewNameRes.first,
                    resLine = staticPreviewNameRes.second,
                    firstRequester = wallpaperStaticRequester,
                    onMove = onStaticPreviewMove,
                    onConfirm = onConfirmStaticPreview,
                ) {
                    when {
                        sPreview < frames.size -> {
                            Image(
                                painter = painterResource(frames[sPreview].resId),
                                contentDescription = frames[sPreview].name,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        hasCustom && sPreview == frames.size -> {
                            val bmp = customBigThumb ?: customThumb
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "我的壁纸",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TvText("我的壁纸", 18, bold = true)
                                }
                            }
                        }
                        else -> {
                            val bmp = pushedStaticBig
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = pushedStaticPreviewFile?.name ?: "推送图片",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TvText(pushedStaticPreviewFile?.name ?: "推送图片", 18, bold = true, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                TvText("左右键预览，确定设为当前。", 18, alpha = 0.95f)
                Spacer(modifier = Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().height((((staticTiles.size + 2) / 3) * 142).dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(staticTiles, key = { _, t -> t.title }) { tileIdx, tile ->
                        DesktopSettingTile(
                            tile = tile,
                            smooth = smooth,
                            firstRequester = null,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                TvText("选择静态壁纸", 22, bold = true)
                if (pushedStaticFiles.isEmpty()) {
                    if (pushedStaticScanError != null) {
                        TvText(pushedStaticScanError!!, 17, bold = true, color = Color(0xFFFFB4A2))
                    } else {
                        TvText("还没有推送图片。", 17, alpha = 0.9f)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val staticBaseCount = frames.size + (if (hasCustom) 1 else 0)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(staticBaseCount + pushedStaticFiles.size) { idx ->
                        if (idx < frames.size) {
                            WallpaperThumb(
                                title = "%02d %s".format(idx + 1, frames[idx].name),
                                subtitle = "内置静态",
                                isSelected = isStaticSelected && selectedFrameIndex == idx,
                                firstRequester = null,
                                onFocused = { onStaticPreviewChange(idx) },
                                onClick = { onStaticPreviewChange(idx); onPickFrame(idx) },
                            ) {
                                Image(
                                    painter = painterResource(frames[idx].resId),
                                    contentDescription = frames[idx].name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        } else if (hasCustom && idx == frames.size) {
                            WallpaperThumb(
                                title = "我的壁纸",
                                subtitle = "自定义 · 中心裁剪16:9",
                                isSelected = isCustomSelected,
                                firstRequester = null,
                                onFocused = { onStaticPreviewChange(frames.size) },
                                onClick = { onStaticPreviewChange(frames.size); onPickCustom() },
                            ) {
                                val bmp = customThumb
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "我的壁纸",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TvText("我的壁纸", 18, bold = true)
                                    }
                                }
                            }
                        } else {
                            val file = pushedStaticFiles.getOrNull(idx - staticBaseCount)
                            if (file != null) {
                                val bmp by produceState<Bitmap?>(null, file.absolutePath) {
                                    value = withContext(Dispatchers.IO) { decodeSampledBitmapFromFile(file.absolutePath, 480) }
                                }
                                WallpaperThumb(
                                    title = file.name,
                                    subtitle = "推送 · 静态图片",
                                    isSelected = isCustomSelected && pushedStaticCurrentName == file.name,
                                    firstRequester = null,
                                    onFocused = { onStaticPreviewChange(idx) },
                                    onClick = { onStaticPreviewChange(idx); onPickPushedStatic(file) },
                                ) {
                                    val b = bmp
                                    if (b != null) {
                                        Image(
                                            bitmap = b.asImageBitmap(),
                                            contentDescription = file.name,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            TvText(file.name, 16, bold = true, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            } else if (wallpaperPage == WallpaperPage.DYNAMIC) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TvText("动态壁纸", 28, bold = true)
                    Spacer(modifier = Modifier.width(18.dp))
                    TvText("返回回到壁纸选择", 17, alpha = 0.92f)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                ) {
                WallpaperPreviewPane(
                    previewIdx = dPreview,
                    total = dynTotal,
                    currentIdx = dynamicCurrentIdx,
                    name = dynamicPreviewNameRes.first,
                    resLine = dynamicPreviewNameRes.second,
                    firstRequester = wallpaperDynamicRequester,
                    onMove = onDynamicPreviewMove,
                    onConfirm = onConfirmDynamicPreview,
                ) {
                    when {
                        dPreview < dynVideos.size -> {
                            Image(
                                painter = painterResource(dynVideos[dPreview].posterResId),
                                contentDescription = dynVideos[dPreview].name,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        onlineDynPreviewItem != null -> {
                            val bmp by produceState<Bitmap?>(null, onlineDynPreviewItem.name) {
                                value = withContext(Dispatchers.IO) {
                                    OnlineWallpaperStore.loadDynamicPoster(context, onlineDynPreviewItem)
                                }
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp!!.asImageBitmap(),
                                    contentDescription = onlineDynPreviewItem.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TvText(onlineDynPreviewItem.title, 18, bold = true, maxLines = 1)
                                }
                            }
                        }
                        hasCustomVideo && dPreview == dynVideos.size + onlineDynItems.size -> {
                            val bmp = customVideoThumb
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "自定义动态壁纸",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TvText("视频", 18, bold = true)
                                }
                            }
                        }
                        else -> {
                            val bmp = pushedDynBig
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = pushedDynPreviewFile?.name ?: "推送视频",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    TvText(pushedDynPreviewFile?.name ?: "视频", 18, bold = true, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                TvText("左右键预览，确定设为当前。流畅模式开时只显示海报。", 18, alpha = 0.95f)
                Spacer(modifier = Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().height((((dynamicTiles.size + 2) / 3) * 142).dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(dynamicTiles, key = { _, t -> t.title }) { tileIdx, tile ->
                        DesktopSettingTile(
                            tile = tile,
                            smooth = smooth,
                            firstRequester = null,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                TvText("选择动态壁纸", 22, bold = true)
                if (onlineDynLoading) {
                    TvText("在线动态列表加载中…", 17, alpha = 0.9f)
                } else if (onlineDynError != null) {
                    TvText(onlineDynError, 17, bold = true, color = Color(0xFFFFB4A2))
                }
                if (pushedDynamicFiles.isEmpty()) {
                    if (pushedDynamicScanError != null) {
                        TvText(pushedDynamicScanError!!, 17, bold = true, color = Color(0xFFFFB4A2))
                    } else {
                        TvText("还没有推送视频。", 17, alpha = 0.9f)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val dynBaseCount = dynVideos.size + onlineDynItems.size + (if (hasCustomVideo) 1 else 0)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxWidth()
                        .height((((dynBaseCount + pushedDynamicFiles.size + 3) / 4) * 190).dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(dynBaseCount + pushedDynamicFiles.size) { idx ->
                        if (idx < dynVideos.size) {
                            WallpaperThumb(
                                title = "动态 · ${dynVideos[idx].name}",
                                subtitle = "内置循环 · 1280×720",
                                isSelected = selectedVideoIndex == idx,
                                firstRequester = null,
                                onFocused = { onDynamicPreviewChange(idx) },
                                onClick = { onDynamicPreviewChange(idx); onPickVideo(idx) },
                            ) {
                                Image(
                                    painter = painterResource(dynVideos[idx].posterResId),
                                    contentDescription = dynVideos[idx].name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        } else if (idx in dynVideos.size until dynVideos.size + onlineDynItems.size) {
                            val item = onlineDynItems[idx - dynVideos.size]
                            val bmp by produceState<Bitmap?>(null, item.name) {
                                value = withContext(Dispatchers.IO) {
                                    OnlineWallpaperStore.loadDynamicPoster(context, item)
                                }
                            }
                            WallpaperThumb(
                                title = item.title,
                                subtitle = when {
                                    onlineDynDownloading == item.name -> "下载中…"
                                    OnlineWallpaperStore.isDynamicCached(context, item.name) -> "在线 · 已下载"
                                    else -> "在线 · 约 ${item.size / 1024 / 1024}MB"
                                },
                                isSelected = isCustomVideoSelected &&
                                    customVideoName == item.title,
                                firstRequester = null,
                                onFocused = { onDynamicPreviewChange(idx) },
                                onClick = { onDynamicPreviewChange(idx); onConfirmDynamicPreview() },
                            ) {
                                val b = bmp
                                if (b != null) {
                                    Image(
                                        bitmap = b.asImageBitmap(),
                                        contentDescription = item.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TvText(item.title, 16, bold = true, maxLines = 1)
                                    }
                                }
                            }
                        } else if (hasCustomVideo && idx == dynVideos.size + onlineDynItems.size) {
                            WallpaperThumb(
                                title = "自定义动态壁纸",
                                subtitle = customVideoName.ifBlank { "本地 mp4 · 循环播放" },
                                isSelected = isCustomVideoSelected,
                                firstRequester = null,
                                onFocused = { onDynamicPreviewChange(dynVideos.size + onlineDynItems.size) },
                                onClick = { onDynamicPreviewChange(dynVideos.size + onlineDynItems.size); onPickCustomVideo() },
                            ) {
                                val bmp = customVideoThumb
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "自定义动态壁纸",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TvText("视频", 18, bold = true)
                                    }
                                }
                            }
                        } else {
                            val file = pushedDynamicFiles.getOrNull(idx - dynBaseCount)
                            if (file != null) {
                                val bmp by produceState<Bitmap?>(null, file.absolutePath) {
                                    value = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val r = MediaMetadataRetriever()
                                            r.setDataSource(context, Uri.fromFile(file))
                                            val b = r.getFrameAtTime(0)
                                            r.release()
                                            b?.let { Bitmap.createScaledBitmap(it, 480, 270, true) }
                                        }.getOrNull()
                                    }
                                }
                                WallpaperThumb(
                                    title = file.name,
                                    subtitle = "推送 · mp4循环",
                                    isSelected = isCustomVideoSelected && customVideoUriStr == Uri.fromFile(file).toString(),
                                    firstRequester = null,
                                    onFocused = { onDynamicPreviewChange(idx) },
                                    onClick = { onDynamicPreviewChange(idx); onPickPushedDynamic(file) },
                                ) {
                                    val b = bmp
                                    if (b != null) {
                                        Image(
                                            bitmap = b.asImageBitmap(),
                                            contentDescription = file.name,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            TvText("视频", 18, bold = true)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            } else if (showMoreSettings) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TvText("更多设置", 28, bold = true)
                    Spacer(modifier = Modifier.width(18.dp))
                    TvText("返回回到桌面设置", 17, alpha = 0.92f)
                }
                Spacer(modifier = Modifier.height(14.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(moreTiles, key = { _, t -> t.title }) { tileIdx, tile ->
                        DesktopSettingTile(
                            tile = tile,
                            smooth = smooth,
                            firstRequester = if (tileIdx == 0) moreFirstRequester else null,
                        )
                    }
                }
            } else if (showManageHome) {
                TvText("首页图标管理（最多 5 个）", 24, bold = true)
                TvText(
                    "菜单键：上移 / 下移 / 移除。确定打开。",
                    17, alpha = 0.95f,
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (manageApps.isEmpty()) {
                    TvText("首页还没有应用，去「第三方应用 / 系统应用 / 全部应用」里聚焦按菜单键固定到首页。", 21)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        manageApps.forEachIndexed { i, app ->
                            ManageHomeRow(
                                app = app,
                                position = i + 1,
                                smooth = smooth,
                                firstRequester = if (i == 0) manageFirstRequester else null,
                                onClick = { onLaunchApp(app) },
                                onMenu = { onAppMenu(app) },
                            )
                        }
                    }
                }
            } else {
                if (category == SettingsCategory.DESKTOP) {
                    TvText("常用设置都在这里，其余在「更多设置」里。", 17, alpha = 0.95f)
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(desktopTiles, key = { _, t -> t.title }) { tileIdx, tile ->
                            DesktopSettingTile(
                                tile = tile,
                                smooth = smooth,
                                firstRequester = when (tileIdx) {
                                    0 -> firstTileRequester
                                    desktopTiles.lastIndex -> moreTileRequester
                                    else -> null
                                },
                            )
                        }
                    }
                } else {
                    val list = when (category) {
                        SettingsCategory.THIRD_PARTY -> thirdPartyApps
                        SettingsCategory.SYSTEM -> systemApps
                        SettingsCategory.ALL -> allApps
                        SettingsCategory.DESKTOP -> emptyList()
                    }
                    if (list.isEmpty()) {
                        TvText("这个分类里没有可启动的应用", 22)
                    } else {
                        TvText("菜单键：固定到首页 / 应用信息 / 卸载", 17, alpha = 0.95f)
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(5),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(list, key = { _, app -> app.packageName + "/" + app.className }) { _, app ->
                                AppGridTile(app = app, smooth = smooth, onClick = { onLaunchApp(app) }, onMenu = { onAppMenu(app) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(
    label: String,
    selected: Boolean,
    requester: FocusRequester?,
    smooth: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .width(200.dp)
            .height(62.dp)
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (selected) Color(0xFF7C3AED) else PanelGrayTab)
            .border(
                if (focused) (if (smooth) 5.dp else 3.dp) else 1.dp,
                if (focused) PurpleFocus else Color.White.copy(alpha = if (selected) 0.35f else 0.15f),
                shape,
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        TvText(label, 24, bold = true)
    }
}


/** Unified lightweight line icons for settings tiles (v0.1.5): one stroke style,
 * one color, drawn with Canvas so old boxes stay light. */
@Composable
private fun TileGlyphIcon(glyph: TileGlyph, modifier: Modifier = Modifier, tint: Color = Color.White) {
    Canvas(modifier = modifier) {
        val c = center
        val r = size.minDimension / 2f
        val w = (r * 0.17f).coerceAtLeast(2f)
        fun frame(inset: Float, rad: Float) {
            drawRoundRect(
                tint, Offset(c.x - r * inset, c.y - r * inset * 0.82f),
                Size(r * inset * 2, r * inset * 1.64f),
                CornerRadius(rad, rad), style = Stroke(w),
            )
        }
        fun mountain(baseY: Float, halfW: Float, h: Float) {
            val path = Path().apply {
                moveTo(c.x - halfW, baseY)
                lineTo(c.x - halfW * 0.28f, baseY - h)
                lineTo(c.x + halfW * 0.18f, baseY - h * 0.45f)
                lineTo(c.x + halfW * 0.52f, baseY - h * 0.8f)
                lineTo(c.x + halfW, baseY)
            }
            drawPath(path, tint, style = Stroke(w))
        }
        fun playTri(cx: Float, cy: Float, rad: Float) {
            val path = Path().apply {
                moveTo(cx - rad * 0.55f, cy - rad * 0.72f)
                lineTo(cx - rad * 0.55f, cy + rad * 0.72f)
                lineTo(cx + rad * 0.85f, cy)
                close()
            }
            drawPath(path, tint)
        }
        when (glyph) {
            TileGlyph.WALLPAPER -> {
                frame(0.74f, r * 0.16f)
                drawCircle(tint, r * 0.14f, Offset(c.x + r * 0.38f, c.y - r * 0.32f))
                mountain(c.y + r * 0.52f, r * 0.58f, r * 0.55f)
            }
            TileGlyph.IMAGE -> {
                frame(0.74f, r * 0.16f)
                mountain(c.y + r * 0.52f, r * 0.58f, r * 0.5f)
                drawLine(tint, Offset(c.x - r * 0.52f, c.y - r * 0.38f), Offset(c.x - r * 0.24f, c.y - r * 0.38f), w)
                drawLine(tint, Offset(c.x - r * 0.38f, c.y - r * 0.52f), Offset(c.x - r * 0.38f, c.y - r * 0.24f), w)
            }
            TileGlyph.VIDEO, TileGlyph.PLAY -> {
                frame(0.74f, r * 0.16f)
                playTri(c.x, c.y, r * 0.52f)
            }
            TileGlyph.TRASH -> {
                drawLine(tint, Offset(c.x - r * 0.62f, c.y - r * 0.52f), Offset(c.x + r * 0.62f, c.y - r * 0.52f), w)
                drawLine(tint, Offset(c.x - r * 0.22f, c.y - r * 0.52f), Offset(c.x - r * 0.22f, c.y - r * 0.7f), w)
                drawLine(tint, Offset(c.x + r * 0.22f, c.y - r * 0.52f), Offset(c.x + r * 0.22f, c.y - r * 0.7f), w)
                val path = Path().apply {
                    moveTo(c.x - r * 0.46f, c.y - r * 0.38f)
                    lineTo(c.x - r * 0.34f, c.y + r * 0.62f)
                    lineTo(c.x + r * 0.34f, c.y + r * 0.62f)
                    lineTo(c.x + r * 0.46f, c.y - r * 0.38f)
                }
                drawPath(path, tint, style = Stroke(w))
                drawLine(tint, Offset(c.x - r * 0.14f, c.y - r * 0.18f), Offset(c.x - r * 0.14f, c.y + r * 0.42f), w)
                drawLine(tint, Offset(c.x + r * 0.14f, c.y - r * 0.18f), Offset(c.x + r * 0.14f, c.y + r * 0.42f), w)
            }
            TileGlyph.PREV -> {
                val path = Path().apply {
                    moveTo(c.x + r * 0.36f, c.y - r * 0.56f)
                    lineTo(c.x - r * 0.3f, c.y)
                    lineTo(c.x + r * 0.36f, c.y + r * 0.56f)
                }
                drawPath(path, tint, style = Stroke(w))
            }
            TileGlyph.NEXT -> {
                val path = Path().apply {
                    moveTo(c.x - r * 0.36f, c.y - r * 0.56f)
                    lineTo(c.x + r * 0.3f, c.y)
                    lineTo(c.x - r * 0.36f, c.y + r * 0.56f)
                }
                drawPath(path, tint, style = Stroke(w))
            }
            TileGlyph.LOOP, TileGlyph.REFRESH -> {
                drawArc(
                    tint, -40f, 260f, false,
                    topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.62f),
                    size = Size(r * 1.24f, r * 1.24f),
                    style = Stroke(w),
                )
                playTri(c.x + r * 0.52f, c.y - r * 0.5f, r * 0.3f)
            }
            TileGlyph.HOME -> {
                val path = Path().apply {
                    moveTo(c.x - r * 0.62f, c.y)
                    lineTo(c.x, c.y - r * 0.62f)
                    lineTo(c.x + r * 0.62f, c.y)
                    moveTo(c.x - r * 0.44f, c.y - r * 0.14f)
                    lineTo(c.x - r * 0.44f, c.y + r * 0.56f)
                    lineTo(c.x + r * 0.44f, c.y + r * 0.56f)
                    lineTo(c.x + r * 0.44f, c.y - r * 0.14f)
                }
                drawPath(path, tint, style = Stroke(w))
            }
            TileGlyph.MOON -> {
                drawArc(
                    tint, 55f, 250f, false,
                    topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.62f),
                    size = Size(r * 1.24f, r * 1.24f),
                    style = Stroke(w),
                )
                drawArc(
                    tint, -115f, 180f, false,
                    topLeft = Offset(c.x - r * 0.2f, c.y - r * 0.5f),
                    size = Size(r * 1.0f, r * 1.0f),
                    style = Stroke(w),
                )
            }
            TileGlyph.SUN -> {
                drawCircle(tint, r * 0.34f, c, style = Stroke(w))
                for (i in 0 until 8) {
                    withTransform({ rotate(degrees = i * 45f, pivot = c) }) {
                        drawLine(tint, Offset(c.x, c.y - r * 0.52f), Offset(c.x, c.y - r * 0.74f), w)
                    }
                }
            }
            TileGlyph.GAUGE -> {
                drawArc(
                    tint, 180f, 180f, false,
                    topLeft = Offset(c.x - r * 0.68f, c.y - r * 0.68f),
                    size = Size(r * 1.36f, r * 1.36f),
                    style = Stroke(w),
                )
                drawLine(tint, c, Offset(c.x + r * 0.42f, c.y - r * 0.42f), w)
                drawCircle(tint, r * 0.12f, c)
                drawLine(tint, Offset(c.x - r * 0.68f, c.y + r * 0.34f), Offset(c.x + r * 0.68f, c.y + r * 0.34f), w)
            }
            TileGlyph.FREEZE -> {
                for (i in 0 until 3) {
                    withTransform({ rotate(degrees = i * 60f, pivot = c) }) {
                        drawLine(tint, Offset(c.x - r * 0.68f, c.y), Offset(c.x + r * 0.68f, c.y), w)
                    }
                }
                drawCircle(tint, r * 0.13f, c)
            }
            TileGlyph.UNFREEZE -> {
                val path = Path().apply {
                    moveTo(c.x, c.y - r * 0.78f)
                    quadraticBezierTo(c.x + r * 0.58f, c.y - r * 0.02f, c.x + r * 0.42f, c.y + r * 0.42f)
                    quadraticBezierTo(c.x + r * 0.24f, c.y + r * 0.76f, c.x, c.y + r * 0.76f)
                    quadraticBezierTo(c.x - r * 0.24f, c.y + r * 0.76f, c.x - r * 0.42f, c.y + r * 0.42f)
                    quadraticBezierTo(c.x - r * 0.58f, c.y - r * 0.02f, c.x, c.y - r * 0.78f)
                    close()
                }
                drawPath(path, tint, style = Stroke(w))
            }
            TileGlyph.RESTORE -> {
                drawArc(
                    tint, 60f, 230f, false,
                    topLeft = Offset(c.x - r * 0.6f, c.y - r * 0.6f),
                    size = Size(r * 1.2f, r * 1.2f),
                    style = Stroke(w),
                )
                val path = Path().apply {
                    moveTo(c.x - r * 0.72f, c.y - r * 0.5f)
                    lineTo(c.x - r * 0.18f, c.y - r * 0.62f)
                    lineTo(c.x - r * 0.42f, c.y - r * 0.06f)
                    close()
                }
                drawPath(path, tint)
            }
            TileGlyph.DEFAULT_HOME -> {
                val path = Path().apply {
                    moveTo(c.x - r * 0.62f, c.y - r * 0.1f)
                    lineTo(c.x, c.y - r * 0.68f)
                    lineTo(c.x + r * 0.62f, c.y - r * 0.1f)
                    moveTo(c.x - r * 0.44f, c.y - r * 0.24f)
                    lineTo(c.x - r * 0.44f, c.y + r * 0.58f)
                    lineTo(c.x + r * 0.44f, c.y + r * 0.58f)
                    lineTo(c.x + r * 0.44f, c.y - r * 0.24f)
                }
                drawPath(path, tint, style = Stroke(w))
                val check = Path().apply {
                    moveTo(c.x - r * 0.26f, c.y + r * 0.18f)
                    lineTo(c.x - r * 0.08f, c.y + r * 0.36f)
                    lineTo(c.x + r * 0.3f, c.y - r * 0.08f)
                }
                drawPath(check, tint, style = Stroke(w))
            }
            TileGlyph.MORE -> {
                drawCircle(tint, r * 0.13f, Offset(c.x - r * 0.45f, c.y))
                drawCircle(tint, r * 0.13f, Offset(c.x, c.y))
                drawCircle(tint, r * 0.13f, Offset(c.x + r * 0.45f, c.y))
            }
            TileGlyph.CLOCK -> {
                drawCircle(tint, r * 0.68f, c, style = Stroke(w))
                drawLine(tint, c, Offset(c.x, c.y - r * 0.42f), w)
                drawLine(tint, c, Offset(c.x + r * 0.34f, c.y + r * 0.1f), w)
                drawCircle(tint, r * 0.09f, c)
            }
            TileGlyph.CALENDAR -> {
                frame(0.72f, r * 0.16f)
                drawLine(tint, Offset(c.x - r * 0.72f, c.y - r * 0.28f), Offset(c.x + r * 0.72f, c.y - r * 0.28f), w)
                drawLine(tint, Offset(c.x - r * 0.38f, c.y - r * 0.68f), Offset(c.x - r * 0.38f, c.y - r * 0.38f), w)
                drawLine(tint, Offset(c.x + r * 0.38f, c.y - r * 0.68f), Offset(c.x + r * 0.38f, c.y - r * 0.38f), w)
                for (dx in listOf(-0.4f, 0f, 0.4f)) {
                    drawCircle(tint, r * 0.08f, Offset(c.x + r * dx, c.y + r * 0.12f))
                }
                for (dx in listOf(-0.4f, 0f, 0.4f)) {
                    drawCircle(tint, r * 0.08f, Offset(c.x + r * dx, c.y + r * 0.38f))
                }
            }
        }
    }
}

@Composable
private fun RowScope.WallpaperHubCard(
    icon: TileGlyph,
    title: String,
    subtitle: String,
    firstRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .weight(1f)
            .height(196.dp)
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) PanelGrayTileFocused else PanelGrayTile)
            .border(
                if (focused) 4.dp else 1.5.dp,
                if (focused) PurpleFocus else Color.White.copy(alpha = 0.25f),
                shape,
            )
            .clickable { onClick() }
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF39445A))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            TileGlyphIcon(icon, Modifier.size(52.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        TvText(title, 32, bold = true)
        Spacer(modifier = Modifier.height(6.dp))
        TvText(subtitle, 20, alpha = 0.95f, align = TextAlign.Center)
    }
}

@Composable
private fun DesktopSettingTile(
    tile: DesktopTile,
    smooth: Boolean,
    firstRequester: FocusRequester?,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(128.dp)
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) PanelGrayTileFocused else PanelGrayTile)
            .border(
                if (focused) (if (smooth) 5.dp else 3.dp) else 1.dp,
                if (focused) PurpleFocus else Color.White.copy(alpha = 0.14f),
                shape,
            )
            .clickable { tile.onClick() }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF39445A))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            TileGlyphIcon(tile.icon, Modifier.size(36.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            TvText(tile.title, 24, bold = true, maxLines = 1)
            Spacer(modifier = Modifier.height(4.dp))
            TvText(tile.value, 19, color = Color(0xFFC4B5FD), maxLines = 1)
        }
    }
}

@Composable
private fun AppGridTile(app: TvApp, smooth: Boolean, onClick: () -> Unit, onMenu: (() -> Unit)? = null) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { ev ->
                if (onMenu != null && ev.key == Key.Menu && ev.type == KeyEventType.KeyDown) {
                    onMenu.invoke()
                    true
                } else false
            }
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .graphicsLayer {
                    val s = if (focused) 1.15f else 1f
                    scaleX = s; scaleY = s
                }
                .clip(shape)
                .then(
                    if (focused) Modifier.border(if (smooth) 5.dp else 3.dp, PurpleFocus, shape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = app.icon
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = app.label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                TvText(app.label.take(1), 30, bold = true)
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        TvText(app.label, 18, bold = focused, maxLines = 1, align = TextAlign.Center)
    }
}

@Composable
private fun WallpaperThumb(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    firstRequester: FocusRequester?,
    onClick: () -> Unit,
    onFocused: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .clickable { onClick() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp)
                .graphicsLayer {
                    val s = if (focused) 1.05f else 1f
                    scaleX = s; scaleY = s
                }
                .clip(shape)
                .border(
                    when {
                        focused -> 4.dp
                        isSelected -> 3.dp
                        else -> 1.dp
                    },
                    when {
                        focused -> PurpleFocus
                        isSelected -> Color.White.copy(alpha = 0.85f)
                        else -> Color.White.copy(alpha = 0.18f)
                    },
                    shape,
                ),
        ) {
            content()
            if (isSelected) {
                TvText(
                    "当前",
                    16, bold = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF7C3AED))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        TvText(title, 18, bold = focused || isSelected, maxLines = 1)
        TvText(subtitle, 15, alpha = 0.92f, maxLines = 1)
    }
}
