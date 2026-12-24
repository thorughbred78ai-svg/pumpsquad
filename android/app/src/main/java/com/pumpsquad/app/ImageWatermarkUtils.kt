package com.pumpsquad.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import androidx.exifinterface.media.ExifInterface
import java.io.File

/**
 * 讀取照片檔案,自動依 EXIF 方向資訊修正拍攝角度(避免直拍/橫拍的照片顯示歪掉),
 * 並可在右下角疊加「拍攝日期」與「座標」文字浮水印。
 */
object ImageWatermarkUtils {

    /**
     * 讀取照片並依 EXIF 方向修正角度,回傳正確方向的 Bitmap。
     * maxDimension:長邊超過此像素會等比例縮小,避免大圖佔用過多記憶體
     * (用在縮圖顯示或匯出 PDF/Excel 前的前置縮小,匯出時仍會再依版面二次縮放)。
     */
    fun decodeRotatedBitmap(file: File, maxDimension: Int = 1600): Bitmap {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)

        var inSampleSize = 1
        val w = boundsOptions.outWidth
        val h = boundsOptions.outHeight
        if (w > 0 && h > 0) {
            while ((w / inSampleSize) > maxDimension || (h / inSampleSize) > maxDimension) {
                inSampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
            ?: throw IllegalStateException("無法讀取照片: ${file.name}")

        val orientation = try {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }

        return if (!matrix.isIdentity) {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
    }

    /**
     * 讀取照片(已修正拍攝角度),在右下角疊加拍攝日期與座標文字浮水印,
     * 回傳合成後的新 Bitmap(不會覆寫原始照片檔案)。
     */
    fun watermark(sourceFile: File, dateText: String, coordText: String): Bitmap {
        val original = decodeRotatedBitmap(sourceFile)
        val bitmap = original.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(bitmap)

        // 文字大小依照片寬度等比例縮放,確保在大小不同的照片上都清楚可讀
        val textSize = (bitmap.width * 0.035f).coerceAtLeast(28f)
        val paint = Paint().apply {
            color = Color.WHITE
            this.textSize = textSize
            isAntiAlias = true
            setShadowLayer(6f, 2f, 2f, Color.BLACK) // 加陰影,避免文字被淺色背景吃掉
        }

        val padding = bitmap.width * 0.02f
        val lineGap = textSize * 1.3f

        val boundsDate = Rect()
        paint.getTextBounds(dateText, 0, dateText.length, boundsDate)
        val boundsCoord = Rect()
        paint.getTextBounds(coordText, 0, coordText.length, boundsCoord)

        val yCoord = bitmap.height - padding
        val yDate = yCoord - lineGap

        val xDate = bitmap.width - boundsDate.width() - padding
        val xCoord = bitmap.width - boundsCoord.width() - padding

        canvas.drawText(dateText, xDate, yDate, paint)
        canvas.drawText(coordText, xCoord, yCoord, paint)

        return bitmap
    }
}
