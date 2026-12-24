package com.pumpsquad.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 將現場抽水紀錄輸出成 PDF(A4,含地圖截圖與每張照片,適合列印/歸檔)
 * 與 Excel(結構化資料 + 內嵌地圖截圖與照片,適合彙整統計)兩種格式。
 */
object RecordExporter {

    data class PumpRecord(
        val vendor: String,
        val fillerName: String = "",
        val workerCount: String = "",
        val spec: String,
        val startTime: String,
        val stopTime: String,
        val lat: Double?,
        val lng: Double?,
        val photoFiles: List<File> = emptyList(),
        // 取得座標當下,畫面上地圖(WebView)的截圖,可為 null(尚未取得座標時)
        val mapSnapshot: Bitmap? = null
    )

    // A4 尺寸 @ 72dpi = 595 x 842 pt(業界慣用值,對應 210mm x 297mm)
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f

    // 麥肯錫顧問風配色:深藏青頁首 + 青色強調 + 灰階內文
    private val COLOR_HEADER_BG = Color.rgb(11, 33, 56)      // 深藏青
    private val COLOR_ACCENT = Color.rgb(0, 150, 175)        // 青色強調
    private val COLOR_ACCENT_LIGHT = Color.rgb(224, 246, 250) // 淺青底
    private val COLOR_TITLE = Color.rgb(17, 34, 51)
    private val COLOR_LABEL = Color.rgb(120, 130, 142)
    private val COLOR_CARD_BG = Color.rgb(247, 249, 251)
    private val COLOR_DIVIDER = Color.rgb(224, 228, 233)

    // ---------- PDF(麥肯錫顧問簡報風格) ----------
    fun generatePdf(context: Context, outputFile: File, record: PumpRecord) {
        val document = PdfDocument()

        val logoWater = decodeLogo(context, R.drawable.logo_water_bureau)
        val logoCity = decodeLogo(context, R.drawable.logo_city_government)

        val totalPages = 1 + (if (record.mapSnapshot != null) 1 else 0) + record.photoFiles.size
        var pageNum = 1

        // ---- 第 1 頁:總覽(Slide Title + One Key Message + 資訊卡片網格) ----
        run {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            var y = drawHeader(canvas, logoWater, logoCity, "現場抽水作業紀錄")

            y += 22f
            val keyMessage = buildString {
                append(record.vendor.ifEmpty { "未填廠商" })
                append(" 於 ")
                append(record.startTime)
                append(" 執行抽水作業")
                if (record.spec.isNotEmpty()) append(",部署 ${record.spec}")
            }
            y = drawKeyMessageBar(canvas, y, keyMessage)

            y += 26f
            y = drawSectionLabel(canvas, y, "作業概況")
            y += 10f

            val items = listOf(
                "廠商" to record.vendor.ifEmpty { "未填" },
                "填寫人員" to record.fillerName.ifEmpty { "未填" },
                "出工人數" to record.workerCount.ifEmpty { "未填" },
                "抽水機規格" to record.spec.ifEmpty { "未填" },
                "開始抽水時間" to record.startTime,
                "停止抽水時間" to record.stopTime,
                "座標" to formatCoord(record.lat, record.lng)
            )
            y = drawInfoCardGrid(canvas, y, items)

            drawFooter(canvas, pageNum, totalPages)
            document.finishPage(page)
            pageNum++
        }

        // ---- 第 2 頁(若有座標):現場位置地圖 ----
        record.mapSnapshot?.let { mapBmp ->
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            var y = drawHeader(canvas, logoWater, logoCity, "現場位置地圖")

            y += 22f
            y = drawKeyMessageBar(canvas, y, "作業地點座標:${formatCoord(record.lat, record.lng)}")

            y += 24f
            val maxW = PAGE_WIDTH - 2 * MARGIN
            val maxH = PAGE_HEIGHT - MARGIN - 50f - y
            if (maxW > 0 && maxH > 0) {
                val scale = minOf(maxW / mapBmp.width, maxH / mapBmp.height)
                val destW = (mapBmp.width * scale).toInt().coerceAtLeast(1)
                val destH = (mapBmp.height * scale).toInt().coerceAtLeast(1)
                val scaledMap = Bitmap.createScaledBitmap(mapBmp, destW, destH, true)
                drawFramedImage(canvas, MARGIN, y, destW.toFloat(), destH.toFloat(), scaledMap)
            }

            drawFooter(canvas, pageNum, totalPages)
            document.finishPage(page)
            pageNum++
        }

        // ---- 之後每頁一張照片(右下角已有拍攝日期與座標浮水印) ----
        record.photoFiles.forEachIndexed { index, file ->
            val watermarked = try {
                ImageWatermarkUtils.watermark(
                    file,
                    "拍攝時間: ${formatFileDate(file)}",
                    "座標: ${formatCoord(record.lat, record.lng)}"
                )
            } catch (e: Exception) {
                null
            } ?: return@forEachIndexed

            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            var y = drawHeader(canvas, logoWater, logoCity, "現場作業影像")

            y += 22f
            y = drawKeyMessageBar(canvas, y, "現場照片 ${index + 1} / ${record.photoFiles.size}")

            y += 24f
            val maxW = PAGE_WIDTH - 2 * MARGIN
            val maxH = PAGE_HEIGHT - MARGIN - 50f - y
            if (maxW > 0 && maxH > 0) {
                val scale = minOf(maxW / watermarked.width, maxH / watermarked.height)
                val destW = (watermarked.width * scale).toInt().coerceAtLeast(1)
                val destH = (watermarked.height * scale).toInt().coerceAtLeast(1)
                val scaledPhoto = Bitmap.createScaledBitmap(watermarked, destW, destH, true)
                drawFramedImage(canvas, MARGIN, y, destW.toFloat(), destH.toFloat(), scaledPhoto)
            }

            drawFooter(canvas, pageNum, totalPages)
            document.finishPage(page)
            pageNum++
        }

        FileOutputStream(outputFile).use { document.writeTo(it) }
        document.close()
    }

    // ---------- PDF 版面繪製小工具(麥肯錫簡報風格) ----------

    private fun decodeLogo(context: Context, resId: Int): Bitmap? = try {
        BitmapFactory.decodeResource(context.resources, resId)
    } catch (e: Exception) {
        null
    }

    /** 頁首:深藏青底色 + 雙 Logo + 頁面大標題(Slide Title)。回傳內容可開始繪製的 y 座標。 */
    private fun drawHeader(canvas: Canvas, logoWater: Bitmap?, logoCity: Bitmap?, pageTitle: String): Float {
        val headerHeight = 74f
        val bgPaint = Paint().apply { color = COLOR_HEADER_BG; isAntiAlias = true }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), headerHeight, bgPaint)

        val accentPaint = Paint().apply { color = COLOR_ACCENT; isAntiAlias = true }
        canvas.drawRect(0f, headerHeight, PAGE_WIDTH.toFloat(), headerHeight + 3f, accentPaint)

        val logoTargetH = 34f
        logoWater?.let {
            val w = it.width * (logoTargetH / it.height)
            val scaled = Bitmap.createScaledBitmap(it, w.toInt().coerceAtLeast(1), logoTargetH.toInt(), true)
            canvas.drawBitmap(scaled, MARGIN, (headerHeight - logoTargetH) / 2f, null)
        }
        logoCity?.let {
            val w = it.width * (logoTargetH / it.height)
            val scaled = Bitmap.createScaledBitmap(it, w.toInt().coerceAtLeast(1), logoTargetH.toInt(), true)
            val x = PAGE_WIDTH - MARGIN - w
            canvas.drawBitmap(scaled, x, (headerHeight - logoTargetH) / 2f, null)
        }

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
            letterSpacing = 0.02f
        }
        val titleWidth = titlePaint.measureText(pageTitle)
        canvas.drawText(pageTitle, (PAGE_WIDTH - titleWidth) / 2f, headerHeight / 2f + 5f, titlePaint)

        return headerHeight + 3f
    }

    /** One Key Message:淺青底色高亮列,放這一頁最重要的一句結論。回傳新的 y 座標。 */
    private fun drawKeyMessageBar(canvas: Canvas, startY: Float, message: String): Float {
        val paint = Paint().apply {
            color = COLOR_TITLE
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val boxWidth = PAGE_WIDTH - 2 * MARGIN
        val textMaxWidth = boxWidth - 40f
        val lines = wrapText(message, paint, textMaxWidth)
        val lineHeight = 20f
        val boxHeight = lines.size * lineHeight + 24f

        val bgPaint = Paint().apply { color = COLOR_ACCENT_LIGHT; isAntiAlias = true }
        val rect = RectF(MARGIN, startY, MARGIN + boxWidth, startY + boxHeight)
        canvas.drawRoundRect(rect, 8f, 8f, bgPaint)

        val barPaint = Paint().apply { color = COLOR_ACCENT; isAntiAlias = true }
        canvas.drawRect(MARGIN, startY, MARGIN + 5f, startY + boxHeight, barPaint)

        var ty = startY + 26f
        for (line in lines) {
            canvas.drawText(line, MARGIN + 20f, ty, paint)
            ty += lineHeight
        }
        return startY + boxHeight
    }

    /** 小節標籤,例如「作業概況」。回傳新的 y 座標。 */
    private fun drawSectionLabel(canvas: Canvas, startY: Float, label: String): Float {
        val barPaint = Paint().apply { color = COLOR_ACCENT; isAntiAlias = true }
        canvas.drawRect(MARGIN, startY - 11f, MARGIN + 4f, startY + 3f, barPaint)

        val paint = Paint().apply {
            color = COLOR_LABEL
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
            letterSpacing = 0.08f
        }
        canvas.drawText(label, MARGIN + 12f, startY, paint)
        return startY
    }

    /** 兩欄資訊卡片網格,每張卡片是 label(小灰字)+ value(粗體深字,寬度不夠會自動換行、卡片跟著變高)。回傳新的 y 座標。 */
    private fun drawInfoCardGrid(canvas: Canvas, startY: Float, items: List<Pair<String, String>>): Float {
        val gap = 12f
        val cardWidth = (PAGE_WIDTH - 2 * MARGIN - gap) / 2f
        val paddingX = 14f
        val valueLineHeight = 19f

        val labelPaint = Paint().apply {
            color = COLOR_LABEL
            textSize = 11f
            isAntiAlias = true
            letterSpacing = 0.05f
        }
        val valuePaint = Paint().apply {
            color = COLOR_TITLE
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            isAntiAlias = true
        }
        val cardBgPaint = Paint().apply { color = COLOR_CARD_BG; isAntiAlias = true }
        val cardBarPaint = Paint().apply { color = COLOR_ACCENT; isAntiAlias = true }

        val textMaxWidth = cardWidth - paddingX * 2

        var y = startY
        var i = 0
        while (i < items.size) {
            val leftItem = items[i]
            val rightItem = items.getOrNull(i + 1)

            val leftLines = wrapText(leftItem.second, valuePaint, textMaxWidth)
            val rightLines = rightItem?.let { wrapText(it.second, valuePaint, textMaxWidth) } ?: emptyList()

            // 卡片高度 = 46(標籤+間距的固定高度)+ (行數-1) * 每行高度,兩欄取較高的一邊,確保同一列對齊
            fun cardHeightFor(lines: List<String>) = 46f + (lines.size - 1).coerceAtLeast(0) * valueLineHeight
            val rowHeight = maxOf(cardHeightFor(leftLines), cardHeightFor(rightLines), 54f)

            drawInfoCard(canvas, MARGIN, y, cardWidth, rowHeight, leftItem.first, leftLines, labelPaint, valuePaint, cardBgPaint, cardBarPaint, paddingX, valueLineHeight)
            if (rightItem != null) {
                drawInfoCard(canvas, MARGIN + cardWidth + gap, y, cardWidth, rowHeight, rightItem.first, rightLines, labelPaint, valuePaint, cardBgPaint, cardBarPaint, paddingX, valueLineHeight)
            }

            y += rowHeight + 10f
            i += 2
        }
        return y - 10f
    }

    private fun drawInfoCard(
        canvas: Canvas, x: Float, y: Float, w: Float, h: Float,
        label: String, valueLines: List<String>,
        labelPaint: Paint, valuePaint: Paint, bgPaint: Paint, barPaint: Paint,
        paddingX: Float, valueLineHeight: Float
    ) {
        val rect = RectF(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, 6f, 6f, bgPaint)
        canvas.drawRect(x, y, x + 4f, y + h, barPaint)

        canvas.drawText(label, x + paddingX, y + 18f, labelPaint)

        var ty = y + 38f
        for (line in valueLines) {
            canvas.drawText(line, x + paddingX, ty, valuePaint)
            ty += valueLineHeight
        }
    }

    /** 圖片外框:淺灰底卡片包住圖片,呈現卡片式視覺。 */
    private fun drawFramedImage(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, bitmap: Bitmap) {
        val framePaint = Paint().apply { color = COLOR_CARD_BG; isAntiAlias = true }
        val frameRect = RectF(x - 8f, y - 8f, x + w + 8f, y + h + 8f)
        canvas.drawRoundRect(frameRect, 8f, 8f, framePaint)
        canvas.drawBitmap(bitmap, x, y, null)

        val borderPaint = Paint().apply {
            color = COLOR_DIVIDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
            isAntiAlias = true
        }
        canvas.drawRoundRect(frameRect, 8f, 8f, borderPaint)
    }

    /** 頁尾:分隔線 + 單位字樣 + 頁碼。 */
    private fun drawFooter(canvas: Canvas, pageNum: Int, totalPages: Int) {
        val footerY = PAGE_HEIGHT - 30f
        val dividerPaint = Paint().apply { color = COLOR_DIVIDER; isAntiAlias = true }
        canvas.drawRect(MARGIN, footerY, PAGE_WIDTH - MARGIN, footerY + 1f, dividerPaint)

        val textPaint = Paint().apply {
            color = COLOR_LABEL
            textSize = 9f
            isAntiAlias = true
        }
        canvas.drawText("桃園市政府水務局．抽水機動隊現場紀錄", MARGIN, footerY + 16f, textPaint)

        val pageText = "第 $pageNum 頁 / 共 $totalPages 頁"
        val pageTextWidth = textPaint.measureText(pageText)
        canvas.drawText(pageText, PAGE_WIDTH - MARGIN - pageTextWidth, footerY + 16f, textPaint)
    }

    /** 簡易文字自動換行(依畫面可用寬度斷行)。 */
    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (ch in text) {
            val test = current.toString() + ch
            if (paint.measureText(test) > maxWidth && current.isNotEmpty()) {
                lines.add(current.toString())
                current = StringBuilder().append(ch)
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    // ---------- Excel ----------
    fun generateXlsx(outputFile: File, record: PumpRecord) {
        val headers = listOf("廠商", "填寫人員", "出工人數", "抽水機規格", "開始抽水時間", "停止抽水時間", "緯度", "經度")
        val row = listOf(
            record.vendor,
            record.fillerName,
            record.workerCount,
            record.spec,
            record.startTime,
            record.stopTime,
            record.lat?.toString().orEmpty(),
            record.lng?.toString().orEmpty()
        )

        val images = mutableListOf<MinimalXlsxWriter.XlsxImage>()
        // 資料列在第 1~2 列(表頭+一列資料),圖片從第 4 列開始放,中間留一列空白
        var rowCursor = 3

        record.mapSnapshot?.let { mapBmp ->
            val resized = scaleBitmapToWidth(mapBmp, 640)
            val bytes = bitmapToPngBytes(resized)
            images.add(
                MinimalXlsxWriter.XlsxImage(
                    bytes = bytes,
                    extension = "png",
                    colFrom = 0,
                    rowFrom = rowCursor,
                    widthPx = resized.width,
                    heightPx = resized.height
                )
            )
            rowCursor += estimateRowsForImage(resized.height)
        }

        record.photoFiles.forEach { file ->
            try {
                val watermarked = ImageWatermarkUtils.watermark(
                    file,
                    "拍攝時間: ${formatFileDate(file)}",
                    "座標: ${formatCoord(record.lat, record.lng)}"
                )
                val resized = scaleBitmapToWidth(watermarked, 520)
                val bytes = bitmapToJpegBytes(resized)
                images.add(
                    MinimalXlsxWriter.XlsxImage(
                        bytes = bytes,
                        extension = "jpeg",
                        colFrom = 0,
                        rowFrom = rowCursor,
                        widthPx = resized.width,
                        heightPx = resized.height
                    )
                )
                rowCursor += estimateRowsForImage(resized.height)
            } catch (e: Exception) {
                // 單張照片處理失敗不影響整份檔案產生
            }
        }

        MinimalXlsxWriter.write(outputFile, headers, listOf(row), images)
    }

    // ---------- 共用小工具 ----------
    private fun formatCoord(lat: Double?, lng: Double?): String {
        return if (lat != null && lng != null) {
            String.format(Locale.US, "%.6f, %.6f", lat, lng)
        } else {
            "未取得"
        }
    }

    private fun formatFileDate(file: File): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.TAIWAN).format(Date(file.lastModified()))
    }

    private fun scaleBitmapToWidth(bitmap: Bitmap, targetWidth: Int): Bitmap {
        if (bitmap.width <= targetWidth) return bitmap
        val ratio = targetWidth.toFloat() / bitmap.width
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun bitmapToPngBytes(bitmap: Bitmap): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        return stream.toByteArray()
    }

    private fun bitmapToJpegBytes(bitmap: Bitmap): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        return stream.toByteArray()
    }

    // 用圖片實際高度(像素)概算要留幾列空間,避免下一張圖片跟前一張重疊
    private fun estimateRowsForImage(heightPx: Int): Int {
        val approxRowHeightPx = 20
        return (heightPx / approxRowHeightPx) + 3
    }
}
