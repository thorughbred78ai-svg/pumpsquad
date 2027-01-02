# Taiwan PumpSquad — Field records for pumping operations

> **Maintenance status: frozen / 維護狀態：凍結。** No new features; security/dependency fixes only. For active development see [taiwan-disaster-dispatch](https://github.com/thorughbred78ai-svg/taiwan-disaster-dispatch) (Taiwan disaster dispatch). 本專案已凍結新功能，僅修安全與依賴問題；現役開發請見 [taiwan-disaster-dispatch](https://github.com/thorughbred78ai-svg/taiwan-disaster-dispatch)。


> **Pain point:** Pumping crews record operations on paper in the rain. This Rust web tool captures field records for mobile pumping teams.

[English](#english) | [繁體中文](#zh-tw)

**One-line install:** `git clone https://github.com/thorughbred78ai-svg/pumpsquad && cd pumpsquad && cargo run --release → http://127.0.0.1:8894`

![screenshot](docs/screenshot.png)

**Ecosystem:** [Taiwan GIS AI](https://github.com/thorughbred78ai-svg/taiwan-gis-ai) · [Gov Data MCP](https://github.com/thorughbred78ai-svg/taiwan-gov-data-mcp) · [Showcase](https://thorughbred78ai-svg.github.io/)

---

<a id="zh-tw"></a>

# 抽水機動隊 PumpSquad — Rust Web 服務

[![License: MIT OR Apache-2.0](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE) [![Release](https://img.shields.io/github/v/release/thorughbred78ai-svg/pumpsquad)](https://github.com/thorughbred78ai-svg/pumpsquad/releases) [![Rust](https://img.shields.io/badge/Rust-axum-orange?logo=rust&logoColor=white)](https://www.rust-lang.org/)

[繁體中文](#繁體中文) | [English](#english)

![主畫面截圖 Screenshot](docs/screenshot.png)

## 繁體中文

**一行啟動 / Quick start：** `git clone https://github.com/thorughbred78ai-svg/pumpsquad.git && cd pumpsquad && cargo run --release`，然後開啟 <http://127.0.0.1:8894>。預編譯 binary（Linux x86_64）見 [Releases](https://github.com/thorughbred78ai-svg/pumpsquad/releases)。

抽水作業現場紀錄工具。原為 Android APP（Kotlin，創作者 **HHHuang**，2026/07），
本 repo 將其改寫為單一 Rust Web 服務，並附上原始 Android 原始碼（`android/`）。
介面支援繁體中文 / English 即時切換（頁首按鈕，偏好存於瀏覽器 localStorage）；
英文模式下列印報告與 Excel 表頭同步英譯，使用者輸入資料原樣保留。

### 功能

- 深色科技風表單：廠商、填寫人員、
  出工人數、抽水機規格數量（3 / 6 / 12 英寸，附規格示意圖）、開始 / 停止抽水時間
- 表單自動儲存到服務主機（後端 API），下次開啟自動帶回；「刪除既有資訊」一鍵清除
- GPS 定位（瀏覽器 Geolocation）+ OpenStreetMap 圖磚拼接靜態地圖標記（免 API Key）
- 拍照 / 選照片多張（`input capture`），縮圖排列，依 EXIF 方向修正，
  右下角疊加拍攝日期與座標浮水印，可刪除單張
- 匯出 **PDF**：A4 簡報風格列印版面（關鍵訊息列、資訊卡片、地圖與
  浮水印照片各一頁），於列印視窗選「另存為 PDF」
- 匯出 **Excel .xlsx**：手刻最小 OOXML（移植 Android 版 `MinimalXlsxWriter`），
  放大字型、加寬欄位，內嵌地圖與浮水印照片
- 紀錄持久化：每筆紀錄 JSON + 照片 + 地圖存於服務主機 `data/records/<id>/`，
  頁面下方有紀錄清單可刪除
- 浮動 GPT 按鈕：新分頁開啟 <https://chatgpt.com/>
- 分享：支援 Web Share API 的瀏覽器可直接分享 .xlsx，否則改為下載

### 架構

- Rust + axum 單一 binary，前端 HTML/CSS/JS 與圖片資源全部內嵌
  （`include_str!` / `include_bytes!`），無外部 CDN 依賴
- 預設監聽 `127.0.0.1:8894`，環境變數 `PUMPSQUAD_ADDR`、`PUMPSQUAD_DATA` 可調整
- API：`GET/PUT/DELETE /api/state`（表單自動儲存）、
  `POST/GET /api/records`、`GET/DELETE /api/records/{id}`、
  `GET /api/records/{id}/files/{file}`、`GET /api/health`
- 安全：檔名白名單防路徑穿越、圖片 magic bytes 檢查、數量與大小上限
  （照片 ≤20 張、單張 ≤8MB、請求 ≤40MB）、原子寫入（tmp + rename）

### Telegram 查詢與推播範例

[`telegram/`](telegram/) 提供標準函式庫 Python Bot 範例：`/status`、`/records`、`/subscribe` 指令查詢與訂閱推播（去重）。token 只走 `TELEGRAM_BOT_TOKEN` 環境變數、chat id 白名單，詳見 [telegram/README.md](telegram/README.md)。

### 建置與執行

```bash
cargo build --release
PUMPSQUAD_DATA=./data ./target/release/pumpsquad
# 開啟 http://127.0.0.1:8894
```

#### systemd socket activation（閒置自動停）

systemd user unit 範本見 `systemd/pumpsquad.service` 與 `systemd/pumpsquad.socket`。
平時只有 socket 在監聽 `127.0.0.1:8894`，第一個連線進來才啟動服務；
閒置 `IDLE_TIMEOUT_SECS` 秒（預設 600）無請求，程序自動退出釋放資源，
下次連線再由 socket 喚醒（本機實測首次喚醒約 20ms）。

```bash
cp systemd/pumpsquad.service systemd/pumpsquad.socket ~/.config/systemd/user/
systemctl --user daemon-reload
systemctl --user disable --now pumpsquad.service   # 不要 enable service 本身
systemctl --user enable --now pumpsquad.socket
curl http://127.0.0.1:8894/api/health               # 觸發喚醒
```

- `IDLE_TIMEOUT_SECS=0` 可停用閒置退出；直接執行 binary（無 socket）時
  仍自行 bind `PUMPSQUAD_ADDR`，行為不變。
- 若要改回常駐：先 `systemctl --user disable --now pumpsquad.socket`，
  再 enable service，避免 socket 與服務同時 bind 同一 port。

### 與 Android 版的差異（誠實列出）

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

### Android 原始碼

`android/` 為原始 Kotlin 專案（Android Studio 開啟，compileSdk/targetSdk 36、
minSdk 26），功能對應表見 `android/README.md`。

### 授權與商標

- 程式碼採 **MIT OR Apache-2.0 雙授權**（見 `LICENSE`），創作者 HHHuang。
- 原機關標誌（LOGO）已移除，頁首改以文字標題呈現；本 repo 不含任何機關商標圖檔。
- 地圖圖磚 © OpenStreetMap contributors（ODbL）。

### 記憶體分配器

全域分配器採 [mimalloc](https://github.com/microsoft/mimalloc)（feature `mimalloc`，預設啟用）；以 `cargo build --release --no-default-features` 可改回系統分配器。小型服務建議設定環境變數 `MIMALLOC_ARENA_EAGER_COMMIT=0` 降低閒置 RSS。

---

## English

![Main screen screenshot](docs/screenshot.png)

**Quick start:** `git clone https://github.com/thorughbred78ai-svg/pumpsquad.git && cd pumpsquad && cargo run --release`, then open <http://127.0.0.1:8894>. Prebuilt binaries (Linux x86_64) are on the [Releases](https://github.com/thorughbred78ai-svg/pumpsquad/releases) page.

A field record tool for pumping operations. Originally an Android app
(Kotlin, creator **HHHuang**, 2026/07); this repo rewrites it as a single
Rust web service and includes the original Android source (`android/`).
The UI supports instant Traditional Chinese / English switching (header
toggle, preference kept in browser localStorage); in English mode the
print report and Excel headers are translated too, while user-entered
data is kept exactly as-is.

### Features

- Dark tech-style form: vendor, completed by, workers on site, pump
  specifications and quantities (3 / 6 / 12-inch, with reference photos),
  pumping start / stop times
- The form auto-saves to the server (backend API) and is restored on the
  next visit; "Delete Saved Information" clears it in one click
- GPS location (browser Geolocation) + a static map stitched from
  OpenStreetMap tiles with a marker (no API key required)
- Take / select multiple photos (`input capture`), shown as thumbnails,
  orientation corrected from EXIF data, with a date and coordinates
  watermark in the bottom-right corner; individual photos can be deleted
- Export **PDF**: an A4 presentation-style print layout (key-info bar,
  info cards, map and watermarked photos one per page); choose
  "Save as PDF" in the print dialog
- Export **Excel .xlsx**: a hand-written minimal OOXML writer (ported
  from the Android `MinimalXlsxWriter`), with larger fonts, wider
  columns, and the map and watermarked photos embedded
- Record persistence: each record's JSON, photos, and map are stored on
  the server under `data/records/<id>/`, with a deletable record list at
  the bottom of the page
- Floating GPT button: opens <https://chatgpt.com/> in a new tab
- Sharing: browsers with the Web Share API can share the .xlsx directly;
  otherwise it is downloaded

### Architecture

- Rust + axum single binary; the frontend HTML/CSS/JS and image assets
  are all embedded (`include_str!` / `include_bytes!`), no external CDN
- Listens on `127.0.0.1:8894` by default; adjustable via the
  `PUMPSQUAD_ADDR` and `PUMPSQUAD_DATA` environment variables
- API: `GET/PUT/DELETE /api/state` (form auto-save),
  `POST/GET /api/records`, `GET/DELETE /api/records/{id}`,
  `GET /api/records/{id}/files/{file}`, `GET /api/health`
- Security: filename allowlist against path traversal, image magic-byte
  checks, count and size limits (photos ≤ 20, each ≤ 8 MB, request
  ≤ 40 MB), atomic writes (tmp + rename)

### Telegram query & push example

[`telegram/`](telegram/) contains a standard-library Python bot example: `/status`, `/records`, `/subscribe` queries plus deduplicated subscription pushes. Token via `TELEGRAM_BOT_TOKEN` environment only, chat-ID allow-list; see [telegram/README.md](telegram/README.md).

### Build and run

```bash
cargo build --release
PUMPSQUAD_DATA=./data ./target/release/pumpsquad
# Open http://127.0.0.1:8894
```

#### systemd socket activation (idle auto-stop)

Sample systemd user units are in `systemd/pumpsquad.service` and
`systemd/pumpsquad.socket`. Normally only the socket listens on
`127.0.0.1:8894`; the first connection starts the service. After
`IDLE_TIMEOUT_SECS` seconds (default 600) without requests, the process
exits to free resources and the socket wakes it on the next connection
(first wake measured locally at about 20 ms).

```bash
cp systemd/pumpsquad.service systemd/pumpsquad.socket ~/.config/systemd/user/
systemctl --user daemon-reload
systemctl --user disable --now pumpsquad.service   # do not enable the service itself
systemctl --user enable --now pumpsquad.socket
curl http://127.0.0.1:8894/api/health               # trigger wake-up
```

- `IDLE_TIMEOUT_SECS=0` disables idle exit; running the binary directly
  (without the socket) still binds `PUMPSQUAD_ADDR` itself, unchanged.
- To go back to always-on: first
  `systemctl --user disable --now pumpsquad.socket`, then enable the
  service, so the socket and service do not bind the same port.

### Differences from the Android version (stated honestly)

| Item | Android | Web |
|---|---|---|
| Runtime | Offline phone app | Needs the server (opened in a browser) |
| GPS / camera | System permissions suffice | Requires **HTTPS or localhost** (browser security); LAN HTTP cannot locate |
| GPT panel | Embedded translucent WebView panel | Opens chatgpt.com in a new tab (no WebView sign-in limits) |
| PDF | PdfDocument writes the file directly | A4 print layout, saved as PDF from the print dialog |
| Excel | Hand-written OOXML with embedded images | Same hand-written OOXML, embedding map and watermarked photos |
| Sharing | System share sheet (LINE etc.) | Web Share API (supported browsers) or download and send manually |
| Storage | Phone "Downloads/PumpSquad" | Server `data/` + browser download |
| Delete a single photo | No | Yes (✕ at the thumbnail's top-right) |

The map needs network access to download OSM tiles; offline, the
coordinates are still recorded and only the map is unavailable.

### Android source

`android/` is the original Kotlin project (open in Android Studio,
compileSdk/targetSdk 36, minSdk 26); see `android/README.md` for the
feature mapping.

### License and trademarks

- Code is **MIT licensed** (see `LICENSE`), creator HHHuang.
- The original agency logo has been removed; the header uses a text
  title instead, and this repo contains no agency trademark images.
- Map tiles © OpenStreetMap contributors (ODbL).

### Memory allocator

The global allocator is [mimalloc](https://github.com/microsoft/mimalloc) (feature `mimalloc`, enabled by default); build with `cargo build --release --no-default-features` to fall back to the system allocator. For small services, setting `MIMALLOC_ARENA_EAGER_COMMIT=0` is recommended to lower idle RSS.

## AI Agent / Skill / MCP

供 AI agent 使用：[`SKILL.md`](SKILL.md)（觸發情境、啟動方式、端點表與
curl 範例、安全規則）、[`docs/API.md`](docs/API.md)（依實際路由盤點的
完整 API）、[`mcp/README.md`](mcp/README.md)（MCP 狀態與建議 tool 映射）。
本專案**未內建 MCP server**；agent 經本機 HTTP API
（`127.0.0.1:8894`，無登入）操作，寫入/刪除端點須經使用者確認，
GPS 座標與照片屬個資，GPS/浮水印/PDF/Excel 匯出為前端功能、無後端 API。

For AI agents: see [`SKILL.md`](SKILL.md) (triggers, startup, endpoint
table with curl examples, safety rules), [`docs/API.md`](docs/API.md)
(full API inventoried from the actual routes) and
[`mcp/README.md`](mcp/README.md) (MCP status and suggested tool mapping).
No built-in MCP server; agents use the local HTTP API
(127.0.0.1:8894, no auth), write/delete endpoints require user
confirmation, GPS coordinates and photos are personal data, and
GPS/watermark/PDF/Excel export are front-end only.

<!-- related-projects -->
## 相關專案 / Related projects

- 台灣水資源開放系列入口 / Taiwan Water Open Series portal: https://github.com/thorughbred78ai-svg/taiwan-water-open-series
- 全部公開專案 / All public projects: https://github.com/thorughbred78ai-svg?tab=repositories
- 創作者 / Creator: HHHuang（MIT License）

## Bind address / 綁定位址

By default the server binds `127.0.0.1` on its default port. Set `PORT` to change the port, or `BIND_ADDR=host:port` to override the full bind address (e.g. `BIND_ADDR=127.0.0.1:9000`). If the address is already in use, the program prints an error and exits non-zero. Binding a non-loopback address exposes the service to your network — do so only intentionally.

預設綁定 `127.0.0.1` 與預設埠。可用 `PORT` 改埠，或以 `BIND_ADDR=host:port` 覆寫完整綁定位址（例如 `BIND_ADDR=127.0.0.1:9000`）。位址已被占用時，程式會印出錯誤並以非零狀態退出。綁定非 loopback 位址會將服務暴露於網路，請僅在有意為之時使用。

## Batch A flagship parity / 旗艦比照改版 (2026-12-31, unreleased / 未發布)

- 日夜主題：Primer 色票 + Linear 字體/圓角/陰影，右下角切換鈕（附加 CSS/JS，
  不改原版面結構與操作），localStorage `hhhuang-theme`，預設跟隨系統。
  Day/night Primer+Linear theme via additive CSS/JS; original layout/operations unchanged.
- 六語 UI（部分翻譯）：繁體中文/English/日本語/한국어/Français/Deutsch，
  僅 AI 狀態卡與主要文案；未譯內容維持繁中/英文並如實標示。README 另有
  ja/ko/fr/de 摘要存根（非全文）。Six-language UI is partial, labelled honestly.
- 本機 AI 狀態卡：`GET /api/ai/status`、`POST /api/ai/start|stop`（僅切換本服務
  AI 閘門，不啟停共用 Ollama）；負載/溫度自動降載（≥85°C 小模型、≥90°C 延後
  推論且不升級雲端）；讀不到負載/溫度 = `cannot_judge`，不代表閒置/安全。
  AI 輸出需專家最終判斷，不取代專業判斷。
- 證據/PMTiles 標示：`GET /api/evidence` 公布證據類別（observed/satellite/
  model/registry/statistics/cannot_judge）；本套為 GIS 相關，PMTiles 單檔圖磚尚未整合，明示 cannot_judge 不假造，既有圖層維持原狀。
- 離線行為：本機服務（127.0.0.1:8894）可離線啟動；CDN/圖磚/上游即時資料
  需連網，斷網時可能空白、缺漏或過期，不得視為即時或安全結論
  （cannot_judge ≠ 安全）。未提供 service worker（除非本套另有說明）。
  Offline: local service starts offline; CDN/tiles/upstream data need connectivity.
- 截圖：docs/screenshot.png 存在，但為改版前擷取、本批未重拍，日夜主題外觀以實機為準（缺口如實）。
- 授權/作者：MIT · HHHuang。無密鑰、無個資；金鑰一律由使用者本機填入。


Dual-licensed under MIT OR Apache-2.0; see `LICENSE` and `LICENSE-APACHE`. 本專案採 MIT OR Apache-2.0 雙授權。
