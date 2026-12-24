# 抽水機動隊 PumpSquad — Rust Web 服務

抽水作業現場紀錄工具。原為 Android APP（Kotlin，創作者 **HHHuang**，2026/07），
本 repo 將其改寫為單一 Rust Web 服務，並附上原始 Android 原始碼（`android/`）。

## 功能

- 雙 Logo（桃園市政府水務局 + 桃園市政府）深色科技風表單：廠商、填寫人員、
  出工人數、抽水機規格數量（3 / 6 / 12 英寸，附規格示意圖）、開始 / 停止抽水時間
- 表單自動儲存到服務主機（後端 API），下次開啟自動帶回；「刪除既有資訊」一鍵清除
- GPS 定位（瀏覽器 Geolocation）+ OpenStreetMap 圖磚拼接靜態地圖標記（免 API Key）
- 拍照 / 選照片多張（`input capture`），縮圖排列，依 EXIF 方向修正，
  右下角疊加拍攝日期與座標浮水印，可刪除單張
- 匯出 **PDF**：A4 簡報風格列印版面（雙 Logo、關鍵訊息列、資訊卡片、地圖與
  浮水印照片各一頁），於列印視窗選「另存為 PDF」
- 匯出 **Excel .xlsx**：手刻最小 OOXML（移植 Android 版 `MinimalXlsxWriter`），
  放大字型、加寬欄位，內嵌地圖與浮水印照片
- 紀錄持久化：每筆紀錄 JSON + 照片 + 地圖存於服務主機 `data/records/<id>/`，
  頁面下方有紀錄清單可刪除
- 浮動 GPT 按鈕：新分頁開啟 <https://chatgpt.com/>
- 分享：支援 Web Share API 的瀏覽器可直接分享 .xlsx，否則改為下載

## 架構

- Rust + axum 單一 binary，前端 HTML/CSS/JS 與圖片資源全部內嵌
  （`include_str!` / `include_bytes!`），無外部 CDN 依賴
- 預設監聽 `127.0.0.1:8894`，環境變數 `PUMPSQUAD_ADDR`、`PUMPSQUAD_DATA` 可調整
- API：`GET/PUT/DELETE /api/state`（表單自動儲存）、
  `POST/GET /api/records`、`GET/DELETE /api/records/{id}`、
  `GET /api/records/{id}/files/{file}`、`GET /api/health`
- 安全：檔名白名單防路徑穿越、圖片 magic bytes 檢查、數量與大小上限
  （照片 ≤20 張、單張 ≤8MB、請求 ≤40MB）、原子寫入（tmp + rename）

## 建置與執行

```bash
cargo build --release
PUMPSQUAD_DATA=./data ./target/release/pumpsquad
# 開啟 http://127.0.0.1:8894
```

systemd user service 範本見 `deploy/pumpsquad.service`：

```bash
cp deploy/pumpsquad.service ~/.config/systemd/user/
systemctl --user daemon-reload
systemctl --user enable --now pumpsquad
```

## 與 Android 版的差異（誠實列出）

| 項目 | Android 版 | Web 版 |
|---|---|---|
| 執行方式 | 手機離線 APP | 需連到服務主機（瀏覽器開啟） |
| GPS / 相機 | 系統權限即可 | 需 **HTTPS 或 localhost**（瀏覽器安全限制），區網 HTTP 無法定位 |
| GPT 面板 | 內嵌 WebView 半透明面板 | 新分頁開啟 chatgpt.com（無 WebView 登入限制） |
| PDF | PdfDocument 直接產生檔案 | A4 列印版面，於列印視窗另存 PDF |
| Excel | 手刻 OOXML 內嵌圖片 | 同樣手刻 OOXML 內嵌地圖與浮水印照片 |
| 分享 | 系統分享選單（LINE 等） | Web Share API（支援的瀏覽器）或下載後自行傳送 |
| 儲存 | 手機「下載/PumpSquad」 | 服務主機 `data/` + 瀏覽器下載 |
| 刪除單張照片 | 無 | 有（縮圖右上角 ✕） |

地圖需網路下載 OSM 圖磚；無網路時定位座標仍可記錄，僅地圖無法顯示。

## Android 原始碼

`android/` 為原始 Kotlin 專案（Android Studio 開啟，compileSdk/targetSdk 36、
minSdk 26），功能對應表見 `android/README.md`。

## 授權與商標

- 程式碼採 **MIT 授權**（見 `LICENSE`），創作者 HHHuang。
- `logo_city_government.png`、`logo_water_bureau.png` 為桃園市政府／
  桃園市政府水務局機關標誌，商標權歸原機關所有，不在 MIT 授權範圍內；
  轉用本程式於其他單位時請更換標誌。
- 地圖圖磚 © OpenStreetMap contributors（ODbL）。
