# M-watch — Architecture, configuration montre & déploiement

Application **Rust + Wear OS** inspirée de [`M-pacer`](../M-pacer) pour transformer une **Samsung Galaxy Watch5 Pro LTE (`SM-R925F`)** en téléphone de sécurité ultra-simple, autonome en 4G/LTE et localisable à la demande.

## 1. Numéros & matériel validés

| Élément | Valeur |
|---|---|
| Modèle | Samsung Galaxy Watch5 Pro LTE (`SM-R925F`, XEF) |
| Système | Android 16 (API 36) / One UI Watch 8.0 |
| eSIM active | **Free Mobile (`20815`)** — Voix VoLTE + Data LTE `IN_SERVICE` |
| Numéro de la montre | `06 88 16 39 56` (`+33688163956`) |
| Numéro de surveillance & liste blanche | `06 63 14 42 69` (`+33663144269`) |
| Outils natifs déjà installés | Samsung Find (`com.samsung.android.app.find`), Localiser ma montre (`com.samsung.android.watch.findmywatch`), SmartThings (`com.samsung.android.oneconnect`) |

## 2. Optimisations d'autonomie appliquées sur la montre

| Paramètre | Avant | Après | Impact |
|---|---:|---:|---|
| `screen_off_timeout` | `1800000` ms (30 min) | `15000` ms (15 s) | Très fort gain batterie |
| `wifi_scan_always_enabled` | `1` | `0` | Réduit le réveil radio |
| `wifi_wakeup_enabled` | `1` | `0` | Évite les reconnexions inutiles |
| `auto_launch_media_controls` | `1` | `0` | Interface plus simple |
| `ambient_enabled` (AOD) | `0` | `0` | Écran éteint hors usage |
| `location_mode` | `3` | `3` | Haute précision GPS conservée pour Samsung Find & M-watch |

## 3. Architecture du dépôt `M-watch`

```text
M-watch/
├── Cargo.toml                     # Workspace Rust
├── crates/
│   ├── mwatch-core/               # Normalisation E.164, liste blanche, délai 4 sonneries, modèles GPS
│   └── mwatch-api/                # Serveur Axum + tableau de bord web Leaflet / OpenStreetMap
├── android/                       # Application Wear OS (Kotlin / Compose)
│   └── app/src/main/java/com/mwatch/watch/
│       ├── MainActivity.kt        # Écran unique : gros bouton APPELER + Envoyer position
│       ├── AutoAnswerReceiver.kt  # Décrochage auto après 4 sonneries (liste blanche stricte)
│       └── LocationReporter.kt    # Envoi GPS + batterie vers POST /api/location
├── charts/mwatch/                 # Chart Helm + values-jo3.yaml
├── deploy/
│   ├── Dockerfile                 # Build multi-stage Rust -> debian:bookworm-slim
│   └── argocd-mwatch.yaml         # Manifeste ArgoCD (à copier dans jo3/Applications/home/)
└── .github/workflows/
    ├── ci.yml                     # cargo test, clippy, helm lint
    └── publish.yml                # Build ghcr.io + bump du digest dans values-jo3.yaml
```

## 4. Fonctionnalités clés

1. **Bouton d'appel direct** : Un seul grand bouton vert `APPELER` appelle immédiatement `06 63 14 42 69` via `Intent.ACTION_CALL`.
2. **Décrochage automatique filtré (4 sonneries)** :
   - Sur réception de `PHONE_STATE` = `RINGING`, le numéro entrant est normalisé en E.164 (`+33...`).
   - S'il figure dans la liste blanche (`+33663144269`), un timer de `4 × 3 s = 12 s` est armé.
   - Si l'appel sonne toujours à l'échéance, `TelecomManager.acceptRingingCall()` décroche.
   - Tous les autres numéros sont ignorés.
3. **Géolocalisation hybride** :
   - **Native Samsung** : Samsung Find / SmartThings Find (accessible directement depuis le site web M-watch).
   - **Personnalisée** : bouton `Envoyer position` sur la montre → `POST /api/location` → carte OpenStreetMap temps réel sur `https://mwatch.p.zacharie.org`.

## 5. Déploiement GitOps (ArgoCD sur `jo3`)

1. Créer le dépôt GitHub `JZacharie/M-watch` et pousser ce dossier.
2. Vérifier que le workflow GitHub Actions [`publish.yml`](../.github/workflows/publish.yml) publie `ghcr.io/jzacharie/mwatch:latest` et épingle le digest dans `charts/mwatch/values-jo3.yaml`.
3. Copier [`deploy/argocd-mwatch.yaml`](../deploy/argocd-mwatch.yaml) vers `jo3/Applications/home/mwatch.yaml`, puis pousser `jo3`.
4. ArgoCD déploie automatiquement `mwatch` sur `https://mwatch.p.zacharie.org`.

## 6. Permissions Android à accorder après installation de l'APK

```powershell
adb shell pm grant com.mwatch.watch android.permission.CALL_PHONE
adb shell pm grant com.mwatch.watch android.permission.READ_PHONE_STATE
adb shell pm grant com.mwatch.watch android.permission.READ_CALL_LOG
adb shell pm grant com.mwatch.watch android.permission.ANSWER_PHONE_CALLS
adb shell pm grant com.mwatch.watch android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.mwatch.watch android.permission.ACCESS_COARSE_LOCATION
adb shell pm grant com.mwatch.watch android.permission.ACCESS_BACKGROUND_LOCATION
```
