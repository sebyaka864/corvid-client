"""Draws the mod menu's icons, white on clear, into one picture: python tools/icons.py

Each icon is a few strokes on a 24x24 grid. Icons.java holds the order (ORDER), so the names live in one place.
"""
import math
import os
import re
import sys

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
CELL, COLUMNS, FINE, PAD = 128, 10, 4, 10
CROW = "79 19 70 12 62 12 55 18 48 24 36 30 28 40 22 54 17 64 2 92 11 86 6 99 17 89 19 98 27 86 38 80 56 80 70 70 77 58 74 52 81 48 80 42 84 38 97 36 95 25"
EYE = "A 12 17 11.18 206.6 333.4;A 12 7 11.18 26.6 153.4;C 12 12 3"
CHAT = "R 3 4 21 17 3;F 7 16 7 22 13 16.5;"

# L line, P closed line, F filled shape, C ring, D disc, R box, B filled box, A arc, K slice, S sparkle, Y rays, H heart, X cut,
# Q filled between two bends, M filled round shape.
ICONS = {
    "fps": "A 12 15 9.5 180 360;L 12 15 16.5 9;D 12 15 1.8;L 3 20 21 20",
    "cps": "R 6 2 18 22 6;L 12 2 12 10;L 6 10 18 10;K 12 8 6 180 270;F 6 8 12 8 12 10 6 10",
    "keystrokes": "B 8.7 4 15.3 10.6 1.5;B 1.4 12.4 8 19 1.5;B 8.7 12.4 15.3 19 1.5;B 16 12.4 22.6 19 1.5",
    "armor": "P 8 3 3 6 5 11 7 10 7 20 17 20 17 10 19 11 21 6 16 3 14 6 10 6",
    "potions": "L 8.5 3 15.5 3;P 10 3 10 9 5 17 7 21 17 21 19 17 14 9 14 3;F 7 15 17 15 18.5 17.5 16.5 20.5 7.5 20.5 5.5 17.5",
    "shinypots": "L 6 3 12 3;L 7.5 3 7.5 9;L 10.5 3 10.5 9;C 9 15 6;S 18.5 6.5 5;S 19.5 17 3",
    "coords": "A 12 10 7 150 390;L 5.94 13.5 12 22 18.06 13.5;C 12 10 2.3",
    "ping": "B 3 15 6 21 1;B 8 11 11 21 1;B 13 7 16 21 1;B 18 3 21 21 1",
    "clock": "C 12 12 9;L 12 6.5 12 12 16 14",
    "server": "R 3 4 21 10.5 2;R 3 13.5 21 20 2;D 7 7.2 1.2;D 7 16.8 1.2;L 12 7.2 17 7.2;L 12 16.8 17 16.8",
    "combo": "L 3 9 9.5 17.5;L 9.5 9 3 17.5;L 13.5 9 14.5 7 17 6 19.7 7.5 19.7 10 13.5 17.5 20.5 17.5",
    "reach": "L 3 12 21 12;L 7 8 3 12 7 16;L 17 8 21 12 17 16;L 12 9 12 15",
    "speed": "L 4 5 11 12 4 19;L 12.5 5 19.5 12 12.5 19",
    "memory": "R 6 6 18 18 2;B 10 10 14 14 .5;L 9 2 9 6;L 15 2 15 6;L 9 18 9 22;L 15 18 15 22;L 2 9 6 9;L 2 15 6 15;L 18 9 22 9;L 18 15 22 15",
    "items": "R 3 4 21 20 2;L 3 11 21 11;B 9.5 8.5 14.5 14.5 1",
    "compass": "C 12 12 9.5;F 17 7 13.8 13.8 7 17 10.2 10.2",
    "inventory": "R 3 3 21 21 2;L 9 3 9 21;L 15 3 15 21;L 3 9 21 9;L 3 15 21 15",
    "saturation": "M 7.6 16.4 7.4 11.5 10 6 15 2.8 19.6 4.4 21.2 9 18 14 12.5 16.6;L 8.4 15.6 5 19;D 3.9 18 1.9;D 6 20.1 1.9",
    "session": "L 5 3 19 3;L 5 21 19 21;P 7 3 17 3 17 7 12 12 7 7;P 12 12 17 17 17 21 7 21 7 17;F 9 20 12 16 15 20",
    "stopwatch": "C 12 14 8;L 9.5 2 14.5 2;L 12 2 12 6;L 12 9.5 12 14;L 18.5 6 20 7.5",
    "day": "R 3 5 21 21 2;L 3 10 21 10;L 8 2.5 8 6;L 16 2.5 16 6;B 7 13 11 17 .5",
    "pack": "R 3 4 21 20 2;D 8.5 9 1.8;L 4 18 10 12.5 14 16 16.5 13.5 20 17",
    "players": "C 9 8 3.7;A 9 20.5 6.8 180 360;A 15.5 8 3.7 -75 75;A 15 20.5 6.8 300 360",
    "customtext": "L 4 8 4 4 20 4 20 8;L 12 4 12 20;L 8.5 20 15.5 20",
    "cooldowns": "C 12 12 9.5;K 12 12 9 -90 60",
    "pickups": "L 12 3 12 14;L 7 9.5 12 14.5 17 9.5;L 3 15 3 20.5 21 20.5 21 15",
    "mousestrokes": "R 8.5 6.5 15.5 17.5 3.5;L 12 7 12 10.5;F 12 1 14.5 4 9.5 4;F 12 23 14.5 20 9.5 20;F 1.5 12 5 9.5 5 14.5;F 22.5 12 19 9.5 19 14.5",
    "togglesprint": "D 15.5 3.8 2.3;L 6 10 8.5 7.5 13 8 15.5 11.5 19.5 11.5;L 13 8 10 14 14 17 13 22;L 9.5 15 8 18.5 3 18.5",
    "oldanimations": "P 21 3 20 7.5 11 16.5 7.5 13 16.5 4;L 5 12 12 19;L 8 16 3.5 20.5",
    "zoom": "C 10 10 7;L 15.2 15.2 21 21;L 7 10 13 10;L 10 7 10 13",
    "staticfov": EYE,
    "crosshair": "C 12 12 7;L 12 1.5 12 8;L 12 16 12 22.5;L 1.5 12 8 12;L 16 12 22.5 12",
    "outline": "P 3 7.5 12 2.5 21 7.5 21 16.5 12 21.5 3 16.5;L 3 7.5 12 12.5 21 7.5;L 12 12.5 12 21.5",
    "particles": "S 9 10 7.5;S 18 18 4.5;D 18.5 6 1.6;D 5 20 1.4",
    "hitcolor": "A 12 14.5 6.8 -30 210;L 17.89 11.1 12 2 6.11 11.1;F 12 7 15.5 13 16 15.5 14.5 18 12 19",
    "hitboxes": "L 3 8 3 3 8 3;L 16 3 21 3 21 8;L 21 16 21 21 16 21;L 8 21 3 21 3 16;D 12 8.5 2.6;K 12 18 5 180 360",
    "hitsounds": "F 2.5 9 7 9 12.5 4 12.5 20 7 15 2.5 15;A 12.5 12 4.6 -45 45;A 12.5 12 8.8 -48 48",
    "killeffects": "A 12 10 8 140 400;L 5.87 15.14 8 17 8 21 16 21 16 17 18.13 15.14;D 9 11 1.9;D 15 11 1.9;L 12 18 12 21",
    "perspective": "R 2 6 15 18 2;P 15 11 22 7 22 17 15 13",
    "chunkborders": "P 12 2.5 22 8 12 13.5 2 8;L 2 12.5 12 18 22 12.5;L 2 17 12 22.5 22 17",
    "glintcolour": "S 10 13.5 9;S 19.5 5 4;S 20 19.5 3",
    "itemsize": "L 14 3 21 3 21 10;L 21 3 14 10;L 10 21 3 21 3 14;L 3 21 10 14",
    "itemphysics": "P 9.5 3 18.5 6 15.5 15 6.5 12;L 3 20.5 21 20.5;L 3 5 3 9;L 21 11 21 15",
    "nametags": "P 3 3 12 3 21.5 12.5 12.5 21.5 3 12;D 7.8 7.8 1.7",
    "ownnametag": "R 3 2.5 21 8 1.5;C 12 13.5 2.5;A 12 22.5 5.5 195 345",
    "skinlayers": "R 3 3 21 21 2;F 3 3 21 3 21 8 17 8 17 6.5 7 6.5 7 8 3 8;B 6.5 11 9.5 14 .3;B 14.5 11 17.5 14 .3;L 9.5 17.5 14.5 17.5",
    "fog": "L 8 4 19 4;L 3 8 16 8;L 7 12 21 12;L 3 16 15 16;L 9 20 18 20",
    "scoreboard": "R 4 2.5 20 21.5 2;L 8 7.5 12 7.5;L 8 12 12 12;L 8 16.5 12 16.5;D 16 7.5 1.2;D 16 12 1.2;D 16 16.5 1.2",
    "tablist": "L 9 6 21 6;L 9 12 21 12;L 9 18 21 18;D 4.5 6 1.8;D 4.5 12 1.8;D 4.5 18 1.8",
    "corvidusers": "crow",
    "bossbar": "R 2 15 22 20 2;L 5 17.5 13 17.5;P 6 11 4.5 4 9 7 12 2.5 15 7 19.5 4 18 11",
    "debugmenu": "L 10 5 4 5 4 19;L 4 12 8.5 12;L 14 5 20.5 5 16.5 11;A 16.3 15 4 -80 150",
    "menublur": "R 3 4 21 20 2;L 3 8 21 8;D 7.5 12 1.2;D 12 12 1.2;D 16.5 12 1.2;D 7.5 16 1.2;D 12 16 1.2;D 16.5 16 1.2",
    "backgroundblur": "R 3 3 15 15 2;X 9 7.5 21 7.5;X 7.5 9 7.5 21;B 9 9 21.5 21.5 2",
    "motionblur": "C 15.5 12 6;L 3 7.5 8 7.5;L 1.5 12 6.5 12;L 3 16.5 8 16.5",
    "fullbright": "D 12 12 4.5;Y 12 12 7.5 10.5 8",
    "dynamiclights": "L 12 14 12 22;L 9 13 15 13;F 12 2 16 7 14.5 11 9.5 11 8 7;L 4 3.5 5.5 5;L 20 3.5 18.5 5;L 3 9 4.5 9;L 21 9 19.5 9",
    "cleanscreen": "R 2 3 22 16.5 2;L 12 16.5 12 21;L 8 21 16 21;S 12 9.75 4.8",
    "damagetint": "H 12 11.5 .58",
    "tnttimer": "D 10 14.5 7.5;L 15 9 17.5 6.5;S 20 4 4",
    "time": "C 12 12 9.5;K 12 12 9 90 270",
    "chat": CHAT + "D 7.8 10.5 1.3;D 12 10.5 1.3;D 16.2 10.5 1.3",
    "autogg": "A 6.5 12 4.7 50 320;L 7.5 12.3 11 12.3 11 16;A 17 12 4.7 50 320;L 18 12.3 21.5 12.3 21.5 16",
    "autotext": CHAT + "L 7 8.5 17 8.5;L 7 12.5 13 12.5",
    "friends": "C 9 8 4;A 9 21 7 180 360;H 19 7 .24",
    "sharecoords": "D 18 5 2.8;D 6 12 2.8;D 18 19 2.8;L 6 12 18 5;L 6 12 18 19",
    "nickhider": EYE + ";X 5 1.5 22 19.5;L 4 3 20 21",
    "invites": "R 2 5 22 19 2;L 3 7 12 13.5 21 7",
    "soundfilter": "F 2 9 6.5 9 12 4 12 20 6.5 15 2 15;L 16 9 22 15;L 22 9 16 15",
    "reconnect": "A 12 12 8.5 20 285;F 20 5.5 12.5 8.5 14.5 .5",
    "durabilitywarn": "P 12 3 22 20.5 2 20.5;L 12 9.5 12 14;D 12 17.2 1.2",
    "durability": "F 21 1.5 21 5 11.5 14.5 8 11 17.5 1.5;L 6.2 9.8 12.7 16.3;L 9 13.5 4.8 17.7;B 3 20 13 22.6 1.3;B 15 20 21 22.6 1.3",
    "foodtooltip": "M 12 8 15.2 6.6 19 7.6 20.8 11.4 19.6 16.6 16.4 21 14 21.4 12 20.8 10 21.4 7.6 21 4.4 16.6 3.2 11.4 5 7.6 8.8 6.6;L 12 7.5 12 4.5;Q 12.6 5.2 13 1.6 18 1.4 17.4 5.4",
    "backgroundfps": "R 2 4 22 20 2;L 9.7 9 9.7 15;L 14.3 9 14.3 15",
    "waypoints": "L 5 2 5 22;F 5 3 20 3 16 8 20 13 5 13",
    "+All": "B 3 3 10.8 10.8 2;B 13.2 3 21 10.8 2;B 3 13.2 10.8 21 2;B 13.2 13.2 21 21 2",
    "+HUD": "R 2 3.5 22 17.5 2;L 8 21 16 21;B 5.5 7 11 10.5 .8",
    "+PvP": "L 3.5 3.5 17 17;L 20.5 3.5 7 17;L 14 20 20 14;L 10 20 4 14;L 17 17 20.5 20.5;L 7 17 3.5 20.5",
    "+Visual": EYE,
    "+Chat": CHAT + "D 7.8 10.5 1.3;D 12 10.5 1.3;D 16.2 10.5 1.3",
    "+Utility": "R 2 8 22 20 2;L 8 8 8 4 16 4 16 8;L 2 13.5 22 13.5;L 12 12 12 15.5",
    "+settings": "C 12 12 6;Y 12 12 7.5 10 8;D 12 12 2",
    "+disable": "A 12 13 8.5 -55 235;L 12 2.5 12 12",
    "+save": "P 3 3 17 3 21 7 21 21 3 21;L 8 3.5 8 8 15 8 15 3.5;R 7 13 17 21 .5",
    "+folder": "P 2.5 4.5 9 4.5 11.5 7.5 21.5 7.5 21.5 20 2.5 20",
    "+reset": "A 12 12 9 -153 150;L 3 2.5 3.8 8 9.3 7.6;D 12 12 2.2",
    "+undo": "L 9 14.5 4 9.5 9 4.5;L 4 9.5 14.5 9.5;A 14.5 15 5.5 -90 90;L 14.5 20.5 10 20.5",
    "+yes": "D 12 12 11;X 7 12.6 10.6 16.2 17 8.6",
    "+no": "D 12 12 11;X 8.2 8.2 15.8 15.8;X 15.8 8.2 8.2 15.8",
    "+bukkit": "D 12 12 11;X 7 8.5 17 8.5;X 7.6 9 9 16.8 15 16.8 16.4 9",
    "+vanilla": "D 12 12 11;X 7.6 7.8 12 16.8 16.4 7.8",
    "+unknown": "D 12 12 11;X 8.7 9.2 9.5 7.4 11 6.5 13 6.5 14.6 7.5 15.2 9.2 14.4 10.9 12 12.4 12 13.4;X 12 17.9",
    "+blocked": "C 12 12 10;L 5 5 19 19",
    "+cross": "L 5 6.4 17.6 19;L 6.4 5 19 17.6;L 19 6.4 6.4 19;L 17.6 5 5 17.6",
    "+join": "F 7.5 4.5 19.5 12 7.5 19.5;L 7.5 4.5 19.5 12 7.5 19.5 7.5 4.5",
    "+up": "F 4.5 16.5 12 7 19.5 16.5;L 4.5 16.5 12 7 19.5 16.5 4.5 16.5",
    "+down": "F 4.5 7.5 12 17 19.5 7.5;L 4.5 7.5 12 17 19.5 7.5 4.5 7.5",
    "+helmet": "K 12 12 9 180 360;F 3 11.5 21 11.5 21 20 16 20 16 14.5 8 14.5 8 20 3 20",
    "+chestplate": "F 7.5 3 9 5.5 15 5.5 16.5 3 22.5 6.5 20.5 12 17.8 11 17.8 21 6.2 21 6.2 11 3.5 12 1.5 6.5",
    "+leggings": "F 5 3 19 3 20 21.5 14.2 21.5 12.6 10.5 11.4 10.5 9.8 21.5 4 21.5",
    "+boots": "F 4 4 10 4 10 20 1.5 20 1.5 15.5 4 14.5;F 14 4 20 4 20 14.5 22.5 15.5 22.5 20 14 20",
}


def draw(spec):
    size = CELL * FINE
    img = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(img)
    k, o = (CELL - 2 * PAD) * FINE / 24, PAD * FINE

    def p(x, y):
        return o + x * k, o + y * k

    def dot(x, y, r, ink=255):
        a, b = p(x, y)
        d.ellipse((a - r * k, b - r * k, a + r * k, b + r * k), fill=ink)

    def line(points, width=2.0, ink=255):
        for a, b in zip(points, points[1:]):
            d.line((p(*a), p(*b)), fill=ink, width=round(width * k))
        for a in points:
            dot(a[0], a[1], width / 2, ink)

    def arc(cx, cy, r, a, b):
        n = max(8, int(abs(b - a) / 3))
        return [(cx + r * math.cos(math.radians(a + (b - a) * i / n)), cy + r * math.sin(math.radians(a + (b - a) * i / n))) for i in range(n + 1)]

    def box(x0, y0, x1, y1, r):
        return arc(x1 - r, y0 + r, r, -90, 0) + arc(x1 - r, y1 - r, r, 0, 90) + arc(x0 + r, y1 - r, r, 90, 180) + arc(x0 + r, y0 + r, r, 180, 270)

    def fill(points):
        d.polygon([p(*q) for q in points], fill=255)

    if spec == "crow":
        v = [float(n) * .22 + 1 for n in CROW.split()]
        fill(list(zip(v[::2], v[1::2])))
        line([(12, 18), (11.5, 21.7), (13.5, 22.2)], 1.1)
        line([(14.3, 17.5), (14.6, 21.4), (16.4, 22)], 1.1)
        dot(16.5, 5.8, .8, 0)
        spec = ""
    for command in filter(None, spec.split(";")):
        op, *n = command.split()
        n = [float(v) for v in n]
        pairs = list(zip(n[::2], n[1::2]))
        if op == "L":
            line(pairs)
        elif op == "X":
            line(pairs, 3.2, 0)
        elif op == "P":
            line(pairs + pairs[:1])
        elif op == "F":
            fill(pairs)
        elif op == "C":
            line(arc(*n, 0, 360))
        elif op == "D":
            dot(*n)
        elif op == "A":
            line(arc(*n))
        elif op == "K":
            fill([(n[0], n[1])] + arc(*n))
        elif op == "R":
            q = box(*n)
            line(q + q[:1])
        elif op == "B":
            fill(box(*n))
        elif op == "Q":
            # From n[0:2] to n[4:6] along one bend, back along another; each bend is given by its control point.
            def bend(c, d, e):
                return [tuple((1 - i / 30) ** 2 * u + 2 * i / 30 * (1 - i / 30) * v + (i / 30) ** 2 * w for u, v, w in zip(c, d, e)) for i in range(31)]
            fill(bend(n[0:2], n[2:4], n[4:6]) + bend(n[4:6], n[6:8], n[0:2]))
        elif op == "M":
            # A round shape through the points (Catmull-Rom).
            q = list(zip(n[::2], n[1::2]))
            fill([tuple(.5 * (2 * b + (c - a) * s + (2 * a - 5 * b + 4 * c - e) * s ** 2 + (3 * b - a - 3 * c + e) * s ** 3) for a, b, c, e in zip(q[i - 1], q[i], q[(i + 1) % len(q)], q[(i + 2) % len(q)]))
                  for i in range(len(q)) for s in (j / 12 for j in range(12))])
        elif op == "S":
            fill([(n[0] + r * math.cos(math.radians(a)), n[1] + r * math.sin(math.radians(a)))
                  for a, r in ((i * 45, n[2] * (1 if i % 2 == 0 else .32)) for i in range(8))])
        elif op == "Y":
            for i in range(int(n[4])):
                a = 2 * math.pi * i / n[4]
                line([(n[0] + r * math.cos(a), n[1] + r * math.sin(a)) for r in n[2:4]])
        elif op == "H":
            t = [math.radians(i * 6) for i in range(60)]
            fill([(n[0] + n[2] * 16 * math.sin(a) ** 3, n[1] - n[2] * (13 * math.cos(a) - 5 * math.cos(2 * a) - 2 * math.cos(3 * a) - math.cos(4 * a)))
                  for a in t])
        else:
            sys.exit("unknown stroke " + command)
    return img.resize((CELL, CELL), Image.LANCZOS)


def main():
    java = open(os.path.join(ROOT, "mod/src/corvid/gui/Icons.java"), encoding="utf-8").read()
    order = " ".join(re.findall(r'"([^"]*)"', re.search(r"ORDER = Arrays\.asList\(\((.*?)\)\.split", java, re.S).group(1))).split()
    assert sorted(order) == sorted(ICONS), "Icons.ORDER and ICONS differ: %s" % (set(order) ^ set(ICONS))
    rows = -(-len(order) // COLUMNS)
    sheet = Image.new("RGBA", (COLUMNS * CELL, rows * CELL), (255, 255, 255, 0))
    for i, name in enumerate(order):
        icon = Image.new("RGBA", (CELL, CELL), (255, 255, 255, 0))
        icon.putalpha(draw(ICONS[name]))
        sheet.paste(icon, (i % COLUMNS * CELL, i // COLUMNS * CELL))
    sheet.save(os.path.join(ROOT, "mod/resources/assets/corvid/textures/gui/icons.png"), optimize=True)
    print(len(order), "icons")


if __name__ == "__main__":
    main()
