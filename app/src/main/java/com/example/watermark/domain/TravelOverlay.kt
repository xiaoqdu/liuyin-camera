package com.example.watermark.domain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface

/**
 * 旅行相机的「可爱外框 + 感悟 + 轻量标签」绘制器。
 *
 * 预览（AndroidView）与导出（Bitmap）共用同一个 [drawTravelOverlay]，
 * 所以框里看到的排版和最后导出的图是同一套像素，不会出现两套排版对不上的问题。
 *
 * 设计约束：
 * 1. 外框只吃画面的边缘 4%~8%，不侵占主体；
 * 2. 文案单侧贴底、最多两行，不压人脸（人脸一般在画面上半部）；
 * 3. 地点只到「城市 · 街道/景区」级别，绝不出门牌号。
 */
enum class TravelFrameStyle(
    val id: String,
    val title: String,
    val category: String,
    val bg: Int,
    val border: Int,
    val accent: Int,
    val text: Int,
    val sticker: StickerKind,
    /** 上下留边比例（胶片风上下更宽）。 */
    val insetY: Float,
    val insetX: Float,
    val radiusRatio: Float,
    /** 照片下方「相纸留白带」的高度（相对画布宽）。感悟与日期都放这里，不压画面。 */
    val bandRatio: Float
) {
    HEALING(
        "healing", "治愈系", "治愈",
        0xFFFFF7F0.toInt(), 0xFFFFD9C2.toInt(), 0xFFF2A65A.toInt(), 0xFF5B4A3F.toInt(),
        StickerKind.PETAL, 0.045f, 0.045f, 0.045f, 0.25f
    ),
    JOURNAL(
        "journal", "手账风", "手账",
        0xFFFBF6EC.toInt(), 0xFFD9C7A7.toInt(), 0xFFC98B5E.toInt(), 0xFF4A3F33.toInt(),
        StickerKind.TAPE, 0.05f, 0.045f, 0.02f, 0.26f
    ),
    FILM(
        "film", "胶片风", "胶片",
        0xFF141414.toInt(), 0xFF2A2A2A.toInt(), 0xFFFFB43A.toInt(), 0xFFF5F5F5.toInt(),
        StickerKind.FILM, 0.085f, 0.035f, 0f, 0.22f
    ),
    FESTIVE(
        "festive", "节庆限定", "节庆",
        0xFFC8321E.toInt(), 0xFFF2C14E.toInt(), 0xFFF2C14E.toInt(), 0xFFFFF6E6.toInt(),
        StickerKind.STAR, 0.05f, 0.045f, 0.03f, 0.245f
    ),
    CITY(
        "city", "城市地标", "城市",
        0xFF12233A.toInt(), 0xFF2E4A6B.toInt(), 0xFF7FD1E8.toInt(), 0xFFEAF2F8.toInt(),
        StickerKind.LINE, 0.055f, 0.045f, 0.015f, 0.235f
    ),
    NATURE(
        "nature", "自然户外", "自然",
        0xFF1F3D2B.toInt(), 0xFF3C6B4D.toInt(), 0xFFA8D5A2.toInt(), 0xFFF0F5EC.toInt(),
        StickerKind.LEAF, 0.05f, 0.045f, 0.05f, 0.235f
    ),

    /** 萌宠：一只卡通小猫趴在照片上边框，前爪搭进画面，尾巴垂在栏外。 */
    CUTE_CAT(
        "cute_cat", "萌宠", "可爱",
        0xFFFFF4F7.toInt(), 0xFFF2C4D4.toInt(), 0xFFE2799A.toInt(), 0xFF6B4A52.toInt(),
        StickerKind.CUTE_CAT, 0.085f, 0.05f, 0.055f, 0.26f
    ),

    /** 小熊：同款「趴边框」构图，换成暖棕小熊，适合户外 / 亲子。 */
    CUTE_BEAR(
        "cute_bear", "小熊", "可爱",
        0xFFFFF6E9.toInt(), 0xFFE7C79B.toInt(), 0xFFC98B5E.toInt(), 0xFF5B4632.toInt(),
        StickerKind.CUTE_BEAR, 0.085f, 0.05f, 0.055f, 0.26f
    ),

    /** 地标萌绘：按地点自动画当地地标卡通剪影（西湖→雷峰塔、上海→东方明珠…），贴在左下角。 */
    LANDMARK(
        "landmark", "地标萌绘", "地标",
        0xFFF3F8FC.toInt(), 0xFFB9D6EA.toInt(), 0xFF3F7FA8.toInt(), 0xFF2E4453.toInt(),
        StickerKind.LANDMARK, 0.05f, 0.045f, 0.05f, 0.245f
    ),

    /** AI 贴纸：本地那批 AI 画的透明底贴纸，按种子随机摆 2~3 张，每次都不一样。 */
    AI_STICKERS(
        "ai_stickers", "AI 贴纸", "AI",
        0xFFFFFDF9.toInt(), 0xFFEADFCF.toInt(), 0xFFE8A33D.toInt(), 0xFF4A3F35.toInt(),
        StickerKind.AI_STICKER, 0.06f, 0.045f, 0.05f, 0.26f
    );

    companion object {
        fun of(id: String?): TravelFrameStyle = values().firstOrNull { it.id == id } ?: HEALING
    }
}

enum class StickerKind { PETAL, JOURNAL_NONE, TAPE, FILM, STAR, LINE, LEAF, CUTE_CAT, CUTE_BEAR, LANDMARK, AI_STICKER }

/** 按地点关键词挑一个地标，画成卡通剪影。认不出来就用通用小山，不会硬塞错地标。 */
enum class LandmarkKind { LEIFENG_PAGODA, PEARL_TOWER, CANTON_TOWER, TIANANMEN, BIG_GOOSE, PANDA, KARST, SKYSCRAPER, HILL }

fun landmarkFor(place: String?): LandmarkKind {
    val p = place.orEmpty()
    return when {
        listOf("西湖", "杭州", "雷峰", "灵隐", "断桥", "苏堤").any { p.contains(it) } -> LandmarkKind.LEIFENG_PAGODA
        listOf("上海", "东方明珠", "外滩", "陆家嘴", "黄浦").any { p.contains(it) } -> LandmarkKind.PEARL_TOWER
        listOf("广州", "小蛮腰", "珠江", "天河").any { p.contains(it) } -> LandmarkKind.CANTON_TOWER
        listOf("北京", "天安门", "故宫", "长安街").any { p.contains(it) } -> LandmarkKind.TIANANMEN
        listOf("西安", "大雁塔", "兵马俑", "城墙").any { p.contains(it) } -> LandmarkKind.BIG_GOOSE
        listOf("成都", "熊猫", "宽窄", "锦里").any { p.contains(it) } -> LandmarkKind.PANDA
        listOf("桂林", "阳朔", "漓江", "喀斯特").any { p.contains(it) } -> LandmarkKind.KARST
        listOf("深圳", "平安", "福田", "南山", "前海").any { p.contains(it) } -> LandmarkKind.SKYSCRAPER
        else -> LandmarkKind.HILL
    }
}

/** 轻量记录信息：默认只放地点与日期，其余按开关。 */
data class TravelLabels(
    val place: String? = null,
    val date: String = "",
    val weather: String? = null,
    val altitude: String? = null,
    val coords: String? = null,
    val showDate: Boolean = true,
    val showPlace: Boolean = true,
    val showWeather: Boolean = true,
    val showAltitude: Boolean = false,
    val showCoords: Boolean = false
)

/** 画布高度：宽 + 顶部留边 + 照片（按原图比例，满宽不裁）+ 底部相纸留白带。预览与导出都用它，尺寸永远一致。 */
/**
 * 输出画布高度。
 * targetAspect 为空 = 跟原图走（照片不裁，画布高随照片）；
 * 指定了就按分享比例定高（1:1、4:5、9:16 等），照片居中裁切填满照片区。
 */
fun travelOutputHeight(
    width: Int,
    photoAspect: Float,
    style: TravelFrameStyle,
    targetAspect: Float? = null
): Int {
    val w = width.toFloat()
    if (targetAspect != null && targetAspect > 0.05f) {
        return (w / targetAspect).toInt()
    }
    val innerW = w * (1f - 2f * style.insetX)
    return (w * style.insetY + innerW / photoAspect.coerceAtLeast(0.2f) + w * style.bandRatio).toInt()
}

/** 外框绘制主入口：先铺底色与外框，再把照片完整放进内框（等比、不裁），最后叠标签与感悟。 */
fun drawTravelOverlay(
    canvas: Canvas,
    width: Int,
    height: Int,
    photo: Bitmap?,
    style: TravelFrameStyle,
    labels: TravelLabels,
    quote: String,
    frameEnabled: Boolean = true,
    overlayAlpha: Float = 1f,
    showQuote: Boolean = true,
    stickers: List<PlacedSticker> = emptyList(),
    targetAspect: Float? = null
) {
    val w = width.toFloat()
    val h = height.toFloat()
    val s = w / 1080f
    val photoAspect = photo?.let { it.width.toFloat() / it.height.toFloat() } ?: (w / h)

    if (!frameEnabled) {
        // 关掉外框就是纯照片 + 可选感悟，其它元素一律不画
        photo?.let { drawPhoto(canvas, it, RectF(0f, 0f, w, h), 0f) }
        if (showQuote && quote.isNotBlank()) {
            drawQuote(canvas, quote, w, h, style, s, bottomInset = 46f * s, alpha = overlayAlpha)
        }
        return
    }

    // 1) 外框底色
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = style.bg
        alpha = (255 * overlayAlpha).toInt().coerceIn(0, 255)
    }
    canvas.drawRect(0f, 0f, w, h, bgPaint)

    // 2) 照片区：宽度吃满，高度按原图比例算，所以照片一定不裁；下方留出相纸带
    val insetX = w * style.insetX
    val insetY = h * style.insetY
    val innerW = w - insetX * 2f
    // 指定了分享比例时，照片区高度由画布剩余空间决定，照片居中裁切铺满，整体才刚好是这个比例
    val innerH = if (targetAspect != null) {
        (h - insetY - w * style.bandRatio).coerceAtLeast(innerW * 0.4f)
    } else {
        innerW / photoAspect
    }
    val inner = RectF(insetX, insetY, w - insetX, insetY + innerH)
    val radius = w * style.radiusRatio
    photo?.let { drawPhoto(canvas, it, inner, radius, cover = targetAspect != null) }

    // 3) 边框与贴纸
    drawFrameDecor(canvas, inner, style, s, w, h, overlayAlpha, labels.place)

    // 3.5) AI 贴纸：贴在边缘的三处落点上，只压一点点画面
    if (stickers.isNotEmpty()) {
        val stickerPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (255 * overlayAlpha).toInt().coerceIn(0, 255)
        }
        stickers.forEach { st ->
            val size = w * st.sizeRatio
            canvas.save()
            canvas.translate(st.cx * w, st.cy * h)
            canvas.rotate(st.rotation)
            val half = size / 2f
            canvas.drawBitmap(st.bitmap, null, RectF(-half, -half, half, half), stickerPaint)
            canvas.restore()
        }
    }

    // 4) 相纸带底部：日期签 + 天气（都在照片外面，不压画面）
    val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = style.text
        textSize = 30f * s
    }
    var chipBottom = h - 26f * s
    var leftCursor = insetX + 10f * s

    if (labels.showDate && labels.date.isNotBlank()) {
        val label = labels.date
        val tw = textPaint.measureText(label)
        val padH = 16f * s
        val padV = 11f * s
        val chipH = textPaint.textSize + padV * 2f
        val rect = RectF(leftCursor, chipBottom - chipH, leftCursor + tw + padH * 2, chipBottom)
        chipPaint.color = withAlpha(style.accent, (46 * overlayAlpha).toInt())
        canvas.drawRoundRect(rect, chipH / 2f, chipH / 2f, chipPaint)
        canvas.drawText(label, rect.left + padH, rect.bottom - padV - textPaint.descent() * 0.2f, textPaint)
        leftCursor = rect.right + 10f * s
    }

    if (labels.showWeather && !labels.weather.isNullOrBlank()) {
        val label = labels.weather
        val tw = textPaint.measureText(label)
        val padH = 14f * s
        val padV = 10f * s
        val chipH = textPaint.textSize + padV * 2f
        val rect = RectF(leftCursor, chipBottom - chipH, leftCursor + tw + padH * 2 + chipH * 0.9f, chipBottom)
        chipPaint.color = withAlpha(style.accent, (38 * overlayAlpha).toInt())
        canvas.drawRoundRect(rect, chipH / 2f, chipH / 2f, chipPaint)
        drawWeatherGlyph(canvas, labels.weather, rect.left + 14f * s, rect.centerY(), chipH * 0.42f, style.accent, overlayAlpha)
        canvas.drawText(label, rect.left + 14f * s + chipH * 0.9f, rect.bottom - padV - textPaint.descent() * 0.2f, textPaint)
    }

    // 5) 右上地点徽章（只到城市 / 街道级别）
    if (labels.showPlace && !labels.place.isNullOrBlank()) {
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            color = style.text
            textSize = 30f * s
        }
        val tw = badgePaint.measureText(labels.place)
        val padH = 20f * s
        val padV = 12f * s
        val badgeH = badgePaint.textSize + padV * 2f
        val right = inner.right - 26f * s
        val top = inner.top + 26f * s
        val rect = RectF(right - tw - padH * 2, top, right, top + badgeH)
        chipPaint.color = withAlpha(style.bg, (225 * overlayAlpha).toInt())
        canvas.drawRoundRect(rect, badgeH / 2f, badgeH / 2f, chipPaint)
        canvas.drawText(labels.place, rect.left + padH, rect.bottom - padV - badgePaint.descent() * 0.2f, badgePaint)
    }

    // 6) 可选小标签：海拔 / 坐标（相纸带顶部一行小字，和感悟、日期各占一行，互不压字）
    val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        color = withAlpha(style.text, (215 * overlayAlpha).toInt())
        textSize = 22f * s
    }
    var smallY = inner.bottom + 32f * s
    if (labels.showAltitude && !labels.altitude.isNullOrBlank()) {
        canvas.drawText(labels.altitude, insetX + 12f * s, smallY, smallPaint)
        smallY += smallPaint.textSize * 1.4f
    }
    if (labels.showCoords && !labels.coords.isNullOrBlank()) {
        canvas.drawText(labels.coords, insetX + 12f * s, smallY, smallPaint)
    }

    // 7) 感悟文案：贴在日期签「上方」两行以内，不和日期/天气压字
    if (showQuote && quote.isNotBlank()) {
        val chipH = textPaint.textSize + 22f * s
        drawQuote(
            canvas = canvas,
            quote = quote,
            w = w,
            h = h,
            style = style,
            s = s,
            bottomInset = h - (chipBottom - chipH - 26f * s),
            alpha = overlayAlpha
        )
    }
}

/** 照片放进内框：cover=false 时整张等比缩进（不裁），cover=true 时等比放大居中裁切铺满。 */
private fun drawPhoto(canvas: Canvas, photo: Bitmap, inner: RectF, radius: Float, cover: Boolean = false) {
    canvas.save()
    if (radius > 0f) {
        val path = Path().apply { addRoundRect(inner, radius, radius, Path.Direction.CW) }
        canvas.clipPath(path)
    } else {
        canvas.clipRect(inner)
    }
    // 不裁：用 min，宁可留底色也不切画面；裁切填满：用 max，保证不出现底色条
    val scale = if (cover) {
        maxOf(inner.width() / photo.width, inner.height() / photo.height)
    } else {
        minOf(inner.width() / photo.width, inner.height() / photo.height)
    }
    val dw = photo.width * scale
    val dh = photo.height * scale
    val dx = inner.left + (inner.width() - dw) / 2f
    val dy = inner.top + (inner.height() - dh) / 2f
    canvas.drawBitmap(photo, Rect(0, 0, photo.width, photo.height), RectF(dx, dy, dx + dw, dy + dh), Paint(Paint.FILTER_BITMAP_FLAG))
    canvas.restore()
}

/** 边框线 + 六种风格的贴纸元素，全部画在内框边缘，不进画面中心。 */
private fun drawFrameDecor(
    canvas: Canvas,
    inner: RectF,
    style: TravelFrameStyle,
    s: Float,
    w: Float,
    h: Float,
    alpha: Float,
    place: String?
) {
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        strokeWidth = 3f * s
        color = withAlpha(style.border, (230 * alpha).toInt())
    }
    if (style.radiusRatio > 0f) {
        canvas.drawRoundRect(inner, w * style.radiusRatio, w * style.radiusRatio, stroke)
    } else {
        canvas.drawRect(inner, stroke)
    }

    val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(style.accent, (235 * alpha).toInt())
    }
    val r = 12f * s

    when (style.sticker) {
        StickerKind.PETAL -> {
            // 四角小花：五瓣 + 花心
            listOf(
                inner.left + 18f * s to inner.top + 18f * s,
                inner.right - 18f * s to inner.top + 18f * s,
                inner.left + 18f * s to inner.bottom - 18f * s,
                inner.right - 18f * s to inner.bottom - 18f * s
            ).forEach { (cx, cy) ->
                repeat(5) { i ->
                    val a = Math.toRadians((i * 72).toDouble())
                    canvas.drawCircle(
                        cx + (r * 0.9f * Math.cos(a)).toFloat(),
                        cy + (r * 0.9f * Math.sin(a)).toFloat(),
                        r * 0.62f, accent
                    )
                }
                accent.color = withAlpha(style.bg, (255 * alpha).toInt())
                canvas.drawCircle(cx, cy, r * 0.42f, accent)
                accent.color = withAlpha(style.accent, (235 * alpha).toInt())
            }
        }
        StickerKind.TAPE -> {
            // 左上斜贴胶带 + 右下小方点
            canvas.save()
            canvas.rotate(-24f, inner.left + 70f * s, inner.top + 40f * s)
            val tape = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(style.accent, (120 * alpha).toInt()) }
            canvas.drawRect(inner.left + 6f * s, inner.top + 20f * s, inner.left + 150f * s, inner.top + 64f * s, tape)
            canvas.restore()
        }
        StickerKind.FILM -> {
            // 只在照片上方那条留边里打胶片孔；下方是相纸带，留给文案
            val holeTop = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFF3A3A3A.toInt(), (255 * alpha).toInt()) }
            var x = inner.left + 24f * s
            val hw = 34f * s
            val hh = 26f * s
            while (x + hw < inner.right) {
                canvas.drawRoundRect(RectF(x, inner.top - 60f * s, x + hw, inner.top - 60f * s + hh), 6f * s, 6f * s, holeTop)
                x += hw + 26f * s
            }
        }
        StickerKind.STAR -> {
            val star = Path()
            fun addStar(cx: Float, cy: Float, size: Float) {
                star.reset()
                for (i in 0 until 10) {
                    val ang = Math.toRadians((i * 36 - 90).toDouble())
                    val rad = if (i % 2 == 0) size else size * 0.42f
                    val px = cx + (rad * Math.cos(ang)).toFloat()
                    val py = cy + (rad * Math.sin(ang)).toFloat()
                    if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
                }
                star.close()
                canvas.drawPath(star, accent)
            }
            addStar(inner.left + 26f * s, inner.top + 26f * s, 20f * s)
            addStar(inner.right - 26f * s, inner.top + 26f * s, 20f * s)
            addStar(inner.left + 26f * s, inner.bottom - 26f * s, 20f * s)
            addStar(inner.right - 26f * s, inner.bottom - 26f * s, 20f * s)
        }
        StickerKind.LINE -> {
            // 内框外再套一条细线，顶部城市感
            val outer = RectF(inner.left - 10f * s, inner.top - 10f * s, inner.right + 10f * s, inner.bottom + 10f * s)
            val thin = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 1.5f * s
                color = withAlpha(style.accent, (160 * alpha).toInt())
            }
            canvas.drawRoundRect(outer, w * (style.radiusRatio + 0.01f), w * (style.radiusRatio + 0.01f), thin)
        }
        StickerKind.LEAF -> {
            fun leaf(cx: Float, cy: Float, rot: Float) {
                canvas.save()
                canvas.rotate(rot, cx, cy)
                val p = Path().apply {
                    moveTo(cx, cy - 26f * s)
                    quadTo(cx + 22f * s, cy, cx, cy + 26f * s)
                    quadTo(cx - 22f * s, cy, cx, cy - 26f * s)
                }
                canvas.drawPath(p, accent)
                canvas.restore()
            }
            leaf(inner.left + 22f * s, inner.top + 26f * s, -30f)
            leaf(inner.right - 22f * s, inner.bottom - 26f * s, 150f)
        }
        StickerKind.CUTE_CAT, StickerKind.CUTE_BEAR -> {
            // 边角撒几颗爪印，再加一只小动物趴在照片上边框
            drawPawPrints(canvas, inner, style, s, alpha)
            drawCutePet(canvas, inner, style, s, alpha, bear = style.sticker == StickerKind.CUTE_BEAR)
            drawTinyButterfly(canvas, inner.right - 46f * s, inner.bottom - 118f * s, 22f * s, style, alpha)
        }
        StickerKind.LANDMARK -> {
            drawLandmarkSticker(canvas, inner, style, s, alpha, landmarkFor(place))
            drawCloud(canvas, inner.right - 120f * s, inner.top - 26f * s, 46f * s, style, alpha)
        }
        StickerKind.AI_STICKER -> Unit
        StickerKind.JOURNAL_NONE -> Unit
    }

    // 胶片风：只在照片上方的留边再压一条深色带，让齿孔有地方咬
    if (style.sticker == StickerKind.FILM) {
        val tooth = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(style.border, (255 * alpha).toInt()) }
        canvas.drawRect(0f, 0f, w, inner.top - 70f * s, tooth)
    }
}

/** 小动物：头压在照片上边框外侧，两只前爪搭进画面，尾巴垂在边外 —— 只吃边缘，不碰画面中心。 */
private fun drawCutePet(
    canvas: Canvas,
    inner: RectF,
    style: TravelFrameStyle,
    s: Float,
    alpha: Float,
    bear: Boolean
) {
    val cx = inner.left + inner.width() * 0.19f
    val top = inner.top
    // 整体放大一点，手机上看着才像「贴纸」而不是小图标
    canvas.save()
    canvas.translate(cx, top)
    canvas.scale(1.16f, 1.16f)
    canvas.translate(-cx, -top)

    val body = withAlpha(if (bear) 0xFFE3B98C.toInt() else 0xFFFFFBF3.toInt(), (255 * alpha).toInt())
    val inkColor = withAlpha(if (bear) 0xFF6B4A3A.toInt() else 0xFF5B4A52.toInt(), (255 * alpha).toInt())
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = body }
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkColor
        this.style = Paint.Style.STROKE
        strokeWidth = 3.4f * s
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    val headCy = top - 16f * s
    val r = 44f * s

    // 尾巴：先粗描边再叠一层浅色，做出「描边 + 填充」的卡通感
    val tail = Path().apply {
        moveTo(cx + 40f * s, top + 30f * s)
        cubicTo(cx + 108f * s, top + 34f * s, cx + 98f * s, top + 112f * s, cx + 54f * s, top + 96f * s)
    }
    canvas.drawPath(tail, Paint(ink).apply { strokeWidth = 20f * s })
    canvas.drawPath(tail, Paint(ink).apply {
        strokeWidth = 14f * s
        color = body
    })

    if (bear) {
        // 熊：两只圆耳
        listOf(cx - 30f * s, cx + 30f * s).forEach { ex ->
            canvas.drawCircle(ex, headCy - 34f * s, 17f * s, fill)
            canvas.drawCircle(ex, headCy - 34f * s, 17f * s, ink)
            canvas.drawCircle(ex, headCy - 34f * s, 8f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFFC98B5E.toInt(), (200 * alpha).toInt())
            })
        }
    } else {
        // 猫：两只三角耳
        val earL = Path().apply {
            moveTo(cx - 40f * s, headCy - 20f * s)
            lineTo(cx - 30f * s, headCy - 68f * s)
            lineTo(cx - 2f * s, headCy - 38f * s)
            close()
        }
        val earR = Path().apply {
            moveTo(cx + 40f * s, headCy - 20f * s)
            lineTo(cx + 30f * s, headCy - 68f * s)
            lineTo(cx + 2f * s, headCy - 38f * s)
            close()
        }
        listOf(earL, earR).forEach {
            canvas.drawPath(it, fill)
            canvas.drawPath(it, ink)
        }
        val pink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFFF2A8BE.toInt(), (230 * alpha).toInt()) }
        canvas.drawCircle(cx - 24f * s, headCy - 46f * s, 8f * s, pink)
        canvas.drawCircle(cx + 24f * s, headCy - 46f * s, 8f * s, pink)
    }

    // 头
    canvas.drawCircle(cx, headCy, r, fill)
    canvas.drawCircle(cx, headCy, r, ink)

    // 闭眼笑的两道弧（猫）/ 圆眼（熊）
    if (bear) {
        val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkColor }
        canvas.drawOval(RectF(cx - 28f * s, headCy - 12f * s, cx - 12f * s, headCy + 6f * s), eye)
        canvas.drawOval(RectF(cx + 12f * s, headCy - 12f * s, cx + 28f * s, headCy + 6f * s), eye)
    } else {
        val eye = Paint(ink).apply { strokeWidth = 4.2f * s }
        canvas.drawArc(RectF(cx - 27f * s, headCy - 12f * s, cx - 5f * s, headCy + 8f * s), 200f, 140f, false, eye)
        canvas.drawArc(RectF(cx + 5f * s, headCy - 12f * s, cx + 27f * s, headCy + 8f * s), 200f, 140f, false, eye)
    }

    // 腮红
    val blush = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFFF08AA8.toInt(), (100 * alpha).toInt()) }
    canvas.drawCircle(cx - 32f * s, headCy + 12f * s, 9f * s, blush)
    canvas.drawCircle(cx + 32f * s, headCy + 12f * s, 9f * s, blush)

    if (bear) {
        // 熊鼻：一块大椭圆 + 下方小嘴
        canvas.drawOval(RectF(cx - 15f * s, headCy + 4f * s, cx + 15f * s, headCy + 22f * s), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFF8A5A3B.toInt(), (255 * alpha).toInt()) })
        val mouth = Paint(ink).apply { strokeWidth = 3f * s }
        canvas.drawArc(RectF(cx - 12f * s, headCy + 16f * s, cx, headCy + 30f * s), 10f, 90f, false, mouth)
        canvas.drawArc(RectF(cx, headCy + 16f * s, cx + 12f * s, headCy + 30f * s), 80f, 90f, false, mouth)
    } else {
        // 猫鼻 + 嘴 + 胡须
        val nose = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(0xFFE2799A.toInt(), (255 * alpha).toInt()) }
        val nosePath = Path().apply {
            moveTo(cx, headCy + 2f * s)
            lineTo(cx - 6f * s, headCy + 10f * s)
            lineTo(cx + 6f * s, headCy + 10f * s)
            close()
        }
        canvas.drawPath(nosePath, nose)
        val mouth = Paint(ink).apply { strokeWidth = 3f * s }
        canvas.drawArc(RectF(cx - 13f * s, headCy + 4f * s, cx - 1f * s, headCy + 18f * s), 10f, 90f, false, mouth)
        canvas.drawArc(RectF(cx + 1f * s, headCy + 4f * s, cx + 13f * s, headCy + 18f * s), 80f, 90f, false, mouth)
        canvas.drawLine(cx - 44f * s, headCy + 6f * s, cx - 66f * s, headCy + 2f * s, mouth)
        canvas.drawLine(cx - 44f * s, headCy + 16f * s, cx - 66f * s, headCy + 18f * s, mouth)
        canvas.drawLine(cx + 44f * s, headCy + 6f * s, cx + 66f * s, headCy + 2f * s, mouth)
        canvas.drawLine(cx + 44f * s, headCy + 16f * s, cx + 66f * s, headCy + 18f * s, mouth)
    }

    // 两只前爪：搭在照片上沿，只压一点点画面
    listOf(cx - 32f * s, cx + 28f * s).forEach { px ->
        canvas.drawOval(RectF(px - 18f * s, top - 6f * s, px + 18f * s, top + 26f * s), fill)
        canvas.drawOval(RectF(px - 18f * s, top - 6f * s, px + 18f * s, top + 26f * s), ink)
        val toe = Paint(ink).apply { strokeWidth = 2.6f * s }
        canvas.drawLine(px - 6f * s, top + 6f * s, px - 7f * s, top + 15f * s, toe)
        canvas.drawLine(px + 6f * s, top + 6f * s, px + 7f * s, top + 15f * s, toe)
    }
    canvas.restore()
}

/** 沿着上边框撒一串淡淡的爪印，像小猫走过的痕迹。 */
private fun drawPawPrints(canvas: Canvas, inner: RectF, style: TravelFrameStyle, s: Float, alpha: Float) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(style.accent, (70 * alpha).toInt()) }
    val spots = listOf(
        inner.left + inner.width() * 0.42f to inner.top + 16f * s,
        inner.left + inner.width() * 0.52f to inner.top + 34f * s,
        inner.left + inner.width() * 0.62f to inner.top + 14f * s
    )
    spots.forEach { (px, py) ->
        val rr = 7.5f * s
        canvas.drawOval(RectF(px - rr, py - rr * 0.1f, px + rr, py + rr * 1.5f), p)
        listOf(-0.75f, -0.25f, 0.25f, 0.75f).forEach { k ->
            canvas.drawCircle(px + rr * k * 0.85f, py - rr * 0.85f, rr * 0.32f, p)
        }
    }
}

/** 小蝴蝶：右下角点缀，纯装饰。 */
private fun drawTinyButterfly(canvas: Canvas, cx: Float, cy: Float, size: Float, style: TravelFrameStyle, alpha: Float) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(style.accent, (150 * alpha).toInt()) }
    val w = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(style.text, (170 * alpha).toInt())
        this.style = Paint.Style.STROKE
        strokeWidth = 2.4f
    }
    val s = size / 22f
    val wing = Path().apply {
        moveTo(cx, cy)
        cubicTo(cx - 22f * s, cy - 26f * s, cx - 26f * s, cy + 2f * s, cx - 2f * s, cy + 4f * s)
        close()
    }
    canvas.drawPath(wing, p)
    val wing2 = Path().apply {
        moveTo(cx, cy)
        cubicTo(cx + 22f * s, cy - 26f * s, cx + 26f * s, cy + 2f * s, cx + 2f * s, cy + 4f * s)
        close()
    }
    canvas.drawPath(wing2, p)
    canvas.drawLine(cx, cy - 12f * s, cx, cy + 10f * s, w)
}

/** 地标贴纸：左下角一枚白色圆底徽章 + 当地地标卡通剪影。 */
private fun drawLandmarkSticker(
    canvas: Canvas,
    inner: RectF,
    style: TravelFrameStyle,
    s: Float,
    alpha: Float,
    kind: LandmarkKind
) {
    val r = 86f * s
    val cx = inner.left + 22f * s + r
    val cy = inner.bottom - 22f * s - r
    val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(style.bg, (238 * alpha).toInt()) }
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(style.border, (255 * alpha).toInt())
        this.style = Paint.Style.STROKE
        strokeWidth = 3.5f * s
    }
    canvas.drawCircle(cx, cy, r, base)
    canvas.drawCircle(cx, cy, r, ring)
    drawLandmark(canvas, kind, cx, cy + 3f * s, r * 1.28f, withAlpha(style.accent, (255 * alpha).toInt()))
}

/** 各类地标的极简卡通剪影，统一以 (cx, cy) 为视觉中心、h 为整体高度。 */
private fun drawLandmark(canvas: Canvas, kind: LandmarkKind, cx: Float, cy: Float, h: Float, color: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    when (kind) {
        LandmarkKind.LEIFENG_PAGODA -> {
            // 五层塔：一层檐 + 一层身，往上逐层收窄，最后是塔刹
            var y = cy + h * 0.46f
            var ww = h * 0.66f
            var layer = 0
            while (layer < 5) {
                val lh = h * 0.135f
                canvas.drawRect(cx - ww / 2f, y - lh * 0.34f, cx + ww / 2f, y, p)
                y -= lh * 0.34f
                canvas.drawRect(cx - ww * 0.33f, y - lh * 0.66f, cx + ww * 0.33f, y, p)
                y -= lh * 0.66f
                ww *= 0.83f
                layer++
            }
            canvas.drawRect(cx - h * 0.016f, y - h * 0.16f, cx + h * 0.016f, y, p)
            canvas.drawCircle(cx, y - h * 0.17f, h * 0.028f, p)
        }
        LandmarkKind.PEARL_TOWER -> {
            // 东方明珠：三根倾斜支柱 + 三颗球 + 尖顶
            val leg = Paint(p).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = h * 0.05f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(cx - h * 0.20f, cy + h * 0.48f, cx - h * 0.02f, cy + h * 0.02f, leg)
            canvas.drawLine(cx + h * 0.20f, cy + h * 0.48f, cx + h * 0.02f, cy + h * 0.02f, leg)
            canvas.drawLine(cx, cy + h * 0.48f, cx, cy - h * 0.30f, leg)
            canvas.drawCircle(cx, cy + h * 0.12f, h * 0.19f, p)
            canvas.drawCircle(cx, cy - h * 0.16f, h * 0.13f, p)
            canvas.drawCircle(cx, cy - h * 0.34f, h * 0.085f, p)
            canvas.drawLine(cx, cy - h * 0.42f, cx, cy - h * 0.52f, Paint(p).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = h * 0.03f
            })
        }
        LandmarkKind.CANTON_TOWER -> {
            // 广州塔：细腰塔身 + 平顶
            val path = Path().apply {
                moveTo(cx - h * 0.24f, cy + h * 0.48f)
                quadTo(cx - h * 0.05f, cy + h * 0.05f, cx - h * 0.10f, cy - h * 0.42f)
                lineTo(cx + h * 0.10f, cy - h * 0.42f)
                quadTo(cx + h * 0.05f, cy + h * 0.05f, cx + h * 0.24f, cy + h * 0.48f)
                close()
            }
            canvas.drawPath(path, p)
            canvas.drawRect(cx - h * 0.015f, cy - h * 0.54f, cx + h * 0.015f, cy - h * 0.42f, p)
        }
        LandmarkKind.TIANANMEN -> {
            // 天安门：城台 + 三拱门 + 翘檐屋顶
            val wallTop = cy - h * 0.06f
            val wallBottom = cy + h * 0.44f
            canvas.drawRect(cx - h * 0.34f, wallTop, cx + h * 0.34f, wallBottom, p)
            val roof = Path().apply {
                moveTo(cx - h * 0.46f, wallTop + h * 0.02f)
                quadTo(cx - h * 0.42f, wallTop - h * 0.10f, cx - h * 0.30f, wallTop - h * 0.16f)
                lineTo(cx + h * 0.30f, wallTop - h * 0.16f)
                quadTo(cx + h * 0.42f, wallTop - h * 0.10f, cx + h * 0.46f, wallTop + h * 0.02f)
                close()
            }
            canvas.drawPath(roof, p)
            // 拱门用底色挖出来（画在贴纸上时底色是圆底，这里用白色近似）
            val gate = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFFFFBF4.toInt() }
            listOf(-h * 0.19f, 0f, h * 0.19f).forEach { dx ->
                canvas.drawRoundRect(
                    RectF(cx + dx - h * 0.055f, cy + h * 0.14f, cx + dx + h * 0.055f, cy + h * 0.44f),
                    h * 0.05f, h * 0.05f, gate
                )
            }
        }
        LandmarkKind.BIG_GOOSE -> {
            // 大雁塔：方形砖塔，逐层收分
            var y = cy + h * 0.46f
            var ww = h * 0.5f
            while (y > cy - h * 0.24f) {
                val lh = h * 0.14f
                canvas.drawRect(cx - ww / 2f, y - lh, cx + ww / 2f, y, p)
                y -= lh
                ww *= 0.86f
            }
            canvas.drawRect(cx - h * 0.03f, y - h * 0.14f, cx + h * 0.03f, y, p)
            canvas.drawCircle(cx, y - h * 0.16f, h * 0.03f, p)
        }
        LandmarkKind.PANDA -> {
            // 熊猫脸：圆脸 + 黑耳 + 黑眼圈 + 鼻子
            canvas.drawCircle(cx - h * 0.26f, cy - h * 0.26f, h * 0.15f, p)
            canvas.drawCircle(cx + h * 0.26f, cy - h * 0.26f, h * 0.15f, p)
            canvas.drawCircle(cx, cy, h * 0.4f, p)
            val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFFFFBF4.toInt() }
            canvas.drawOval(RectF(cx - h * 0.3f, cy - h * 0.26f, cx - h * 0.02f, cy + h * 0.1f), white)
            canvas.drawOval(RectF(cx + h * 0.02f, cy - h * 0.26f, cx + h * 0.3f, cy + h * 0.1f), white)
            canvas.drawCircle(cx - h * 0.16f, cy - h * 0.08f, h * 0.08f, p)
            canvas.drawCircle(cx + h * 0.16f, cy - h * 0.08f, h * 0.08f, p)
            canvas.drawCircle(cx, cy + h * 0.14f, h * 0.06f, p)
        }
        LandmarkKind.KARST -> {
            // 喀斯特群山：三座圆润山峰
            listOf(-h * 0.26f to h * 0.2f, 0f to h * 0.34f, h * 0.26f to h * 0.16f).forEach { (dx, hh) ->
                val path = Path().apply {
                    moveTo(cx + dx - h * 0.2f, cy + h * 0.46f)
                    quadTo(cx + dx - h * 0.1f, cy - hh, cx + dx, cy - hh)
                    quadTo(cx + dx + h * 0.1f, cy - hh, cx + dx + h * 0.2f, cy + h * 0.46f)
                    close()
                }
                canvas.drawPath(path, p)
            }
        }
        LandmarkKind.SKYSCRAPER -> {
            // 平安大厦：三栋高楼，中间最高带尖顶
            canvas.drawRect(cx - h * 0.36f, cy - h * 0.16f, cx - h * 0.2f, cy + h * 0.48f, p)
            canvas.drawRect(cx + h * 0.2f, cy - h * 0.24f, cx + h * 0.36f, cy + h * 0.48f, p)
            canvas.drawRect(cx - h * 0.09f, cy - h * 0.3f, cx + h * 0.09f, cy + h * 0.48f, p)
            val tip = Path().apply {
                moveTo(cx - h * 0.09f, cy - h * 0.3f)
                lineTo(cx, cy - h * 0.54f)
                lineTo(cx + h * 0.09f, cy - h * 0.3f)
                close()
            }
            canvas.drawPath(tip, p)
        }
        LandmarkKind.HILL -> {
            val path = Path().apply {
                moveTo(cx - h * 0.42f, cy + h * 0.46f)
                quadTo(cx - h * 0.24f, cy - h * 0.34f, cx - h * 0.02f, cy + h * 0.46f)
                close()
            }
            canvas.drawPath(path, p)
            val path2 = Path().apply {
                moveTo(cx - h * 0.06f, cy + h * 0.46f)
                quadTo(cx + h * 0.16f, cy - h * 0.12f, cx + h * 0.4f, cy + h * 0.46f)
                close()
            }
            canvas.drawPath(path2, p)
            canvas.drawCircle(cx + h * 0.28f, cy - h * 0.3f, h * 0.09f, Paint(p).apply { alpha = 150 })
        }
    }
}

/** 地标风格顶部那朵小云。 */
private fun drawCloud(canvas: Canvas, cx: Float, cy: Float, size: Float, style: TravelFrameStyle, alpha: Float) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(style.border, (150 * alpha).toInt()) }
    canvas.drawCircle(cx - size * 0.45f, cy, size * 0.4f, p)
    canvas.drawCircle(cx, cy - size * 0.22f, size * 0.5f, p)
    canvas.drawCircle(cx + size * 0.46f, cy, size * 0.36f, p)
    canvas.drawRect(cx - size * 0.45f, cy, cx + size * 0.46f, cy + size * 0.36f, p)
}

/** 感悟文案：贴底居中，最多两行，带一点投影保证任何底色上都读得清。 */
private fun drawQuote(
    canvas: Canvas,
    quote: String,
    w: Float,
    h: Float,
    style: TravelFrameStyle,
    s: Float,
    bottomInset: Float,
    alpha: Float
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = withAlpha(style.text, (255 * alpha).toInt())
        textSize = 46f * s
        setShadowLayer(6f * s, 0f, 2f * s, withAlpha(0x000000, (120 * alpha).toInt()))
    }
    val maxWidth = w - 220f * s
    val lines = wrapText(quote.trim(), paint, maxWidth).take(2)
    val lineH = paint.textSize * 1.32f
    var baseline = h - bottomInset - (lines.size - 1) * lineH
    lines.forEach { line ->
        val tw = paint.measureText(line)
        canvas.drawText(line, (w - tw) / 2f, baseline, paint)
        baseline += lineH
    }
}

/** 按像素宽度折行，中文按字符切，英文按单词切。 */
fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    if (text.isBlank()) return emptyList()
    val out = mutableListOf<String>()
    val sb = StringBuilder()
    for (ch in text) {
        val candidate = sb.toString() + ch
        if (paint.measureText(candidate) > maxWidth && sb.isNotEmpty()) {
            out.add(sb.toString())
            sb.setLength(0)
            if (ch != ' ') sb.append(ch)
        } else {
            sb.append(ch)
        }
    }
    if (sb.isNotEmpty()) out.add(sb.toString())
    return out
}

private fun drawWeatherGlyph(canvas: Canvas, weather: String, left: Float, cy: Float, r: Float, color: Int, alpha: Float) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = withAlpha(color, (235 * alpha).toInt()) }
    when {
        weather.contains("雨") -> {
            canvas.drawCircle(left + r, cy - r * 0.2f, r * 0.7f, p)
            val rain = Paint(p).apply { strokeWidth = r * 0.22f; style = Paint.Style.STROKE }
            canvas.drawLine(left + r * 0.55f, cy + r * 0.5f, left + r * 0.35f, cy + r * 1.05f, rain)
            canvas.drawLine(left + r * 1.2f, cy + r * 0.5f, left + r * 1.0f, cy + r * 1.05f, rain)
        }
        weather.contains("雪") -> {
            val snow = Paint(p).apply { strokeWidth = r * 0.2f; style = Paint.Style.STROKE }
            repeat(3) { i ->
                val a = Math.toRadians((i * 60).toDouble())
                val dx = (r * Math.cos(a)).toFloat()
                val dy = (r * Math.sin(a)).toFloat()
                canvas.drawLine(left + r - dx, cy - dy, left + r + dx, cy + dy, snow)
            }
        }
        weather.contains("云") || weather.contains("阴") -> {
            canvas.drawCircle(left + r * 0.85f, cy + r * 0.1f, r * 0.55f, p)
            canvas.drawCircle(left + r * 1.5f, cy + r * 0.2f, r * 0.42f, p)
            canvas.drawCircle(left + r * 1.2f, cy + r * 0.42f, r * 0.5f, p)
        }
        else -> {
            canvas.drawCircle(left + r, cy, r * 0.65f, p)
            val ray = Paint(p).apply { strokeWidth = r * 0.18f; style = Paint.Style.STROKE }
            repeat(8) { i ->
                val a = Math.toRadians((i * 45).toDouble())
                canvas.drawLine(
                    left + r + (r * 0.85f * Math.cos(a)).toFloat(),
                    cy + (r * 0.85f * Math.sin(a)).toFloat(),
                    left + r + (r * 1.2f * Math.cos(a)).toFloat(),
                    cy + (r * 1.2f * Math.sin(a)).toFloat(),
                    ray
                )
            }
        }
    }
}

private fun withAlpha(color: Int, alpha: Int): Int {
    val a = alpha.coerceIn(0, 255)
    return (color and 0x00FFFFFF) or (a shl 24)
}

/**
 * 隐私分级：地点只保留「城市 · 街道/景区」，去掉门牌号、楼栋、房号。
 * 例如「深圳市 南湾街道 布澜路 12 号 3 栋 502」→「深圳市 南湾街道」。
 */
fun privacySafePlace(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val parts = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return null
    val safe = parts.filter { part ->
        !part.any { it.isDigit() } &&
            listOf("号", "栋", "室", "楼", "单元", "小区", "公寓", "酒店", "民宿", "客栈").none { part.contains(it) }
    }
    // 至少保留一级，城市化处理
    val kept = safe.take(2)
    return if (kept.isEmpty()) parts.first().takeWhile { !it.isDigit() } else kept.joinToString(" · ")
}
