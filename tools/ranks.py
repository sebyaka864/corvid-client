"""Keeps the ranks given to players (dev, tester, legend, vip) for good: run by .github/workflows/market.yml in a checkout
of the market branch. A rank is a signed line posted to ntfy (corvid-ranks-v1) by the launcher. The root key, which only
the project's owner has, signs any rank; a developer's own key signs the others, never for another developer. The newest
one for a name counts, and rank "none" takes it away. ranks.json is what the game, the launcher and the site read.
Pure Python (Ed25519 from RFC 8032), no packages.

python tools/ranks.py root                    makes the root key (once), kept outside the repository
python tools/ranks.py key NAME dev|tester|... writes a license key for NAME, signed by the root key"""
import base64, hashlib, json, os, re, sys, time, urllib.error, urllib.request

TOPIC = "https://ntfy.sh/corvid-ranks-v1/json?poll=1&since=13h"
ROOT = "hqEBaMXMdtHOXWNU84jf6R9_5aEjePOR9kSRYVfKEkA"
RANKS = ("dev", "tester", "legend", "vip", "none")
KEYS = os.path.join(os.path.expanduser("~"), "dev", "corvid-keys")

P = 2**255 - 19
L = 2**252 + 27742317777372353535851937790883648493
D = -121665 * pow(121666, P - 2, P) % P
I = pow(2, (P - 1) // 4, P)


def add(a, b):
    x = (a[1] - a[0]) * (b[1] - b[0]) % P
    y = (a[1] + a[0]) * (b[1] + b[0]) % P
    c = 2 * a[3] * b[3] * D % P
    d = 2 * a[2] * b[2] % P
    e, f, g, h = y - x, d - c, d + c, y + x
    return e * f % P, g * h % P, f * g % P, e * h % P


def times(n, a):
    out = (0, 1, 1, 0)
    while n:
        if n & 1:
            out = add(out, a)
        a = add(a, a)
        n >>= 1
    return out


def point(data):
    y = int.from_bytes(data, "little")
    sign, y = y >> 255, y & (1 << 255) - 1
    if len(data) != 32 or y >= P:
        raise ValueError("point")
    x2 = (y * y - 1) * pow(D * y * y + 1, P - 2, P) % P
    x = pow(x2, (P + 3) // 8, P)
    if (x * x - x2) % P:
        x = x * I % P
    if (x * x - x2) % P or x == 0 and sign:
        raise ValueError("point")
    if x & 1 != sign:
        x = P - x
    return x, y, 1, x * y % P


BASE = point((4 * pow(5, P - 2, P) % P).to_bytes(32, "little"))


def packed(a):
    z = pow(a[2], P - 2, P)
    return (a[1] * z % P | (a[0] * z % P & 1) << 255).to_bytes(32, "little")


def number(*parts):
    return int.from_bytes(hashlib.sha512(b"".join(parts)).digest(), "little")


def secret(seed):
    h = hashlib.sha512(seed).digest()
    return int.from_bytes(h[:32], "little") & (1 << 254) - 8 | 1 << 254, h[32:]


def public(seed):
    return packed(times(secret(seed)[0], BASE))


def sign(seed, text):
    a, prefix = secret(seed)
    pub, r = public(seed), number(prefix, text) % L
    head = packed(times(r, BASE))
    return head + ((r + number(head, pub, text) * a) % L).to_bytes(32, "little")


def verify(pub, signature, text):
    s = int.from_bytes(signature[32:], "little")
    if len(signature) != 64 or s >= L:
        return False
    return packed(times(s, BASE)) == packed(add(point(signature[:32]), times(number(signature[:32], pub, text) % L, point(pub))))


def b64(data):
    return base64.urlsafe_b64encode(data).decode().rstrip("=")


def unb64(text):
    return base64.urlsafe_b64decode(text + "=" * (-len(text) % 4))


def text(name, rank, when, by, pub):
    """What is signed; the launcher builds the same (launcher/src/ranks.rs)."""
    return ("corvid-rank-v1\n%s\n%s\n%d\n%s\n%s" % (name.lower(), rank, when, by.lower(), pub)).encode()


def accept(ranks, o, posted, root):
    """The entry a post makes, or None. `ranks` maps lower-case names to entries."""
    name, rank, when, by, pub, sig = (o.get(k) for k in ("name", "rank", "time", "by", "pub", "sig"))
    if not all(isinstance(v, str) for v in (name, rank, by, pub, sig)) or type(when) is not int:
        return None
    if not re.fullmatch(r"[A-Za-z0-9_]{1,16}", name) or rank not in RANKS or when > posted + 600:
        return None
    old = ranks.get(name.lower())
    if old and when <= old["time"]:
        return None
    if by:
        giver = ranks.get(by.lower())
        if not giver or giver["rank"] != "dev" or rank == "dev" or old and old["rank"] == "dev":
            return None
        key = unb64(giver["pub"])
    else:
        key = root
    if (rank == "dev") != bool(pub) or pub and len(unb64(pub)) != 32:
        return None
    if not verify(key, unb64(sig), text(name, rank, when, by, pub)):
        return None
    return {"name": name, "rank": rank, "time": when, "by": by, "pub": pub}


def merge(ranks, lines, root):
    changed = []
    for line in lines:
        try:
            message = json.loads(line)
            if message.get("event") != "message":
                continue
            e = accept(ranks, json.loads(message["message"]), int(message["time"]), root)
        except Exception:
            continue
        if e:
            ranks[e["name"].lower()] = e
            changed.append(e)
    return changed


def profile(name):
    """(id, name as its owner writes it) from Mojang, two empty texts for a name nobody has."""
    try:
        with urllib.request.urlopen("https://api.mojang.com/users/profiles/minecraft/" + name, timeout=20) as r:
            o = json.load(r)
            return o["id"], o["name"]
    except urllib.error.HTTPError as e:
        if e.code in (204, 404):
            return "", ""
        raise


def uuid(name):
    return profile(name)[0]


def main():
    ranks = {e["name"].lower(): e for e in json.load(open("ranks.json"))} if os.path.exists("ranks.json") else {}
    request = urllib.request.Request(TOPIC, headers={"User-Agent": "corvid-market"})
    with urllib.request.urlopen(request, timeout=30) as r:
        merge(ranks, r.read().decode("utf-8").splitlines(), unb64(ROOT))
    for e in ranks.values():
        if "uuid" not in e:
            try:
                # Tried again next time when Mojang does not answer; "" is a name Mojang does not know.
                e["uuid"] = uuid(e["name"])
            except Exception as problem:
                print("uuid of", e["name"], problem)
    json.dump(sorted(ranks.values(), key=lambda e: (RANKS.index(e["rank"]), e["name"].lower())), open("ranks.json", "w"), indent=1)


def license_key(root_seed, name, rank, when):
    seed = os.urandom(32) if rank == "dev" else b""
    pub = b64(public(seed)) if seed else ""
    sig = b64(sign(root_seed, text(name, rank, when, "", pub)))
    return "CORVID.%s.%s.%d..%s.%s" % (name, rank, when, sig, b64(seed))


def tool(args):
    root = os.path.join(KEYS, "root.key")
    if args == ["root"]:
        os.makedirs(KEYS, exist_ok=True)
        seed = os.urandom(32)
        with open(root, "x") as f:
            f.write(b64(seed))
        print("public root key:", b64(public(seed)))
    elif len(args) == 3 and args[0] == "key" and args[2] in RANKS and re.fullmatch(r"[A-Za-z0-9_]{1,16}", args[1]):
        out = os.path.join(KEYS, "%s-%s.txt" % (args[1], args[2]))
        with open(out, "w") as f:
            f.write(license_key(unb64(open(root).read()), args[1], args[2], int(time.time())))
        print("license key written to", out)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    tool(sys.argv[1:]) if len(sys.argv) > 1 else main()
