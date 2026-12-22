"""python tools/test_ranks.py: who may give which rank, and that Ed25519 agrees with RFC 8032's first test vector."""
import json, os, sys

sys.path.insert(0, os.path.dirname(__file__))
import ranks as r

seed = bytes.fromhex("9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60")
assert r.public(seed).hex() == "d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a"
assert r.sign(seed, b"").hex().startswith("e5564300c360ac729086e2cc806e828a")
assert r.verify(r.public(seed), r.sign(seed, b"x"), b"x") and not r.verify(r.public(seed), r.sign(seed, b"x"), b"y")

root, dev = b"\1" * 32, b"\2" * 32
pub = r.b64(r.public(dev))


def post(key, name, rank, when, by="", pub=""):
    o = {"name": name, "rank": rank, "time": when, "by": by, "pub": pub, "sig": r.b64(r.sign(key, r.text(name, rank, when, by, pub)))}
    return json.dumps({"event": "message", "time": 1000, "message": json.dumps(o)})


def run(*lines):
    ranks = {}
    r.merge(ranks, lines, r.public(root))
    return {n: e["rank"] for n, e in ranks.items()}


boss = post(root, "Boss", "dev", 10, pub=pub)
assert run(boss, post(dev, "Alex", "vip", 11, "Boss")) == {"boss": "dev", "alex": "vip"}
assert run(post(dev, "Alex", "vip", 11, "Boss")) == {}, "a stranger's gift"
assert run(boss, post(dev, "Alex", "dev", 11, "Boss", pub)) == {"boss": "dev"}, "a developer makes no developers"
assert run(boss, post(dev, "Boss", "none", 12, "Boss")) == {"boss": "dev"}, "nor removes them"
assert run(boss, post(dev, "Alex", "vip", 11)) == {"boss": "dev"}, "a developer's key is not the root key"
assert run(boss, post(dev, "Alex", "vip", 11, "Boss"), post(dev, "Alex", "none", 12, "Boss"), post(dev, "Alex", "vip", 11, "Boss"))["alex"] == "none"
assert run(boss, post(root, "Boss", "none", 13), post(dev, "Alex", "vip", 14, "Boss")) == {"boss": "none"}, "a former developer"
assert run(boss.replace("Boss", "Mallory")) == {}, "someone else's key"
assert run(post(root, "Late", "vip", 5000)) == {}, "from the future"
key = r.license_key(root, "Boss", "dev", 10).split(".")
assert len(key) == 7 and r.verify(r.public(root), r.unb64(key[5]), r.text("Boss", "dev", 10, "", r.b64(r.public(r.unb64(key[6])))))
print("ranks ok")
