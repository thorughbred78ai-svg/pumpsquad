# MCP 說明 / MCP status

## 誠實標示 / Honest status

**本專案未內建 MCP（Model Context Protocol）server**，也未隨專案發布
任何 MCP wrapper。Agent 目前應透過 [`../SKILL.md`](../SKILL.md) 與
[`../docs/API.md`](../docs/API.md) 以 HTTP API（`http://127.0.0.1:8894`）
操作本服務。

This project does **not** ship a built-in MCP server or wrapper. Use the
HTTP API described in `../docs/API.md` (see also `../SKILL.md`).

## 建議 tool 映射 / Suggested tool mapping

若自行以 HTTP-to-MCP wrapper 包裝，建議映射如下（唯讀與寫入分開，
寫入類 tool 應要求使用者確認）：

| 建議 tool | 對應 API | 唯讀？ |
|---|---|---|
| `pumpsquad_health` | `GET /api/health` | 是 |
| `pumpsquad_get_state` | `GET /api/state` | 是 |
| `pumpsquad_list_records` | `GET /api/records` | 是 |
| `pumpsquad_get_record` | `GET /api/records/{id}` | 是 |
| `pumpsquad_get_record_file` | `GET /api/records/{id}/files/{file}` | 是 |
| `pumpsquad_put_state` | `PUT /api/state`（整份覆寫，先 GET 合併） | 否，需確認 |
| `pumpsquad_create_record` | `POST /api/records`（照片為 JPEG data URL） | 否，需確認 |
| `pumpsquad_delete_state` | `DELETE /api/state` | 否，需確認 |
| `pumpsquad_delete_record` | `DELETE /api/records/{id}`（含照片，不可逆） | 否，需確認 |

注意：GPS 定位、照片浮水印、PDF/Excel 匯出為瀏覽器前端功能，
無法映射為後端 tool；紀錄含 GPS 座標與照片，唯讀 tool 的回傳
也應視為個資處理。

## Wrapper 設定範例 / Example wrapper config

以下僅為**範例**，使用通用 HTTP-to-MCP wrapper 的概念設定；
**未隨專案發布、未經本專案測試**，實際欄位依你選用的 wrapper 而定，
請勿直接複製後假設可用：

```json
{
  "mcpServers": {
    "pumpsquad": {
      "command": "<your-http-to-mcp-wrapper>",
      "args": ["--base-url", "http://127.0.0.1:8894"],
      "env": {}
    }
  }
}
```

- 服務預設只綁 127.0.0.1 且無登入驗證，wrapper 應與服務跑在同一台
  主機，不要把 API 經 wrapper 直接暴露到區網/網際網路。
- 寫入與刪除 tool 建議在 MCP client 端設為需人工核准。
