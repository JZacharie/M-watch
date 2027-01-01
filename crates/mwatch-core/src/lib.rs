//! Noyau métier M-watch : normalisation des numéros, politique de décrochage
//! automatique sur liste blanche et modèles de géolocalisation partagés entre
//! l'API serveur et l'application Wear OS.

use serde::{Deserialize, Serialize};
use time::OffsetDateTime;

/// Numéro eSIM de la montre de référence (Free Mobile).
pub const DEFAULT_WATCH_NUMBER: &str = "+33688163956";

/// Numéro principal de surveillance et d'appel (Joseph Zacharie).
pub const DEFAULT_GUARDIAN_NUMBER: &str = "+33663144269";

/// Numéro secondaire du bureau (appel rapide + liste blanche).
pub const DEFAULT_OFFICE_NUMBER: &str = "+33699945152";

/// Nombre de sonneries avant décrochage automatique par défaut.
pub const DEFAULT_RINGS_BEFORE_ANSWER: u8 = 4;

/// Durée moyenne estimée d'une sonnerie sur le réseau mobile français (en ms).
pub const DEFAULT_RING_DURATION_MS: u64 = 3_000;

/// Normalise un numéro de téléphone français ou international en format E.164 simple.
///
/// Exemples :
/// - `"06 63 14 42 69"` -> `"+33663144269"`
/// - `"0033663144269"` -> `"+33663144269"`
/// - `"+33663144269"` -> `"+33663144269"`
pub fn normalize_phone_number(raw: &str) -> String {
    let cleaned: String = raw
        .chars()
        .filter(|c| c.is_ascii_digit() || *c == '+')
        .collect();

    if let Some(rest) = cleaned.strip_prefix("00") {
        return format!("+{rest}");
    }
    if cleaned.starts_with('+') {
        return cleaned;
    }
    if cleaned.len() == 10 && cleaned.starts_with('0') {
        return format!("+33{}", &cleaned[1..]);
    }
    cleaned
}

/// Vérifie si un numéro entrant figure dans la liste blanche autorisée.
pub fn is_number_whitelisted(incoming: &str, whitelist: &[String]) -> bool {
    let normalized_in = normalize_phone_number(incoming);
    if normalized_in.is_empty() {
        return false;
    }
    whitelist
        .iter()
        .any(|allowed| normalize_phone_number(allowed) == normalized_in)
}

/// Politique de décrochage automatique configurée sur la montre et le serveur.
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct AutoAnswerPolicy {
    pub enabled: bool,
    pub rings_before_answer: u8,
    pub ring_duration_ms: u64,
    pub primary_contact: String,
    pub whitelist: Vec<String>,
}

impl Default for AutoAnswerPolicy {
    fn default() -> Self {
        Self {
            enabled: true,
            rings_before_answer: DEFAULT_RINGS_BEFORE_ANSWER,
            ring_duration_ms: DEFAULT_RING_DURATION_MS,
            primary_contact: DEFAULT_GUARDIAN_NUMBER.to_string(),
            whitelist: vec![
                DEFAULT_GUARDIAN_NUMBER.to_string(),
                DEFAULT_OFFICE_NUMBER.to_string(),
            ],
        }
    }
}

impl AutoAnswerPolicy {
    /// Délai total (en millisecondes) avant de décrocher un appel autorisé.
    pub fn answer_delay_ms(&self) -> u64 {
        u64::from(self.rings_before_answer) * self.ring_duration_ms
    }

    /// Indique si un appel entrant doit déclencher le décrochage automatique.
    pub fn should_auto_answer(&self, incoming: &str) -> bool {
        self.enabled && is_number_whitelisted(incoming, &self.whitelist)
    }
}

/// Position GPS et télémétrie légère remontées par la montre.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LocationReport {
    pub lat: f64,
    pub lon: f64,
    #[serde(default)]
    pub accuracy_m: Option<f32>,
    #[serde(default)]
    pub battery_pct: Option<u8>,
    #[serde(default)]
    pub is_charging: Option<bool>,
    #[serde(default)]
    pub battery_temp_c: Option<f32>,
    #[serde(default)]
    pub network_type: Option<String>,
    #[serde(default)]
    pub steps_today: Option<u32>,
    #[serde(default)]
    pub wear_detected: Option<bool>,
    #[serde(default = "default_source")]
    pub source: String,
    #[serde(default = "default_watch_number")]
    pub watch_number: String,
    #[serde(default = "now_utc", with = "time::serde::rfc3339")]
    pub recorded_at: OffsetDateTime,
}

/// Horodatage courant en UTC.
pub fn now_utc() -> OffsetDateTime {
    OffsetDateTime::now_utc()
}

fn default_source() -> String {
    "gps".to_string()
}

fn default_watch_number() -> String {
    DEFAULT_WATCH_NUMBER.to_string()
}

/// État renvoyé à la montre lorsqu'elle interroge le serveur.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct WatchPollResponse {
    pub locate_requested: bool,
    #[serde(default, with = "time::serde::rfc3339::option")]
    pub requested_at: Option<OffsetDateTime>,
    pub policy: AutoAnswerPolicy,
}

/// État global renvoyé à l'interface web de surveillance.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DashboardSnapshot {
    pub watch_number: String,
    pub latest_location: Option<LocationReport>,
    pub history_count: usize,
    pub locate_requested: bool,
    #[serde(default, with = "time::serde::rfc3339::option")]
    pub requested_at: Option<OffsetDateTime>,
    pub policy: AutoAnswerPolicy,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn normalizes_french_numbers() {
        assert_eq!(normalize_phone_number("06 63 14 42 69"), "+33663144269");
        assert_eq!(normalize_phone_number("0688163956"), "+33688163956");
        assert_eq!(normalize_phone_number("0033663144269"), "+33663144269");
        assert_eq!(normalize_phone_number("+33 6 63 14 42 69"), "+33663144269");
    }

    #[test]
    fn whitelist_allows_only_configured_numbers() {
        let policy = AutoAnswerPolicy::default();
        assert!(policy.should_auto_answer("06 63 14 42 69"));
        assert!(policy.should_auto_answer("+33663144269"));
        assert!(policy.should_auto_answer("06 99 94 51 52"));
        assert!(policy.should_auto_answer("+33699945152"));
        assert!(!policy.should_auto_answer("06 00 00 00 00"));
        assert!(!policy.should_auto_answer(""));
    }

    #[test]
    fn answer_delay_matches_four_rings() {
        let policy = AutoAnswerPolicy::default();
        assert_eq!(policy.rings_before_answer, 4);
        assert_eq!(policy.answer_delay_ms(), 12_000);
    }

    #[test]
    fn disabled_policy_never_auto_answers() {
        let policy = AutoAnswerPolicy {
            enabled: false,
            ..Default::default()
        };
        assert!(!policy.should_auto_answer("0663144269"));
    }
}
