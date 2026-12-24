package com.pumpsquad.app

import android.Manifest
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.pumpsquad.app.databinding.ActivityMainBinding
import java.io.File as JFile
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_NAME = "pump_squad_prefs"
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    private var currentLat: Double? = null
    private var currentLng: Double? = null
    private var startTimeText: String? = null
    private var stopTimeText: String? = null

    // 拍照可拍多張,依序存在這個清單裡
    private val photoFiles = mutableListOf<JFile>()
    private var pendingPhotoUri: Uri? = null
    private var pendingPhotoFile: JFile? = null

    // 地圖是否已載入完成(截圖前用來提醒使用者)
    private var isMapLoaded = false

    // 目前的靜態地圖圖片(取得座標成功後在背景執行緒下載組成)
    private var currentMapBitmap: Bitmap? = null

    private val executor = Executors.newSingleThreadExecutor()

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val locationGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (locationGranted) {
            fetchLocation()
        } else {
            Toast.makeText(this, "需要定位權限才能取得座標", Toast.LENGTH_SHORT).show()
        }
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(this, "需要相機權限才能拍照", Toast.LENGTH_SHORT).show()
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            generateAndSaveRecord()
        } else {
            Toast.makeText(this, "需要儲存權限才能將檔案存到手機", Toast.LENGTH_SHORT).show()
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            pendingPhotoFile?.let { file ->
                photoFiles.add(file)
                addPhotoThumbnail(file)
                binding.tvPhotoCount.text = "已拍攝 ${photoFiles.size} 張照片"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        applyEdgeToEdgeInsets()

        binding.btnStartTime.setOnClickListener { pickDateTime { startTimeText = it; binding.tvStartTime.text = it } }
        binding.btnStopTime.setOnClickListener { pickDateTime { stopTimeText = it; binding.tvStopTime.text = it } }

        binding.btnLocation.setOnClickListener { checkLocationPermissionAndFetch() }
        binding.btnCamera.setOnClickListener { checkCameraPermissionAndLaunch() }
        binding.btnUpload.setOnClickListener { checkStoragePermissionAndGenerate() }
        binding.btnExitApp.setOnClickListener { confirmExitApp() }
        binding.btnClearForm.setOnClickListener { confirmDeleteSavedInfo() }

        setupChatPanel()

        loadSavedForm()
    }

    // ---------- 浮動 GPT 對話面板 ----------
    private var chatLoaded = false

    private fun setupChatPanel() {
        binding.fabChat.setOnClickListener { toggleChatPanel() }
        binding.btnCloseChatPanel.setOnClickListener { hideChatPanel() }

        binding.chatWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            // 用桌面版 UA 開啟,ChatGPT 網頁版在桌面模式下操作介面較完整
            userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        }
    }

    private fun toggleChatPanel() {
        if (binding.chatPanel.visibility == View.VISIBLE) {
            hideChatPanel()
        } else {
            showChatPanel()
        }
    }

    private fun showChatPanel() {
        binding.chatPanel.visibility = View.VISIBLE
        if (!chatLoaded) {
            binding.chatWebView.loadUrl("https://chatgpt.com/")
            chatLoaded = true
        }
    }

    private fun hideChatPanel() {
        binding.chatPanel.visibility = View.GONE
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (binding.chatPanel.visibility == View.VISIBLE) {
            hideChatPanel()
        } else {
            super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        saveFormToPrefs()
    }

    // ---------- 表單自動儲存 / 載入 ----------
    private fun saveFormToPrefs() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("vendor", binding.etVendor.text?.toString().orEmpty())
            putString("fillerName", binding.etFillerName.text?.toString().orEmpty())
            putString("workerCount", binding.etWorkerCount.text?.toString().orEmpty())
            putString("qty3", binding.etQty3Inch.text?.toString().orEmpty())
            putString("qty6", binding.etQty6Inch.text?.toString().orEmpty())
            putString("qty12", binding.etQty12Inch.text?.toString().orEmpty())
            putString("startTime", startTimeText.orEmpty())
            putString("stopTime", stopTimeText.orEmpty())
            putString("lat", currentLat?.toString().orEmpty())
            putString("lng", currentLng?.toString().orEmpty())
            apply()
        }
    }

    private fun loadSavedForm() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        binding.etVendor.setText(prefs.getString("vendor", ""))
        binding.etFillerName.setText(prefs.getString("fillerName", ""))
        binding.etWorkerCount.setText(prefs.getString("workerCount", ""))
        binding.etQty3Inch.setText(prefs.getString("qty3", "0") ?: "0")
        binding.etQty6Inch.setText(prefs.getString("qty6", "0") ?: "0")
        binding.etQty12Inch.setText(prefs.getString("qty12", "0") ?: "0")

        val savedStart = prefs.getString("startTime", "")
        if (!savedStart.isNullOrEmpty()) {
            startTimeText = savedStart
            binding.tvStartTime.text = savedStart
        }
        val savedStop = prefs.getString("stopTime", "")
        if (!savedStop.isNullOrEmpty()) {
            stopTimeText = savedStop
            binding.tvStopTime.text = savedStop
        }

        val savedLat = prefs.getString("lat", "")?.toDoubleOrNull()
        val savedLng = prefs.getString("lng", "")?.toDoubleOrNull()
        if (savedLat != null && savedLng != null) {
            currentLat = savedLat
            currentLng = savedLng
            binding.tvLocation.text = "緯度: $savedLat, 經度: $savedLng"
            loadStaticMap(savedLat, savedLng)
        }
    }

    private fun confirmDeleteSavedInfo() {
        AlertDialog.Builder(this)
            .setTitle("刪除既有資訊")
            .setMessage("確定要清除已儲存的表單資料嗎?此動作無法復原。")
            .setPositiveButton("確定清除") { _, _ ->
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
                resetFormFields()
                Toast.makeText(this, "已清除既有資訊", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun resetFormFields() {
        binding.etVendor.setText("")
        binding.etFillerName.setText("")
        binding.etWorkerCount.setText("")
        binding.etQty3Inch.setText("0")
        binding.etQty6Inch.setText("0")
        binding.etQty12Inch.setText("0")
        startTimeText = null
        stopTimeText = null
        binding.tvStartTime.text = "尚未選擇"
        binding.tvStopTime.text = "尚未選擇"
        currentLat = null
        currentLng = null
        currentMapBitmap = null
        isMapLoaded = false
        binding.tvLocation.text = "尚未取得座標"
        binding.ivMapPreview.setImageDrawable(null)
        binding.tvMapStatus.text = ""
    }

    // ---------- 邊到邊顯示的邊距處理(Android 15/16 預設強制邊到邊,需自行避開系統列) ----------
    private fun applyEdgeToEdgeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    // ---------- 關閉 App ----------
    private fun confirmExitApp() {
        AlertDialog.Builder(this)
            .setTitle("關閉 App")
            .setMessage("確定要關閉抽水機動隊嗎?尚未產生的紀錄不會自動儲存。")
            .setPositiveButton("確定關閉") { _, _ ->
                finishAndRemoveTask()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---------- 地圖(靜態圖磚拼接,不需要 API Key) ----------
    private fun loadStaticMap(lat: Double, lng: Double) {
        isMapLoaded = false
        currentMapBitmap = null
        binding.ivMapPreview.setImageDrawable(null)
        binding.tvMapStatus.text = "地圖載入中..."

        executor.execute {
            val bitmap = MapImageUtils.buildStaticMapBitmap(lat, lng)
            runOnUiThread {
                if (bitmap != null) {
                    currentMapBitmap = bitmap
                    isMapLoaded = true
                    binding.ivMapPreview.setImageBitmap(bitmap)
                    binding.tvMapStatus.text = ""
                } else {
                    binding.tvMapStatus.text = "地圖載入失敗,請確認網路連線後重新取得座標"
                }
            }
        }
    }

    // ---------- 日期時間選擇 ----------
    private fun pickDateTime(onPicked: (String) -> Unit) {
        val cal = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            TimePickerDialog(this, { _, h, min ->
                cal.set(y, m, d, h, min)
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.TAIWAN)
                onPicked(fmt.format(cal.time))
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    // ---------- 定位 ----------
    private fun checkLocationPermissionAndFetch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED
        ) {
            fetchLocation()
        } else {
            requestPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    private fun fetchLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                currentLat = location.latitude
                currentLng = location.longitude
                binding.tvLocation.text = "緯度: ${location.latitude}, 經度: ${location.longitude}"
                loadStaticMap(location.latitude, location.longitude)
            } else {
                Toast.makeText(this, "無法取得座標,請確認 GPS 已開啟", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ---------- 拍照(可多張) ----------
    private fun checkCameraPermissionAndLaunch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            launchCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchCamera() {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.TAIWAN).format(Date())
        val dir = getExternalFilesDir("Pictures")
        val file = JFile.createTempFile("PUMP_$timestamp", ".jpg", dir)
        pendingPhotoFile = file
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        pendingPhotoUri = uri
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        takePictureLauncher.launch(intent)
    }

    private fun addPhotoThumbnail(file: JFile) {
        val sizePx = (88 * resources.displayMetrics.density).toInt()
        val marginPx = (6 * resources.displayMetrics.density).toInt()
        val imageView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                marginEnd = marginPx
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        binding.photoGallery.addView(imageView)

        // 照片解碼(尤其是套用 EXIF 旋轉)是有一定成本的操作,絕對不能放在主執行緒做,
        // 不然容易讓畫面卡住太久,導致系統判定視窗失去回應、
        // 出現「Channel is unrecoverably broken and will be disposed」並把輸入通道砍斷。
        executor.execute {
            val thumbnailBitmap = try {
                ImageWatermarkUtils.decodeRotatedBitmap(file, maxDimension = 300)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                thumbnailBitmap?.let { imageView.setImageBitmap(it) }
            }
        }
    }

    // ---------- 分享檔案 ----------
    private fun buildShareIntent(uris: ArrayList<Uri>): Intent {
        // 每次都重新 new 一個全新的 Intent,不要用複製建構子 Intent(intent) 去複製
        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, uris[0])
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    private fun shareFilesToLine(files: List<JFile>) {
        try {
            val uris = ArrayList(files.map { file ->
                FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            })

            // 不再用 setPackage 直接指定跳轉到 LINE ——
            // 部分機型的系統分享元件在「只有單一符合目標、自動跳過選擇畫面直接啟動」時,
            // 會觸發新版 Android 安全機制(IntentRedirect Hardening)的內部錯誤,屬於系統元件本身的問題。
            // 改成一律呼叫標準分享選單,讓使用者自己在清單裡點選 LINE,可以穩定避開這個問題。
            Log.d("PumpSquad", "開啟分享選單,分享檔案數: ${uris.size}")
            try {
                val chooserIntent = buildShareIntent(uris)
                startActivity(Intent.createChooser(chooserIntent, "分享紀錄檔案(請在清單中選擇 LINE)"))
            } catch (e: Exception) {
                Log.e("PumpSquad", "開啟分享選單失敗", e)
                Toast.makeText(this, "找不到可以分享檔案的應用程式: ${e.message}", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Log.e("PumpSquad", "分享檔案時發生未預期錯誤", e)
            Toast.makeText(this, "分享時發生錯誤: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- 儲存權限檢查(僅 Android 9 以下需要) ----------
    private fun checkStoragePermissionAndGenerate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            == PackageManager.PERMISSION_GRANTED
        ) {
            generateAndSaveRecord()
        } else {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    // ---------- 產生紀錄並存到手機(已取消雲端硬碟同步) ----------
    private fun generateAndSaveRecord() {
        val vendor = binding.etVendor.text?.toString()?.trim().orEmpty()
        val fillerName = binding.etFillerName.text?.toString()?.trim().orEmpty()
        val workerCount = binding.etWorkerCount.text?.toString()?.trim().orEmpty()
        val qty3 = binding.etQty3Inch.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val qty6 = binding.etQty6Inch.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val qty12 = binding.etQty12Inch.text?.toString()?.trim()?.toIntOrNull() ?: 0

        if (vendor.isEmpty()) {
            Toast.makeText(this, "請填寫廠商", Toast.LENGTH_SHORT).show()
            return
        }
        if (qty3 <= 0 && qty6 <= 0 && qty12 <= 0) {
            Toast.makeText(this, "請至少輸入一種抽水機規格的數量", Toast.LENGTH_SHORT).show()
            return
        }

        val specParts = mutableListOf<String>()
        if (qty3 > 0) specParts.add("3英寸 x $qty3 台")
        if (qty6 > 0) specParts.add("6英寸 x $qty6 台")
        if (qty12 > 0) specParts.add("12英寸 x $qty12 台")
        val specSummary = specParts.joinToString("、")

        val savePdf = binding.cbPdf.isChecked
        val saveExcel = binding.cbExcel.isChecked
        val shareToLine = binding.cbShareLine.isChecked
        if (!savePdf && !saveExcel) {
            Toast.makeText(this, "請至少勾選一種儲存格式(PDF 或 Excel)", Toast.LENGTH_SHORT).show()
            return
        }

        if (currentLat != null && currentMapBitmap == null) {
            Toast.makeText(this, "地圖尚未準備好,紀錄裡會先不含地圖圖片", Toast.LENGTH_SHORT).show()
        }

        binding.tvStatus.text = "處理中..."
        val mapBitmap = currentMapBitmap

        executor.execute {
            try {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.TAIWAN).format(Date())
                val record = RecordExporter.PumpRecord(
                    vendor = vendor,
                    fillerName = fillerName,
                    workerCount = workerCount,
                    spec = specSummary,
                    startTime = startTimeText ?: "未填",
                    stopTime = stopTimeText ?: "未填",
                    lat = currentLat,
                    lng = currentLng,
                    photoFiles = photoFiles.toList(),
                    mapSnapshot = mapBitmap
                )

                var savedLocalCount = 0
                val generatedFiles = mutableListOf<JFile>()

                if (savePdf) {
                    val pdfName = "抽水紀錄_$timestamp.pdf"
                    val pdfFile = JFile(cacheDir, pdfName)
                    RecordExporter.generatePdf(this, pdfFile, record)
                    if (FileSaveUtils.saveToDownloads(this, pdfFile, "application/pdf", pdfName)) {
                        savedLocalCount++
                    }
                    generatedFiles.add(pdfFile)
                }

                if (saveExcel) {
                    val xlsxName = "抽水紀錄_$timestamp.xlsx"
                    val xlsxFile = JFile(cacheDir, xlsxName)
                    RecordExporter.generateXlsx(xlsxFile, record)
                    val xlsxMime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    if (FileSaveUtils.saveToDownloads(this, xlsxFile, xlsxMime, xlsxName)) {
                        savedLocalCount++
                    }
                    generatedFiles.add(xlsxFile)
                }

                runOnUiThread {
                    binding.tvStatus.text = "已儲存 $savedLocalCount 個檔案到手機「下載/PumpSquad」資料夾"
                    Toast.makeText(this, "處理完成", Toast.LENGTH_SHORT).show()
                    if (shareToLine && generatedFiles.isNotEmpty()) {
                        shareFilesToLine(generatedFiles)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    binding.tvStatus.text = "處理失敗: ${e.message}"
                }
            }
        }
    }

}
