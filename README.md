# M-watch

Application **Rust + Wear OS** de sécurité et de géolocalisation simple pour **Samsung Galaxy Watch5 Pro LTE (`SM-R925F`)**, inspirée de `M-pacer` et déployée via **ArgoCD (`jo3`)**.

## Fonctionnalités

- **Bouton d'appel direct** (`06 63 14 42 69`) sur un écran unique Wear OS.
- **Décrochage automatique filtré** après **4 sonneries** (`12 s`) uniquement pour les numéros autorisés (liste blanche E.164).
- **Géolocalisation hybride** : Samsung Find / SmartThings Find natif + envoi GPS à la demande vers le tableau de bord web (`https://mwatch.p.zacharie.org`).
- **CI/CD & GitOps** : GitHub Actions (`ci.yml`, `publish.yml` → `ghcr.io/jzacharie/mwatch`) + Helm chart [`charts/mwatch`](charts/mwatch) + manifeste ArgoCD [`deploy/argocd-mwatch.yaml`](deploy/argocd-mwatch.yaml).

## Documentation

- Architecture & configuration montre : [`docs/architecture.md`](docs/architecture.md)
- Présentation PowerPoint : [`docs/M-watch-presentation.pptx`](docs/M-watch-presentation.pptx)

## Tests locaux

```powershell
cargo test --workspace
cargo run --bin mwatch-api
```
