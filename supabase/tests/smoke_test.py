import json
import os
import sys
import time
import urllib.error
import urllib.request
import uuid

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def load_props():
    props = {}
    with open(os.path.join(ROOT, "local.properties"), encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                props[k.strip()] = v.strip()
    return props


PROPS = load_props()
URL = PROPS["SUPABASE_URL"].rstrip("/")
KEY = PROPS["SUPABASE_PUBLISHABLE_KEY"]

results = []


def http(method, path, body=None, token=None, headers=None, raw=None, content_type="application/json"):
    h = {"apikey": KEY, "Authorization": "Bearer " + (token or KEY), "User-Agent": "snapmap-smoke-test"}
    if headers:
        h.update(headers)
    data = raw
    if body is not None:
        data = json.dumps(body).encode()
    if data is not None:
        h["Content-Type"] = content_type
    req = urllib.request.Request(URL + path, data=data, headers=h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            text = r.read().decode()
            return r.status, (json.loads(text) if text else None)
    except urllib.error.HTTPError as e:
        text = e.read().decode()
        try:
            return e.code, json.loads(text)
        except ValueError:
            return e.code, text


def check(name, ok, detail=""):
    results.append(ok)
    print(("PASS " if ok else "FAIL ") + name + (f"  [{detail}]" if detail and not ok else ""))


def signup(label):
    email = f"snapmap.smoketest.{label}.{uuid.uuid4().hex[:8]}@example.com"
    status, body = http("POST", "/auth/v1/signup",
                        {"email": email, "password": "Test-pass-1234", "data": {"display_name": f"Tester {label}"}})
    if status != 200 or not isinstance(body, dict) or "access_token" not in body:
        print(f"Sign-up failed ({status}): {body}")
        sys.exit(1)
    return body["user"]["id"], body["access_token"]


TINY_JPEG = bytes.fromhex(
    "ffd8ffe000104a46494600010100000100010000ffdb004300080606070605080707070909080a0c140d0c0b0b0c1912130f"
    "141d1a1f1e1d1a1c1c20242e2720222c231c1c2837292c30313434341f27393d38323c2e333432ffc0000b080001000101011100"
    "ffc4001f0000010501010101010100000000000000000102030405060708090a0bffc400b5100002010303020403050504040000"
    "017d01020300041105122131410613516107227114328191a1082342b1c11552d1f02433627282090a161718191a25262728292a"
    "3435363738393a434445464748494a535455565758595a636465666768696a737475767778797a838485868788898a9293949596"
    "9798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae1e2e3e4e5e6e7e8e9eaf1f2"
    "f3f4f5f6f7f8f9faffda0008010100003f00fbd3ffd9")

print(f"Testing {URL}\n")

s, cats = http("GET", "/rest/v1/categories?select=id,name&order=sort_order")
check("guest reads categories", s == 200 and isinstance(cats, list) and len(cats) >= 1, f"{s} {cats}")
cat_id = cats[0]["id"] if s == 200 and cats else 1

s, b = http("POST", "/rest/v1/rpc/get_pois_with_coords", {"min_lat": -90, "min_lng": -180, "max_lat": 90, "max_lng": 180})
check("guest calls get_pois_with_coords", s == 200 and isinstance(b, list), f"{s} {b}")

s, b = http("POST", "/rest/v1/pois", {"title": "Guest spot", "category_id": cat_id, "location": "SRID=4326;POINT(0 0)"})
check("guest CANNOT insert a POI", s in (401, 403), f"{s} {b}")

s, b = http("POST", "/rest/v1/rpc/create_poi",
            {"p_title": "Guest spot", "p_description": None, "p_category_id": cat_id, "p_lat": 0, "p_lng": 0})
check("guest CANNOT call create_poi", s in (401, 403), f"{s} {b}")

a_id, a_tok = signup("a")
b_id, b_tok = signup("b")
check("sign-up returns a session (email confirmation off)", True)

s, b = http("GET", f"/rest/v1/profiles?id=eq.{a_id}&select=display_name", token=a_tok)
check("profile row created by trigger", s == 200 and b and b[0]["display_name"] == "Tester a", f"{s} {b}")

lat, lng = 37.4419, -122.1430
s, poi_id = http("POST", "/rest/v1/rpc/create_poi",
                 {"p_title": f"Smoke test spot {uuid.uuid4().hex[:4]}", "p_description": "Created by smoke_test.py",
                  "p_category_id": cat_id, "p_lat": lat, "p_lng": lng}, token=a_tok)
check("user A creates a POI via create_poi", s == 200 and isinstance(poi_id, str), f"{s} {poi_id}")

s, b = http("POST", "/rest/v1/rpc/create_poi",
            {"p_title": "Bad coords", "p_description": None, "p_category_id": cat_id, "p_lat": 91, "p_lng": 0}, token=a_tok)
check("invalid latitude is rejected", s == 400, f"{s} {b}")

s, b = http("POST", "/rest/v1/rpc/get_pois_with_coords",
            {"min_lat": lat - 0.01, "min_lng": lng - 0.01, "max_lat": lat + 0.01, "max_lng": lng + 0.01})
row = next((r for r in b if r["id"] == poi_id), None) if s == 200 else None
check("get_pois_with_coords finds it with lat/lng in the right order",
      row is not None and abs(row["lat"] - lat) < 1e-6 and abs(row["lng"] - lng) < 1e-6, f"{s} {row}")

s, b = http("POST", "/rest/v1/rpc/nearby_pois", {"user_lat": lat + 0.009, "user_lng": lng})
row = next((r for r in b if r["id"] == poi_id), None) if s == 200 else None
check("nearby_pois returns distance (~1000 m)", row is not None and 900 < row["distance_m"] < 1100, f"{s} {row}")

s, b = http("POST", "/rest/v1/rpc/search_pois_by_title", {"search_query": "smoke TEST"})
check("search_pois_by_title is case-insensitive", s == 200 and any(r["id"] == poi_id for r in b), f"{s} {b}")

s, b = http("POST", "/rest/v1/rpc/search_pois_by_title", {"search_query": "%"})
check("search treats % literally (no match-all)", s == 200 and not any(r["id"] == poi_id for r in b), f"{s} {b}")

s, b = http("PATCH", f"/rest/v1/pois?id=eq.{poi_id}", {"title": "Hijacked"}, token=b_tok,
            headers={"Prefer": "return=representation"})
check("user B CANNOT edit A's POI", s == 200 and b == [], f"{s} {b}")

s, b = http("PATCH", f"/rest/v1/profiles?id=eq.{a_id}", {"display_name": "Hijacked"}, token=b_tok,
            headers={"Prefer": "return=representation"})
check("user B CANNOT edit A's profile", s == 200 and b == [], f"{s} {b}")

s, b = http("PATCH", f"/rest/v1/profiles?id=eq.{a_id}", {"bio": "Hello"}, token=a_tok,
            headers={"Prefer": "return=representation"})
check("user A edits own profile", s == 200 and b and b[0]["bio"] == "Hello", f"{s} {b}")

a_path = f"{a_id}/{uuid.uuid4()}.jpg"
s, b = http("POST", f"/storage/v1/object/photos/{a_path}", raw=TINY_JPEG, token=a_tok, content_type="image/jpeg")
check("user A uploads to own folder", s == 200, f"{s} {b}")

s, b = http("POST", f"/storage/v1/object/photos/{b_id}/{uuid.uuid4()}.jpg", raw=TINY_JPEG, token=a_tok,
            content_type="image/jpeg")
check("user A CANNOT upload into B's folder", s in (400, 403), f"{s} {b}")

s, b = http("POST", f"/storage/v1/object/photos/{a_id}/{uuid.uuid4()}.txt", raw=b"hello", token=a_tok,
            content_type="text/plain")
check("non-image upload is rejected", s in (400, 415), f"{s} {b}")

s, b = http("POST", f"/storage/v1/object/photos/{uuid.uuid4()}.jpg", raw=TINY_JPEG, content_type="image/jpeg")
check("guest CANNOT upload", s in (400, 401, 403), f"{s} {b}")

req = urllib.request.Request(f"{URL}/storage/v1/object/public/photos/{a_path}", headers={"User-Agent": "snapmap-smoke-test"})
try:
    with urllib.request.urlopen(req, timeout=30) as r:
        public_ok = r.status == 200
except urllib.error.HTTPError:
    public_ok = False
check("uploaded photo is publicly readable", public_ok)

s, b = http("POST", "/rest/v1/rpc/create_post",
            {"p_poi_id": poi_id, "p_caption": "Smoke test",
             "p_photos": [{"path": f"{b_id}/stolen.jpg", "width": 1, "height": 1}]}, token=a_tok)
check("create_post rejects photos outside your folder", s in (401, 403), f"{s} {b}")

s, post_id = http("POST", "/rest/v1/rpc/create_post",
                  {"p_poi_id": poi_id, "p_caption": "Smoke test",
                   "p_photos": [{"path": a_path, "width": 1, "height": 1}]}, token=a_tok)
check("user A creates a post with a photo", s == 200 and isinstance(post_id, str), f"{s} {post_id}")

s, b = http("GET", f"/rest/v1/posts?poi_id=eq.{poi_id}"
                   "&select=id,caption,author:profiles(display_name),photos(storage_path,position)")
check("guest reads posts with author and photos embedded",
      s == 200 and b and b[0]["author"]["display_name"] == "Tester a" and b[0]["photos"][0]["storage_path"] == a_path,
      f"{s} {b}")

s, b = http("POST", "/rest/v1/rpc/get_pois_with_coords",
            {"min_lat": lat - 0.01, "min_lng": lng - 0.01, "max_lat": lat + 0.01, "max_lng": lng + 0.01})
row = next((r for r in b if r["id"] == poi_id), None) if s == 200 else None
check("POI summary shows photo_count=1 and a cover", row and row["photo_count"] == 1 and row["cover_path"] == a_path,
      f"{s} {row}")

s, b = http("POST", "/rest/v1/reports", {"post_id": post_id, "reason": "Smoke test report"}, token=b_tok)
check("user B files a report", s == 201, f"{s} {b}")
s, b = http("GET", "/rest/v1/reports?select=id", token=b_tok)
check("reports are NOT readable through the API", s == 200 and b == [], f"{s} {b}")

s, b = http("DELETE", f"/rest/v1/pois?id=eq.{poi_id}", token=b_tok, headers={"Prefer": "return=representation"})
check("user B CANNOT delete A's POI", s == 200 and b == [], f"{s} {b}")
s, _ = http("DELETE", f"/rest/v1/pois?id=eq.{poi_id}", token=a_tok)
check("user A deletes own POI", s == 204, str(s))
s, b = http("DELETE", "/storage/v1/object/photos", {"prefixes": [a_path]}, token=b_tok)
check("user B CANNOT delete A's file", s == 200 and b == [], f"{s} {b}")
s, b = http("DELETE", "/storage/v1/object/photos", {"prefixes": [a_path]}, token=a_tok)
check("user A deletes own file", s == 200 and isinstance(b, list) and len(b) == 1, f"{s} {b}")

passed = sum(results)
print(f"\n{passed}/{len(results)} checks passed")
sys.exit(0 if passed == len(results) else 1)
