"""Render local store copy and static support and privacy pages from app strings."""
import argparse
import datetime
import html
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
STORE = ROOT / "build/deployment/store"


def write(name, body):
    path = STORE / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(body.strip()+"\n", encoding="utf-8")


def page(title, content, draft):
    label = '<aside>Local draft · Add the publisher and public contact before publishing.</aside>' if draft else ""
    return f"""<!doctype html>
<html lang="en"><head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="no-referrer">
<title>{title} · Dotkip</title>
<style>
:root{{color-scheme:light dark;--page:#f5f9f8;--ink:#122823;--brand:#006e60;--rule:#d7e4de}}
@media(prefers-color-scheme:dark){{:root{{--page:#0d1a18;--ink:#effaf6;--brand:#96f3c4;--rule:#324d47}}}}
body{{margin:0;background:var(--page);color:var(--ink);font:1.08rem/1.62 system-ui,sans-serif}}
main{{max-width:40rem;margin:auto;padding:2rem 6vw 4rem;overflow-wrap:anywhere}}
header,footer{{display:flex;justify-content:space-between;gap:1rem;align-items:center;flex-wrap:wrap}}
strong,a{{color:var(--brand)}}header strong{{font-size:1.4rem}}a{{text-underline-offset:4px}}
h1{{letter-spacing:-.04em;line-height:1.15;font-size:clamp(2rem,6vw,3.25rem);margin:2.5rem 0 1rem}}
h2{{font-size:1.22rem;margin:2rem 0 .4rem}}p{{margin:.5rem 0 1rem}}
aside,footer{{border-top:1px solid var(--rule);margin-top:2rem;padding-top:1rem;font-size:1rem}}
</style></head>
<body><main><header><strong>Dotkip</strong><a href="{'support' if title=='Privacy policy' else 'privacy'}.html">{'Support' if title=='Privacy policy' else 'Privacy policy'}</a></header>
{label}<h1>{title}</h1>{content}
<footer>Updated {datetime.date.today().isoformat()} · Dotkip for Android and iOS</footer>
</main></body></html>"""


def render(publisher, email):
    live = bool(publisher and email)
    folder = "website" if live else "website-draft"
    strings = ET.parse(ROOT/"shared/src/commonMain/composeResources/values/strings.xml")
    copy = {node.get("name"): html.escape(node.text) for node in strings.findall("string")}
    contact = copy["privacyContact"]
    if live:
        contact = (f'Contact {html.escape(publisher)} at <a href="mailto:{email}">{email}</a> '
                   'for help or privacy questions. Please keep private QR codes, passwords and personal details out of your message.')
    sections = [("Local processing", "Local"), ("Camera and photos", "Camera"),
                ("Storage and deletion", "Storage"), ("Sharing and links", "Sharing"),
                ("Platform services", "Services")]
    policy = "".join(f'<h2>{heading}</h2><p>{copy["privacy"+key]}</p>' for heading, key in sections)
    policy += f'<h2>Contact</h2><p>{contact}</p>'
    support = f"""<p>{contact} Include your app version, phone model, operating system and steps to reproduce the problem.</p>
<h2>How do I save a code?</h2><p>Choose Text, Link or Wi-Fi. Enter the details and wait for the preview. Tap Save PNG and choose a folder. Wi-Fi codes include the password, so share them only with people you trust.</p>
<h2>How do I scan a saved image?</h2><p>Tap Scan, then Choose image. On iOS, use Browse Files for a saved PNG or Photo Library for a picture. A local image works offline. A cloud-only file may need a connection.</p>
<h2>Why is the camera unavailable?</h2><p>Allow camera access for Dotkip in your device settings. If the scanner has trouble focusing, keep the full code in view, increase the light and move the phone back. You can choose an image even with camera access off.</p>
<h2>Can I retrieve an old code?</h2><p>Dotkip has no scan history or account. Look in the folder where you saved the PNG or scan the original again.</p>"""
    write(folder+"/privacy.html", page("Privacy policy", policy, not live))
    write(folder+"/support.html", page("Support", support, not live))
    metadata = {
        "title": ("Dotkip: QR Generator & Scanner", 30),
        "app-store/subtitle": ("Create, save and read offline", 30),
        "app-store/keywords": ("reader,maker,wifi,link,text,photo,screenshot,png,share,camera", 100),
        "google-play/short-description": ("Make QR codes for links, text and Wi-Fi. Scan with your camera or a photo.", 80),
        "description": ("""Make a QR code as you type. Share a website, a message or your guest Wi-Fi details. Save the code as a PNG for printing or send it through your favorite app.

Scan with the camera or pick an image from your device. Review the result before copying, sharing or opening a web address. Use Scan again to read the next code.

Creation and scanning work offline. No sign-in, ads or scan history. Opening websites, downloading cloud photos and sending messages may need a connection.

Wi-Fi codes contain the network password. Share them only with people you trust.""", 4000),
        "google-play/release-notes": ("Create QR codes for text, links and Wi-Fi. Save a PNG, share it or scan a code from your camera or a saved image.", 500),
        "app-store/review-notes": ("""No login or subscription is required. Open Create and enter text to generate a code. Use Scan with a printed QR or choose a screenshot. Camera permission is optional for image imports. Dotkip shows the decoded content before any browser action. It never joins a Wi-Fi network automatically.""", 4000)
    }
    for key, (text, limit) in metadata.items():
        if len(text.encode("utf-8")) > limit:
            raise SystemExit(f"Review the length of {key}")
        write(key+".txt", text)
    print("Local store files generated in", STORE, "with pages in", folder)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--publisher")
    parser.add_argument("--email")
    args = parser.parse_args()
    if args.publisher is not None or args.email is not None:
        if not (args.publisher or "").strip() or not re.fullmatch(r"[a-zA-Z0-9._+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}", args.email or ""):
            parser.error("Supply both the publisher and a valid public support email")
    render(args.publisher, args.email)
