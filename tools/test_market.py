"""python tools/test_market.py: a shared profile is deleted only by the key its owner hash names, or, shared before
owners, by its author's name; a later share of the same name stays. Nobody else can take a shared profile's place."""
import base64, hashlib, json, os, sys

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
e, _, _ = market.entry(message({"name": "PvP", "author": "Seby", "profile": {}, "owner": owned["owner"]}))
assert e["owner"] == owned["owner"]
e, _, _ = market.entry(message({"name": "PvP", "author": "Seby", "profile": {}, "owner": "not a hash"}))
assert "owner" not in e


def sha(k):
    return hashlib.sha256(k.encode()).hexdigest()


def share(id, time, owner=None, key=None, name="PvP", author="Seby"):
    o = {"name": name, "author": author, "profile": {}}
    o.update({k: v for k, v in (("owner", owner), ("key", key)) if v})
    return json.dumps(dict(message(o, time), id=id))


def ids(index, *lines):
    return [e["id"] for e in market.merge(index, lines)[0]]


first, update = share("one", 100, sha("k1")), share("two", 200, sha("k2"), "k1")
assert ids([], first, share("fake", 150, sha("x"))) == ["one"]
assert ids([], first, share("fake", 150, sha("k1"))) == ["one"], "the owner hash is public, only the key counts"
assert ids([], first, update) == ["two"]
assert ids([], first, update, share("fake", 300, sha("x"), "k1")) == ["two"], "a key already posted is used up"
index = market.merge([], [first, update])[0]
assert ids(index, first, update) == ["two"], "read again on the next run"
gone = json.dumps(message({"delete": "PvP", "author": "Seby", "key": "k1"}, 200))
again = share("new", 300, sha("k3"))
assert ids([], first, gone) == []
assert ids([], first, gone, again) == ["new"]
assert ids(market.merge([], [first, gone, again])[0], first, gone, again) == ["new"]
assert ids([old], share("mine", 200, sha("k1"), name="Old")) == ["mine"]
flood = [share("f%d" % i, 200 + i, name="n%d" % i, author="spam") for i in range(market.KEEP + 50)]
full = ids([], first, *flood)
assert "one" in full and len(full) == market.KEEP
assert "two" in ids(market.merge([], [first] + flood)[0], share("two", 9999, sha("k2"), "k1")), "updates still work when full"
# A crosshair as Corvid writes it is the only text a profile keeps, and only as a bare picture.
drawn = "iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAA6klEQVR4XtWTAQ7CMAwD83N+zhCsq1LLDk03EXYS0sjqOHVXM7PNOK7+UGsCBo3Sq/oUMwa35Am7WYn/ALXYe4cWf0T3rhjCe/JoOO9YMdqorhg9E8LLqPD8CjuKTKwI0zKPKVgzRWZtJ5pspWGkkV7+hWzQ6n5tfxYa30uaI5+Fx2+Vpp82zZK9+yE+xmHiMwYYfftPEykfYIVLjwAp+QhLr6F8YcEwAZEm8pJEDZHM2gE22XIz41rm8QdUTOU9M7Gou6/qitEzIbyM7llhfsC88TgysSKoxd43x+/m1M6U2NUxyhkGjdJvLynhqSHVXaRgAAAAAElFTkSuQmCC"
png = base64.b64decode(drawn)
note = png[:-12] + b"\0\0\0\2tEXthi\0\0\0\0" + png[-12:]
wide = png[:18] + b"\1" + png[19:]
assert market.clean({"crosshair": {"settings": {"drawing": drawn, "mode": 2, "words": drawn}}}) == {"crosshair": {"settings": {"drawing": drawn, "mode": 2}}}
assert market.clean({"crosshair": {"settings": {"presetpicture": drawn}}, "customtext": {"settings": {"drawing": drawn}}}) == {
    "crosshair": {"settings": {"presetpicture": drawn}}, "customtext": {"settings": {}}}
for bad in ("hello", "", 7, None, *(base64.b64encode(b).decode() for b in (note, wide, png + b"hello", png[:40], b"\x89PNG\r\n\x1a\n"))):
    assert not market.picture(bad), bad
print("market ok")
