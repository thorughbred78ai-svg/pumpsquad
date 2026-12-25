---
name: pumpsquad
description: >-
  Use when the user wants to read or update the local PumpSquad （抽水機動隊）
  pumping-operation form state, or list / read / create / delete pumping
  records （抽水紀錄，含照片與地圖） stored by the local pumpsquad service,
  e.g. 「查目前抽水表單填了什麼」「列出抽水紀錄」「新增一筆抽水紀錄」
  「刪除某筆紀錄」. Local HTTP API on 127.0.0.1:8894; no login. Not for
  GPS positioning, photo watermarking or PDF/Excel export — those run only
  in the browser front end.
---

# pumpsquad — AI Agent Skill

## 用途 / Purpose

抽水作業現場紀錄工具（Rust axum 單一 binary，MIT，創作者 HHHuang；
原 Android APP 改寫，原始碼在 `android/`）。後端只負責 **表單 state 與
紀錄（JSON＋照片＋地圖）持久化**；GPS 定位、OpenStreetMap 地圖拼接、
照片浮水印、PDF 列印版面與 Excel .xlsx 匯出都在瀏覽器前端，
**沒有**對應的後端 API，agent 無法經 API 定位、拍照或匯出檔案。

Pumping-operation field record tool. The backend only persists form state
and records (JSON + photos + map image); GPS, map rendering, photo
watermarking and PDF/Excel export are browser-only.

## 安裝與啟動 / Install & run

預編譯版（Linux x86_64，GitHub Release v1.0.0）：

```bash
curl -L https://github.com/thorughbred78ai-svg/pumpsquad/releases/download/v1.0.0/pumpsquad-v1.0.0-linux-x86_64.tar.gz | tar xz
./pumpsquad               # http://127.0.0.1:8894
```

或由原始碼建置（需 Rust / cargo）：

```bash
git clone https://github.com/thorughbred78ai-svg/pumpsquad.git
cd pumpsquad
cargo build --release
./target/release/pumpsquad
```

- 預設綁 `127.0.0.1:8894`；`PUMPSQUAD_ADDR` 改監聽位址、
  `PUMPSQUAD_DATA` 改資料目錄（預設 `data/`）。
- 閒置自動退出：`IDLE_TIMEOUT_SECS` 預設 600 秒無請求即退出
  （配合 systemd socket activation，下次連線再喚醒）；常駐請設
  `IDLE_TIMEOUT_SECS=0`。Agent 連不上時先確認服務/ socket 是否啟動。
- 健康檢查：`curl http://127.0.0.1:8894/api/health`
  → `{"ok":true,"service":"pumpsquad"}`

## API 端點 / Endpoints

完整規格見 [`docs/API.md`](docs/API.md)。以下 `BASE=http://127.0.0.1:8894`。

| 方法 | 路徑 | 說明 | 寫入？ |
|---|---|---|---|
| GET | `/` | 內嵌前端頁面 | 否 |
| GET | `/assets/{name}` | 抽水機規格示意圖（3/6/12 英寸 jpg） | 否 |
| GET | `/api/health` | 健康檢查 | 否 |
| GET | `/api/state` | 讀表單自動儲存 state | 否 |
| PUT | `/api/state` | 整份覆寫 state | **是** |
| DELETE | `/api/state` | 清除 state | **是** |
| POST | `/api/records` | 新增紀錄（form＋照片＋地圖） | **是** |
| GET | `/api/records` | 紀錄清單（新到舊） | 否 |
| GET | `/api/records/{id}` | 讀單筆紀錄（含 form） | 否 |
| DELETE | `/api/records/{id}` | 刪除整筆紀錄（含照片，不可逆） | **是** |
| GET | `/api/records/{id}/files/{file}` | 讀紀錄照片/地圖檔 | 否 |

### curl 範例 / Examples

```bash
BASE=http://127.0.0.1:8894

curl -s $BASE/api/health

# 讀目前表單 state（無資料時 state 為 null）
curl -s $BASE/api/state
# {"ok":true,"state":{"vendor":"...","filler":"...","workers":"3",
#  "qty3":"1","qty6":"0","qty12":"0","startTime":"2026-12-25T08:00",
#  "stopTime":"","lat":null,"lng":null}}

# 寫 state：整份覆寫，先 GET 合併再 PUT（上限 64KB）
curl -s -X PUT -H 'Content-Type: application/json' \
  -d '{"vendor":"範例廠商","filler":"","workers":"3","qty3":"1","qty6":"0","qty12":"0","startTime":"","stopTime":"","lat":null,"lng":null}' \
  $BASE/api/state

# 紀錄清單 / 單筆
curl -s $BASE/api/records
curl -s $BASE/api/records/<id>

# 新增紀錄：photos 為 JPEG data URL 陣列（≤20 張、單張 ≤8MB），
# map 為 PNG data URL 或 null；form 上限 64KB、請求上限 40MB
curl -s -X POST -H 'Content-Type: application/json' \
  -d '{"form":{"vendor":"範例廠商","workers":"3","qty3":"1","qty6":"0","qty12":"0","lat":null,"lng":null},"photos":[],"map":null}' \
  $BASE/api/records
# {"ok":true,"id":"<epoch>-<nanos>"}

# 讀照片/地圖（檔名僅 photo-<n>.jpg 或 map.png）
curl -s -o photo-1.jpg $BASE/api/records/<id>/files/photo-1.jpg

# 刪除（不可逆，執行前必須經使用者確認）
curl -s -X DELETE $BASE/api/state
curl -s -X DELETE $BASE/api/records/<id>
```

## 輸入輸出 / Input & output

- 表單欄位（前端定義，後端存任意 JSON）：`vendor` 廠商、`filler`
  填寫人員、`workers` 出工人數、`qty3`/`qty6`/`qty12` 3/6/12 英寸
  抽水機台數、`startTime`/`stopTime` 開始/停止抽水時間
  （`datetime-local` 字串）——以上皆為**字串**；`lat`/`lng` 為數字或
  `null`（GPS 座標）。Agent 寫入時應維持相同型別，否則前端還原異常。
- 紀錄清單每筆：`{id, created_epoch, form, photo_count, has_map}`；
  單筆：`{ok, record:{id, created_epoch, form, photos:[檔名], map}}`。
- 錯誤回應：`{"ok":false,"error":"<訊息>"}` 搭配 400 / 404 / 413 / 500。

## 限制與安全 / Limits & safety

- **只綁 127.0.0.1、無登入驗證**：任何能連到該埠的本機程序都能讀寫刪。
  不要改綁 `0.0.0.0` 直接對外；需遠端存取時加反向代理與存取控制
  （注意：瀏覽器 GPS/相機本來就需要 HTTPS 或 localhost）。
- **寫入端點（PUT/DELETE state、POST/DELETE records）執行前須經
  使用者確認**；DELETE 紀錄會連照片整目錄刪除且不可逆；PUT state
  是整份覆寫，未先 GET 合併會洗掉使用者正在填的表單。
- **GPS 座標、照片、廠商與填寫人員姓名屬個資/敏感資訊**：照片可能含
  人臉、車牌與拍攝地點。Agent 不應把座標、照片或完整紀錄轉送外部
  服務，除非使用者明確要求；回報時只摘述必要部分、座標避免全精度外傳。
- 上限：state / form 各 64KB、照片 ≤20 張且單張 ≤8MB（JPEG）、
  地圖 PNG ≤8MB、請求 body ≤40MB；圖片以 magic bytes 驗證。
- 地圖圖磚需網路（OpenStreetMap）；後端 API 本身不需網路。
- 本專案**未內建 MCP server**，見 [`mcp/README.md`](mcp/README.md)。

## English summary

`pumpsquad` is a local-only (127.0.0.1:8894, no auth) Rust service storing
the pumping-operation form state and records (form JSON + JPEG photos +
PNG map). Agents may read state/records freely; writing state (PUT replaces
the whole form — GET and merge first), creating records and any DELETE
require explicit user confirmation. GPS coordinates, photos and names are
personal data — do not forward them externally without consent. GPS,
watermarking and PDF/Excel export are browser-only. See `docs/API.md` and
`mcp/README.md` (no built-in MCP server).
