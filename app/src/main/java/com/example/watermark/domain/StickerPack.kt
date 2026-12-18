package com.example.watermark.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlin.random.Random

/** 一枚已定位好的贴纸：坐标是画布归一化值，预览和导出算出来是同一组。 */
data class PlacedSticker(
    val bitmap: Bitmap,
    /** 中心点，0~1（相对画布宽 / 高）。 */
    val cx: Float,
    val cy: Float,
    /** 贴纸边长，相对画布宽。 */
    val sizeRatio: Float,
    val rotation: Float
)

/**
 * AI 贴纸包：assets/stickers 下的一批透明底贴纸，运行时随机组合。
 *
 * 为什么不用在线生成：拍照场景要「按下去就有」，在线图生图 5~15 秒 + 按张计费 + 要 Key + 弱网不可用。
 * 这批素材是一次性用 AI 画好的，本地随机摆放，效果仍然是「每次都不一样」，但零等待、零成本、离线可用。
 * 以后接 Seedream 图生图时，只要把这里换成「云端返回的贴纸列表」，上层绘制不用改。
 */
object StickerPack {
    private var loaded = false
    private val items = mutableListOf<Bitmap>()

    val isReady: Boolean get() = items.isNotEmpty()

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            context.assets.list("stickers")?.sorted()?.forEach { name ->
                runCatching {
                    context.assets.open("stickers/$name").use { BitmapFactory.decodeStream(it) }
                }.getOrNull()?.let { bmp -> items.add(bmp) }
            }
        }
    }

    /**
     * 按种子随机摆一组贴纸。同一张照片（同一个种子）预览与导出永远一致；换种子就是「换一批」。
     * 落点只有三个，全部贴着画布边缘，不往画面中心放，避免挡人脸和主体。
     */
    fun compose(photoAspect: Float, style: TravelFrameStyle, seed: Long): List<PlacedSticker> {
        if (items.isEmpty()) return emptyList()
        val rnd = Random(seed)
        val w = 1080f
        val h = travelOutputHeight(1080, photoAspect, style).toFloat()
        val insetX = w * style.insetX
        val innerW = w - insetX * 2f
        val innerH = innerW / photoAspect.coerceAtLeast(0.2f)
        val innerTop = h * style.insetY
        val innerLeft = insetX
        val innerRight = w - insetX

        // 左上角 / 右上角 / 相纸带右下角，都留出一点边距，不顶到画布边缘
        val slots = listOf(
            floatArrayOf(innerLeft + w * 0.085f, innerTop + h * 0.030f, 0.19f),
            floatArrayOf(innerRight - w * 0.085f, innerTop + h * 0.055f, 0.17f),
            floatArrayOf(innerRight - w * 0.085f, h - h * 0.075f, 0.145f)
        )
        val count = if (rnd.nextFloat() < 0.5f) 2 else 3
        val picks = items.indices.shuffled(rnd).take(count)
        return picks.mapIndexed { idx, i ->
            val slot = slots[idx]
            val jitterX = (rnd.nextFloat() - 0.5f) * w * 0.03f
            val jitterY = (rnd.nextFloat() - 0.5f) * h * 0.02f
            val rot = (rnd.nextFloat() - 0.5f) * 26f
            val size = slot[2] * (0.9f + rnd.nextFloat() * 0.2f)
            PlacedSticker(
                bitmap = items[i],
                cx = (slot[0] + jitterX) / w,
                cy = (slot[1] + jitterY) / h,
                sizeRatio = size,
                rotation = rot
            )
        }
    }
}
