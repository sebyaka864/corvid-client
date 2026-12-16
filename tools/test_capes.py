"""python tools/test_capes.py: a cape post signed by the launcher's test (launcher/src/cosmetics.rs) with a stand-in
"Mojang" key is kept, and any change to it is refused."""
import base64, json, os, sys

sys.path.insert(0, os.path.dirname(__file__))
import capes

fx = json.load(open(os.path.join(os.path.dirname(__file__), "capes_fixture.json")))
keys, meta, posted = [base64.b64decode(fx["mojang_key"])], fx["meta"], fx["posted"]
assert capes.millis("2023-11-15T22:13:20.123456789Z") == 1700086400123
assert capes.check(meta, posted, keys) == (meta["uuid"], "remove")
assert capes.check(dict(meta, uuid="0" * 32), posted, keys) is None
assert capes.check(dict(meta, sha="a" * 64), posted, keys) is None
assert capes.check(meta, posted + 5000, keys) is None
assert capes.check(meta, posted, [base64.b64decode(meta["key"])]) is None
print("capes ok")
