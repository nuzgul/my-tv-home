"""Fetch CC0 background photos from Wikimedia Commons, crop to 16:9, write assets + CREDITS.md.
Run: python -I tools/fetch_backgrounds.py   (needs Pillow)"""
import io, json, os, re, urllib.parse, urllib.request
from PIL import Image

UA = {"User-Agent": "my-tv-home/1.0 (personal project)"}
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
OUT = os.path.join(ROOT, "android", "home", "assets", "bg")
os.makedirs(OUT, exist_ok=True)
PICKS = [  # (slug, display name, Commons title)
    ("dusk", "Mountain Dusk", "File:Sunset with mountain landscape. (Unsplash).jpg"),
    ("coast", "Coast", "File:Leigh-on-Sea beach sunset (Unsplash).jpg"),
    ("forest", "Misty Forest", "File:Misty forest landscape in Dilijan.jpg"),
    ("quebec", "Old Quebec", "File:Chateau Frontenac at dusk in Quebec City.jpg"),
    ("city", "City Night", "File:Night skyline of Toronto, Canada 374759.jpg"),
    ("tuscany", "Tuscan Sunset", "File:The Towers of San Gimignano at Sunset from the Rocca of Montestaffoli.jpg"),
]


import time
def get(url):
    time.sleep(4)
    return urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60).read()


credits = ["# Background photo credits", "", "All images are CC0 / public domain per their Wikimedia Commons pages (checked at download time). Cropped to 16:9 and recompressed.", ""]
names = []
for slug, name, title in PICKS:
    api = ("https://commons.wikimedia.org/w/api.php?action=query&prop=imageinfo&iiprop=url|extmetadata&iiurlwidth=1920&format=json&titles="
           + urllib.parse.quote(title))
    page = next(iter(json.loads(get(api))["query"]["pages"].values()))
    info = page["imageinfo"][0]; meta = info["extmetadata"]
    lic = meta.get("LicenseShortName", {}).get("value", "?")
    if lic not in ("CC0", "Public domain"):
        print("SKIP (license)", title, lic); continue
    im = Image.open(io.BytesIO(get(info["thumburl"]))).convert("RGB")
    w, h = im.size; th = int(w * 9 / 16)
    if th <= h:
        top = (h - th) // 2; im = im.crop((0, top, w, top + th))
    im = im.resize((1920, 1080), Image.LANCZOS)
    im.save(os.path.join(OUT, slug + ".jpg"), "JPEG", quality=76, optimize=True, progressive=False)
    artist = re.sub(r"<[^>]+>", "", meta.get("Artist", {}).get("value", "Unknown")).strip()
    credits.append(f"- **{name}** ({slug}.jpg): {artist} - {lic} - {info['descriptionurl']}")
    names.append(name)
    print("ok", slug, os.path.getsize(os.path.join(OUT, slug + ".jpg")) // 1024, "KB")
open(os.path.join(ROOT, "CREDITS.md"), "w", encoding="utf-8").write("\n".join(credits) + "\n")
json.dump(names, open(os.path.join(OUT, "names.json"), "w"))
