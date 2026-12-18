package com.zxys.tvdesktop

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class Frame(val name: String, val resId: Int)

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

private val PurpleFocus = Color(0xFFA78BFA)
private val PurpleGlow = Color(0xFF7C3AED)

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
            shadow = Shadow(Color.Black.copy(alpha = 0.55f), androidx.compose.ui.geometry.Offset(0f, 2f), 6f),
            textAlign = align,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun glassPanel(color: Color, borderAlpha: Float = 0.5f): Modifier {
    val shape = RoundedCornerShape(24.dp)
    return Modifier
        .clip(shape)
        .background(color)
        .border(1.5.dp, Color.White.copy(alpha = borderAlpha), shape)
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

@Composable
private fun TvDesktopApp(prefs: Prefs, apps: List<TvApp>) {
    val context = LocalContext.current
    var group by remember { mutableStateOf(prefs.bgGroup) }
    var mode by remember { mutableStateOf(prefs.bgMode) }
    var autoPlay by remember { mutableStateOf(prefs.autoPlay) }
    var dynamicOn by remember { mutableStateOf(prefs.dynamicOn) }
    var smooth by remember { mutableStateOf(prefs.smoothMode) }
    var index by remember { mutableIntStateOf(prefs.wallpaperIndex.coerceIn(0, frames.lastIndex)) }

    var showSettings by remember { mutableStateOf(false) }
    var showAllApps by remember { mutableStateOf(false) }
    var hasOpenedSettings by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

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

    // Default 11-frame carousel. Smooth mode / dynamic off / video mode all stop it.
    LaunchedEffect(group, mode, autoPlay, dynamicOn, smooth) {
        if (group == Prefs.BgGroup.DYNAMIC && mode == Prefs.BgMode.FRAMES && autoPlay && dynamicOn && !smooth) {
            while (true) {
                delay(6000)
                index = (index + 1) % frames.size
                prefs.wallpaperIndex = index
            }
        }
    }

    val showVideo = group == Prefs.BgGroup.DYNAMIC && mode == Prefs.BgMode.VIDEO && dynamicOn && !smooth

    val staticBitmap by produceState<Bitmap?>(null, smooth) {
        value = withContext(Dispatchers.IO) {
            decodeSampledBitmap(context, R.drawable.static_bg, if (smooth) 1280 else 1920)
        }
    }

    val firstAppFr = remember { FocusRequester() }
    val settingsBtnFr = remember { FocusRequester() }
    val settingsFirstFr = remember { FocusRequester() }
    val allAppsFirstFr = remember { FocusRequester() }

    LaunchedEffect(apps.size) {
        if (apps.isNotEmpty() && !showSettings && !showAllApps) {
            delay(120)
            runCatching { firstAppFr.requestFocus() }
        }
    }
    LaunchedEffect(showSettings) {
        if (showSettings) {
            hasOpenedSettings = true
            delay(120)
            runCatching { settingsFirstFr.requestFocus() }
        } else if (hasOpenedSettings) {
            delay(80)
            runCatching { settingsBtnFr.requestFocus() }
        }
    }
    LaunchedEffect(showAllApps) {
        if (showAllApps) {
            delay(120)
            runCatching { allAppsFirstFr.requestFocus() }
        } else if (hasOpenedSettings) {
            delay(80)
            if (showSettings) runCatching { settingsFirstFr.requestFocus() }
        }
    }

    BackHandler(enabled = showAllApps) {
        showAllApps = false
    }
    BackHandler(enabled = showSettings && !showAllApps) {
        showSettings = false
    }

    fun setGroup(v: Prefs.BgGroup) { group = v; prefs.bgGroup = v }
    fun setMode(v: Prefs.BgMode) { mode = v; prefs.bgMode = v }
    fun setAutoPlay(v: Boolean) { autoPlay = v; prefs.autoPlay = v }
    fun setDynamicOn(v: Boolean) { dynamicOn = v; prefs.dynamicOn = v }
    fun setSmooth(v: Boolean) { smooth = v; prefs.smoothMode = v }
    fun setIndex(v: Int) {
        val nv = ((v % frames.size) + frames.size) % frames.size
        index = nv; prefs.wallpaperIndex = nv
    }

    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val timeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val weekDays = listOf("日", "一", "二", "三", "四", "五", "六")
    val dateText = "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 星期${weekDays[cal.get(Calendar.DAY_OF_WEEK) - 1]}"

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B1026))) {
        // ---- Fullscreen wallpaper stage (16:9 TV) ----
        if (showVideo) {
            val videoUri = remember {
                Uri.parse("android.resource://${context.packageName}/${R.raw.wallpaper}")
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        isFocusable = false
                        isFocusableInTouchMode = false
                        setVideoURI(videoUri)
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            mp.setVolume(0f, 0f)
                            start()
                        }
                        setOnErrorListener { _, _, _ -> true }
                    }
                },
                update = { vv ->
                    // Recompose with video still wanted: keep playing, never refocus to the view.
                    if (!vv.isPlaying) runCatching { vv.start() }
                },
            )
        } else if (group == Prefs.BgGroup.STATIC) {
            val bmp = staticBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Image(
                    painter = painterResource(frames[index].resId),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        } else {
            Image(
                painter = painterResource(frames[index].resId),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }

        // ---- Home content, inside overscan-safe margins ----
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 56.dp, vertical = 44.dp),
        ) {
            // Top-left clock cluster. Global-transparency recipe: thin glass, bright rim,
            // no heavy dark backing; white text + soft shadow keeps the brightest frame readable.
            Box(
                modifier = glassPanel(Color.White.copy(alpha = 0.12f)).padding(horizontal = 22.dp, vertical = 14.dp),
            ) {
                Column {
                    TvText(timeText, if (smooth) 72 else 64, bold = true)
                    TvText(dateText, if (smooth) 27 else 24)
                    TvText("示例城市 24° 晴 · 最高26° 最低18°", if (smooth) 23 else 20, alpha = 0.95f)
                    TvText("明日多云 19-24° · 示意天气 · 非真实数据", if (smooth) 21 else 18, alpha = 0.9f)
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            if (message != null) {
                Box(
                    modifier = glassPanel(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    TvText(message ?: "", 20, bold = true)
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Current wallpaper pill
            Box(
                modifier = glassPanel(Color.White.copy(alpha = 0.10f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                val label = if (group == Prefs.BgGroup.STATIC) {
                    "内置静态 · 横版尺寸放大图（细节来自原图，不是原生8K）"
                } else {
                    "%02d %s".format(index + 1, frames[index].name)
                }
                TvText(label, 18, alpha = 0.95f)
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Bottom glass bar: real installed apps (left, scrollable) + Settings (right, same row)
            Row(
                modifier = glassPanel(Color.White.copy(alpha = 0.13f))
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 36.dp, bottom = 14.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (apps.isEmpty()) {
                    TvText(
                        "正在扫描已安装应用…",
                        20,
                        modifier = Modifier.weight(1f).padding(vertical = 18.dp),
                    )
                } else {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(apps, key = { _, app -> app.packageName + "/" + app.className }) { idx, app ->
                            AppBarItem(
                                app = app,
                                smooth = smooth,
                                firstRequester = if (idx == 0) firstAppFr else null,
                                onLaunch = {
                                    val ok = AppScanner.launch(context, app)
                                    message = if (ok) null else "「${app.label}」暂时打不开"
                                },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                var settingsFocused by remember { mutableStateOf(false) }
                val settingsShape = RoundedCornerShape(22.dp)
                Box(
                    modifier = Modifier
                        .width(118.dp)
                        .height(88.dp)
                        .focusRequester(settingsBtnFr)
                        .onFocusChanged { settingsFocused = it.isFocused }
                        .graphicsLayer {
                            val s = if (settingsFocused) 1.06f else 1f
                            scaleX = s; scaleY = s
                        }
                        .clip(settingsShape)
                        .background(
                            if (settingsFocused) Color(0xFF8B5CF6).copy(alpha = 0.45f)
                            else Color.White.copy(alpha = 0.14f)
                        )
                        .border(
                            if (settingsFocused) (if (smooth) 5.dp else 3.dp) else 1.5.dp,
                            if (settingsFocused) PurpleFocus else Color.White.copy(alpha = 0.55f),
                            settingsShape,
                        )
                        .clickable { showSettings = true },
                    contentAlignment = Alignment.Center,
                ) {
                    TvText("设置", 27, bold = true)
                }
            }
        }

        // ---- Settings panel ----
        if (showSettings && !showAllApps) {
            SettingsPanel(
                smooth = smooth,
                groupValue = if (group == Prefs.BgGroup.DYNAMIC) "动态壁纸" else "内置静态",
                modeValue = if (mode == Prefs.BgMode.FRAMES) "画面轮播" else "视频循环",
                autoPlayValue = if (autoPlay) "开" else "关",
                dynamicOnValue = if (dynamicOn) "开" else "关",
                smoothValue = if (smooth) "开" else "关",
                indexValue = "%02d %s".format(index + 1, frames[index].name),
                firstRequester = settingsFirstFr,
                onClose = { showSettings = false },
                onToggleGroup = {
                    setGroup(if (group == Prefs.BgGroup.DYNAMIC) Prefs.BgGroup.STATIC else Prefs.BgGroup.DYNAMIC)
                },
                onToggleMode = {
                    setMode(if (mode == Prefs.BgMode.FRAMES) Prefs.BgMode.VIDEO else Prefs.BgMode.FRAMES)
                },
                onToggleAutoPlay = { setAutoPlay(!autoPlay) },
                onToggleDynamicOn = { setDynamicOn(!dynamicOn) },
                onToggleSmooth = { setSmooth(!smooth) },
                onPrev = { setGroup(Prefs.BgGroup.DYNAMIC); setMode(Prefs.BgMode.FRAMES); setIndex(index - 1) },
                onNext = { setGroup(Prefs.BgGroup.DYNAMIC); setMode(Prefs.BgMode.FRAMES); setIndex(index + 1) },
                onOpenPlayer = {
                    val ok = PlayerShell.open(context)
                    if (!ok) message = "未安装播放器壳，无法打开"
                },
                onOpenAllApps = { showAllApps = true },
                onRestoreOriginal = {
                    message = HomeManager.restoreOriginal(context, prefs)
                },
                onOpenHomeSettings = {
                    val ok = HomeManager.openHomeSettings(context)
                    if (!ok) message = "打不开系统默认桌面设置"
                },
            )
        }

        // ---- All-apps panel ----
        if (showAllApps) {
            AllAppsPanel(
                apps = apps,
                firstRequester = allAppsFirstFr,
                onClose = { showAllApps = false },
                onLaunch = { app ->
                    val ok = AppScanner.launch(context, app)
                    if (!ok) message = "「${app.label}」暂时打不开"
                },
            )
        }
    }
}

@Composable
private fun AppBarItem(
    app: TvApp,
    smooth: Boolean,
    firstRequester: FocusRequester?,
    onLaunch: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val liftPx = with(LocalDensity.current) { 6.dp.toPx() }
    Column(
        modifier = Modifier
            .width(104.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                translationY = if (focused) -liftPx else 0f
            }
            .clickable { onLaunch() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .graphicsLayer {
                    val s = if (focused) 1.45f else 1f
                    scaleX = s; scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(shape)
                .background(Color.White.copy(alpha = if (focused) 0.28f else 0.14f))
                .border(
                    if (focused) (if (smooth) 5.dp else 3.dp) else 1.5.dp,
                    if (focused) PurpleFocus else Color.White.copy(alpha = 0.5f),
                    shape,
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
        Spacer(modifier = Modifier.height(6.dp))
        TvText(app.label, 15, maxLines = 1, align = TextAlign.Center)
    }
}

private data class SettingRow(
    val title: String,
    val subtitle: String,
    val value: String,
    val requester: FocusRequester? = null,
    val onClick: () -> Unit,
)

@Composable
private fun SettingsPanel(
    smooth: Boolean,
    groupValue: String,
    modeValue: String,
    autoPlayValue: String,
    dynamicOnValue: String,
    smoothValue: String,
    indexValue: String,
    firstRequester: FocusRequester,
    onClose: () -> Unit,
    onToggleGroup: () -> Unit,
    onToggleMode: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onToggleDynamicOn: () -> Unit,
    onToggleSmooth: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenAllApps: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onOpenHomeSettings: () -> Unit,
) {
    val rows = listOf(
        SettingRow("壁纸分组", "内置静态为尺寸放大的横版图，细节来自原图，不是原生8K", groupValue, firstRequester, onToggleGroup),
        SettingRow("动态模式", "视频为静音循环；流畅模式或动态关闭时不播放视频", modeValue, onClick = onToggleMode),
        SettingRow("自动轮播", "动态组 · 画面模式时，每6秒换下一张", autoPlayValue, onClick = onToggleAutoPlay),
        SettingRow("动态背景", "关闭后停在当前画面，不轮播、不播视频", dynamicOnValue, onClick = onToggleDynamicOn),
        SettingRow("上一张壁纸", "切换到动态组并回到上一张", indexValue, onClick = onPrev),
        SettingRow("下一张壁纸", "切换到动态组并换到下一张", indexValue, onClick = onNext),
        SettingRow("老电视流畅模式", "停轮播、停视频、停动画，焦点框加粗、文字加大；真机验证待做", smoothValue, onClick = onToggleSmooth),
        SettingRow("播放器壳（点播）", "打开已安装的播放器壳；没装会提示，未安装不会假装打开", "打开", onClick = onOpenPlayer),
        SettingRow("应用列表", "全部已扫描到的可启动应用", "查看", onClick = onOpenAllApps),
        SettingRow("恢复原桌面", "启动接管前记录的原默认桌面，并清除本桌面默认偏好", "恢复", onClick = onRestoreOriginal),
        SettingRow("系统默认桌面设置", "打不开恢复时，可在系统设置里选回原桌面", "打开", onClick = onOpenHomeSettings),
        SettingRow("关闭设置", "返回桌面，焦点回到「设置」", "", onClick = onClose),
    )

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .fillMaxHeight(0.88f)
                .then(glassPanel(Color.White.copy(alpha = 0.24f), borderAlpha = 0.65f))
                .padding(horizontal = 26.dp, vertical = 20.dp),
        ) {
            TvText("设置", 34, bold = true)
            TvText("遥控器上下移动，OK 确认，返回关闭", 18, alpha = 0.9f)
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rows.forEach { row ->
                    SettingItemRow(row = row, smooth = smooth)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SettingItemRow(row: SettingRow, smooth: Boolean) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (row.requester != null) Modifier.focusRequester(row.requester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(Color.White.copy(alpha = if (focused) 0.30f else 0.13f))
            .border(
                if (focused) (if (smooth) 5.dp else 3.dp) else 1.dp,
                if (focused) PurpleFocus else Color.White.copy(alpha = 0.4f),
                shape,
            )
            .clickable { row.onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            TvText(row.title, 25, bold = true)
            TvText(row.subtitle, 18, alpha = 0.92f)
        }
        if (row.value.isNotBlank()) {
            Spacer(modifier = Modifier.width(16.dp))
            TvText(row.value, 23, bold = true, color = Color(0xFFDDD6FE))
        }
    }
}

@Composable
private fun AllAppsPanel(
    apps: List<TvApp>,
    firstRequester: FocusRequester,
    onClose: () -> Unit,
    onLaunch: (TvApp) -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .fillMaxHeight(0.88f)
                .then(glassPanel(Color.White.copy(alpha = 0.24f), borderAlpha = 0.65f))
                .padding(horizontal = 26.dp, vertical = 20.dp),
        ) {
            TvText("应用列表", 34, bold = true)
            TvText("已安装可启动应用 · 返回回到设置", 18, alpha = 0.9f)
            Spacer(modifier = Modifier.height(12.dp))
            if (apps.isEmpty()) {
                TvText("未扫描到应用", 22)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(apps.size) { idx ->
                        val app = apps[idx]
                        AllAppRow(
                            app = app,
                            firstRequester = if (idx == 0) firstRequester else null,
                            onLaunch = { onLaunch(app) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllAppRow(app: TvApp, firstRequester: FocusRequester?, onLaunch: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(Color.White.copy(alpha = if (focused) 0.30f else 0.13f))
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) PurpleFocus else Color.White.copy(alpha = 0.4f),
                shape,
            )
            .clickable { onLaunch() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.15f)),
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
        Column {
            TvText(app.label, 22, bold = true, maxLines = 1)
            TvText(app.packageName, 16, alpha = 0.85f, maxLines = 1)
        }
    }
}
