"""Runtime (SRG) names of a Minecraft class's members, with their readable (MCP) names, for code that has to use
reflection (the test mod): python tools/srgname.py net.minecraft.client.settings.GameSettings gammaSetting ...
Reads build/srg-1.8.9.srg and build/mcp/*.csv, which tools/build.ps1 makes."""
import csv
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
names = {}
for kind in ("methods", "fields"):
    with open(os.path.join(ROOT, "build", "mcp", kind + ".csv"), newline="") as f:
        for row in csv.DictReader(f):
            names[row["searge"]] = row["name"]

owner = sys.argv[1].replace(".", "/")
wanted = set(sys.argv[2:])
with open(os.path.join(ROOT, "build", "srg-1.8.9.srg")) as f:
    for line in f:
        p = line.split()
        target, desc = (p[2], "") if p[0] == "FD:" else (p[3], p[4]) if p[0] == "MD:" else (None, None)
        if target is None or target.rsplit("/", 1)[0] != owner:
            continue
        srg = target.rsplit("/", 1)[1]
        mcp = names.get(srg, srg)
        if not wanted or mcp in wanted:
            print(mcp.ljust(32), srg, desc)
