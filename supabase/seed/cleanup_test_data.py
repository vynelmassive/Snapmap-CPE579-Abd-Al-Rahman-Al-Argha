import json
import os
import sys
import urllib.parse
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
TEST_PLACE = "M10 Test Spot"
TEST_POST_PLACES = (TEST_PLACE, "Hoover Tower")

props = {}
with open(os.path.join(ROOT, "local.properties"), encoding="utf-8") as f:
    for line in f:
        if "=" in line and not line.lstrip().startswith("#"):
            k, v = line.strip().split("=", 1)
            props[k] = v
URL, KEY = props["SUPABASE_URL"].rstrip("/"), props["SUPABASE_PUBLISHABLE_KEY"]


def http(method, path, body=None, token=None):
    req = urllib.request.Request(
        URL + path, method=method,
        data=json.dumps(body).encode() if body is not None else None,
        headers={"apikey": KEY, "Authorization": f"Bearer {token or KEY}",
                 "Content-Type": "application/json", "Prefer": "return=representation"})
    with urllib.request.urlopen(req) as r:
        text = r.read()
        return json.loads(text) if text else None


auth = http("POST", "/auth/v1/token?grant_type=password",
            {"email": props["DEMO_ACCOUNT_EMAIL"], "password": props["DEMO_ACCOUNT_PASSWORD"]})
token, uid = auth["access_token"], auth["user"]["id"]

posts = http("GET", f"/rest/v1/posts?user_id=eq.{uid}&select=id,poi:pois(title),photos(storage_path)", token=token)
test_posts = [p for p in posts if p["poi"] and p["poi"]["title"] in TEST_POST_PLACES]
paths = [ph["storage_path"] for p in test_posts for ph in p["photos"]]
place_filter = f"title=eq.{urllib.parse.quote(TEST_PLACE)}&created_by=eq.{uid}"
places = http("GET", f"/rest/v1/pois?{place_filter}&select=id,title", token=token)

print(f"test posts: {len(test_posts)}, photo files: {len(paths)}, test places: {len(places)}")
if "--delete" not in sys.argv:
    print("dry run; add --delete to remove them")
    sys.exit(0)

for p in test_posts:
    http("DELETE", f"/rest/v1/posts?id=eq.{p['id']}", token=token)
if paths:
    http("DELETE", "/storage/v1/object/photos", {"prefixes": paths}, token)
if places:
    http("DELETE", f"/rest/v1/pois?{place_filter}", token=token)
print("deleted")
