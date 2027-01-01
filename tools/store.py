"""Keeps who bought which cosmetic: run by .github/workflows/market.yml in the market branch, after ranks.py. A developer
posts it from the launcher to the ranks' topic, signed like a rank: "+w_katana,halo" gives the two to a name, "-halo" takes
one back. The newest word on each counts. tools/kofi posts the same for what was paid on Ko-fi, with a key that only gives. owned.json is what the game reads: a player's UUIDs (Mojang's, and the one
offline servers give the name, where small and capital letters count), the ids, and a hash of the name, by which the
store page knows what the one logged in has."""
import hashlib, json, os, re, urllib.request

import ranks as r

KOFI = "wAraGrD2hb-2AqdbdB744HFGWu4_ZT0UQu3vGcSWvLA"
ITEMS = re.compile(r"[+-][a-z_]{2,24}(,[a-z_]{2,24}){0,199}")


def offline(name):
    """Java's UUID.nameUUIDFromBytes, as Minecraft servers in offline mode use it."""
    h = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode()).digest())
    h[6], h[8] = h[6] & 15 | 48, h[8] & 63 | 128
    return bytes(h).hex()


def accept(ranks, o, posted):
    """(name, give, ids, time) of a post a developer signed, or None."""
    name, what, when, by, sig = (o.get(k) for k in ("name", "rank", "time", "by", "sig"))
    if not all(isinstance(v, str) for v in (name, what, by, sig)) or type(when) is not int or when > posted + 600:
        return None
    giver = {"rank": "dev", "pub": KOFI} if by == "kofi" and what[:1] == "+" else ranks.get(by.lower())
    if not re.fullmatch(r"[A-Za-z0-9_]{1,16}", name) or not ITEMS.fullmatch(what) or not giver or giver["rank"] != "dev":
        return None
    if not r.verify(r.unb64(giver["pub"]), r.unb64(sig), r.text(name, what, when, by, "")):
        return None
    return name, what[0] == "+", what[1:].split(","), when


def merge(owned, ranks, lines, lookup):
    """`owned`: a list of {"ids": [uuid, ...], "items": {id: time}}, a time below 0 for one taken back."""
    for line in lines:
        try:
            message = json.loads(line)
            got = accept(ranks, json.loads(message["message"]), int(message["time"])) if message.get("event") == "message" else None
        except Exception:
            continue
        if not got:
            continue
        name, give, items, when = got
        try:
            known, written = lookup(name)
        except Exception as problem:
            # Posts stay readable for twelve hours: the next run asks Mojang again.
            print("uuid of a buyer:", type(problem).__name__)
            continue
        ids = list(dict.fromkeys(i for i in (known, written and offline(written), offline(name)) if i))
        entry = next((e for e in owned if e["ids"][0] == ids[0]), None)
        if not entry:
            entry = {"ids": ids, "items": {}}
            owned.append(entry)
        entry["ids"], entry["name"] = ids, hashlib.sha256((written or name).lower().encode()).hexdigest()
        for item in items:
            if when > abs(entry["items"].get(item, 0)):
                entry["items"][item] = when if give else -when
    return owned


def main():
    ranks = {e["name"].lower(): e for e in json.load(open("ranks.json"))}
    owned = json.load(open("owned.json")) if os.path.exists("owned.json") else []
    request = urllib.request.Request(r.TOPIC, headers={"User-Agent": "corvid-market"})
    with urllib.request.urlopen(request, timeout=30) as answer:
        merge(owned, ranks, answer.read().decode("utf-8").splitlines(), r.profile)
    json.dump(owned, open("owned.json", "w"), indent=1)


if __name__ == "__main__":
    main()
