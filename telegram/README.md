# Telegram 查詢與推播範例 / Telegram query & push example

以 Python 標準函式庫（免安裝套件）串接本機 `pumpsquad` API（`http://127.0.0.1:8894`），提供 Telegram 指令查詢與訂閱推播。僅回傳紀錄計數、時間與照片數，不回傳表單欄位值。

A standard-library-only Python example that connects this platform's local API (`http://127.0.0.1:8894`) to Telegram for command queries and subscription pushes. Only record counts, times and photo counts are reported, never form values.

## 安全 / Security

- Bot token 只從環境變數 `TELEGRAM_BOT_TOKEN` 讀取，**不要寫入 repo、不要貼到公開聊天室**。
- 只有 `TELEGRAM_ALLOWED_CHAT_IDS` 白名單內的 chat 可查詢與訂閱；未授權者僅能用 `/id` 取得自己的 chat id。
- 訂閱狀態存於本機 `telegram_subscriptions.json`（已列入 `telegram/.gitignore`），不含 token。

The token is read only from `TELEGRAM_BOT_TOKEN`; never commit it. Only allow-listed chat IDs can query or subscribe; others can only use `/id`. Subscription state stays in the git-ignored local `telegram_subscriptions.json`.

## 啟動 / Run

先啟動平台（`http://127.0.0.1:8894`），向 BotFather 建立自己的 bot，然後：

```bash
export TELEGRAM_BOT_TOKEN='（你的 bot token）'
export TELEGRAM_ALLOWED_CHAT_IDS='（你的 chat id，多個以逗號分隔）'
python3 telegram/bot.py
```

不知道 chat id 時，先只設 token 啟動，對 bot 傳 `/id`，再把回覆值加入白名單並重新啟動。

可選環境變數：`PUMPSQUAD_API_BASE`（預設 `http://127.0.0.1:8894`）、`TELEGRAM_PUSH_INTERVAL_SECS`（推播檢查間隔，預設 1800 秒）、`TELEGRAM_STATE_PATH`。

Start the platform first, create your own bot via BotFather, export the variables above, then run `python3 telegram/bot.py`. If you do not know your chat ID, start with only the token, send `/id`, add the value to the allow-list, and restart.

## 指令 / Commands

| 指令 | 說明 |
|---|---|
| `/status、/summary` | 服務狀態與紀錄計數 |
| `/records` | 最近紀錄時間與照片數 |
| `/subscribe` | 訂閱新抽水紀錄推播 |
| `/unsubscribe`、`/subscriptions` | 取消／查看訂閱 |
| `/id` | 顯示 chat id |

也可直接輸入「狀態」「彙總」。

| Command | Description |
|---|---|
| `/status、/summary` | status and record count |
| `/records` | latest record times and photo counts |
| `/subscribe` | push for new pumping records |
| `/unsubscribe`, `/subscriptions` | cancel / view subscription |
| `/id` | show chat id |

## 測試 / Test

```bash
python3 telegram/bot.py --self-test          # 離線邏輯測試 / offline logic test
python3 -m unittest discover -s telegram -v  # 單元測試（含 mock 推播去重）/ unit tests (mock push dedup)
python3 telegram/bot.py --dry-run            # 查詢本機 API 並印出，不連 Telegram / query local API only
```

## 限制 / Limitations

- 範例採 long polling、單機 JSON 狀態，適合個人／小規模使用；多人正式服務請改 webhook、資料庫與權限控管。
- 推播以項目 id／狀態雜湊去重，訂閱當下資料為基準、不補推舊資料；平台未啟動時不推播，下次檢查再比對。
- 僅回傳紀錄計數、時間與照片數，不回傳表單欄位值。

Long polling with a local JSON state file suits personal/small use. Pushes are deduplicated by item ID / state hash against the baseline taken at subscribe time.
