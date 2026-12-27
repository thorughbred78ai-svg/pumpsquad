//! PumpSquad 抽水機動隊 — Rust Web 服務
//! 原 Android APP（Kotlin，創作者 HHHuang）改寫為單一 axum 服務：
//! 前端與圖片資源內嵌 binary，表單自動儲存與紀錄（JSON + 照片）存於 data/。

// 全域記憶體分配器：mimalloc（Microsoft 維護，小體積、高效能；
// 可用 --no-default-features 關閉，改回系統分配器）。
#[cfg(feature = "mimalloc")]
#[global_allocator]
static GLOBAL: mimalloc::MiMalloc = mimalloc::MiMalloc;

use axum::{
    extract::{DefaultBodyLimit, Path, State},
    http::{header, StatusCode},
    response::{Html, IntoResponse, Response},
    routing::{delete, get, post, put},
    Json, Router,
};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::{
    fs,
    io::Write,
    net::SocketAddr,
    path::{Path as FsPath, PathBuf},
    sync::Arc,
    time::{SystemTime, UNIX_EPOCH},
};

const INDEX_HTML: &str = include_str!("../static/index.html");
const MAX_STATE_BYTES: usize = 64 * 1024;
const MAX_PHOTOS: usize = 20;
const MAX_IMAGE_BYTES: usize = 8 * 1024 * 1024;
const MAX_BODY_BYTES: usize = 40 * 1024 * 1024;

#[derive(Clone)]
struct AppState {
    data_dir: Arc<PathBuf>,
}

#[derive(Deserialize)]
struct RecordRequest {
    form: Value,
    #[serde(default)]
    photos: Vec<String>, // data URL (image/jpeg)
    #[serde(default)]
    map: Option<String>, // data URL (image/png)
}

#[derive(Serialize, Deserialize)]
struct RecordMeta {
    id: String,
    created_epoch: u64,
    form: Value,
    photos: Vec<String>,
    map: Option<String>,
}

fn err(code: StatusCode, msg: &str) -> Response {
    (code, Json(json!({"ok": false, "error": msg}))).into_response()
}

fn atomic_write(path: &FsPath, bytes: &[u8]) -> std::io::Result<()> {
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent)?;
    }
    let tmp = path.with_extension(format!("tmp{}", std::process::id()));
    {
        let mut f = fs::File::create(&tmp)?;
        f.write_all(bytes)?;
        f.sync_all()?;
    }
    fs::rename(&tmp, path)
}

fn valid_id(id: &str) -> bool {
    !id.is_empty()
        && id.len() <= 64
        && id.chars().all(|c| c.is_ascii_alphanumeric() || c == '-')
}

fn valid_file(name: &str) -> bool {
    // 僅允許本服務產生的檔名，防路徑穿越
    (name == "map.png"
        || (name.starts_with("photo-")
            && name.ends_with(".jpg")
            && name[6..name.len() - 4].chars().all(|c| c.is_ascii_digit())))
        && !name.contains('/')
        && !name.contains("..")
}

/// 最小 base64 解碼（標準字母表，容忍換行）
fn b64_decode(input: &str) -> Option<Vec<u8>> {
    fn val(c: u8) -> Option<u32> {
        match c {
            b'A'..=b'Z' => Some((c - b'A') as u32),
            b'a'..=b'z' => Some((c - b'a' + 26) as u32),
            b'0'..=b'9' => Some((c - b'0' + 52) as u32),
            b'+' => Some(62),
            b'/' => Some(63),
            _ => None,
        }
    }
    let clean: Vec<u8> = input.bytes().filter(|b| !b.is_ascii_whitespace()).collect();
    if clean.is_empty() || clean.len() % 4 != 0 {
        return None;
    }
    let mut out = Vec::with_capacity(clean.len() / 4 * 3);
    for chunk in clean.chunks(4) {
        let pad = chunk.iter().filter(|&&c| c == b'=').count();
        if pad > 2 {
            return None;
        }
        let mut acc: u32 = 0;
        for (i, &c) in chunk.iter().enumerate() {
            let v = if c == b'=' { 0 } else { val(c)? };
            acc |= v << (18 - 6 * i);
        }
        out.push((acc >> 16) as u8);
        if pad < 2 {
            out.push((acc >> 8) as u8);
        }
        if pad < 1 {
            out.push(acc as u8);
        }
    }
    Some(out)
}

fn decode_data_url(url: &str, expect: &str) -> Option<Vec<u8>> {
    let prefix = format!("data:{};base64,", expect);
    let b64 = url.strip_prefix(&prefix)?;
    let bytes = b64_decode(b64)?;
    if bytes.is_empty() || bytes.len() > MAX_IMAGE_BYTES {
        return None;
    }
    // magic bytes 檢查，避免任意檔案冒充圖片
    let ok = match expect {
        "image/jpeg" => bytes.starts_with(&[0xFF, 0xD8, 0xFF]),
        "image/png" => bytes.starts_with(&[0x89, b'P', b'N', b'G']),
        _ => false,
    };
    if ok {
        Some(bytes)
    } else {
        None
    }
}

fn epoch_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}

async fn index() -> Html<&'static str> {
    Html(INDEX_HTML)
}

async fn asset(Path(name): Path<String>) -> Response {
    let (bytes, ctype): (&'static [u8], &str) = match name.as_str() {
        "pump_spec_3inch.jpg" => (
            include_bytes!("../static/assets/pump_spec_3inch.jpg"),
            "image/jpeg",
        ),
        "pump_spec_6inch.jpg" => (
            include_bytes!("../static/assets/pump_spec_6inch.jpg"),
            "image/jpeg",
        ),
        "pump_spec_12inch.jpg" => (
            include_bytes!("../static/assets/pump_spec_12inch.jpg"),
            "image/jpeg",
        ),
        _ => return err(StatusCode::NOT_FOUND, "not found"),
    };
    (
        [
            (header::CONTENT_TYPE, ctype),
            (header::CACHE_CONTROL, "public, max-age=86400"),
            (header::X_CONTENT_TYPE_OPTIONS, "nosniff"),
        ],
        bytes,
    )
        .into_response()
}

async fn health() -> Json<Value> {
    Json(json!({"ok": true, "service": "pumpsquad"}))
}

async fn get_state(State(st): State<AppState>) -> Response {
    let path = st.data_dir.join("state.json");
    match fs::read(&path) {
        Ok(bytes) => match serde_json::from_slice::<Value>(&bytes) {
            Ok(v) => Json(json!({"ok": true, "state": v})).into_response(),
            Err(_) => Json(json!({"ok": true, "state": null})).into_response(),
        },
        Err(_) => Json(json!({"ok": true, "state": null})).into_response(),
    }
}

async fn put_state(State(st): State<AppState>, Json(body): Json<Value>) -> Response {
    let bytes = match serde_json::to_vec(&body) {
        Ok(b) => b,
        Err(_) => return err(StatusCode::BAD_REQUEST, "invalid json"),
    };
    if bytes.len() > MAX_STATE_BYTES {
        return err(StatusCode::PAYLOAD_TOO_LARGE, "state too large");
    }
    match atomic_write(&st.data_dir.join("state.json"), &bytes) {
        Ok(()) => Json(json!({"ok": true})).into_response(),
        Err(e) => err(StatusCode::INTERNAL_SERVER_ERROR, &e.to_string()),
    }
}

async fn delete_state(State(st): State<AppState>) -> Response {
    let _ = fs::remove_file(st.data_dir.join("state.json"));
    Json(json!({"ok": true})).into_response()
}

async fn create_record(
    State(st): State<AppState>,
    Json(req): Json<RecordRequest>,
) -> Response {
    if req.photos.len() > MAX_PHOTOS {
        return err(StatusCode::BAD_REQUEST, "too many photos");
    }
    let form_bytes = serde_json::to_vec(&req.form).unwrap_or_default();
    if form_bytes.len() > MAX_STATE_BYTES {
        return err(StatusCode::PAYLOAD_TOO_LARGE, "form too large");
    }
    // 先全部驗證再寫入，避免半套紀錄
    let mut photo_bytes = Vec::new();
    for p in &req.photos {
        match decode_data_url(p, "image/jpeg") {
            Some(b) => photo_bytes.push(b),
            None => return err(StatusCode::BAD_REQUEST, "invalid photo"),
        }
    }
    let map_bytes = match &req.map {
        Some(m) => match decode_data_url(m, "image/png") {
            Some(b) => Some(b),
            None => return err(StatusCode::BAD_REQUEST, "invalid map"),
        },
        None => None,
    };

    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    let id = format!("{}-{}", epoch_secs(), nanos % 1_000_000_000);
    let dir = st.data_dir.join("records").join(&id);
    if let Err(e) = fs::create_dir_all(&dir) {
        return err(StatusCode::INTERNAL_SERVER_ERROR, &e.to_string());
    }
    let mut photo_names = Vec::new();
    for (i, b) in photo_bytes.iter().enumerate() {
        let name = format!("photo-{}.jpg", i + 1);
        if let Err(e) = atomic_write(&dir.join(&name), b) {
            return err(StatusCode::INTERNAL_SERVER_ERROR, &e.to_string());
        }
        photo_names.push(name);
    }
    let map_name = if let Some(b) = &map_bytes {
        if let Err(e) = atomic_write(&dir.join("map.png"), b) {
            return err(StatusCode::INTERNAL_SERVER_ERROR, &e.to_string());
        }
        Some("map.png".to_string())
    } else {
        None
    };
    let meta = RecordMeta {
        id: id.clone(),
        created_epoch: epoch_secs(),
        form: req.form,
        photos: photo_names,
        map: map_name,
    };
    let meta_bytes = serde_json::to_vec_pretty(&meta).unwrap_or_default();
    if let Err(e) = atomic_write(&dir.join("record.json"), &meta_bytes) {
        return err(StatusCode::INTERNAL_SERVER_ERROR, &e.to_string());
    }
    Json(json!({"ok": true, "id": id})).into_response()
}

async fn list_records(State(st): State<AppState>) -> Response {
    let base = st.data_dir.join("records");
    let mut items: Vec<Value> = Vec::new();
    if let Ok(entries) = fs::read_dir(&base) {
        for entry in entries.flatten() {
            let name = entry.file_name().to_string_lossy().to_string();
            if !valid_id(&name) {
                continue;
            }
            if let Ok(bytes) = fs::read(entry.path().join("record.json")) {
                if let Ok(meta) = serde_json::from_slice::<RecordMeta>(&bytes) {
                    items.push(json!({
                        "id": meta.id,
                        "created_epoch": meta.created_epoch,
                        "form": meta.form,
                        "photo_count": meta.photos.len(),
                        "has_map": meta.map.is_some(),
                    }));
                }
            }
        }
    }
    items.sort_by(|a, b| {
        b["created_epoch"]
            .as_u64()
            .unwrap_or(0)
            .cmp(&a["created_epoch"].as_u64().unwrap_or(0))
    });
    Json(json!({"ok": true, "records": items})).into_response()
}

async fn get_record(State(st): State<AppState>, Path(id): Path<String>) -> Response {
    if !valid_id(&id) {
        return err(StatusCode::BAD_REQUEST, "invalid id");
    }
    let path = st.data_dir.join("records").join(&id).join("record.json");
    match fs::read(&path) {
        Ok(bytes) => match serde_json::from_slice::<Value>(&bytes) {
            Ok(v) => Json(json!({"ok": true, "record": v})).into_response(),
            Err(_) => err(StatusCode::INTERNAL_SERVER_ERROR, "corrupt record"),
        },
        Err(_) => err(StatusCode::NOT_FOUND, "not found"),
    }
}

async fn delete_record(State(st): State<AppState>, Path(id): Path<String>) -> Response {
    if !valid_id(&id) {
        return err(StatusCode::BAD_REQUEST, "invalid id");
    }
    let dir = st.data_dir.join("records").join(&id);
    // 再次確認目標在 records/ 之下才遞迴刪除
    let base = st.data_dir.join("records");
    if dir.parent() != Some(base.as_path()) {
        return err(StatusCode::BAD_REQUEST, "invalid path");
    }
    match fs::remove_dir_all(&dir) {
        Ok(()) => Json(json!({"ok": true})).into_response(),
        Err(_) => err(StatusCode::NOT_FOUND, "not found"),
    }
}

async fn record_file(
    State(st): State<AppState>,
    Path((id, file)): Path<(String, String)>,
) -> Response {
    if !valid_id(&id) || !valid_file(&file) {
        return err(StatusCode::BAD_REQUEST, "invalid path");
    }
    let path = st.data_dir.join("records").join(&id).join(&file);
    match fs::read(&path) {
        Ok(bytes) => {
            let ctype = if file.ends_with(".png") {
                "image/png"
            } else {
                "image/jpeg"
            };
            (
                [
                    (header::CONTENT_TYPE, ctype),
                    (header::X_CONTENT_TYPE_OPTIONS, "nosniff"),
                ],
                bytes,
            )
                .into_response()
        }
        Err(_) => err(StatusCode::NOT_FOUND, "not found"),
    }
}


// --- systemd socket activation + idle exit (no extra dependencies) ---
// When started via a .socket unit, systemd passes the listening socket as
// fd 3 and sets LISTEN_FDS>=1; otherwise we bind the address ourselves.
// After IDLE_TIMEOUT_SECS (default 600, 0 = disabled) with no requests the
// process exits and the socket unit re-activates it on the next connection.
static LAST_ACTIVITY: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);

fn now_secs() -> u64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}

async fn track_activity(req: axum::extract::Request, next: axum::middleware::Next) -> Response {
    LAST_ACTIVITY.store(now_secs(), std::sync::atomic::Ordering::Relaxed);
    let resp = next.run(req).await;
    LAST_ACTIVITY.store(now_secs(), std::sync::atomic::Ordering::Relaxed);
    resp
}

fn spawn_idle_exit(service: &'static str) {
    let timeout: u64 = std::env::var("IDLE_TIMEOUT_SECS")
        .ok()
        .and_then(|v| v.parse().ok())
        .unwrap_or(600);
    LAST_ACTIVITY.store(now_secs(), std::sync::atomic::Ordering::Relaxed);
    if timeout == 0 {
        return;
    }
    std::thread::spawn(move || loop {
        std::thread::sleep(std::time::Duration::from_secs(1));
        let last = LAST_ACTIVITY.load(std::sync::atomic::Ordering::Relaxed);
        if now_secs().saturating_sub(last) >= timeout {
            println!(
                "{service} idle for {timeout}s, exiting (socket activation restarts on next request)"
            );
            std::process::exit(0);
        }
    });
}

async fn make_listener(addr: &str) -> std::io::Result<tokio::net::TcpListener> {
    // systemd socket activation is Unix-only; on other platforms (e.g.
    // Windows CI) always bind the address ourselves.
    #[cfg(unix)]
    {
        let listen_fds: i32 = std::env::var("LISTEN_FDS")
            .ok()
            .and_then(|v| v.parse().ok())
            .unwrap_or(0);
        if listen_fds >= 1 {
            use std::os::unix::io::FromRawFd;
            // SAFETY: systemd socket activation passes the listening socket as fd 3.
            let std_listener = unsafe { std::net::TcpListener::from_raw_fd(3) };
            std_listener.set_nonblocking(true)?;
            return tokio::net::TcpListener::from_std(std_listener);
        }
    }
    tokio::net::TcpListener::bind(&addr).await
}

#[tokio::main]
async fn main() {
    let data_dir = std::env::var("PUMPSQUAD_DATA").unwrap_or_else(|_| "data".to_string());
    let addr_str = std::env::var("BIND_ADDR")
        .or_else(|_| std::env::var("PUMPSQUAD_ADDR"))
        .unwrap_or_else(|_| format!("127.0.0.1:{}", std::env::var("PORT").ok().and_then(|v| v.parse::<u16>().ok()).unwrap_or(8894)));
    let addr: SocketAddr = match addr_str.parse() {
        Ok(a) => a,
        Err(e) => { eprintln!("error: invalid bind address {addr_str}: {e} (set BIND_ADDR, PUMPSQUAD_ADDR or PORT)"); std::process::exit(2); }
    };
    let state = AppState {
        data_dir: Arc::new(PathBuf::from(&data_dir)),
    };
    let _ = fs::create_dir_all(state.data_dir.join("records"));

    let app = Router::new()
        .route("/", get(index))
        .route("/assets/{name}", get(asset))
        .route("/api/health", get(health))
        .route("/api/state", get(get_state))
        .route("/api/state", put(put_state))
        .route("/api/state", delete(delete_state))
        .route("/api/records", post(create_record))
        .route("/api/records", get(list_records))
        .route("/api/records/{id}", get(get_record))
        .route("/api/records/{id}", delete(delete_record))
        .route("/api/records/{id}/files/{file}", get(record_file))
        .layer(DefaultBodyLimit::max(MAX_BODY_BYTES))
        .with_state(state);

    let app = app.layer(axum::middleware::from_fn(track_activity));
    spawn_idle_exit("pumpsquad");
    let listener = match make_listener(&addr_str).await {
        Ok(v) => v,
        Err(e) => { eprintln!("error: cannot bind: {e} (address already in use or invalid; set PORT or BIND_ADDR to a free address)"); std::process::exit(1); }
    };
    println!(
        "pumpsquad listening on http://{} data={}",
        listener.local_addr().unwrap_or(addr),
        data_dir
    );
    if let Err(e) = axum::serve(listener, app).await { eprintln!("error: server failed: {e}"); std::process::exit(1); }
}
