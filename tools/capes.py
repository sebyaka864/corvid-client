"""Keeps the capes shared on ntfy (corvid-capes-v1) for good: run by .github/workflows/market.yml in a checkout of the
market branch. A post is kept only if Mojang signed the account's key pair (its player certificate) and that key signed
the post, so a cape can only be put on your own account. capes/<uuid>.png holds each cape and capes/index.json maps
each UUID to its file's SHA-256; Corvid reads both. Pure Python: RSA PKCS#1 v1.5 checked by hand, no packages."""
import base64, calendar, hashlib, json, os, re, struct, sys, urllib.request

TOPIC = "https://ntfy.sh/corvid-capes-v1/json?poll=1&since=13h"
KEYS = "https://api.minecraftservices.com/publickeys"
MAX_BYTES = 64 * 1024
SHA1_PREFIX = bytes.fromhex("3021300906052b0e03021a05000414")
SHA256_PREFIX = bytes.fromhex("3031300d060960864801650304020105000420")


def der(data, i):
    """One DER element at i: (tag, start of its content, end of its content)."""
    tag, length = data[i], data[i + 1]
    i += 2
    if length & 0x80:
        n = length & 0x7F
        length = int.from_bytes(data[i:i + n], "big")
        i += n
    return tag, i, i + length


def rsa_public(spki):
    """n and e from an X.509 SubjectPublicKeyInfo (what Java's PublicKey.getEncoded gives)."""
    _, s, _ = der(spki, 0)
    _, a, a_end = der(spki, s)
    tag, b, b_end = der(spki, a_end)
    if tag != 0x03:
        raise ValueError("no key bits")
    key = spki[b + 1:b_end]
    _, k, _ = der(key, 0)
    _, n0, n1 = der(key, k)
    _, e0, e1 = der(key, n1)
    return int.from_bytes(key[n0:n1], "big"), int.from_bytes(key[e0:e1], "big")


def verify(spki, signature, data, prefix, algorithm):
    n, e = rsa_public(spki)
    size = (n.bit_length() + 7) // 8
    if len(signature) != size:
        return False
    em = pow(int.from_bytes(signature, "big"), e, n).to_bytes(size, "big")
    digest = prefix + hashlib.new(algorithm, data).digest()
    return em == b"\x00\x01" + b"\xff" * (size - len(digest) - 3) + b"\x00" + digest


def millis(iso):
    """Java's Instant.parse(...).toEpochMilli() for Mojang's expiresAt."""
    m = re.fullmatch(r"(\d{4})-(\d\d)-(\d\d)T(\d\d):(\d\d):(\d\d)(?:\.(\d+))?Z", iso)
    if not m:
        raise ValueError("expiresAt")
    seconds = calendar.timegm(tuple(int(x) for x in m.groups()[:6]))
    return seconds * 1000 + int((m.group(7) or "0")[:3].ljust(3, "0"))


def signed_text(uuid, when, sha):
    return "corvid-cape-v1\n%s\n%d\n%s" % (uuid, when, sha)


def check(meta, posted, mojang_keys):
    """The post's UUID and SHA-256 ("remove" to take the cape away) when both signatures hold, else None."""
    uuid, when, sha = meta.get("uuid"), meta.get("time"), meta.get("sha")
    if not isinstance(uuid, str) or not re.fullmatch(r"[0-9a-f]{32}", uuid) or not isinstance(when, int):
        return None
    if not isinstance(sha, str) or not (sha == "remove" or re.fullmatch(r"[0-9a-f]{64}", sha)) or abs(when - posted) > 600:
        return None
    key = base64.b64decode(meta["key"])
    expires = millis(meta["expires"])
    if when * 1000 > expires:
        return None
    certified = bytes.fromhex(uuid) + struct.pack(">q", expires) + key
    mojang = base64.b64decode(meta["mojang"])
    if not any(verify(k, mojang, certified, SHA1_PREFIX, "sha1") for k in mojang_keys):
        return None
    if not verify(key, base64.b64decode(meta["sig"]), signed_text(uuid, when, sha).encode(), SHA256_PREFIX, "sha256"):
        return None
    return uuid, sha


def png_size(data):
    if data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR":
        return None
    return struct.unpack(">II", data[16:24])


def fetch(url, limit=None):
    req = urllib.request.Request(url, headers={"User-Agent": "Corvid market"})
    data = urllib.request.urlopen(req, timeout=30).read(limit + 1 if limit else -1)
    if limit and len(data) > limit:
        raise ValueError("too big")
    return data


def main():
    keys = [base64.b64decode(k["publicKey"]) for k in json.loads(fetch(KEYS))["playerCertificateKeys"]]
    os.makedirs("capes", exist_ok=True)
    path = "capes/index.json"
    index = json.load(open(path)) if os.path.exists(path) else {}
    kept = changed = 0
    for line in fetch(TOPIC).decode("utf-8").splitlines():
        try:
            message = json.loads(line)
            if message.get("event") != "message":
                continue
            got = check(json.loads(message.get("message", "")), int(message["time"]), keys)
            if got is None:
                continue
            uuid, sha = got
            when = json.loads(message["message"])["time"]
            if index.get(uuid, {}).get("time", 0) >= when:
                continue
            if sha == "remove":
                index.pop(uuid, None)
                if os.path.exists("capes/%s.png" % uuid):
                    os.remove("capes/%s.png" % uuid)
                changed += 1
                continue
            data = fetch(message["attachment"]["url"], MAX_BYTES)
            size = png_size(data)
            if hashlib.sha256(data).hexdigest() != sha or size is None or size[0] != 2 * size[1] or not 64 <= size[0] <= 1024:
                continue
            with open("capes/%s.png" % uuid, "wb") as f:
                f.write(data)
            index[uuid] = {"sha": sha, "time": when}
            kept += 1
        except Exception as e:
            print("skipped a post:", e)
    with open(path, "w") as f:
        json.dump(index, f, indent=1, sort_keys=True)
    print("capes kept", kept, "removed", changed, "total", len(index))


if __name__ == "__main__":
    sys.exit(main())
