package com.example.watermark.domain

import android.graphics.Bitmap

/**
 * 画面感知：从照片本身读出「这张图大概是什么场景」，用来给文案推荐加权。
 *
 * 全部在本地算，不联网、不调模型：把图缩到 48×48，统计亮度与颜色占比，得到几个粗标签
 * （夜景 / 天空 / 海 / 草木 / 人像 / 室内 / 暖光 / 雪）。这些标签只用来挑句子，不做识别展示，
 * 所以「粗」不是问题：挑错一句比识别错一个物体要轻得多。
 */
object SceneSense {

    fun of(bitmap: Bitmap): Set<String> {
        val small = runCatching { Bitmap.createScaledBitmap(bitmap, 48, 48, true) }.getOrNull() ?: return emptySet()
        val w = small.width
        val h = small.height
        var n = 0
        var lumSum = 0.0
        var sky = 0
        var skyTop = 0
        var skyBottom = 0
        var green = 0
        var warm = 0
        var bright = 0
        var skin = 0
        repeat(h) { y ->
            repeat(w) { x ->
                val p = small.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = 0.299 * r + 0.587 * g + 0.114 * b
                n++
                lumSum += lum
                if (b > r + 18 && b > g + 6 && b > 90) {
                    sky++
                    if (y < h / 3) skyTop++ else if (y > h * 2 / 3) skyBottom++
                }
                if (g > r + 15 && g > b + 15 && g > 60) green++
                if (r > g + 22 && r > b + 45) warm++
                if (lum > 215) bright++
                // 肤色：木地板/原木家具是低饱和米色，红蓝差一般不到 50，用它把人造木色排除
                if (r > 95 && g > 40 && b > 20 && r - g in 22..55 && g - b in 12..50 &&
                    r - b > 50 && lum in 60.0..225.0
                ) skin++
            }
        }
        if (n == 0) return emptySet()
        if (small !== bitmap) small.recycle()

        val lumMean = lumSum / n
        val skyF = sky.toDouble() / n
        val skyTopF = skyTop.toDouble() / n
        val skyBottomF = skyBottom.toDouble() / n
        val greenF = green.toDouble() / n
        val warmF = warm.toDouble() / n
        val brightF = bright.toDouble() / n
        val skinF = skin.toDouble() / n

        val tags = linkedSetOf<String>()
        if (lumMean < 58 || (lumMean < 82 && brightF < 0.12)) tags += "夜景"
        if (skyF > 0.14 && skyBottomF > 0.12) tags += "海" else if (skyTopF > 0.16) tags += "天空"
        if (greenF > 0.22) tags += "草木"
        if (skinF > 0.09 && warmF < 0.35) tags += "人像"
        if (brightF > 0.45 && lumMean > 180) tags += "雪"
        if (warmF > 0.42 && lumMean > 70) tags += "暖光"
        // 室内：既没有大片天空和草木，也不是夜景，亮度偏中等
        if ("天空" !in tags && "海" !in tags && greenF < 0.18 && "夜景" !in tags && lumMean in 60.0..185.0) {
            tags += "室内"
        }
        return tags
    }

    /** 给用户看的一句话标签，最多两个。 */
    fun hint(tags: Set<String>): String? {
        if (tags.isEmpty()) return null
        val order = listOf("海", "天空", "草木", "雪", "夜景", "人像", "暖光", "室内")
        return tags.sortedBy { i -> order.indexOf(i).let { if (it < 0) 99 else it } }
            .take(2)
            .joinToString(" · ")
    }
}
