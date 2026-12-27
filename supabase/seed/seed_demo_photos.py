import io
import json
import math
import os
import random
import secrets
import sys
import urllib.error
import urllib.request
import uuid

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PROPS_PATH = os.path.join(ROOT, "local.properties")


def load_props():
    props = {}
    with open(PROPS_PATH, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                props[k.strip()] = v.strip()
    return props


PROPS = load_props()
URL = PROPS["SUPABASE_URL"].rstrip("/")
KEY = PROPS["SUPABASE_PUBLISHABLE_KEY"]


def http(method, path, body=None, token=None, headers=None, raw=None, content_type="application/json"):
    h = {"apikey": KEY, "Authorization": "Bearer " + (token or KEY), "User-Agent": "snapmap-seed"}
    if headers:
        h.update(headers)
    data = raw if body is None else json.dumps(body).encode()
    if data is not None:
        h["Content-Type"] = content_type
    req = urllib.request.Request(URL + path, data=data, headers=h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            text = r.read().decode()
            return r.status, (json.loads(text) if text else None)
    except urllib.error.HTTPError as e:
        text = e.read().decode()
        try:
            return e.code, json.loads(text)
        except ValueError:
            return e.code, text


def demo_credentials():
    email = PROPS.get("DEMO_ACCOUNT_EMAIL")
    password = PROPS.get("DEMO_ACCOUNT_PASSWORD")
    if email and password:
        return email, password, False
    email = "snapmap.demo@example.com"
    password = secrets.token_urlsafe(12)
    with open(PROPS_PATH, "a", encoding="utf-8") as f:
        f.write("\n# Demo account created by supabase/seed/seed_demo_photos.py (test data only)\n")
        f.write(f"DEMO_ACCOUNT_EMAIL={email}\nDEMO_ACCOUNT_PASSWORD={password}\n")
    return email, password, True


def sign_in(email, password, create):
    if create:
        s, b = http("POST", "/auth/v1/signup",
                    {"email": email, "password": password, "data": {"display_name": "Snapmap Demo"}})
    else:
        s, b = http("POST", "/auth/v1/token?grant_type=password", {"email": email, "password": password})
    if s != 200 or "access_token" not in (b or {}):
        sys.exit(f"Could not {'sign up' if create else 'sign in'} the demo account ({s}): {b}")
    return b["user"]["id"], b["access_token"]


PALETTES = [
    ((255, 183, 120), (156, 67, 35), (60, 40, 52)),
    ((255, 214, 165), (232, 120, 90), (48, 52, 80)),
    ((190, 220, 255), (120, 160, 210), (40, 70, 60)),
    ((255, 200, 200), (180, 110, 160), (50, 45, 70)),
]


def make_photo(label, seed, portrait=False):
    from PIL import Image, ImageDraw, ImageFont

    rnd = random.Random(seed)
    w, h = (1080, 1440) if portrait else (1600, 1200)
    top, mid, ground = PALETTES[seed % len(PALETTES)]
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    horizon = int(h * rnd.uniform(0.55, 0.7))
    for y in range(horizon):
        t = y / horizon
        d.line([(0, y), (w, y)], fill=tuple(int(top[i] * (1 - t) + mid[i] * t) for i in range(3)))
    sun_x, sun_r = rnd.randint(w // 5, 4 * w // 5), rnd.randint(60, 130)
    d.ellipse([sun_x - sun_r, horizon - sun_r * 1.6, sun_x + sun_r, horizon + sun_r * 0.4], fill=(255, 236, 200))
    for layer in range(3):
        shade = tuple(int(ground[i] + (mid[i] - ground[i]) * (0.5 - layer * 0.2)) for i in range(3))
        base = horizon + layer * h // 14
        amp, freq, phase = rnd.randint(30, 90), rnd.uniform(1.5, 3.5), rnd.uniform(0, 6.28)
        pts = [(x, base - amp * (0.5 + 0.5 * math.sin(x / w * freq * 6.28 + phase))) for x in range(0, w + 40, 40)]
        d.polygon(pts + [(w, h), (0, h)], fill=shade)
    try:
        font = ImageFont.truetype("arial.ttf", 44)
        small = ImageFont.truetype("arial.ttf", 30)
    except OSError:
        font = small = ImageFont.load_default()
    d.text((48, h - 130), label, fill=(255, 255, 255), font=font)
    d.text((48, h - 74), "Snapmap test photo", fill=(255, 255, 255, 200), font=small)
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=85)
    return buf.getvalue(), w, h


PLAN = {
    "Golden Gate Bridge Vista Point": [("Fog rolling in just before sunset.", 3), ("Clear morning, worth the early start.", 1)],
    "Shoreline Lake": [("Calm water at golden hour.", 2)],
    "Palo Alto Baylands": [(None, 1)],
    "Stanford Main Quad": [("Arcades in the late afternoon light.", 2)],
    "Painted Ladies": [("Classic view from Alamo Square.", 1)],
}


def seed():
    email, password, created = demo_credentials()
    uid, tok = sign_in(email, password, created)
    print(f"Signed in as {email} ({'new' if created else 'existing'} account)")
    seed_no = 0
    for title, posts in PLAN.items():
        s, rows = http("GET", f"/rest/v1/pois?select=id&title=eq.{urllib.parse.quote(title)}")
        if s != 200 or not rows:
            print(f"  skip '{title}': POI not found (run test_pois.sql first)")
            continue
        poi_id = rows[0]["id"]
        for caption, count in posts:
            photos = []
            for i in range(count):
                seed_no += 1
                data, w, h = make_photo(title, seed_no, portrait=(seed_no % 3 == 0))
                path = f"{uid}/{uuid.uuid4()}.jpg"
                s, b = http("POST", f"/storage/v1/object/photos/{path}", raw=data, token=tok, content_type="image/jpeg")
                if s != 200:
                    sys.exit(f"Upload failed ({s}): {b}")
                photos.append({"path": path, "width": w, "height": h})
            s, post_id = http("POST", "/rest/v1/rpc/create_post",
                              {"p_poi_id": poi_id, "p_caption": caption, "p_photos": photos}, token=tok)
            if s != 200:
                sys.exit(f"create_post failed ({s}): {post_id}")
            print(f"  {title}: post with {count} photo(s)")
    print("Done.")


def delete():
    email, password = PROPS.get("DEMO_ACCOUNT_EMAIL"), PROPS.get("DEMO_ACCOUNT_PASSWORD")
    if not (email and password):
        sys.exit("No demo account in local.properties; nothing to delete.")
    uid, tok = sign_in(email, password, False)
    s, posts = http("GET", f"/rest/v1/posts?user_id=eq.{uid}&select=id,photos(storage_path)", token=tok)
    paths = [p["storage_path"] for post in (posts or []) for p in post["photos"]]
    s, _ = http("DELETE", f"/rest/v1/posts?user_id=eq.{uid}", token=tok)
    print(f"Deleted {len(posts or [])} post(s) (HTTP {s})")
    if paths:
        s, removed = http("DELETE", "/storage/v1/object/photos", {"prefixes": paths}, token=tok)
        print(f"Deleted {len(removed or [])} of {len(paths)} file(s) (HTTP {s})")
    print("The demo account itself remains (delete it in Dashboard > Authentication if wanted).")


if __name__ == "__main__":
    import urllib.parse
    delete() if "--delete" in sys.argv else seed()
