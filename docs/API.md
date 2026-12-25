# pumpsquad API

依 `src/main.rs` 實際路由盤點（2026-12-25）。後端僅做表單 state 與
紀錄（JSON＋照片＋地圖）持久化；GPS 定位、地圖拼接（OpenStreetMap
圖磚）、照片浮水印、PDF 列印版面、Excel .xlsx 匯出與分享皆在前端，
**無**對應後端端點，也無計算/統計 API。

Base URL：`http://127.0.0.1:8894`（`PUMPSQUAD_ADDR` 可改監聽位址、
`PUMPSQUAD_DATA` 改資料目錄，預設 `data/`；無登入驗證）。
資料佈局：`data/state.json`、`data/records/<id>/record.json`、
`photo-<n>.jpg`、`map.png`。閒置 `IDLE_TIMEOUT_SECS`（預設 600）秒
無請求程序自動退出，配合 systemd socket activation 於下次連線喚醒；
設 `0` 停用。

錯誤格式：HTTP 400 / 404 / 413 / 500，
body `{"ok":false,"error":"<訊息>"}`。

## 端點總覽

| 方法 | 路徑 | 說明 |
|---|---|---|
| GET | `/` | 內嵌前端頁面（HTML） |
| GET | `/assets/{name}` | 規格示意圖：`pump_spec_3inch.jpg` / `pump_spec_6inch.jpg` / `pump_spec_12inch.jpg`，其餘 404 |
| GET | `/api/health` | 健康檢查 |
| GET | `/api/state` | 讀表單 state |
| PUT | `/api/state` | 整份覆寫 state |
| DELETE | `/api/state` | 清除 state |
| POST | `/api/records` | 新增紀錄 |
| GET | `/api/records` | 紀錄清單 |
| GET | `/api/records/{id}` | 讀單筆紀錄 |
| DELETE | `/api/records/{id}` | 刪除整筆紀錄 |
| GET | `/api/records/{id}/files/{file}` | 讀照片/地圖檔 |

## GET /api/health

```bash
curl -s http://127.0.0.1:8894/api/health
# {"ok":true,"service":"pumpsquad"}
```

## 表單欄位（state 與 record.form 共用）

後端存任意 JSON，欄位由前端定義；寫入時請維持型別一致：

| 欄位 | 型別 | 說明 |
|---|---|---|
| `vendor` | string | 廠商 |
| `filler` | string | 填寫人員 |
| `workers` | string | 出工人數 |
| `qty3` / `qty6` / `qty12` | string | 3 / 6 / 12 英寸抽水機台數 |
| `startTime` / `stopTime` | string | 開始/停止抽水時間（`datetime-local`，如 `2026-12-25T08:00`，可為空字串） |
| `lat` / `lng` | number \| null | GPS 座標 |

## GET /api/state

```bash
curl -s http://127.0.0.1:8894/api/state
# {"ok":true,"state":{...表單欄位...}}；無資料或檔案損壞時 "state":null
```

## PUT /api/state

整份覆寫 state（序列化後上限 64KB，超過 413）。Body 為任意 JSON
（實務上即上表欄位物件）。成功 `{"ok":true}`。
寫入前先 GET 合併，避免洗掉使用者正在填的表單。

## DELETE /api/state

刪除 `state.json`（不存在也回成功）：`{"ok":true}`。

## POST /api/records

新增一筆紀錄。請求 body 上限 40MB：

```json
{
  "form": { "vendor": "範例廠商", "workers": "3", "qty3": "1",
            "qty6": "0", "qty12": "0", "lat": null, "lng": null },
  "photos": ["data:image/jpeg;base64,..."],
  "map": "data:image/png;base64,..."
}
```

- `form`：必填，序列化後上限 64KB（413）。
- `photos`：可省略，JPEG data URL 陣列，≤20 張（400）、單張解碼後
  ≤8MB 且須通過 JPEG magic bytes 檢查（400 `invalid photo`）。
- `map`：可省略或 `null`，PNG data URL，≤8MB 且須通過 PNG magic
  bytes 檢查（400 `invalid map`）。
- 全部驗證通過才寫入。成功：`{"ok":true,"id":"<epoch秒>-<nanos尾數>"}`，
  照片存為 `photo-1.jpg`…、地圖存為 `map.png`。

## GET /api/records

紀錄清單，依 `created_epoch` 新到舊：

```bash
curl -s http://127.0.0.1:8894/api/records
# {"ok":true,"records":[{"id":"...","created_epoch":...,"form":{...},
#   "photo_count":2,"has_map":true}]}
```

## GET /api/records/{id}

`{"ok":true,"record":{"id":"...","created_epoch":...,"form":{...},
"photos":["photo-1.jpg"],"map":"map.png"}}`（`map` 可為 `null`）。
`id` 只允許英數字與 `-`（≤64 字元），否則 400；不存在 404。

## DELETE /api/records/{id}

遞迴刪除該紀錄目錄（含照片與地圖，不可逆）。
成功 `{"ok":true}`；不存在 404；id 不合法 400。

## GET /api/records/{id}/files/{file}

讀紀錄檔案，`file` 僅允許 `map.png` 或 `photo-<數字>.jpg`
（白名單防路徑穿越），否則 400；不存在 404。
回 `image/png` 或 `image/jpeg`，附 `X-Content-Type-Options: nosniff`。

```bash
curl -s -o photo-1.jpg \
  http://127.0.0.1:8894/api/records/<id>/files/photo-1.jpg
```

## 安全注意事項

- 無登入、預設只綁 127.0.0.1：本機任何程序皆可讀寫刪。勿改綁
  0.0.0.0 直接對外；需遠端存取請加反向代理與存取控制。
- GPS 座標、照片、廠商/填寫人員屬個資：勿未經使用者同意轉送外部服務。
- 寫入/刪除端點應由使用者確認後再呼叫；DELETE 不可逆。
