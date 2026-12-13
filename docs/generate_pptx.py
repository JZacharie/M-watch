from pathlib import Path
from pptx import Presentation
from pptx.util import Inches, Pt
from pptx.dml.color import RGBColor

prs = Presentation()
prs.slide_width = Inches(13.333)
prs.slide_height = Inches(7.5)

BG = RGBColor(15, 23, 42)
ACCENT = RGBColor(56, 189, 248)
TEXT = RGBColor(248, 250, 252)
MUTED = RGBColor(148, 163, 184)
GREEN = RGBColor(34, 197, 94)

def add_slide(title: str, bullets: list[str], subtitle: str = ""):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    bg = slide.background.fill
    bg.solid()
    bg.fore_color.rgb = BG

    # Top accent bar
    bar = slide.shapes.add_shape(1, Inches(0), Inches(0), Inches(13.333), Inches(0.12))
    bar.fill.solid()
    bar.fill.fore_color.rgb = ACCENT
    bar.line.fill.background()

    # Title
    tb = slide.shapes.add_textbox(Inches(0.8), Inches(0.5), Inches(11.7), Inches(1.0))
    tf = tb.text_frame
    p = tf.paragraphs[0]
    p.text = title
    p.font.size = Pt(36)
    p.font.bold = True
    p.font.color.rgb = TEXT

    if subtitle:
        ps = tf.add_paragraph()
        ps.text = subtitle
        ps.font.size = Pt(18)
        ps.font.color.rgb = ACCENT
        ps.space_before = Pt(6)

    # Bullets
    bb = slide.shapes.add_textbox(Inches(0.9), Inches(1.85), Inches(11.5), Inches(5.0))
    btf = bb.text_frame
    btf.word_wrap = True
    for idx, item in enumerate(bullets):
        p = btf.paragraphs[0] if idx == 0 else btf.add_paragraph()
        p.text = f"•  {item}"
        p.font.size = Pt(22)
        p.font.color.rgb = TEXT
        p.space_after = Pt(14)

add_slide(
    "M-watch — Montre de sécurité simplifiée",
    [
        "Matériel : Samsung Galaxy Watch5 Pro LTE (SM-R925F), Android 16 / One UI Watch 8.0",
        "eSIM Free Mobile (20815) active — VoLTE + Data LTE opérationnels",
        "Numéro montre : 06 88 16 39 56   |   Contact principal : 06 63 14 42 69",
        "Inspiré de M-pacer : Rust (Axum) + Wear OS (Kotlin/Compose) + ArgoCD (jo3)",
    ],
    "Appel direct · Décrochage automatique filtré · Géolocalisation à la demande",
)

add_slide(
    "1. Configuration & Autonomie de la montre",
    [
        "Délai d'extinction écran (screen_off_timeout) : ramené de 30 min à 15 secondes",
        "Scan Wi-Fi permanent et réveil Wi-Fi automatique désactivés",
        "Lancement automatique des contrôles média désactivé",
        "Always-On Display (AOD) désactivé, animations à 0.5x",
        "Mode de localisation maintenu à haute précision (3) pour GPS et Samsung Find",
    ],
)

add_slide(
    "2. Application Wear OS ultra-simple (com.mwatch.watch)",
    [
        "Écran unique : un grand bouton vert APPELER pour composer immédiatement le 06 63 14 42 69",
        "Bouton secondaire « Envoyer position » : relève GPS + batterie et pousse vers le serveur",
        "Décrochage automatique après 4 sonneries (12 s) uniquement pour la liste blanche",
        "Filtrage strict en format E.164 : seuls les numéros autorisés (ex. +33663144269) déclenchent la réponse",
        "Permissions gérées explicitement : CALL_PHONE, READ_PHONE_STATE, READ_CALL_LOG, ANSWER_PHONE_CALLS, LOCATION",
    ],
)

add_slide(
    "3. Géolocalisation hybride & site web M-watch",
    [
        "Outils natifs déjà présents sur la montre : Samsung Find, Localiser ma montre, SmartThings",
        "Serveur Rust (mwatch-api) exposant /api/location, /api/location/latest, /api/location/request, /api/config",
        "Interface web responsive avec carte Leaflet / OpenStreetMap et bouton « Localiser maintenant »",
        "Lien rapide vers Samsung SmartThings Find intégré sur le tableau de bord",
    ],
)

add_slide(
    "4. CI/CD GitHub Actions & Déploiement ArgoCD (jo3)",
    [
        "ci.yml : exécute cargo test, cargo clippy et helm lint sur chaque push / PR",
        "publish.yml : construit l'image Docker multi-stage Rust, publie sur ghcr.io/jzacharie/mwatch",
        "Épingle le digest SHA256 dans charts/mwatch/values-jo3.yaml pour déclencher ArgoCD",
        "Prochaine étape : créer le dépôt GitHub JZacharie/M-watch, pousser et copier deploy/argocd-mwatch.yaml dans jo3/Applications/home/",
    ],
)

out = Path(__file__).parent / "M-watch-presentation.pptx"
prs.save(out)
print(f"Saved {out}")
