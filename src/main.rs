use axum::{
    extract::State,
    http::{header::AUTHORIZATION, HeaderMap, StatusCode},
    response::{Html, IntoResponse},
    routing::{get, post},
    Json, Router,
};
use reqwest::Client;
use serde::{Deserialize, Serialize};
use std::{
    env,
    path::PathBuf,
    sync::Arc,
    time::{Duration, SystemTime, UNIX_EPOCH},
};
use tokio::{sync::Mutex, time};

#[derive(Clone)]
struct Config {
    interval: Duration,
    token: String,
    webhook: String,
    message: String,
    media_url: String,
    state_file: PathBuf,
}
#[derive(Clone)]
struct AppState {
    config: Arc<Config>,
    state: Arc<Mutex<PersistedState>>,
    client: Client,
}
#[derive(Clone, Serialize, Deserialize)]
struct PersistedState {
    last_reset: u64,
    sent: bool,
}
#[derive(Serialize)]
struct Status {
    last_reset: u64,
    due_at: u64,
    interval_seconds: u64,
    sent: bool,
}

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    let interval = env::var("DMS_INTERVAL").unwrap_or_else(|_| "720h".into());
    let interval = humantime::parse_duration(&interval)?;
    if interval.as_secs() == 0 {
        return Err("DMS_INTERVAL must be at least one second".into());
    }
    let config = Arc::new(Config {
        interval,
        token: required("DMS_RESET_TOKEN")?,
        webhook: required("DMS_DISCORD_WEBHOOK")?,
        message: required("DMS_MESSAGE")?,
        media_url: env::var("DMS_MEDIA_URL").unwrap_or_default(),
        state_file: env::var("DMS_STATE_FILE")
            .unwrap_or_else(|_| "/var/lib/deadman-switch/state.json".into())
            .into(),
    });
    let parent = config
        .state_file
        .parent()
        .ok_or("DMS_STATE_FILE must have a parent directory")?;
    tokio::fs::create_dir_all(parent).await?;
    let state = match tokio::fs::read(&config.state_file).await {
        Ok(data) => serde_json::from_slice(&data)?,
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => {
            let initial = PersistedState {
                last_reset: now(),
                sent: false,
            };
            persist(&config.state_file, &initial).await?;
            initial
        }
        Err(e) => return Err(e.into()),
    };
    let app_state = AppState {
        config,
        state: Arc::new(Mutex::new(state)),
        client: Client::builder().timeout(Duration::from_secs(15)).build()?,
    };
    tokio::spawn(scheduler(app_state.clone()));
    let app = Router::new()
        .route("/", get(index))
        .route("/api/status", get(status))
        .route("/api/reset", post(reset))
        .route("/reset", post(reset))
        .with_state(app_state);
    let listen = env::var("DMS_LISTEN").unwrap_or_else(|_| "127.0.0.1:8787".into());
    let listener = tokio::net::TcpListener::bind(&listen).await?;
    println!("listening on {listen}");
    axum::serve(listener, app).await?;
    Ok(())
}

async fn index() -> Html<&'static str> {
    Html(include_str!("../web/index.html"))
}
async fn status(State(app): State<AppState>) -> Json<Status> {
    let state = app.state.lock().await;
    Json(Status {
        last_reset: state.last_reset,
        due_at: state
            .last_reset
            .saturating_add(app.config.interval.as_secs()),
        interval_seconds: app.config.interval.as_secs(),
        sent: state.sent,
    })
}
async fn reset(State(app): State<AppState>, headers: HeaderMap) -> impl IntoResponse {
    let expected = format!("Bearer {}", app.config.token);
    if !headers
        .get(AUTHORIZATION)
        .and_then(|v| v.to_str().ok())
        .is_some_and(|v| constant_time_eq(v.as_bytes(), expected.as_bytes()))
    {
        return (StatusCode::UNAUTHORIZED, "unauthorized");
    }
    let mut state = app.state.lock().await;
    let next = PersistedState {
        last_reset: now(),
        sent: false,
    };
    if let Err(e) = persist(&app.config.state_file, &next).await {
        eprintln!("could not save reset: {e}");
        return (StatusCode::INTERNAL_SERVER_ERROR, "could not save reset");
    }
    *state = next;
    (StatusCode::NO_CONTENT, "")
}
async fn scheduler(app: AppState) {
    let mut ticker = time::interval(Duration::from_secs(30));
    loop {
        ticker.tick().await;
        let mut state = app.state.lock().await;
        if state.sent || now().saturating_sub(state.last_reset) < app.config.interval.as_secs() {
            continue;
        }
        let mut payload = serde_json::json!({"content": app.config.message});
        if !app.config.media_url.is_empty() {
            payload["embeds"] = serde_json::json!([{"image": {"url": app.config.media_url}}]);
        }
        let response = app
            .client
            .post(format!("{}?wait=true", app.config.webhook))
            .json(&payload)
            .send()
            .await;
        match response {
            Ok(r) if r.status().is_success() => {
                let mut delivered = state.clone();
                delivered.sent = true;
                match persist(&app.config.state_file, &delivered).await {
                    Ok(()) => *state = delivered,
                    Err(e) => eprintln!("delivery succeeded but state write failed: {e}"),
                }
            }
            Ok(r) => eprintln!("Discord returned {}", r.status()),
            Err(e) => eprintln!("delivery failed: {e}"),
        }
    }
}
async fn persist(path: &PathBuf, state: &PersistedState) -> std::io::Result<()> {
    let tmp = path.with_extension("tmp");
    let data = serde_json::to_vec(state).map_err(std::io::Error::other)?;
    tokio::fs::write(&tmp, data).await?;
    tokio::fs::rename(tmp, path).await
}
fn required(name: &str) -> Result<String, Box<dyn std::error::Error>> {
    let value = env::var(name).map_err(|_| format!("{name} is required"))?;
    if value.trim().is_empty() {
        return Err(format!("{name} is required").into());
    }
    Ok(value)
}
fn now() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs()
}
fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
    let mut diff = a.len() ^ b.len();
    for i in 0..a.len().max(b.len()) {
        diff |= usize::from(a.get(i).copied().unwrap_or(0) ^ b.get(i).copied().unwrap_or(0));
    }
    diff == 0
}
