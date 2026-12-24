package com.pumpsquad.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/**
 * 產生「靜態地圖圖片」(不是互動式網頁地圖):
 * 直接下載 OpenStreetMap 的圖磚(tile),拼接成一張圖,並在正確位置畫上標記。
 *
 * 這個做法取代了原本用 WebView 顯示互動地圖再截圖的方式 —— WebView 在部分機型上
 * (尤其搭配軟體繪圖層時)會整個顯示不出來,而且截圖穩定度也不好。
 * 改成直接組一張 Bitmap,螢幕顯示、PDF、Excel 都用同一張圖,不會再有顯示不一致的問題。
 *
 * 必須在背景執行緒呼叫(內部會做網路連線)。
 */
object MapImageUtils {

    private const val TILE_SIZE = 256
    private const val ZOOM = 16
    private const val GRID = 3 // 3x3 圖磚拼接,確保標記點不會太靠近邊緣
    private const val VIEW_WIDTH = 560
    private const val VIEW_HEIGHT = 340

    /**
     * 依經緯度組出一張含紅色標記的靜態地圖圖片,失敗(例如沒有網路)回傳 null。
     */
    fun buildStaticMapBitmap(lat: Double, lng: Double): Bitmap? {
        return try {
            val n = 2.0.pow(ZOOM)
            val latRad = Math.toRadians(lat)
            val xGlobalPx = (lng + 180.0) / 360.0 * n * TILE_SIZE
            val yGlobalPx = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n * TILE_SIZE

            val centerTileX = (xGlobalPx / TILE_SIZE).toInt()
            val centerTileY = (yGlobalPx / TILE_SIZE).toInt()

            val composed = Bitmap.createBitmap(
                GRID * TILE_SIZE, GRID * TILE_SIZE, Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(composed)
            var anyTileLoaded = false

            for (dx in -1..1) {
                for (dy in -1..1) {
                    val tx = centerTileX + dx
                    val ty = centerTileY + dy
                    val destX = ((dx + 1) * TILE_SIZE).toFloat()
                    val destY = ((dy + 1) * TILE_SIZE).toFloat()
                    val tile = fetchTileBitmap(ZOOM, tx, ty)
                    if (tile != null) {
                        canvas.drawBitmap(tile, destX, destY, null)
                        anyTileLoaded = true
                    } else {
                        val placeholder = Paint().apply { color = Color.rgb(224, 224, 224) }
                        canvas.drawRect(destX, destY, destX + TILE_SIZE, destY + TILE_SIZE, placeholder)
                    }
                }
            }

            if (!anyTileLoaded) return null // 完全沒有網路或圖磚服務不可用

            // 標記在整張拼接圖裡的座標
            val markerX = (xGlobalPx - (centerTileX - 1) * TILE_SIZE).toFloat()
            val markerY = (yGlobalPx - (centerTileY - 1) * TILE_SIZE).toFloat()
            drawMarker(canvas, markerX, markerY)

            // 裁切成適合畫面顯示與存檔的大小,並確保標記維持在裁切範圍內
            val maxLeft = (composed.width - VIEW_WIDTH).toFloat()
            val maxTop = (composed.height - VIEW_HEIGHT).toFloat()
            val cropLeft = (markerX - VIEW_WIDTH / 2f).coerceIn(0f, maxLeft)
            val cropTop = (markerY - VIEW_HEIGHT / 2f).coerceIn(0f, maxTop)

            Bitmap.createBitmap(
                composed, cropLeft.toInt(), cropTop.toInt(), VIEW_WIDTH, VIEW_HEIGHT
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun drawMarker(canvas: Canvas, x: Float, y: Float) {
        val outerPaint = Paint().apply {
            color = Color.WHITE
            isAntiAlias = true
        }
        val innerPaint = Paint().apply {
            color = Color.rgb(217, 48, 37) // 紅色標記,跟 Google/OSM 常見標記色系接近
            isAntiAlias = true
        }
        canvas.drawCircle(x, y, 12f, outerPaint)
        canvas.drawCircle(x, y, 8f, innerPaint)
    }

    private fun fetchTileBitmap(zoom: Int, x: Int, y: Int): Bitmap? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL("https://tile.openstreetmap.org/$zoom/$x/$y.png")
            connection = (url.openConnection() as HttpURLConnection).apply {
                // OpenStreetMap 圖磚使用規範要求標示 User-Agent,識別是哪個應用程式在使用
                setRequestProperty("User-Agent", "PumpSquadApp/1.0 (Android internal tool)")
                connectTimeout = 8000
                readTimeout = 8000
                doInput = true
            }
            connection.connect()
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.use { BitmapFactory.decodeStream(it) }
            } else {
                null
            }
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
