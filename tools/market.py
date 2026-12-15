"""Keeps the profiles shared on ntfy (corvid-profiles-v1) for good: run by .github/workflows/market.yml in a checkout of
the market branch. Each valid profile goes to profiles/<id>.json and index.json lists them, newest first, one per author
and name. ntfy only keeps messages for 12 hours, so this runs more often than that."""
import base64, gzip, json, math, os, re, sys, urllib.request

TOPIC = "https://ntfy.sh/corvid-profiles-v1/json?poll=1&since=13h"
PRIVATE = {"autogg", "autotext", "chatfilter", "corvidusers", "discord", "invites", "friends", "nickhider", "reconnect",
           "sharecoords", "waypoints"}
KEEP = 500


def number(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool) and math.isfinite(v)


def clean(profile):
    """Only what a shared profile may hold (the client checks it again against its modules)."""
    if not isinstance(profile, dict) or len(profile) > 200:
        return None
    out = {}
    for module, o in profile.items():
        if not re.fullmatch(r"[a-z]{1,24}", module) or module in PRIVATE or not isinstance(o, dict):
            continue
        c = {}
        if isinstance(o.get("enabled"), bool):
            c["enabled"] = o["enabled"]
        for k in ("x", "y", "scale"):
            if number(o.get(k)):
                c[k] = o[k]
        s = o.get("settings")
        if isinstance(s, dict):
            c["settings"] = {k: v for k, v in s.items() if re.fullmatch(r"[A-Za-z0-9.]{1,40}", k) and number(v)}
        out[module] = c
    return out


def entry(message):
    if message.get("event") != "message" or not re.fullmatch(r"[A-Za-z0-9]{1,24}", message.get("id", "")):
        return None
    body = message.get("message", "")
    if body.startswith("gz:"):
        raw = gzip.decompress(base64.b64decode(body[3:]))
        if len(raw) > 65536:
            return None
        body = raw.decode("utf-8")
    o = json.loads(body)
    name, author = o.get("name"), o.get("author")
    if not isinstance(name, str) or not re.fullmatch(r"[A-Za-z0-9 _.-]{1,32}", name.strip()) or name.strip().startswith("."):
        return None
    if not isinstance(author, str) or not re.fullmatch(r"[A-Za-z0-9_]{1,16}", author):
        return None
    profile = clean(o.get("profile"))
    if profile is None:
        return None
    return {"id": message["id"], "name": name.strip(), "author": author, "time": int(message["time"])}, profile


def main():
    index = json.load(open("index.json")) if os.path.exists("index.json") else []
    req = urllib.request.Request(TOPIC, headers={"User-Agent": "Corvid market"})
    lines = urllib.request.urlopen(req, timeout=30).read().decode("utf-8").splitlines()
    os.makedirs("profiles", exist_ok=True)
    known = {e["id"] for e in index}
    added = 0
    for line in lines:
        try:
            got = entry(json.loads(line))
        except Exception:
            continue
        if got is None or got[0]["id"] in known:
            continue
        e, profile = got
        with open("profiles/%s.json" % e["id"], "w") as f:
            json.dump(profile, f, separators=(",", ":"))
        index.append(e)
        known.add(e["id"])
        added += 1
    newest = {}
    for e in sorted(index, key=lambda e: e["time"]):
        newest[(e["author"].lower(), e["name"].lower())] = e
    index = sorted(newest.values(), key=lambda e: -e["time"])[:KEEP]
    kept = {e["id"] for e in index}
    for f in os.listdir("profiles"):
        if f.endswith(".json") and f[:-5] not in kept:
            os.remove(os.path.join("profiles", f))
    with open("index.json", "w") as f:
        json.dump(index, f, indent=1)
    print("added", added, "kept", len(index))


if __name__ == "__main__":
    sys.exit(main())
