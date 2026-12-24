package com.pumpsquad.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream

/**
 * 將已產生的 PDF / Excel 檔案另存一份到手機的「下載/PumpSquad」資料夾,
 * 讓使用者可以直接在檔案管理器或下載清單看到,不必依賴雲端硬碟上傳成功。
 *
 * Android 10 (API 29) 以上使用 MediaStore,不需要額外的儲存權限。
 * Android 9 (API 28) 以下使用傳統公用目錄寫入,需要 WRITE_EXTERNAL_STORAGE 權限。
 */
object FileSaveUtils {

    fun saveToDownloads(
        context: Context,
        sourceFile: File,
        mimeType: String,
        displayName: String
    ): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/PumpSquad"
                    )
                }
                val resolver = context.contentResolver
                val uri: Uri? = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    }
                    true
                } else {
                    false
                }
            } else {
                @Suppress("DEPRECATION")
                val downloadsDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "PumpSquad"
                )
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val destFile = File(downloadsDir, displayName)
                FileInputStream(sourceFile).use { input ->
                    destFile.outputStream().use { out -> input.copyTo(out) }
                }
                true
            }
        } catch (e: Exception) {
            false
        }
    }
}
