"""python tools/test_market.py: a shared profile is deleted only by the key its owner hash names, or, shared before
owners, by its author's name; a later share of the same name stays."""
import hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(__file__))
import market

key = "0123456789abcdef0123456789abcdef"
owned = {"id": "a", "name": "PvP", "author": "Seby", "time": 100, "owner": hashlib.sha256(key.encode()).hexdigest()}
old = {"id": "b", "name": "Old", "author": "Seby", "time": 100}


def message(o, time=200):
    return {"event": "message", "id": "m", "time": time, "message": json.dumps(o)}


d = market.delete(message({"v": 1, "delete": "PvP", "author": "seby", "key": key}))
assert d == ("seby", "pvp", key, 200)
assert market.deleted(owned, d)
assert not market.deleted(owned, market.delete(message({"delete": "PvP", "author": "Seby", "key": "wrong"})))
assert not market.deleted(owned, market.delete(message({"delete": "PvP", "author": "Seby"})))
assert not market.deleted(dict(owned, time=300), d)
assert market.deleted(old, market.delete(message({"delete": "old", "author": "SEBY"})))
assert not market.deleted(old, market.delete(message({"delete": "Old", "author": "someone"})))
assert market.delete(message({"name": "PvP", "author": "Seby", "profile": {}})) is None
e, _ = market.entry(message({"name": "PvP", "author": "Seby", "profile": {}, "owner": owned["owner"]}))
assert e["owner"] == owned["owner"]
e, _ = market.entry(message({"name": "PvP", "author": "Seby", "profile": {}, "owner": "not a hash"}))
assert "owner" not in e
print("market ok")
