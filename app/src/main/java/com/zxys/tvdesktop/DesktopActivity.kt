package com.zxys.tvdesktop

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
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
private val PanelGray = Color(0xFF2F333A)
private val PanelGrayTile = Color(0xFF3A4049)
private val PanelGrayTileFocused = Color(0xFF454C59)
private val PanelGrayTab = Color(0xFF3D434D)

private enum class SettingsCategory(val label: String) {
    DESKTOP("桌面设置"),
    THIRD_PARTY("第三方应用"),
    SYSTEM("系统应用"),
    ALL("全部应用"),
}

private data class DesktopTile(
    val mark: String,
    val color: Color,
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

@Composable
private fun TvDesktopApp(prefs: Prefs, apps: List<TvApp>) {
    val context = LocalContext.current
    var group by remember { mutableStateOf(prefs.bgGroup) }
    var autoPlay by remember { mutableStateOf(prefs.autoPlay) }
    var smooth by remember { mutableStateOf(prefs.smoothMode) }
    var index by remember { mutableIntStateOf(prefs.wallpaperIndex.coerceIn(0, frames.lastIndex)) }

    var showSettings by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(SettingsCategory.DESKTOP) }
    var showPicker by remember { mutableStateOf(false) }
    var hasOpenedSettings by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var panelMessage by remember { mutableStateOf<String?>(null) }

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

    // v0.1.2 static-only: fixed wallpaper by default; carousel only when the
    // Settings switch is on (default off). Smooth mode stops it.
    LaunchedEffect(group, autoPlay, smooth) {
        if (group == Prefs.BgGroup.DYNAMIC && autoPlay && !smooth) {
            while (true) {
                delay(6000)
                index = (index + 1) % frames.size
                prefs.wallpaperIndex = index
            }
        }
    }

    val staticBitmap by produceState<Bitmap?>(null, smooth) {
        value = withContext(Dispatchers.IO) {
            decodeSampledBitmap(context, R.drawable.static_bg, if (smooth) 1280 else 1920)
        }
    }

    // Home shows at most 5 app icons: third-party/user apps first (name order), system apps only fill gaps.
    // AppScanner already sorts third-party before system, then by label; make the rule explicit here.
    val thirdPartyApps = remember(apps) { apps.filter { !it.isSystem } }
    val systemApps = remember(apps) { apps.filter { it.isSystem } }
    val homeApps = remember(apps) { (thirdPartyApps + systemApps).take(5) }

    val firstAppFr = remember { FocusRequester() }
    val settingsBtnFr = remember { FocusRequester() }
    val tabRequesters = remember { List(4) { FocusRequester() } }
    val firstTileFr = remember { FocusRequester() }
    val pickerFirstFr = remember { FocusRequester() }
    var wasPicker by remember { mutableStateOf(false) }

    LaunchedEffect(showSettings) {
        if (showSettings) {
            hasOpenedSettings = true
            panelMessage = null
            delay(140)
            runCatching { tabRequesters[category.ordinal].requestFocus() }
        } else {
            showPicker = false
            if (hasOpenedSettings) {
                delay(90)
                if (homeApps.isNotEmpty()) runCatching { firstAppFr.requestFocus() }
                else runCatching { settingsBtnFr.requestFocus() }
            }
        }
    }
    LaunchedEffect(homeApps.isNotEmpty(), showSettings) {
        if (!showSettings && homeApps.isNotEmpty()) {
            delay(150)
            runCatching { firstAppFr.requestFocus() }
        }
    }
    LaunchedEffect(showPicker) {
        if (showPicker) {
            delay(140)
            runCatching { pickerFirstFr.requestFocus() }
        } else if (wasPicker) {
            delay(90)
            runCatching { firstTileFr.requestFocus() }
        }
        wasPicker = showPicker
    }

    BackHandler(enabled = showSettings) {
        if (showPicker) showPicker = false else showSettings = false
    }

    fun setGroup(v: Prefs.BgGroup) { group = v; prefs.bgGroup = v }
    fun setAutoPlay(v: Boolean) { autoPlay = v; prefs.autoPlay = v }
    fun setSmooth(v: Boolean) { smooth = v; prefs.smoothMode = v }
    fun setIndex(v: Int) {
        val nv = ((v % frames.size) + frames.size) % frames.size
        index = nv; prefs.wallpaperIndex = nv
    }

    val desktopTiles = listOf(
        DesktopTile("图", Color(0xFF7C3AED), "切换壁纸", "%02d %s".format(index + 1, frames[index].name)) {
            showPicker = true
        },
        DesktopTile("‹", Color(0xFF2563EB), "上一张", "静态壁纸") {
            setGroup(Prefs.BgGroup.DYNAMIC); setIndex(index - 1)
            panelMessage = "已切换到上一张静态壁纸"
        },
        DesktopTile("›", Color(0xFF2563EB), "下一张", "静态壁纸") {
            setGroup(Prefs.BgGroup.DYNAMIC); setIndex(index + 1)
            panelMessage = "已切换到下一张静态壁纸"
        },
        DesktopTile("轮", Color(0xFF059669), "自动轮播", if (autoPlay) "开" else "关") {
            setAutoPlay(!autoPlay)
            panelMessage = if (autoPlay) "自动轮播已开（每6秒换一张）" else "自动轮播已关"
        },
        DesktopTile("畅", Color(0xFFDB2777), "老电视流畅模式", if (smooth) "开" else "关") {
            setSmooth(!smooth)
            panelMessage = if (smooth) "流畅模式已开：停轮播，焦点框加粗" else "流畅模式已关"
        },
        DesktopTile("壳", Color(0xFF4F46E5), "播放器壳", "打开") {
            val ok = PlayerShell.open(context)
            panelMessage = if (ok) null else "未安装播放器壳，无法打开"
        },
        DesktopTile("复", Color(0xFF65A30D), "恢复原桌面", "恢复") {
            panelMessage = HomeManager.restoreOriginal(context, prefs)
        },
        DesktopTile("默", Color(0xFF64748B), "系统默认桌面", "打开设置") {
            val ok = HomeManager.openHomeSettings(context)
            panelMessage = if (ok) "已打开系统默认桌面设置" else "打不开系统默认桌面设置"
        },
    )

    val cal = remember(nowMillis) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val timeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val weekDays = listOf("日", "一", "二", "三", "四", "五", "六")
    val dateText = "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 星期${weekDays[cal.get(Calendar.DAY_OF_WEEK) - 1]}"

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B1026))) {
        // ---- Fullscreen static wallpaper stage (16:9 TV). v0.1.2: static only, no video. ----
        if (group == Prefs.BgGroup.STATIC) {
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

        // Faint deep-blue radial wash from the top-left corner (over wallpaper,
        // behind text). Full-screen draw, so it has no rectangle edges; it fades
        // to transparent well before mid-screen. Keeps the weather readable
        // even on the brightest frame without bringing back any frame/box.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val deep = Color(0xFF0A1E4E)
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
                    TvText(timeText, if (smooth) 72 else 64, bold = true)
                    Spacer(modifier = Modifier.height(4.dp))
                    TvText(dateText, if (smooth) 27 else 24)
                    Spacer(modifier = Modifier.height(8.dp))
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

            Spacer(modifier = Modifier.weight(1f))

            if (message != null) {
                TvText(message ?: "", 22, bold = true, modifier = Modifier.padding(bottom = 14.dp))
            }

            // Bottom row: at most 5 bare app icons (left) + bare Settings gear (right, separate).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (homeApps.isEmpty()) {
                    TvText(
                        "正在扫描已安装应用…",
                        20,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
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

        // ---- Gray categorized settings popup ----
        if (showSettings) {
            SettingsPopup(
                smooth = smooth,
                category = category,
                onCategory = { c ->
                    category = c
                    showPicker = false
                },
                showPicker = showPicker,
                desktopTiles = desktopTiles,
                thirdPartyApps = thirdPartyApps,
                systemApps = systemApps,
                allApps = apps,
                panelMessage = panelMessage,
                isStaticSelected = group == Prefs.BgGroup.STATIC,
                selectedFrameIndex = index,
                tabRequesters = tabRequesters,
                firstTileRequester = firstTileFr,
                pickerFirstRequester = pickerFirstFr,
                onPickFrame = { i ->
                    setGroup(Prefs.BgGroup.DYNAMIC)
                    setIndex(i)
                    showPicker = false
                    panelMessage = "已切换壁纸：%02d %s（原生 2340×1080 横版静态帧）".format(i + 1, frames[i].name)
                },
                onPickStatic = {
                    setGroup(Prefs.BgGroup.STATIC)
                    showPicker = false
                    panelMessage = "已切换为内置静态壁纸（横版尺寸放大图，细节来自原图，不是原生8K）"
                },
                onLaunchApp = { app ->
                    val ok = AppScanner.launch(context, app)
                    if (!ok) panelMessage = "「${app.label}」暂时打不开"
                },
            )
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
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    val liftPx = with(LocalDensity.current) { 8.dp.toPx() }
    Column(
        modifier = Modifier
            .width(112.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer { translationY = if (focused) -liftPx else 0f }
            .clickable { onLaunch() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .graphicsLayer {
                    val s = if (focused) 1.45f else 1f
                    scaleX = s; scaleY = s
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
        TvText(app.label, 18, bold = focused, maxLines = 1, align = TextAlign.Center)
    }
}

@Composable
private fun HomeSettingsIcon(
    smooth: Boolean,
    requester: FocusRequester,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    val liftPx = with(LocalDensity.current) { 8.dp.toPx() }
    Column(
        modifier = Modifier
            .width(112.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer { translationY = if (focused) -liftPx else 0f }
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .graphicsLayer {
                    val s = if (focused) 1.45f else 1f
                    scaleX = s; scaleY = s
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
            GearIcon(
                color = if (focused) Color(0xFFDDD6FE) else Color.White,
                modifier = Modifier.size(72.dp),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        TvText("设置", 18, bold = focused)
    }
}

@Composable
private fun SettingsPopup(
    smooth: Boolean,
    category: SettingsCategory,
    onCategory: (SettingsCategory) -> Unit,
    showPicker: Boolean,
    desktopTiles: List<DesktopTile>,
    thirdPartyApps: List<TvApp>,
    systemApps: List<TvApp>,
    allApps: List<TvApp>,
    panelMessage: String?,
    isStaticSelected: Boolean,
    selectedFrameIndex: Int,
    tabRequesters: List<FocusRequester>,
    firstTileRequester: FocusRequester,
    pickerFirstRequester: FocusRequester,
    onPickFrame: (Int) -> Unit,
    onPickStatic: () -> Unit,
    onLaunchApp: (TvApp) -> Unit,
) {
    val context = LocalContext.current
    val staticThumb by produceState<Bitmap?>(null) {
        value = withContext(Dispatchers.IO) {
            decodeSampledBitmap(context, R.drawable.static_bg, 720)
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
                TvText("上方标签左右切换分类 · 下方进图标 · 返回关闭", 17, alpha = 0.75f)
            }
            Spacer(modifier = Modifier.height(14.dp))

            // Category tabs
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SettingsCategory.entries.forEachIndexed { i, cat ->
                    SettingsTab(
                        label = cat.label,
                        selected = category == cat && !showPicker,
                        requester = tabRequesters.getOrNull(i),
                        smooth = smooth,
                        onClick = { onCategory(cat) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (showPicker) {
                TvText("选择壁纸（点一张切换，返回回到桌面设置）", 24, bold = true)
                TvText(
                    "壁纸为原生 2340×1080 横版静态帧（共 11 张，本版起只有静态壁纸、无视频文件）；内置静态为横版尺寸放大图（不是原生8K）。",
                    17, alpha = 0.85f,
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(12) { idx ->
                        if (idx < frames.size) {
                            WallpaperThumb(
                                title = "%02d %s".format(idx + 1, frames[idx].name),
                                subtitle = "原生2340×1080",
                                isSelected = !isStaticSelected && selectedFrameIndex == idx,
                                firstRequester = if (idx == 0) pickerFirstRequester else null,
                                onClick = { onPickFrame(idx) },
                            ) {
                                Image(
                                    painter = painterResource(frames[idx].resId),
                                    contentDescription = frames[idx].name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        } else {
                            WallpaperThumb(
                                title = "内置静态横版",
                                subtitle = "尺寸放大 · 非原生8K",
                                isSelected = isStaticSelected,
                                firstRequester = null,
                                onClick = onPickStatic,
                            ) {
                                val bmp = staticThumb
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "内置静态横版",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize().background(Color(0xFF475569)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TvText("静态图", 18, bold = true)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (category == SettingsCategory.DESKTOP) {
                    TvText(
                        "壁纸为原生 2340×1080 静态帧；内置静态继续标尺寸放大、非原生8K。本版只有静态壁纸，无视频文件。",
                        17, alpha = 0.85f,
                    )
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
                                firstRequester = if (tileIdx == 0) firstTileRequester else null,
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
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(5),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(list, key = { _, app -> app.packageName + "/" + app.className }) { _, app ->
                                AppGridTile(app = app, smooth = smooth, onClick = { onLaunchApp(app) })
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
                .clip(RoundedCornerShape(16.dp))
                .background(tile.color),
            contentAlignment = Alignment.Center,
        ) {
            TvText(tile.mark, 27, bold = true)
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
private fun AppGridTile(app: TvApp, smooth: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .onFocusChanged { focused = it.isFocused }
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
    content: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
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
        TvText(subtitle, 15, alpha = 0.8f, maxLines = 1)
    }
}
