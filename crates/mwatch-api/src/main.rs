use std::{collections::VecDeque, net::SocketAddr, sync::Arc};

use axum::{
    body::Body,
    extract::{Request, State},
    http::{header, HeaderMap, StatusCode},
    middleware::{self, Next},
    response::{Html, IntoResponse, Response},
    routing::{get, post},
    Json, Router,
};
use base64::Engine;
use mwatch_core::{
    normalize_phone_number, AutoAnswerPolicy, DashboardSnapshot, LocationReport, WatchPollResponse,
    DEFAULT_WATCH_NUMBER,
};
use time::OffsetDateTime;
use tokio::sync::RwLock;
use tower_http::cors::CorsLayer;
use tracing::{info, warn};

const MAX_HISTORY: usize = 200;

struct AppState {
    watch_number: String,
    api_token: Option<String>,
    basic_auth_header: Option<String>,
    locate_requested: bool,
    requested_at: Option<OffsetDateTime>,
    history: VecDeque<LocationReport>,
    policy: AutoAnswerPolicy,
}

type SharedState = Arc<RwLock<AppState>>;

#[tokio::main]
async fn main() {
    tracing_subscriber::fmt()
        .with_env_filter(
            tracing_subscriber::EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| "mwatch_api=info,tower_http=info".into()),
        )
        .init();

    let watch_number =
        std::env::var("MWATCH_NUMBER").unwrap_or_else(|_| DEFAULT_WATCH_NUMBER.to_string());
    let api_token = std::env::var("MWATCH_API_TOKEN")
        .ok()
        .filter(|s| !s.trim().is_empty());
    let basic_auth_header = match (
        std::env::var("MWATCH_AUTH_USER")
            .ok()
            .filter(|s| !s.is_empty()),
        std::env::var("MWATCH_AUTH_PASS")
            .ok()
            .filter(|s| !s.is_empty()),
    ) {
        (Some(user), Some(pass)) => {
            let encoded = base64::engine::general_purpose::STANDARD
                .encode(format!("{user}:{pass}").as_bytes());
            info!(user = %user, "HTTP Basic Auth enabled");
            Some(format!("Basic {encoded}"))
        }
        _ => None,
    };

    let state = Arc::new(RwLock::new(AppState {
        watch_number: normalize_phone_number(&watch_number),
        api_token,
        basic_auth_header,
        locate_requested: false,
        requested_at: None,
        history: VecDeque::with_capacity(MAX_HISTORY),
        policy: AutoAnswerPolicy::default(),
    }));

    let protected = Router::new()
        .route("/", get(index_page))
        .route("/api/location/latest", get(get_latest_location))
        .route("/api/location/history", get(get_location_history))
        .route("/api/location/request", post(request_location))
        .route("/api/config", get(get_config).put(update_config))
        .route_layer(middleware::from_fn_with_state(
            state.clone(),
            require_basic_auth,
        ));

    let app = Router::new()
        .route("/healthz", get(healthz))
        .route("/api/location", post(post_location))
        .route("/api/location/poll", get(poll_watch))
        .merge(protected)
        .layer(CorsLayer::permissive())
        .with_state(state);

    let port: u16 = std::env::var("PORT")
        .ok()
        .and_then(|v| v.parse().ok())
        .unwrap_or(8080);
    let addr = SocketAddr::from(([0, 0, 0, 0], port));
    info!(%addr, "M-watch API started");

    let listener = tokio::net::TcpListener::bind(addr)
        .await
        .expect("bind TCP port");
    axum::serve(listener, app).await.expect("serve HTTP");
}

async fn require_basic_auth(
    State(state): State<SharedState>,
    req: Request<Body>,
    next: Next,
) -> Response {
    let expected = {
        let guard = state.read().await;
        guard.basic_auth_header.clone()
    };
    let Some(expected_header) = expected else {
        return next.run(req).await;
    };
    let provided = req
        .headers()
        .get(header::AUTHORIZATION)
        .and_then(|v| v.to_str().ok());
    if provided == Some(expected_header.as_str()) {
        next.run(req).await
    } else {
        Response::builder()
            .status(StatusCode::UNAUTHORIZED)
            .header(header::WWW_AUTHENTICATE, "Basic realm=\"M-watch\"")
            .body(Body::from("Authentification requise"))
            .unwrap()
    }
}

fn check_token(headers: &HeaderMap, expected: &Option<String>) -> bool {
    let Some(secret) = expected else {
        return true;
    };
    let provided = headers
        .get("x-mwatch-token")
        .and_then(|v| v.to_str().ok())
        .or_else(|| {
            headers
                .get("authorization")
                .and_then(|v| v.to_str().ok())
                .and_then(|s| s.strip_prefix("Bearer "))
        });
    provided == Some(secret.as_str())
}

async fn healthz() -> impl IntoResponse {
    (StatusCode::OK, Json(serde_json::json!({ "status": "ok" })))
}

async fn post_location(
    State(state): State<SharedState>,
    headers: HeaderMap,
    Json(mut report): Json<LocationReport>,
) -> impl IntoResponse {
    let mut guard = state.write().await;
    if !check_token(&headers, &guard.api_token) {
        warn!("Unauthorized location report rejected");
        return (
            StatusCode::UNAUTHORIZED,
            Json(serde_json::json!({ "error": "unauthorized" })),
        );
    }

    report.watch_number = normalize_phone_number(&report.watch_number);
    report.recorded_at = OffsetDateTime::now_utc();
    guard.locate_requested = false;
    guard.requested_at = None;
    if guard.history.len() >= MAX_HISTORY {
        guard.history.pop_back();
    }
    guard.history.push_front(report.clone());

    info!(lat = report.lat, lon = report.lon, battery = ?report.battery_pct, "Location updated");
    (StatusCode::CREATED, Json(serde_json::json!({ "ok": true })))
}

async fn get_latest_location(State(state): State<SharedState>) -> Json<DashboardSnapshot> {
    let guard = state.read().await;
    Json(DashboardSnapshot {
        watch_number: guard.watch_number.clone(),
        latest_location: guard.history.front().cloned(),
        history_count: guard.history.len(),
        locate_requested: guard.locate_requested,
        requested_at: guard.requested_at,
        policy: guard.policy.clone(),
    })
}

async fn get_location_history(State(state): State<SharedState>) -> Json<Vec<LocationReport>> {
    let guard = state.read().await;
    Json(guard.history.iter().cloned().collect())
}

async fn request_location(State(state): State<SharedState>) -> impl IntoResponse {
    let mut guard = state.write().await;
    guard.locate_requested = true;
    guard.requested_at = Some(OffsetDateTime::now_utc());
    info!("On-demand location requested");
    Json(serde_json::json!({
        "locate_requested": true,
        "requested_at": guard.requested_at
    }))
}

async fn poll_watch(State(state): State<SharedState>, headers: HeaderMap) -> impl IntoResponse {
    let guard = state.read().await;
    if !check_token(&headers, &guard.api_token) {
        return (
            StatusCode::UNAUTHORIZED,
            Json(serde_json::json!({ "error": "unauthorized" })),
        );
    }
    (
        StatusCode::OK,
        Json(
            serde_json::to_value(WatchPollResponse {
                locate_requested: guard.locate_requested,
                requested_at: guard.requested_at,
                policy: guard.policy.clone(),
            })
            .unwrap(),
        ),
    )
}

async fn get_config(State(state): State<SharedState>) -> Json<AutoAnswerPolicy> {
    let guard = state.read().await;
    Json(guard.policy.clone())
}

async fn update_config(
    State(state): State<SharedState>,
    Json(mut policy): Json<AutoAnswerPolicy>,
) -> Json<AutoAnswerPolicy> {
    policy.primary_contact = normalize_phone_number(&policy.primary_contact);
    policy.whitelist = policy
        .whitelist
        .into_iter()
        .map(|n| normalize_phone_number(&n))
        .filter(|n| !n.is_empty())
        .collect();
    if policy.rings_before_answer == 0 {
        policy.rings_before_answer = 4;
    }

    let mut guard = state.write().await;
    guard.policy = policy.clone();
    info!(rings = policy.rings_before_answer, whitelist = ?policy.whitelist, "Policy updated");
    Json(policy)
}

async fn index_page() -> Html<&'static str> {
    Html(INDEX_HTML)
}

const INDEX_HTML: &str = r#"<!doctype html>
<html lang="fr">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>M-watch — Localisation & Sécurité</title>
  <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
  <style>
    :root { --bg: #0f172a; --card: #1e293b; --text: #f8fafc; --muted: #94a3b8; --accent: #38bdf8; --ok: #22c55e; --warn: #f59e0b; }
    * { box-sizing: border-box; font-family: system-ui, -apple-system, sans-serif; }
    body { margin: 0; background: var(--bg); color: var(--text); padding: 16px; }
    .container { max-width: 960px; margin: 0 auto; display: grid; gap: 16px; }
    .card { background: var(--card); border-radius: 14px; padding: 16px; border: 1px solid #334155; }
    h1 { margin: 0 0 6px; font-size: 1.4rem; }
    .muted { color: var(--muted); font-size: 0.9rem; }
    .row { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; justify-content: space-between; }
    .actions { display: flex; flex-wrap: wrap; gap: 10px; }
    button, a.btn {
      background: var(--accent); color: #0f172a; border: none; border-radius: 10px;
      padding: 10px 16px; font-weight: 700; cursor: pointer; text-decoration: none; font-size: 0.95rem;
    }
    a.btn.secondary { background: #334155; color: var(--text); }
    #map { width: 100%; height: 420px; border-radius: 12px; background: #0b1220; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; }
    .stat { background: #0f172a; border-radius: 10px; padding: 12px; border: 1px solid #334155; }
    .stat .label { font-size: 0.8rem; color: var(--muted); }
    .stat .val { font-size: 1.1rem; font-weight: 700; margin-top: 4px; }
    .badge { display: inline-block; padding: 4px 10px; border-radius: 999px; font-size: 0.8rem; font-weight: 700; background: #334155; }
    .badge.ok { background: rgba(34,197,94,.2); color: var(--ok); }
    .badge.warn { background: rgba(245,158,11,.2); color: var(--warn); }
  </style>
</head>
<body>
  <div class="container">
    <div class="card row">
      <div>
        <h1>M-watch — Suivi montre</h1>
        <div class="muted">Galaxy Watch5 Pro LTE · eSIM Free <strong id="watchNum">+33688163956</strong></div>
      </div>
      <div class="actions">
        <button id="locateBtn">Localiser maintenant</button>
        <a class="btn secondary" href="https://smartthingsfind.samsung.com/" target="_blank" rel="noreferrer">Samsung Find</a>
      </div>
    </div>

    <div class="card grid">
      <div class="stat"><div class="label">Statut</div><div class="val" id="status"><span class="badge">Chargement…</span></div></div>
      <div class="stat"><div class="label">Batterie</div><div class="val" id="battery">—</div></div>
      <div class="stat"><div class="label">Précision</div><div class="val" id="accuracy">—</div></div>
      <div class="stat"><div class="label">Dernière position</div><div class="val" id="updated">—</div></div>
      <div class="stat"><div class="label">Réseau</div><div class="val" id="network">—</div></div>
      <div class="stat"><div class="label">Portée au poignet</div><div class="val" id="worn">—</div></div>
      <div class="stat"><div class="label">Temp. batterie</div><div class="val" id="temp">—</div></div>
      <div class="stat"><div class="label">Pas</div><div class="val" id="steps">—</div></div>
    </div>

    <div class="card">
      <div id="map"></div>
    </div>

    <div class="card">
      <div class="row">
        <div>
          <strong>Décrochage automatique</strong>
          <div class="muted" id="policyText">Chargement de la politique…</div>
        </div>
        <span class="badge ok" id="policyBadge">4 sonneries</span>
      </div>
    </div>
  </div>

  <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
  <script>
    const map = L.map('map').setView([48.8566, 2.3522], 12);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; OpenStreetMap'
    }).addTo(map);
    let marker = null;
    let circle = null;

    async function refresh() {
      const res = await fetch('/api/location/latest');
      const data = await res.json();
      document.getElementById('watchNum').textContent = data.watch_number;
      document.getElementById('policyBadge').textContent = data.policy.enabled
        ? data.policy.rings_before_answer + ' sonneries'
        : 'Désactivé';
      document.getElementById('policyText').textContent =
        'Contact principal : ' + data.policy.primary_contact +
        ' · Liste blanche : ' + data.policy.whitelist.join(', ');

      const statusEl = document.getElementById('status');
      if (data.locate_requested) {
        statusEl.innerHTML = '<span class="badge warn">Demande envoyée…</span>';
      } else if (data.latest_location) {
        statusEl.innerHTML = '<span class="badge ok">Position reçue</span>';
      } else {
        statusEl.innerHTML = '<span class="badge">En attente</span>';
      }

      if (data.latest_location) {
        const loc = data.latest_location;
        const chargeIcon = loc.is_charging ? ' ⚡' : '';
        document.getElementById('battery').textContent = loc.battery_pct != null ? loc.battery_pct + ' %' + chargeIcon : '—';
        document.getElementById('accuracy').textContent = loc.accuracy_m != null ? Math.round(loc.accuracy_m) + ' m' : '—';
        document.getElementById('updated').textContent = new Date(loc.recorded_at).toLocaleString('fr-FR');
        document.getElementById('network').textContent = loc.network_type || '—';
        document.getElementById('worn').textContent = loc.wear_detected == null ? '—' : (loc.wear_detected ? 'Oui' : 'Posée');
        document.getElementById('temp').textContent = loc.battery_temp_c != null ? loc.battery_temp_c.toFixed(1) + ' °C' : '—';
        document.getElementById('steps').textContent = loc.steps_today != null ? loc.steps_today.toLocaleString('fr-FR') : '—';
        const pos = [loc.lat, loc.lon];
        if (!marker) {
          marker = L.marker(pos).addTo(map);
          map.setView(pos, 16);
        } else {
          marker.setLatLng(pos);
        }
        if (loc.accuracy_m) {
          if (!circle) circle = L.circle(pos, { radius: loc.accuracy_m }).addTo(map);
          else { circle.setLatLng(pos); circle.setRadius(loc.accuracy_m); }
        }
      }
    }

    document.getElementById('locateBtn').addEventListener('click', async () => {
      await fetch('/api/location/request', { method: 'POST' });
      refresh();
    });

    refresh();
    setInterval(refresh, 5000);
  </script>
</body>
</html>
"#;
