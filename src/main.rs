use argon2::{
    password_hash::{rand_core::OsRng, PasswordHash, PasswordHasher, PasswordVerifier, SaltString},
    Argon2,
};
use axum::{
    extract::State,
    http::{header::AUTHORIZATION, HeaderMap, StatusCode},
    response::{Html, IntoResponse},
    routing::{get, post},
    Json, Router,
};
use rand::RngCore;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use std::{
    collections::HashMap,
    env,
    path::PathBuf,
    sync::Arc,
    time::{Duration, SystemTime, UNIX_EPOCH},
};
use tokio::{sync::Mutex, time};
use url::Url;

#[derive(Clone, Serialize, Deserialize)]
struct Account {
    username: String,
    password_hash: String,
}
#[derive(Clone, Serialize, Deserialize)]
struct Settings {
    webhook_url: String,
    message: String,
    media_url: String,
    interval: String,
}
#[derive(Clone, Serialize, Deserialize)]
struct PersistedState {
    last_reset: u64,
    sent: bool,
    #[serde(default)]
    account: Option<Account>,
    #[serde(default)]
    settings: Option<Settings>,
}
#[derive(Clone)]
struct AppState {
    state: Arc<Mutex<PersistedState>>,
    sessions: Arc<Mutex<HashMap<String, u64>>>,
    state_file: PathBuf,
    client: Client,
}
#[derive(Serialize)]
struct Status {
    setup_required: bool,
    configured: bool,
    username: Option<String>,
    last_reset: u64,
    due_at: Option<u64>,
    sent: bool,
}
#[derive(Serialize)]
struct SetupStatus {
    setup_required: bool,
}
#[derive(Deserialize)]
struct SetupRequest {
    username: String,
    password: String,
    webhook_url: String,
    message: String,
    media_url: String,
    interval: String,
}
#[derive(Deserialize)]
struct LoginRequest {
    username: String,
    password: String,
}
#[derive(Serialize)]
struct LoginResponse {
    token: String,
    username: String,
}

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    let state_file: PathBuf = env::var("DMS_STATE_FILE")
        .unwrap_or_else(|_| "/var/lib/deadman-switch/state.json".into())
        .into();
    let parent = state_file
        .parent()
        .ok_or("DMS_STATE_FILE must have a parent directory")?;
    tokio::fs::create_dir_all(parent).await?;
    let state = match tokio::fs::read(&state_file).await {
        Ok(data) => serde_json::from_slice(&data)?,
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => {
            let initial = PersistedState {
                last_reset: now(),
                sent: false,
                account: None,
                settings: None,
            };
            persist(&state_file, &initial).await?;
            initial
        }
        Err(e) => return Err(e.into()),
    };
    let app_state = AppState {
        state: Arc::new(Mutex::new(state)),
        sessions: Arc::new(Mutex::new(HashMap::new())),
        state_file,
        client: Client::builder().timeout(Duration::from_secs(15)).build()?,
    };
    tokio::spawn(scheduler(app_state.clone()));
    let app = Router::new()
        .route("/", get(index))
        .route("/api/setup-status", get(setup_status))
        .route("/api/setup", post(setup))
        .route("/api/login", post(login))
        .route("/api/logout", post(logout))
        .route("/api/status", get(status))
        .route("/api/settings", get(get_settings).put(update_settings))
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
async fn setup_status(State(app): State<AppState>) -> Json<SetupStatus> {
    let state = app.state.lock().await;
    Json(SetupStatus {
        setup_required: state.account.is_none(),
    })
}
async fn setup(State(app): State<AppState>, Json(body): Json<SetupRequest>) -> impl IntoResponse {
    let settings = Settings {
        webhook_url: body.webhook_url,
        message: body.message,
        media_url: body.media_url,
        interval: body.interval,
    };
    if let Err(message) = validate(&body.username, &body.password, &settings) {
        return (StatusCode::BAD_REQUEST, message).into_response();
    }
    if app.state.lock().await.account.is_some() {
        return (StatusCode::CONFLICT, "Account already exists").into_response();
    }
    let salt = SaltString::generate(&mut OsRng);
    let password_hash = match Argon2::default().hash_password(body.password.as_bytes(), &salt) {
        Ok(hash) => hash.to_string(),
        Err(_) => {
            return (
                StatusCode::INTERNAL_SERVER_ERROR,
                "Could not create account",
            )
                .into_response()
        }
    };
    let mut state = app.state.lock().await;
    if state.account.is_some() {
        return (StatusCode::CONFLICT, "Account already exists").into_response();
    }
    let mut next = state.clone();
    next.account = Some(Account {
        username: body.username.trim().to_owned(),
        password_hash,
    });
    next.settings = Some(settings);
    next.last_reset = now();
    next.sent = false;
    if let Err(e) = persist(&app.state_file, &next).await {
        return (
            StatusCode::INTERNAL_SERVER_ERROR,
            format!("Could not save setup: {e}"),
        )
            .into_response();
    }
    *state = next;
    (
        StatusCode::CREATED,
        "Account created. Sign in to manage your switch.",
    )
        .into_response()
}
async fn login(State(app): State<AppState>, Json(body): Json<LoginRequest>) -> impl IntoResponse {
    let state = app.state.lock().await;
    let Some(account) = state.account.as_ref() else {
        return (StatusCode::CONFLICT, "Create an account first").into_response();
    };
    let verified = PasswordHash::new(&account.password_hash)
        .ok()
        .is_some_and(|hash| {
            Argon2::default()
                .verify_password(body.password.as_bytes(), &hash)
                .is_ok()
        });
    if account.username != body.username || !verified {
        return (
            StatusCode::UNAUTHORIZED,
            "Username or password was not accepted",
        )
            .into_response();
    }
    let username = account.username.clone();
    drop(state);
    let mut bytes = [0u8; 32];
    OsRng.fill_bytes(&mut bytes);
    let token = bytes.iter().map(|b| format!("{b:02x}")).collect::<String>();
    let mut sessions = app.sessions.lock().await;
    sessions.retain(|_, expires| *expires >= now());
    sessions.insert(token.clone(), now() + 60 * 60 * 24 * 7);
    (StatusCode::OK, Json(LoginResponse { token, username })).into_response()
}
async fn logout(State(app): State<AppState>, headers: HeaderMap) -> StatusCode {
    if let Some(token) = bearer(&headers) {
        app.sessions.lock().await.remove(token);
    }
    StatusCode::NO_CONTENT
}
async fn status(State(app): State<AppState>, headers: HeaderMap) -> impl IntoResponse {
    if !authorized(&app, &headers).await {
        return StatusCode::UNAUTHORIZED.into_response();
    }
    let state = app.state.lock().await;
    Json(Status {
        setup_required: state.account.is_none(),
        configured: state.settings.is_some(),
        username: state.account.as_ref().map(|a| a.username.clone()),
        last_reset: state.last_reset,
        due_at: due_at(&state),
        sent: state.sent,
    })
    .into_response()
}
async fn get_settings(State(app): State<AppState>, headers: HeaderMap) -> impl IntoResponse {
    if !authorized(&app, &headers).await {
        return (StatusCode::UNAUTHORIZED, "unauthorized").into_response();
    }
    let state = app.state.lock().await;
    match state.settings.clone() {
        Some(settings) => Json(settings).into_response(),
        None => (StatusCode::NOT_FOUND, "Settings are not configured").into_response(),
    }
}
async fn update_settings(
    State(app): State<AppState>,
    headers: HeaderMap,
    Json(settings): Json<Settings>,
) -> impl IntoResponse {
    if !authorized(&app, &headers).await {
        return (StatusCode::UNAUTHORIZED, "unauthorized").into_response();
    }
    if let Err(message) = validate_settings(&settings) {
        return (StatusCode::BAD_REQUEST, message).into_response();
    }
    let mut state = app.state.lock().await;
    let mut next = state.clone();
    next.settings = Some(settings);
    if let Err(e) = persist(&app.state_file, &next).await {
        return (
            StatusCode::INTERNAL_SERVER_ERROR,
            format!("Could not save settings: {e}"),
        )
            .into_response();
    }
    *state = next;
    (StatusCode::NO_CONTENT, "").into_response()
}
async fn reset(State(app): State<AppState>, headers: HeaderMap) -> impl IntoResponse {
    if !authorized(&app, &headers).await {
        return (StatusCode::UNAUTHORIZED, "unauthorized");
    }
    let mut state = app.state.lock().await;
    let mut next = state.clone();
    next.last_reset = now();
    next.sent = false;
    if let Err(e) = persist(&app.state_file, &next).await {
        eprintln!("could not save reset: {e}");
        return (StatusCode::INTERNAL_SERVER_ERROR, "could not save reset");
    }
    *state = next;
    (StatusCode::NO_CONTENT, "")
}
async fn authorized(app: &AppState, headers: &HeaderMap) -> bool {
    let Some(token) = bearer(headers) else {
        return false;
    };
    let mut sessions = app.sessions.lock().await;
    let Some(expires) = sessions.get(token).copied() else {
        return false;
    };
    if expires < now() {
        sessions.remove(token);
        false
    } else {
        true
    }
}
fn bearer(headers: &HeaderMap) -> Option<&str> {
    headers
        .get(AUTHORIZATION)?
        .to_str()
        .ok()?
        .strip_prefix("Bearer ")
}
async fn scheduler(app: AppState) {
    let mut ticker = time::interval(Duration::from_secs(30));
    loop {
        ticker.tick().await;
        let mut state = app.state.lock().await;
        let Some(settings) = state.settings.clone() else {
            continue;
        };
        let Ok(interval) = humantime::parse_duration(&settings.interval) else {
            continue;
        };
        if state.sent || now().saturating_sub(state.last_reset) < interval.as_secs() {
            continue;
        }
        let mut payload = serde_json::json!({"content": settings.message});
        if !settings.media_url.is_empty() {
            payload["embeds"] = serde_json::json!([{"image": {"url": settings.media_url}}]);
        }
        let mut webhook = match Url::parse(&settings.webhook_url) {
            Ok(url) => url,
            Err(_) => continue,
        };
        webhook.query_pairs_mut().append_pair("wait", "true");
        match app.client.post(webhook).json(&payload).send().await {
            Ok(r) if r.status().is_success() => {
                let mut delivered = state.clone();
                delivered.sent = true;
                if let Err(e) = persist(&app.state_file, &delivered).await {
                    eprintln!("delivery succeeded but state write failed: {e}");
                } else {
                    *state = delivered;
                }
            }
            Ok(r) => eprintln!("Discord returned {}", r.status()),
            Err(_) => eprintln!("Discord request failed; check the network and webhook settings"),
        }
    }
}
fn validate(username: &str, password: &str, settings: &Settings) -> Result<(), &'static str> {
    if username.trim().is_empty() || username.chars().count() > 64 {
        return Err("Username must be 1 to 64 characters");
    }
    if password.chars().count() < 12 {
        return Err("Choose a password with at least 12 characters");
    }
    validate_settings(settings)
}
fn validate_settings(settings: &Settings) -> Result<(), &'static str> {
    let Ok(webhook) = Url::parse(&settings.webhook_url) else {
        return Err("Use a Discord HTTPS webhook URL");
    };
    if webhook.scheme() != "https"
        || !matches!(webhook.host_str(), Some("discord.com" | "discordapp.com"))
        || !webhook.path().starts_with("/api/webhooks/")
    {
        return Err("Use a Discord HTTPS webhook URL");
    }
    if settings.message.trim().is_empty() || settings.message.chars().count() > 2000 {
        return Err("Message must be 1 to 2000 characters");
    }
    if !settings.media_url.is_empty()
        && Url::parse(&settings.media_url)
            .ok()
            .is_none_or(|url| url.scheme() != "https" || url.host_str().is_none())
    {
        return Err("Media URL must be a public HTTPS URL");
    }
    if humantime::parse_duration(&settings.interval)
        .ok()
        .is_none_or(|duration| duration.as_secs() == 0)
    {
        return Err("Enter a valid interval of at least one second");
    }
    Ok(())
}
fn due_at(state: &PersistedState) -> Option<u64> {
    state
        .settings
        .as_ref()
        .and_then(|settings| humantime::parse_duration(&settings.interval).ok())
        .map(|duration| state.last_reset.saturating_add(duration.as_secs()))
}
async fn persist(path: &PathBuf, state: &PersistedState) -> std::io::Result<()> {
    let tmp = path.with_extension("tmp");
    let data = serde_json::to_vec(state).map_err(std::io::Error::other)?;
    tokio::fs::write(&tmp, data).await?;
    tokio::fs::rename(tmp, path).await
}
fn now() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs()
}
