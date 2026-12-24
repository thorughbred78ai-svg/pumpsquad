# 抽水機動隊 (PumpSquad) — Android 專案

這是一個完整的 Android Studio 專案原始碼,功能包含:
- 畫面最上方顯示雙 Logo(桃園市政府水務局 + 桃園市政府)
- 整體介面採**深色科技風設計**:深藍漸層背景、霓虹青色強調色、卡片分區配左側強調色條、發光邊框輸入框,詳見下方「視覺設計」章節
- 表單輸入:廠商、填寫人員姓名、出工人數(文字輸入)、抽水機規格數量(3英寸 / 6英寸 / 12英寸各自輸入數量,可同時登記多種規格)、開始抽水時間、停止抽水時間
- 表單內容(廠商、填寫人員、出工人數、規格數量、開始/停止時間、座標)會在 App 關閉時**自動儲存到手機**,下次打開 App 會自動帶回上次填寫的內容(座標還原後也會自動重新載入地圖圖片)
- 「刪除既有資訊」按鈕可一次清除已儲存的表單資料,重新開始填寫
- 畫面右下角有半透明浮動「GPT」按鈕,點開會彈出半透明對話面板(內嵌 ChatGPT 網頁 https://chatgpt.com/ ),操作人員可直接在裡面問答;再點一次按鈕或按右上角 ✕ 收合
- GPS 定位取得目前座標,並下載一張標示該點位的靜態地圖圖片顯示在畫面上,**不需要申請任何 API Key**,也不依賴互動式網頁地圖(避免部分機型 WebView 顯示不出來的問題)
- 相機拍照,**可連續拍攝多張**,拍好的照片會以縮圖排列在畫面上,並自動依照片的 EXIF 拍攝角度修正方向(避免直拍/橫拍的照片顯示歪斜)
- 紀錄可選擇輸出成 **PDF(A4 尺寸,採麥肯錫顧問簡報風格:每頁一個重點、關鍵訊息列、結構化資訊卡片,頁首含雙 Logo)** 與 / 或 **Excel(.xlsx,文字放大易讀)**,兩種格式都會內嵌「地圖圖片」與「每張照片(右下角自動標註拍攝日期與座標)」,畫面上有勾選框可分別開關
- 產生的 PDF / Excel 會存到手機「下載/PumpSquad」資料夾,**不會上傳到任何雲端服務**
- 畫面最下方顯示開發者資訊面板
- 產生紀錄時可勾選「同時開啟分享選單」,完成後自動開啟系統分享選單,可在清單中選 LINE 再選要傳給誰或哪個群組
- App 開屏圖示已換成抽水機主題圖案
- 已處理 Android 15/16 強制邊到邊(edge-to-edge)顯示的問題,畫面內容不會被手機的狀態列/虛擬導覽列擋住

目標環境:`compileSdk / targetSdk = 36`(對應 Android 16),`minSdk = 26`,可在 One UI 8.5 上正常安裝執行。

---

## 為什麼沒有直接附上 .apk?

產生可安裝的 APK 必須用 Android SDK + Gradle 實際編譯。這個版本已移除所有需要另外申請金鑰/帳號的雲端功能(地圖改用免費、不需 API Key 的 OpenStreetMap;雲端硬碟上傳功能已整個拿掉),因此**你不需要準備任何 Google Cloud 帳號或金鑰**,直接編譯即可產出可用的 APK。

---

## 視覺設計

整體介面改成深色科技風,設計檔案都在 `res/values/colors.xml`(配色)、`res/values/themes.xml`(元件樣式)、`res/drawable/bg_*.xml`(卡片/漸層/邊框圖形)裡,方便你之後想微調顏色或風格。

- **配色**:深藍黑背景(`bg_base` / `bg_surface`)+ 霓虹青色強調(`accent_cyan`),搭配綠色(成功/儲存)、紅色(危險操作)、琥珀色點綴
- **版面**:每個功能區塊(基本資料、規格數量、作業時間、現場定位、現場照片、紀錄輸出)都獨立卡片呈現,卡片左上角有青色強調色條 + 標題
- **按鈕分級**:主要動作(取得座標、拍照、產生紀錄)用實心青色按鈕;次要動作(選時間、刪除既有資訊)用青色外框的線框按鈕;危險動作(關閉 App)用紅色按鈕
- **輸入框**:深色底 + 霓虹青色外框,聚焦時更亮
- **規格縮圖**:三種抽水機規格的示意圖加上青色細框,呼應整體風格
- **頂部橫幅**:雙 Logo 上方搭配深藍到近黑的斜角漸層背景,標題文字加寬字距營造科技感

如果之後想換成別的主題色(例如換成水務局慣用的藍綠色),只要改 `colors.xml` 裡的 `accent_cyan` 系列顏色即可,其他地方都是引用這幾個顏色變數,不用逐一修改版面檔案。

---

## 建置步驟

### 1. 用 Android Studio 開啟專案
1. 下載並解壓縮這個資料夾,**放到全英文、無空格的路徑**(例如 `C:\AndroidProjects\PumpSquad`),避免中文路徑導致編譯失敗。
2. 開啟 Android Studio(建議 Ladybug 或更新版本,需 JDK 17)。
3. `File > Open`,選擇 `PumpSquad` 資料夾。
4. 第一次開啟時允許 Android Studio 自動補齊 Gradle Wrapper 並同步。

### 2. 產生 APK
- 測試用:`Build > Build App Bundle(s) / APK(s) > Build APK(s)`,產出於 `app/build/outputs/apk/debug/`。
- 正式發佈:`Build > Generate Signed Bundle / APK`,依畫面建立或選擇簽署金鑰。

### 3. 安裝到手機
將產出的 `app-debug.apk`(或簽署版 APK)透過 USB / 檔案傳輸方式安裝到 One UI 8.5 手機上;由於不是從 Play 商店安裝,需要在手機的「安裝未知來源應用程式」設定中允許。

---

## 關於地圖顯示

地圖改用**靜態圖片**的做法,不再用互動式網頁地圖:取得座標後,程式會在背景執行緒直接下載 OpenStreetMap 的圖磚(tile)圖片、拼接成一張圖並疊上紅色標記,存成一張 `Bitmap` 顯示在畫面上。這張圖同時也是 PDF/Excel 裡用的地圖圖片,螢幕看到什麼、存檔就是什麼,不會再有顯示不一致的問題。

(先前版本用 WebView 顯示互動式地圖再截圖,但 WebView 為了截圖必須切成軟體繪圖層,這在部分手機上反而會讓地圖整個顯示不出來,所以改用現在這個更穩定的靜態圖片做法。)

**使用需求:**
- 手機需要有網路連線(下載地圖圖磚),沒有網路時地圖區塊會顯示「地圖載入失敗,請確認網路連線後重新取得座標」,但不影響其他功能。
- 按下「取得目前座標」後,畫面上的地圖文字會先顯示「地圖載入中...」,下載完成後才會顯示圖片,通常一兩秒內完成。

---

## 功能對應的程式位置

| 功能 | 檔案 / 方法 |
|---|---|
| 表單欄位 | `activity_main.xml`(廠商、填寫人員姓名、出工人數輸入框,三種規格的數量輸入,開始/停止時間按鈕) |
| 雙 Logo | `res/drawable/logo_water_bureau.png`(桃園市政府水務局)+ `logo_city_government.png`(桃園市政府),顯示在畫面最上方 |
| 表單自動儲存 / 載入 | `MainActivity.kt` → `saveFormToPrefs()`(App `onPause` 時儲存)/ `loadSavedForm()`(`onCreate` 時載入),使用 `SharedPreferences` |
| 刪除既有資訊 | `activity_main.xml` 的 `btnClearForm` + `MainActivity.kt` → `confirmDeleteSavedInfo()`(清除 SharedPreferences 並重置表單) |
| 浮動 GPT 對話面板 | `activity_main.xml` 的 `fabChat` / `chatPanel` / `chatWebView` + `MainActivity.kt` → `setupChatPanel()` / `toggleChatPanel()`(內嵌 WebView 載入 `https://chatgpt.com/`) |
| 抽水機規格數量 | `activity_main.xml` 的 `etQty3Inch` / `etQty6Inch` / `etQty12Inch`,`MainActivity.kt` → `generateAndSaveRecord()` 組成規格摘要字串 |
| 規格示意圖 | `res/drawable/pump_spec_3inch.jpg`、`pump_spec_6inch.jpg`、`pump_spec_12inch.jpg`,固定顯示在對應規格的數量輸入框旁 |
| 定位 | `MainActivity.kt` → `fetchLocation()`(FusedLocationProviderClient) |
| 座標地圖標示 | `MainActivity.kt` → `loadStaticMap()` + `MapImageUtils.kt` → `buildStaticMapBitmap()`(背景執行緒下載 OpenStreetMap 圖磚並疊加標記,顯示於 `activity_main.xml` 的 `ivMapPreview`) |
| 多張拍照 | `MainActivity.kt` → `launchCamera()` + `photoFiles` 清單 + `addPhotoThumbnail()`(縮圖畫廊) |
| 照片角度修正(EXIF) | `ImageWatermarkUtils.kt` → `decodeRotatedBitmap()`(讀取 EXIF 方向資訊並旋轉,套用在縮圖顯示與 PDF/Excel 匯出) |
| 存檔到手機下載資料夾 | `FileSaveUtils.kt` → `saveToDownloads()`(API 29+ 用 MediaStore,API 28- 用傳統公用目錄) |
| 產生 PDF | `RecordExporter.kt` → `generatePdf()`(內建 `PdfDocument`,**A4 尺寸** 595x842pt;**麥肯錫顧問簡報風格**:每頁頁首深藏青底 + 雙 Logo + 頁面大標題,標題下方有「關鍵訊息列」高亮該頁一句結論,第一頁用兩欄卡片網格呈現作業資訊,地圖與每張照片各自獨立一頁並加外框,頁尾有單位字樣 + 頁碼) |
| 產生 Excel | `RecordExporter.kt` → `generateXlsx()` + `MinimalXlsxWriter.kt`(手刻最小可用 OOXML,不依賴 Apache POI;**已放大表頭/資料字型與欄寬**,並內嵌地圖截圖與浮水印照片) |
| 地圖圖片 | `MainActivity.kt` → 取得座標成功後呼叫 `loadStaticMap()`,結果存進 `currentMapBitmap`,產生紀錄時傳入 `RecordExporter.PumpRecord.mapSnapshot` |
| 照片浮水印 | `ImageWatermarkUtils.kt` → `watermark()`(在照片右下角疊加拍攝日期與座標文字) |
| 開發者資訊面板 | `activity_main.xml` 最底部的固定文字 TextView |
| 關閉 App | `activity_main.xml` 的 `btnExitApp` + `MainActivity.kt` → `confirmExitApp()`(跳確認對話框後呼叫 `finishAndRemoveTask()`) |
| 分享檔案 | `activity_main.xml` 的 `cbShareLine` + `MainActivity.kt` → `shareFilesToLine()`(單一檔案用 `ACTION_SEND`、多檔用 `ACTION_SEND_MULTIPLE`,一律呼叫系統標準分享選單,由使用者自己在清單中點選 LINE) |
| App 開屏圖示 | `res/drawable-xxxhdpi/ic_launcher_foreground.png`(抽水機示意圖裁成圓形,白底 + 深藍色背景)+ `res/mipmap-anydpi-v26/ic_launcher.xml` |
| 避免內容被系統列擋住 | `MainActivity.kt` → `applyEdgeToEdgeInsets()`(套用 `WindowInsetsCompat` 系統列邊距) |

---

## 可視需要調整的地方
- 目前每次「產生紀錄」都會產生**新的一份** PDF / Excel(檔名含時間戳記),彼此不會互相覆蓋,方便同一天多次抽水都各自留存紀錄。
- 每次按「拍照」都會新增一張到清單,目前沒有刪除單張照片的功能;若需要可以加一顆刪除鈕在縮圖上。
- Excel 目前每次是「單筆一列」的 .xlsx;若要做成長期彙整表(每次紀錄自動附加到同一份 Excel 的新一列),我可以再幫你加。
- 地圖圖片是取得座標成功後在背景下載組成的,所以**必須先按過「取得目前座標」並等它顯示出來**,PDF/Excel 裡才會有地圖圖片;沒有網路連線時地圖會顯示載入失敗訊息,但不影響其他內容。
- Excel 內嵌圖片是手動組出的 OOXML 格式,已用 Excel、WPS、Google 試算表測試可正常開啟顯示;若日後改用其他小眾試算表軟體開啟有問題,再跟我說,我可以再調整相容性。
- 分享到 LINE 這個功能,Android 系統不允許 App 直接「幫你選好」要傳給誰,只能開啟 LINE 讓你在裡面自己挑聯絡人或群組,這是所有第三方 App 分享到 LINE 的標準流程,無法繞過。
- **已知問題與修正歷程**:
  1. 一開始版本用 `Intent(intent)` 複製建構子產生分享 Intent,遇到「完全沒反應」,原因是被 Android 新的 `IntentRedirect Hardening` 安全機制擋下(缺少 creator token)。改成每次都重新建立全新的 Intent 物件後,問題依舊。
  2. 進一步從 Logcat 分析,發現問題出在:App 直接用 `setPackage("jp.naver.line.android")` 指定跳轉,若 LINE 本身有多個符合的分享頁面,系統會在內部生成一個「僅限 LINE 內部」的選擇畫面(`ResolverActivity`),而這個內部轉發流程在部分 Android 16 系統版本上有相容性問題,啟動時會被安全機制誤擋。
  3. 最終修正:**不再指定特定套件**,一律呼叫標準的系統分享選單(`Intent.createChooser`),讓使用者自己從完整的 App 清單裡點選 LINE。這是 Android 上最主流、經過最多測試的分享路徑,可以穩定避開上述系統內部轉發的問題。
  4. 如果你的系統版本比較舊、或這個問題已被 Android 官方修好,一樣可以正常運作,只是使用上多一個「自己從清單選 LINE」的步驟。
- **「Channel is unrecoverably broken and will be disposed」錯誤修正**:這個錯誤代表畫面被主執行緒的工作卡住太久,系統判定視窗失去回應,直接把輸入通道砍斷。原因是拍照後產生縮圖這段程式(`addPhotoThumbnail()`)原本是在主執行緒直接解碼照片(尤其還要套用 EXIF 旋轉),遇到高畫質相機照片容易卡頓。已修正為把解碼工作丟到背景執行緒處理,只有最後把縮圖顯示到畫面上這一步才切回主執行緒,大幅降低卡住畫面的機會。

## 關於浮動 GPT 對話面板的重要限制

這個面板本質上是內嵌一個 WebView 讀取 `https://chatgpt.com/`,操作上有兩個先天限制,不是程式錯誤:

1. **用 Google 帳號登入會被擋**:Google 基於安全政策,禁止在 WebView(非獨立瀏覽器)裡完成 Google 帳號登入,登入時會看到「這個瀏覽器或App可能不安全」的錯誤畫面。**改用 Email + 密碼登入 ChatGPT 帳號就不會有這個問題**;如果操作人員的帳號只能用 Google 登入,建議請他們額外設定一組 OpenAI 的 Email 密碼登入方式。
2. **需要網路連線**:現場如果收訊不好,對話面板會打不開或回應很慢,這跟其他功能(拍照、存檔)互不影響,可以正常使用其他功能。
3. 對話內容不會被這個 App 記錄或上傳到任何地方,單純是嵌入你手機瀏覽器等級的網頁畫面,登入狀態、對話紀錄都是 ChatGPT 官方網站自己在管理。
