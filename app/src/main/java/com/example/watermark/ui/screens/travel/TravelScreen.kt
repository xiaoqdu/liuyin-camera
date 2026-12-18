package com.example.watermark.ui.screens.travel

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavHostController
import com.example.watermark.domain.ExtraFields
import com.example.watermark.domain.LocationProvider
import com.example.watermark.domain.PlacedSticker
import com.example.watermark.domain.SceneSense
import com.example.watermark.domain.StickerPack
import com.example.watermark.domain.TravelFrameStyle
import com.example.watermark.domain.TravelLabels
import com.example.watermark.domain.TravelQuotes
import com.example.watermark.domain.drawTravelOverlay
import com.example.watermark.domain.privacySafePlace
import com.example.watermark.ui.theme.WmColor
import com.example.watermark.ui.components.WmIcon
import com.example.watermark.ui.components.WmIconView
import com.example.watermark.ui.components.GlassIconButton
import com.example.watermark.ui.screens.camera.ShutterButton
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.coroutines.resume

/**
 * 旅行相机：拍照或选一张图 → 挑一个外框 → 自动带出地点 → 推荐三条感悟 → 改一改 → 导出分享。
 *
 * 只做三件事，但每件都当主功能打磨：
 * 1) 外框不丑：六套预设，全部只吃画面边缘，不压主体；
 * 2) 文案不尬：按天气/季节/时段/场景打分推荐，可从三条里挑或自己改；
 * 3) 隐私不泄露：地点只到城市 · 街道/景区，经纬度默认关闭，分享前给检查清单。
 */
@Composable
fun TravelScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope2()

    var photo by remember { mutableStateOf<Bitmap?>(null) }
    // 底部相册格里的最近一张图（和工作相机的缩略图格同一个作用）
    var lastThumb by remember { mutableStateOf<Bitmap?>(null) }
    var style by remember { mutableStateOf(TravelFrameStyle.HEALING) }
    var frameEnabled by remember { mutableStateOf(true) }
    var overlayAlpha by remember { mutableStateOf(1f) }
    var quote by remember { mutableStateOf("") }
    var quoteOptions by remember { mutableStateOf(listOf<String>()) }
    var usedQuotes by remember { mutableStateOf(setOf<String>()) }
    // 用户手动改过文案后，就不再被自动推荐覆盖
    var quoteTouched by remember { mutableStateOf(false) }
    // 画面感知出来的场景标签（本地算，用来给文案加权）
    var sceneTags by remember { mutableStateOf(setOf<String>()) }
    // 真实检测到的人脸数（0 = 没脸），隐私检查的第一依据
    var faceCount by remember { mutableStateOf(0) }
    // 点「重新看图」时 +1，强制重算标签并重新配一句
    var rescene by remember { mutableStateOf(0) }

    // 分享比例：空 = 跟原图（不裁）；其余按目标比例裁切照片铺满
    var ratioKey by remember { mutableStateOf("") }
    val targetAspect: Float? = when (ratioKey) {
        "1:1" -> 1f
        "4:5" -> 4f / 5f
        "3:4" -> 3f / 4f
        "9:16" -> 9f / 16f
        else -> null
    }

    // AI 贴纸：一批贴纸用一个种子摆放，换种子＝换一批；同一张照片预览与导出共用这个种子
    var stickerSeed by remember { mutableStateOf(System.currentTimeMillis()) }
    var packReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { StickerPack.ensureLoaded(context) }
        packReady = true
    }

    var place by remember { mutableStateOf("") }
    var weatherText by remember { mutableStateOf<String?>(null) }
    var altitudeText by remember { mutableStateOf<String?>(null) }
    var coords by remember { mutableStateOf<String?>(null) }

    var showDate by remember { mutableStateOf(true) }
    var showPlace by remember { mutableStateOf(true) }
    var showWeather by remember { mutableStateOf(true) }
    var showAltitude by remember { mutableStateOf(false) }
    var showCoords by remember { mutableStateOf(false) }

    // 隐私检查：同一个画面确认过一次就不再反复拦，换图/换文案/改比例后重新检查
    var privacyOk by remember { mutableStateOf(false) }
    var privacyRisksShown by remember { mutableStateOf(listOf<String>()) }
    var pendingShare by remember { mutableStateOf(false) }
    LaunchedEffect(photo, quote, showPlace, showCoords, ratioKey) { privacyOk = false }

    val dateText = remember { SimpleDateFormat("yyyy.MM.dd · EEE", Locale.CHINA).format(Date()) }
    val labels = TravelLabels(
        place = place.ifBlank { null }, date = dateText, weather = weatherText,
        altitude = altitudeText, coords = coords,
        showDate = showDate, showPlace = showPlace, showWeather = showWeather,
        showAltitude = showAltitude, showCoords = showCoords
    )

    // 定位 + 天气：只跑一次，拿不到就留空（标签自己会隐藏，不会出现「未知位置」这种工程感文案）
    LaunchedEffect(Unit) {
        val fix = LocationProvider(context).getBestFix()
        if (fix != null) {
            place = privacySafePlace(fix.address).orEmpty()
            if (showAltitude) fix.altitude?.let { altitudeText = "海拔 ${it.toInt()} m" }
            coords = "${String.format(Locale.US, "%.3f", fix.latitude)}°N, ${String.format(Locale.US, "%.3f", fix.longitude)}°E"
            val w = runCatching {
                com.example.watermark.domain.WeatherProvider.fetch(fix.latitude, fix.longitude)
            }.getOrNull()
            if (w?.text != null) {
                weatherText = buildString {
                    append(w.text)
                    w.temperature?.let { append(" $it℃") }
                }
            }
        }
    }

    // 照片一变（或用户点「重新看图」）就重新「看一眼」这张图，读出场景标签
    LaunchedEffect(photo, rescene) {
        val p = photo
        if (p == null) {
            sceneTags = emptySet()
            return@LaunchedEffect
        }
        sceneTags = withContext(Dispatchers.Default) { SceneSense.of(p) }
    }

    // 人脸检测：照片一变就跑一次真正的找脸，隐私检查用它，不靠肤色猜
    LaunchedEffect(photo) {
        val p = photo
        faceCount = if (p == null) 0
        else withContext(Dispatchers.Default) { com.example.watermark.domain.FaceScan.count(p) }
    }

    // 地点 / 天气 / 画面场景任一变化，都重算三条候选；用户没手动改过就自动换一句没出现过的
    LaunchedEffect(sceneTags, weatherText, place, rescene) {
        val cal = Calendar.getInstance()
        quoteOptions = TravelQuotes.recommend(
            place = place.ifBlank { null },
            weather = weatherText,
            month = cal.get(Calendar.MONTH) + 1,
            hour = cal.get(Calendar.HOUR_OF_DAY),
            count = 3,
            sceneTags = sceneTags
        )
        if (!quoteTouched) {
            val pool = quoteOptions.filter { it != quote }   // 不和当前这句重复
            quote = pool.firstOrNull { !usedQuotes.contains(it) }
                ?: pool.firstOrNull()
                ?: quote
            usedQuotes = usedQuotes + quote
        }
    }

    // 相册选图
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bmp = runCatching {
                    val ori = runCatching {
                        context.contentResolver.openInputStream(uri)?.use {
                            android.media.ExifInterface(it)
                                .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)
                        } ?: 1
                    }.getOrDefault(1)
                    decodeScaled({ context.contentResolver.openInputStream(uri) })?.let { rotateByExif(it, ori) }
                }.getOrNull()
                if (bmp != null) scope.launch {
                    lastThumb = bmp
                    photo = bmp
                }
            }
        }
    }

    // AI 贴纸只在选中该外框时才算，其它外框不背这个开销
    val stickers: List<PlacedSticker> = remember(stickerSeed, style, photo, packReady) {
        val p = photo
        if (p == null || style != TravelFrameStyle.AI_STICKERS) emptyList()
        else StickerPack.compose(p.width.toFloat() / p.height.toFloat(), style, stickerSeed)
    }

    // 导出动作：预览和成片用同一套像素，分享比例也带进去
    val doExport: (Boolean) -> Unit = { share ->
        val bmp = photo
        if (bmp != null) {
            val out = renderTravelBitmap(
                bmp, style, labels, quote, frameEnabled, overlayAlpha, stickers, targetAspect
            )
            if (share) shareTravel(context, out, quote, place.ifBlank { null }) else saveTravel(context, out)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(WmColor.Ink)) {
        // 底部要给浮岛导航让位（48dp 岛 + 14dp 悬浮 + 间隙），否则快门和导出按钮被盖住
        val dockSpace = 74.dp
        Column(Modifier.fillMaxSize().padding(bottom = dockSpace)) {
            // 顶栏
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 44.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color(0x1AFFFFFF))
                        .clickable { navController.popBackStack() },
                    contentAlignment = Alignment.Center
                ) { Text("‹", color = WmColor.TextPrimary, fontSize = 24.sp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("旅行相机", color = WmColor.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "可爱外框 · 一句感悟 · 地点只到街道",
                        color = WmColor.TextSecondary, fontSize = 11.sp
                    )
                }
                if (photo != null) {
                    Text(
                        "重选",
                        color = WmColor.Amber,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                photo = null
                                quote = ""
                                quoteTouched = false
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // 工具条：所有设置都在预览图上方，一条横向可滑的胶囊条 + 一行感悟
            if (photo != null) {
                TravelToolbar(
                    style = style,
                    onStyle = { style = it },
                    frameEnabled = frameEnabled,
                    onFrameEnabled = { frameEnabled = it },
                    alpha = overlayAlpha,
                    onAlpha = { overlayAlpha = it },
                    quote = quote,
                    onQuote = {
                        quote = it
                        quoteTouched = true
                        usedQuotes = usedQuotes + it
                    },
                    options = quoteOptions,
                    sceneHint = SceneSense.hint(sceneTags),
                    onRescene = {
                        quoteTouched = false
                        rescene++
                        stickerSeed = System.currentTimeMillis()
                    },
                    onShuffle = {
                        quote = TravelQuotes.nextOne(place.ifBlank { null }, weatherText, Calendar.getInstance().get(Calendar.MONTH) + 1,
                            Calendar.getInstance().get(Calendar.HOUR_OF_DAY), usedQuotes, sceneTags)
                        quoteTouched = true
                        usedQuotes = usedQuotes + quote
                    },
                    showDate = showDate, onShowDate = { showDate = it },
                    showPlace = showPlace, onShowPlace = { showPlace = it },
                    showWeather = showWeather, onShowWeather = { showWeather = it },
                    showAltitude = showAltitude, onShowAltitude = { showAltitude = it },
                    showCoords = showCoords, onShowCoords = { showCoords = it },
                    place = place,
                    onPlace = { place = it },
                    ratioKey = ratioKey,
                    onRatio = { ratioKey = it },
                    onStickerShuffle = { stickerSeed = System.currentTimeMillis() }
                )
            }

            // 画面区
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val current = photo
                if (current == null) {
                    CameraStage(
                        modifier = Modifier.fillMaxSize(),
                        thumb = lastThumb,
                        onCaptured = {
                            lastThumb = it
                            photo = it
                        },
                        onPick = {
                            pickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    )
                } else {
                    TravelCanvas(
                        photo = current,
                        style = style,
                        labels = labels,
                        quote = quote,
                        frameEnabled = frameEnabled,
                        overlayAlpha = overlayAlpha,
                        stickers = stickers,
                        targetAspect = targetAspect,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    )
                }
            }

            // 底部只留两个动作按钮，设置全在上面的工具条里
            if (photo != null) {
                val onExport: (Boolean) -> Unit = { share ->
                    // 先过一遍隐私检查：有风险就先弹窗，用户确认了再导出
                    val risks = privacyRisks(place, showPlace, showCoords, coords, sceneTags, faceCount)
                    if (risks.isNotEmpty() && !privacyOk) {
                        pendingShare = share
                        privacyRisksShown = risks
                    } else {
                        doExport(share)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        Modifier.weight(1f).height(46.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x1FFFFFFF))
                            .clickable { onExport(false) },
                        contentAlignment = Alignment.Center
                    ) { Text("存到相册", color = WmColor.TextPrimary, fontSize = 14.sp) }
                    Box(
                        Modifier.weight(1.4f).height(46.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(WmColor.Amber)
                            .clickable { onExport(true) },
                        contentAlignment = Alignment.Center
                    ) { Text("分享出去", color = Color(0xFF1B1B1F), fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    // 隐私检查弹窗：只在真的有可能泄露时才拦一下
    if (privacyRisksShown.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { privacyRisksShown = emptyList() },
            containerColor = Color(0xFF1E1E24),
            title = { Text("分享前看一眼", color = WmColor.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("这张图上可能有：", color = WmColor.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    privacyRisksShown.forEach {
                        Text("· $it", color = WmColor.TextPrimary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("确认没问题就继续，也可以回去改掉再发。", color = WmColor.TextSecondary, fontSize = 11.sp)
                }
            },
            confirmButton = {
                Text(
                    "继续",
                    color = WmColor.Amber,
                    fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp))
                        .clickable {
                            privacyRisksShown = emptyList()
                            privacyOk = true
                            doExport(pendingShare)
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            },
            dismissButton = {
                Text(
                    "回去改",
                    color = WmColor.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp))
                        .clickable { privacyRisksShown = emptyList() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        )
    }
}

/** 分享前的隐私清单：命中哪条就提示哪条，没命中不打扰。 */
private fun privacyRisks(
    place: String,
    showPlace: Boolean,
    showCoords: Boolean,
    coords: String?,
    sceneTags: Set<String>,
    faceCount: Int = 0
): List<String> {
    val risks = mutableListOf<String>()
    if (showCoords && !coords.isNullOrBlank()) risks += "精确经纬度（能定位到具体位置）"
    if (showPlace) {
        // 门牌号 / 酒店这类信息比景区名敏感得多
        if (Regex("\\d+\\s*(号|栋|幢|楼|室|层)").containsMatchIn(place)) risks += "门牌或楼栋号：$place"
        if (listOf("酒店", "宾馆", "民宿", "公寓", "小区", "宿舍", "客栈", "旅馆").any { place.contains(it) })
            risks += "住宿类地点：$place"
    }
    // 人脸以真实检测为准（FaceScan），肤色标签只作为兜底
    if (faceCount > 0) {
        risks += if (faceCount == 1) "画面里有人脸（可能是同行的人）"
        else "画面里有 $faceCount 张人脸（可能是同行的人）"
    } else if (sceneTags.contains("人像")) {
        risks += "画面里可能有人脸（可能是同行的人）"
    }
    return risks
}

/** 相册选图 + 拍照。拍照走 CameraX，比例固定 3:4（分享最稳的竖构图）。 */
@Composable
private fun CameraStage(
    modifier: Modifier = Modifier,
    thumb: Bitmap? = null,
    onCaptured: (Bitmap) -> Unit,
    onPick: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var ready by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    // 镜头反转：朋友合拍、自拍打卡都要用到，默认后置
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    val previewViewRef = remember { mutableStateOf<PreviewView?>(null) }

    // 真机上偶发「绑定成功但画面全黑」，靠重试 + 重新挂一次 SurfaceProvider 自愈
    var attempt by remember { mutableStateOf(0) }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
        }
    }

    LaunchedEffect(attempt, lensFacing) {
        // 等 PreviewView 挂上再绑，否则 surfaceProvider 为空会一直黑屏
        val previewView = snapshotFlow { previewViewRef.value }.filterNotNull().first()
        // 还必须等它真的显示在窗口上：切 tab 时视图是后挂的，Surface 建在「没显示的视图」上，
        // 相机照样出帧（logcat 一直 returnBuffer），屏幕却是黑的
        kotlinx.coroutines.withTimeoutOrNull(2500) {
            snapshotFlow {
                previewView.isAttachedToWindow && previewView.isShown &&
                    previewView.width > 0 && previewView.height > 0
            }.first { it }
        }
        if (attempt > 0) kotlinx.coroutines.delay(700)
        ready = false
        errorText = null
        try {
            val provider = withContext(Dispatchers.IO) {
                ProcessCameraProvider.getInstance(context).get()
            }
            val sensorRatio = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                .setAspectRatioStrategy(
                    androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                )
                .build()
            // 竖屏拍出来必须是竖的：不设 targetRotation 的话，默认按传感器 0° 出片，成片会躺倒
            val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
            val preview = Preview.Builder()
                .setResolutionSelector(sensorRatio)
                .setTargetRotation(rotation)
                .build()
            val capture = ImageCapture.Builder()
                .setResolutionSelector(sensorRatio)
                .setTargetRotation(rotation)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.Builder().requireLensFacing(lensFacing).build(),
                preview,
                capture
            )
            preview.setSurfaceProvider(previewView.surfaceProvider)
            imageCapture = capture
            ready = true
            // 部分机型首帧不出图：挂上等一拍，再换一次 provider，逼它重新出画面
            kotlinx.coroutines.delay(900)
            if (attempt < 2) {
                preview.setSurfaceProvider(null)
                kotlinx.coroutines.delay(120)
                preview.setSurfaceProvider(previewView.surfaceProvider)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorText = "相机不可用：${e.message}"
            ready = false
            if (attempt < 2) {
                kotlinx.coroutines.delay(600)
                attempt += 1
            }
        }
    }

    Column(modifier) {
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FIT_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef.value = this
                    }
                },
                modifier = Modifier.fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF111114))
            )
            if (!ready) {
                Text(
                    errorText ?: "相机准备中…",
                    color = WmColor.TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
        }
        // 底部按钮行：和工作相机逐像素对齐——左侧 54dp 相册格、中间快门（94dp）、右侧 54dp 翻转列
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp)
                // 底部再留 51dp：让快门/相册/翻转的纵向位置和工作相机逐像素对齐（实测差 171px @3.375）
                .padding(bottom = 51.dp)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 相册：跟工作相机同一个尺寸/圆角/描边/label，中心点自然一致
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF23282F))
                    .border(1.5.dp, Color(0x80FFFFFF), RoundedCornerShape(12.dp))
                    .clickable { onPick() },
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = "相册",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    WmIconView(WmIcon.Gallery, tint = WmColor.TextSecondary, size = 22.dp)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(15.dp)
                        .background(Color(0x8C000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("相册", color = Color(0xFFDDE2E9), fontSize = 9.sp)
                }
            }

            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                ShutterButton(
                    enabled = ready,
                    onClick = {
                        val ic = imageCapture ?: return@ShutterButton
                        takeTravelPhoto(context, ic) { bmp -> if (bmp != null) onCaptured(bmp) }
                    }
                )
            }

            // 镜头反转：跟工作相机的「翻转」同款同位置（快门右侧 54dp 列，46dp 玻璃圆钮 + 小字）
            Column(
                modifier = Modifier.width(54.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GlassIconButton(
                    icon = WmIcon.Flip,
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                            CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                    },
                    size = 46.dp
                )
                Text(
                    text = "翻转",
                    color = WmColor.TextSecondary,
                    fontSize = 10.sp,
                    letterSpacing = 0.4.sp,
                    modifier = Modifier.padding(top = 7.dp)
                )
            }
        }
    }
}

/** 图片 + 外框：直接用同一个绘制函数画在 AndroidView 上，跟导出同一套像素。 */
@Composable
private fun TravelCanvas(
    photo: Bitmap,
    style: TravelFrameStyle,
    labels: TravelLabels,
    quote: String,
    frameEnabled: Boolean,
    overlayAlpha: Float,
    stickers: List<PlacedSticker>,
    targetAspect: Float? = null,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // 画布比例由 travelOutputHeight 决定：宽度满、照片按原图比例（或按选定分享比例裁切）、下方是相纸带
        val photoAspect = photo.width.toFloat() / photo.height.toFloat()
        val canvasAspect = 1080f / com.example.watermark.domain.travelOutputHeight(1080, photoAspect, style, targetAspect)
        val maxW = maxWidth
        val maxH = maxHeight - 8.dp
        var w = maxW
        var h = w / canvasAspect
        if (h > maxH) {
            h = maxH
            w = h * canvasAspect
        }

        // 预览走「离屏渲染成 Bitmap 再显示」：外框底色是半透明的（浓度可调），
        // 用 View 直绘会残留上一帧像素，换图/换文案后旧文字会透在新画布下面（重影）。
        // 离屏渲染同时也保证预览和导出是同一套像素，彻底没有偏差。
        var rendered by remember { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(photo, style, labels, quote, frameEnabled, overlayAlpha, stickers, targetAspect) {
            rendered = withContext(Dispatchers.Default) {
                renderTravelBitmap(
                    photo = photo, style = style, labels = labels, quote = quote,
                    frameEnabled = frameEnabled, alpha = overlayAlpha,
                    stickers = stickers, targetAspect = targetAspect, maxWidth = 1080
                )
            }
        }
        val shown = rendered
        if (shown != null) {
            Image(
                bitmap = shown.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(w, h).clip(RoundedCornerShape(20.dp))
            )
        } else {
            Box(Modifier.size(w, h).clip(RoundedCornerShape(20.dp)).background(Color(0xFF141418)))
        }
    }
}

/** 预览图上方的工具条：一排图标按钮，点哪个弹哪个设置窗口，改完关掉回来看效果。 */
@Composable
private fun TravelToolbar(
    style: TravelFrameStyle,
    onStyle: (TravelFrameStyle) -> Unit,
    frameEnabled: Boolean,
    onFrameEnabled: (Boolean) -> Unit,
    alpha: Float,
    onAlpha: (Float) -> Unit,
    quote: String,
    onQuote: (String) -> Unit,
    options: List<String>,
    sceneHint: String?,
    onRescene: () -> Unit,
    onShuffle: () -> Unit,
    showDate: Boolean, onShowDate: (Boolean) -> Unit,
    showPlace: Boolean, onShowPlace: (Boolean) -> Unit,
    showWeather: Boolean, onShowWeather: (Boolean) -> Unit,
    showAltitude: Boolean, onShowAltitude: (Boolean) -> Unit,
    showCoords: Boolean, onShowCoords: (Boolean) -> Unit,
    place: String,
    onPlace: (String) -> Unit,
    ratioKey: String,
    onRatio: (String) -> Unit,
    onStickerShuffle: () -> Unit
) {
    var sheet by remember { mutableStateOf("") }
    var draftQuote by remember { mutableStateOf("") }
    var draftPlace by remember { mutableStateOf("") }

    Row(
        Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ToolIconButton("🖼", "外框", active = frameEnabled || sheet == "frame") {
            sheet = if (sheet == "frame") "" else "frame"
        }
        // 风格和比例：点一下就在图标下面浮出一条细长的选项条，选完立刻回到预览
        ToolIconButton(
            frameEmoji(style),
            if (sheet == "style") "收起" else "风格",
            active = sheet == "style"
        ) { sheet = if (sheet == "style") "" else "style" }
        ToolIconButton(
            "📐",
            if (sheet == "ratio") "收起" else if (ratioKey.isBlank()) "比例" else ratioKey,
            active = sheet == "ratio"
        ) { sheet = if (sheet == "ratio") "" else "ratio" }
        ToolIconButton("💬", "文案") { draftQuote = quote; sheet = "quote" }
        ToolIconButton("📍", "地点", active = showPlace) { draftPlace = place; sheet = "place" }
        ToolIconButton("🏷", "标签", active = sheet == "labels") {
            sheet = if (sheet == "labels") "" else "labels"
        }
    }

    // 风格浮条：紧贴图标下面浮出，点哪套预览立刻变，条不消失，方便连着比
    if (sheet == "style") {
        ToolStrip {
            TravelFrameStyle.values().forEach { item ->
                ToolFramePill(item, item == style) { onStyle(item) }
            }
            if (style == TravelFrameStyle.AI_STICKERS) {
                ToolPill("🎀 换一批") { onStickerShuffle() }
            }
        }
    }

    // 比例浮条
    if (sheet == "ratio") {
        ToolStrip {
            listOf("" to "原图", "3:4" to "3:4", "4:5" to "4:5", "1:1" to "1:1", "9:16" to "9:16")
                .forEach { (key, label) ->
                    ToolPill(label, active = ratioKey == key) { onRatio(key) }
                }
        }
    }

    // 外框：开 / 关 + 浓度
    if (sheet == "frame") {
        ToolSheet("外框", onClose = { sheet = "" }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolPill("开着", active = frameEnabled) { onFrameEnabled(true) }
                ToolPill("关掉", active = !frameEnabled) { onFrameEnabled(false) }
            }
            Spacer(Modifier.height(14.dp))
            Text("浓度", color = WmColor.TextSecondary, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1f to "100%", 0.85f to "85%", 0.7f to "70%").forEach { (value, label) ->
                    ToolPill(label, active = kotlinAbs(alpha - value) < 0.03f) { onAlpha(value) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "浓度越低，外框和贴纸越淡，人脸和主体更清楚。",
                color = WmColor.TextTertiary, fontSize = 10.5.sp
            )
        }
    }

    // 感悟文案：三条候选 + 换一句 + 自己写
    if (sheet == "quote") {
        ToolSheet(if (sceneHint != null) "感悟 · $sceneHint" else "感悟", onClose = { sheet = "" }) {
            options.forEach { option ->
                ToolPill(option, active = option == quote, maxWidth = 999.dp) {
                    onQuote(option)
                    sheet = ""
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolPill("🔀 换一句") { onShuffle() }
                ToolPill("🔄 重新看图") { onRescene(); sheet = "" }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x14FFFFFF))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                BasicTextField(
                    value = draftQuote,
                    onValueChange = { if (it.length <= 24) draftQuote = it },
                    textStyle = TextStyle(color = WmColor.TextPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(WmColor.Amber),
                    modifier = Modifier.fillMaxWidth()
                )
                if (draftQuote.isBlank()) {
                    Text("写一句自己的，最多 24 字", color = WmColor.TextTertiary, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "还能写 ${(24 - draftQuote.length).coerceAtLeast(0)} 字",
                    color = WmColor.TextTertiary, fontSize = 10.sp,
                    modifier = Modifier.weight(1f)
                )
                ToolPill("用这句", active = true) {
                    onQuote(draftQuote)
                    sheet = ""
                }
            }
        }
    }

    // 地点：只到城市 · 街道 / 景区
    if (sheet == "place") {
        ToolSheet("地点", onClose = { sheet = "" }) {
            Box(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x14FFFFFF))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                BasicTextField(
                    value = draftPlace,
                    onValueChange = { if (it.length <= 20) draftPlace = it },
                    textStyle = TextStyle(color = WmColor.TextPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(WmColor.Amber),
                    modifier = Modifier.fillMaxWidth()
                )
                if (draftPlace.isBlank()) {
                    Text("城市 · 街道 / 景区名", color = WmColor.TextTertiary, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolPill("显示地点", active = showPlace) { onShowPlace(!showPlace) }
                ToolPill("用这个地点", active = true) {
                    onPlace(draftPlace)
                    sheet = ""
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "只写到城市 · 街道或景区，别写门牌号和酒店名。",
                color = WmColor.TextTertiary, fontSize = 10.5.sp
            )
        }
    }

    // 小标签开关：日期 / 天气 / 海拔 / 经纬度
    if (sheet == "labels") {
        ToolSheet("小标签", onClose = { sheet = "" }) {
            ToolToggleRow("日期", showDate) { onShowDate(it) }
            ToolToggleRow("天气", showWeather) { onShowWeather(it) }
            ToolToggleRow("海拔", showAltitude) { onShowAltitude(it) }
            ToolToggleRow("经纬度", showCoords) { onShowCoords(it) }
            Spacer(Modifier.height(8.dp))
            Text(
                "经纬度和海拔越精确越容易定位到你，分享前建议关掉。",
                color = WmColor.TextTertiary, fontSize = 10.5.sp
            )
        }
    }
}

/** 工具条上的图标按钮：42dp 圆角方块 + 一行小字。 */
@Composable
private fun ToolIconButton(emoji: String, label: String, active: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.width(49.dp).clip(RoundedCornerShape(16.dp)).clickable { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (active) Color(0x33FFB43A) else Color(0x14FFFFFF))
                .border(1.dp, if (active) WmColor.Amber else Color(0x1AFFFFFF), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) { Text(emoji, fontSize = 17.sp) }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = if (active) WmColor.Amber else WmColor.TextSecondary,
            fontSize = 9.5.sp,
            maxLines = 1
        )
    }
}

/** 图标按钮下面浮出来的细长选项条。 */
@Composable
private fun ToolStrip(content: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1C1C22))
                .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(16.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/** 浮条里的风格胶囊：emoji + 名字。 */
@Composable
private fun ToolFramePill(item: TravelFrameStyle, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(item.bg))
            .border(1.5.dp, if (selected) WmColor.Amber else Color(item.border), RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "${frameEmoji(item)} ${item.title}",
            // 每套风格自带底色和正文色，浅底配深字才读得清
            color = if (selected) WmColor.Amber else Color(item.text),
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

/** 设置弹窗：标题 + 完成，内容各自往里塞。 */
@Composable
private fun ToolSheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF1C1C22))
                .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(22.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = WmColor.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "完成",
                    color = WmColor.Amber,
                    fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp))
                        .clickable { onClose() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** 弹窗里的一行开关。 */
@Composable
private fun ToolToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = WmColor.TextPrimary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        ToolPill("开", active = on) { if (!on) onChange(true) }
        Spacer(Modifier.width(6.dp))
        ToolPill("关", active = !on) { if (on) onChange(false) }
    }
}

/** 弹窗里的胶囊选项。 */
@Composable
private fun ToolPill(
    text: String,
    active: Boolean = false,
    maxWidth: androidx.compose.ui.unit.Dp = 300.dp,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .heightIn(min = 32.dp)
            .widthIn(max = maxWidth)
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) Color(0x33FFB43A) else Color(0x14FFFFFF))
            .border(1.dp, if (active) WmColor.Amber else Color(0x1AFFFFFF), RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (active) WmColor.Amber else WmColor.TextPrimary,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

private fun frameEmoji(item: TravelFrameStyle): String = when (item) {
    TravelFrameStyle.HEALING -> "🌸"
    TravelFrameStyle.JOURNAL -> "📎"
    TravelFrameStyle.FILM -> "🎞"
    TravelFrameStyle.FESTIVE -> "✨"
    TravelFrameStyle.CITY -> "🌆"
    TravelFrameStyle.NATURE -> "🌿"
    TravelFrameStyle.CUTE_CAT -> "🐱"
    TravelFrameStyle.CUTE_BEAR -> "🐻"
    TravelFrameStyle.LANDMARK -> "🏯"
    TravelFrameStyle.AI_STICKERS -> "🎀"
}

@Composable
private fun FrameChip(item: TravelFrameStyle, selected: Boolean, onClick: () -> Unit) {
    val emoji = when (item) {
        TravelFrameStyle.HEALING -> "🌸"
        TravelFrameStyle.JOURNAL -> "📎"
        TravelFrameStyle.FILM -> "🎞"
        TravelFrameStyle.FESTIVE -> "✨"
        TravelFrameStyle.CITY -> "🌆"
        TravelFrameStyle.NATURE -> "🌿"
        TravelFrameStyle.CUTE_CAT -> "🐱"
        TravelFrameStyle.CUTE_BEAR -> "🐻"
        TravelFrameStyle.LANDMARK -> "🏯"
        TravelFrameStyle.AI_STICKERS -> "🎀"
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(item.bg))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) WmColor.Amber else Color(item.border),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 26.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(item.title, color = if (selected) WmColor.Amber else WmColor.TextSecondary, fontSize = 10.sp)
    }
}

@Composable
private fun TagToggle(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (on) Color(0x33FFB43A) else Color(0x14FFFFFF))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text, color = if (on) WmColor.Amber else WmColor.TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun SmallSwitch(checked: Boolean, onChecked: (Boolean) -> Unit) {
    Box(
        Modifier.width(42.dp).height(24.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (checked) WmColor.Amber else Color(0x33FFFFFF))
            .clickable { onChecked(!checked) }
    ) {
        Box(
            Modifier.padding(3.dp).size(18.dp).clip(CircleShape)
                .background(if (checked) Color(0xFF1B1B1F) else Color(0xCCFFFFFF))
                .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
        )
    }
}

@Composable
private fun PillButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0x1FFFFFFF))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(text, color = WmColor.TextPrimary, fontSize = 13.sp)
    }
}

// ---------------- 导出 / 分享 ----------------

/** 预览与导出同一套绘制：先画到 Bitmap，宽高与预览框一致。 */
private fun renderTravelBitmap(
    photo: Bitmap,
    style: TravelFrameStyle,
    labels: TravelLabels,
    quote: String,
    frameEnabled: Boolean,
    alpha: Float,
    stickers: List<PlacedSticker>,
    targetAspect: Float? = null,
    maxWidth: Int = 1440
): Bitmap {
    // 输出宽度压到 1440（预览用 1080），高度按同一个外框公式算，预览和成片尺寸永远对得上
    val maxW = maxWidth.toFloat()
    val scale = minOf(1f, maxW / photo.width)
    val outW = (photo.width * scale).toInt().coerceAtLeast(1)
    val outH = com.example.watermark.domain.travelOutputHeight(
        outW,
        photo.width.toFloat() / photo.height.toFloat(),
        style,
        targetAspect
    )
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(photo, outW, (photo.height * scale).toInt(), true) else photo
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    drawTravelOverlay(
        canvas = Canvas(out),
        width = outW,
        height = outH,
        photo = scaled,
        style = style,
        labels = labels,
        quote = quote,
        frameEnabled = frameEnabled,
        overlayAlpha = alpha,
        stickers = stickers,
        targetAspect = targetAspect
    )
    return out
}

private fun saveTravel(context: Context, bitmap: Bitmap) {
    val name = "travel_${System.currentTimeMillis()}.jpg"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/留印相机")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    uri?.let {
        context.contentResolver.openOutputStream(it)?.use { os ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 94, os)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(it, values, null, null)
        }
    }
    android.widget.Toast.makeText(context, "已存到相册", android.widget.Toast.LENGTH_SHORT).show()
}

/** 分享：先落一份到 cache/share，再用 FileProvider 给出 content:// 交给系统分享面板（朋友圈 / 小红书 / 抖音都在里面）。 */
private fun shareTravel(context: Context, bitmap: Bitmap, quote: String, place: String?) {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "liuyin_travel_${System.currentTimeMillis()}.jpg")
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    val text = buildString {
        if (quote.isNotBlank()) append(quote)
        if (!place.isNullOrBlank()) {
            if (isNotEmpty()) append(" · ")
            append(place)
        }
        if (isNotEmpty()) append("\n")
        append("#留印相机")
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享到"))
}

/** 拍照：固定 3:4，解码后交给编辑页。 */
private fun takeTravelPhoto(context: Context, imageCapture: ImageCapture, onDone: (Bitmap?) -> Unit) {
    val file = File(context.cacheDir, "travel_${System.currentTimeMillis()}.jpg")
    val options = ImageCapture.OutputFileOptions.Builder(file).build()
    val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    imageCapture.takePicture(
        options,
        executor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val ori = runCatching {
                    android.media.ExifInterface(file.absolutePath)
                        .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)
                }.getOrDefault(1)
                val bmp = runCatching {
                    decodeScaled({ java.io.FileInputStream(file) })?.let { rotateByExif(it, ori) }
                }.getOrNull()
                file.delete()
                android.os.Handler(android.os.Looper.getMainLooper()).post { onDone(bmp) }
                executor.shutdown()
            }

            override fun onError(exception: androidx.camera.core.ImageCaptureException) {
                file.delete()
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    android.widget.Toast.makeText(context, "拍照失败：${exception.message}", android.widget.Toast.LENGTH_SHORT).show()
                    onDone(null)
                }
                executor.shutdown()
            }
        }
    )
}

/** 只在旅游页用的小作用域，避免和外层 rememberCoroutineScope 冲突。 */
@Composable
private fun rememberCoroutineScope2() = androidx.compose.runtime.rememberCoroutineScope()

/** 按最长边采样解码，避免 12MP 原图直接把预览拖卡。 */
private fun decodeScaled(open: () -> java.io.InputStream?, maxSide: Int = 2400): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { open()?.use { BitmapFactory.decodeStream(it, null, bounds) } }
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longest > 0 && longest / (sample * 2) >= maxSide) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return runCatching { open()?.use { BitmapFactory.decodeStream(it, null, opts) } }.getOrNull()
}

/** JPEG 的 EXIF 方向：BitmapFactory 不解它，这里自己转正，否则竖拍成片会躺倒。 */
private fun rotateByExif(src: Bitmap, orientation: Int): Bitmap {
    val matrix = android.graphics.Matrix()
    when (orientation) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return src
    }
    return runCatching {
        Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }.getOrDefault(src)
}

private fun kotlinAbs(v: Float): Float = if (v < 0f) -v else v
