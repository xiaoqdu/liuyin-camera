package com.example.watermark.domain

import android.graphics.Bitmap
import android.media.FaceDetector

/**
 * 本地人脸检测：分享前的隐私检查要靠它，不能靠「肤色占比」这种猜法。
 *
 * 用系统自带的 FaceDetector（离线、不联网、不依赖任何模型文件），缩到长边 720 再检测，
 * 一张图 30~80ms，放在 IO/Default 线程里跑不影响预览。
 * 只回答「有没有脸、几张」，不做识别、不留数据。
 */
object FaceScan {

    /** 返回检测到的人脸数量（0 表示没检测到）。出错一律按「没检测到」处理，不阻断用户。 */
    fun count(bitmap: Bitmap, maxFaces: Int = 5): Int = runCatching {
        val limit = maxFaces.coerceAtLeast(1)
        val longSide = maxOf(bitmap.width, bitmap.height)
        val scale = if (longSide > 720) 720f / longSide else 1f
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)

        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, w, h, true) else bitmap
        // FaceDetector 只吃 RGB_565
        val probe = if (scaled.config == Bitmap.Config.RGB_565) scaled
        else (scaled.copy(Bitmap.Config.RGB_565, false) ?: return 0)

        val detector = FaceDetector(probe.width, probe.height, limit)
        val faces = arrayOfNulls<FaceDetector.Face>(limit)
        val found = detector.findFaces(probe, faces)
        if (probe !== bitmap && probe !== scaled) probe.recycle()
        if (scaled !== bitmap) scaled.recycle()
        found.coerceIn(0, limit)
    }.getOrDefault(0)
}
