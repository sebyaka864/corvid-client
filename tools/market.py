"""Keeps the profiles shared on ntfy (corvid-profiles-v1) for good: run by .github/workflows/market.yml in a checkout of
the market branch. Each valid profile goes to profiles/<id>.json and index.json lists them, newest first, one per author
and name. A share takes the place of one with the same author and name, and a delete message takes one out, only with the
key whose SHA-256 that share named as its owner, or, for a share made before owners, from the same author name. ntfy only keeps messages for 12 hours, so this runs more often than that."""
import base64, gzip, hashlib, json, math, os, re, struct, sys, urllib.request

TOPIC = "https://ntfy.sh/corvid-profiles-v1/json?poll=1&since=13h"
PRIVATE = {"autofriend", "autogg", "autotext", "chatfilter", "corvidusers", "discord", "invites", "friends", "nickhider", "reconnect",
           "sharecoords", "waypoints"}
KEEP = 500


def number(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool) and math.isfinite(v)


def picture(v):
    """The crosshair's picture, the only text let through: a png of at most 64x64 with nothing else in it."""
    if not isinstance(v, str) or len(v) > 20000:
        return False
    try:
        png = base64.b64decode(v, validate=True)
        at, kinds = 8, []
        while at < len(png):
            size, kind = struct.unpack(">I4s", png[at:at + 8])
            kinds.append(kind)
            at += size + 12
        side, high = struct.unpack(">II", png[16:24])
    except (ValueError, struct.error):
        return False
    return (png[:8] == b"\x89PNG\r\n\x1a\n" and at == len(png) and 1 <= side == high <= 64 and kinds[0] == b"IHDR"
            and kinds[-1] == b"IEND" and len(kinds) > 2 and set(kinds[1:-1]) == {b"IDAT"})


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
            c["settings"] = {k: v for k, v in s.items() if re.fullmatch(r"[A-Za-z0-9.]{1,40}", k) and number(v)
                             or module == "crosshair" and k in ("drawing", "presetpicture") and picture(v)}
        out[module] = c
    return out


def body(message):
    body = message.get("message", "")
    if body.startswith("gz:"):
        raw = gzip.decompress(base64.b64decode(body[3:]))
        if len(raw) > 65536:
            return None
        body = raw.decode("utf-8")
    return json.loads(body)


def delete(message):
    """A delete message: (author, name, key, time), or None."""
    if message.get("event") != "message":
        return None
    o = body(message)
    if not isinstance(o, dict) or not isinstance(o.get("delete"), str) or not isinstance(o.get("author"), str):
        return None
    key = o.get("key") if isinstance(o.get("key"), str) else ""
    return o["author"].lower(), o["delete"].strip().lower(), key, int(message["time"])


def deleted(e, d):
    author, name, key, time = d
    if e["author"].lower() != author or e["name"].lower() != name or e["time"] > time:
        return False
    return "owner" not in e or hashlib.sha256(key.encode("utf-8")).hexdigest() == e["owner"]


def replaces(e, key, old):
    """Whether a share may take the place of `old`, the one kept under its author and name. The key is public once
    posted, which is why each share names a new owner."""
    return e["time"] > old["time"] and ("owner" not in old
                                        or hashlib.sha256(key.encode("utf-8")).hexdigest() == old["owner"])


def entry(message):
    if message.get("event") != "message" or not re.fullmatch(r"[A-Za-z0-9]{1,24}", message.get("id", "")):
        return None
    o = body(message)
    if not isinstance(o, dict):
        return None
    name, author = o.get("name"), o.get("author")
    if not isinstance(name, str) or not re.fullmatch(r"[A-Za-z0-9 _.-]{1,32}", name.strip()) or name.strip().startswith("."):
        return None
    if not isinstance(author, str) or not re.fullmatch(r"[A-Za-z0-9_]{1,16}", author):
        return None
    profile = clean(o.get("profile"))
    if profile is None:
        return None
    e = {"id": message["id"], "name": name.strip(), "author": author, "time": int(message["time"])}
    owner = o.get("owner")
    if isinstance(owner, str) and re.fullmatch(r"[0-9a-f]{64}", owner):
        e["owner"] = owner
    return e, profile, o["key"] if isinstance(o.get("key"), str) else ""


def merge(index, lines):
    """The index after ntfy's messages, oldest first, and the new profiles by id."""
    kept = {(e["author"].lower(), e["name"].lower()): e for e in sorted(index, key=lambda e: e["time"])}
    profiles = {}
    for line in lines:
        try:
            message = json.loads(line)
            d = delete(message)
            got = entry(message) if d is None else None
        except Exception:
            continue
        if d is not None:
            old = kept.get(d[:2])
            if old and deleted(old, d):
                del kept[d[:2]]
        elif got is not None:
            e, profile, key = got
            at = (e["author"].lower(), e["name"].lower())
            # When full, new names are turned away: dropping the oldest let a flood of posts empty the marketplace.
            if replaces(e, key, kept[at]) if at in kept else len(kept) < KEEP:
                kept[at] = e
                profiles[e["id"]] = profile
    return sorted(kept.values(), key=lambda e: -e["time"]), profiles


def main():
    index = json.load(open("index.json")) if os.path.exists("index.json") else []
    req = urllib.request.Request(TOPIC, headers={"User-Agent": "Corvid market"})
    lines = urllib.request.urlopen(req, timeout=30).read().decode("utf-8").splitlines()
    os.makedirs("profiles", exist_ok=True)
    index, profiles = merge(index, lines)
    for id, profile in profiles.items():
        with open("profiles/%s.json" % id, "w") as f:
            json.dump(profile, f, separators=(",", ":"))
    kept = {e["id"] for e in index}
    for f in os.listdir("profiles"):
        if f.endswith(".json") and f[:-5] not in kept:
            os.remove(os.path.join("profiles", f))
    with open("index.json", "w") as f:
        json.dump(index, f, indent=1)
    print("read", len(profiles), "kept", len(index))


if __name__ == "__main__":
    sys.exit(main())
