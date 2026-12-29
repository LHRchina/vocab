#!/usr/bin/env python3
"""Tiny SVG drawing kit for the PicWords illustrations.

Every illustration is a 400x400 flat-style scene. A scene is a function returning an SVG fragment
(no <svg> root); build.py wraps and writes it. Dependency-free on purpose: `python3 tools/art/build.py`.
"""
from math import atan2, cos, degrees, pi, radians, sin

W = H = 400

# ---- palette ---------------------------------------------------------------
INK = "#2B344B"
INK_SOFT = "#4B5570"
BLUE = "#4A90E2"
BLUE_D = "#2F6FC4"
SKY = "#D6E9FB"
TEAL = "#2CB1A6"
TEAL_D = "#1E8C84"
MINT = "#D4F1EA"
GREEN = "#5CBE6E"
GREEN_D = "#3E9E52"
MOSS = "#DDF2DC"
RED = "#F0656F"
RED_D = "#D34B55"
ROSE = "#FDE1E3"
ORANGE = "#F79647"
ORANGE_D = "#DB7427"
PEACH = "#FDE7D3"
YELLOW = "#FFD166"
YELLOW_D = "#EFB03A"
CREAM = "#FFF3CF"
PURPLE = "#8E7CF3"
PURPLE_D = "#6D5AD8"
LILAC = "#E9E3FD"
PINK = "#F286A8"
PINK_D = "#DC6690"
BLUSH = "#FCE3EC"
BROWN = "#B07A50"
BROWN_D = "#7F5234"
SAND = "#F2E3CB"
GRAY = "#AEB7C6"
GRAY_D = "#7D889C"
GRAY_L = "#E8ECF2"
WHITE = "#FFFFFF"
SKIN = "#F6C9A4"
SKIN_D = "#DCA47A"
SKIN_2 = "#C68B59"
SKIN_3 = "#8D5A3B"
HAIR = "#3A2A22"
HAIR_2 = "#6B4632"
HAIR_3 = "#D9A441"
GOLD = "#FFC94D"
GOLD_D = "#E8A62B"
ICE = "#EAF8FD"
ICE_D = "#B5E0F3"


# ---- primitives ------------------------------------------------------------
def num(v):
    if isinstance(v, float):
        s = f"{v:.2f}".rstrip("0").rstrip(".")
        return "0" if s == "-0" else s
    return str(v)


def _attrs(kw):
    out = []
    for key, val in kw.items():
        if val is None or key.startswith("_"):
            continue
        name = {"sw": "stroke-width", "opacity": "opacity"}.get(key) or key.lstrip("_").replace("_", "-")
        out.append(f' {name}="{val}"')
    return "".join(out)


def rect(x, y, w, h, fill, rx=0, **kw):
    r = f' rx="{num(rx)}"' if rx else ""
    return f'<rect x="{num(x)}" y="{num(y)}" width="{num(w)}" height="{num(h)}" fill="{fill}"{r}{_attrs(kw)}/>'


def circ(cx, cy, r, fill, **kw):
    return f'<circle cx="{num(cx)}" cy="{num(cy)}" r="{num(r)}" fill="{fill}"{_attrs(kw)}/>'


def ell(cx, cy, rx, ry, fill, **kw):
    return f'<ellipse cx="{num(cx)}" cy="{num(cy)}" rx="{num(rx)}" ry="{num(ry)}" fill="{fill}"{_attrs(kw)}/>'


def line(x1, y1, x2, y2, stroke, sw=6, **kw):
    kw.setdefault("stroke_linecap", "round")
    return (f'<line x1="{num(x1)}" y1="{num(y1)}" x2="{num(x2)}" y2="{num(y2)}" '
            f'stroke="{stroke}" stroke-width="{num(sw)}"{_attrs(kw)}/>')


def _stroke_attrs(stroke, sw, kw, cap=True):
    if not stroke:
        return ""
    if cap:
        kw.setdefault("stroke_linecap", "round")
    kw.setdefault("stroke_linejoin", "round")
    return f' stroke="{stroke}" stroke-width="{num(sw)}"'


def path(d, fill="none", stroke=None, sw=0, **kw):
    return f'<path d="{d}" fill="{fill}"{_stroke_attrs(stroke, sw, kw)}{_attrs(kw)}/>'


def poly(pts, fill, stroke=None, sw=0, **kw):
    p = " ".join(f"{num(x)},{num(y)}" for x, y in pts)
    return f'<polygon points="{p}" fill="{fill}"{_stroke_attrs(stroke, sw, kw, cap=False)}{_attrs(kw)}/>'


def g(content, transform=None, **kw):
    t = f' transform="{transform}"' if transform else ""
    return f"<g{t}{_attrs(kw)}>{content}</g>"


def spark(cx, cy, r, fill, inner=0.28):
    """Four-point sparkle."""
    pts = []
    for i in range(8):
        a = radians(-90 + i * 45)
        rr = r if i % 2 == 0 else r * inner
        pts.append((cx + rr * cos(a), cy + rr * sin(a)))
    return poly(pts, fill)


def star(cx, cy, r, fill, inner=0.45, rot=-90):
    pts = []
    for i in range(10):
        a = radians(rot + i * 36)
        rr = r if i % 2 == 0 else r * inner
        pts.append((cx + rr * cos(a), cy + rr * sin(a)))
    return poly(pts, fill)


def arrow_head(x, y, angle, size, fill):
    """Triangle whose tip is at (x, y); angle in screen degrees (0 = pointing right)."""
    a = radians(angle)
    p1 = (x - size * cos(a - 0.5), y - size * sin(a - 0.5))
    p2 = (x - size * cos(a + 0.5), y - size * sin(a + 0.5))
    return poly([(x, y), p1, p2], fill)


def arrow(x1, y1, x2, y2, fill, sw=14, head=26, **kw):
    a = atan2(y2 - y1, x2 - x1)
    bx, by = x2 - head * 0.7 * cos(a), y2 - head * 0.7 * sin(a)
    return line(x1, y1, bx, by, fill, sw, **kw) + arrow_head(x2, y2, degrees(a), head, fill)


def pt(cx, cy, r, deg):
    a = radians(deg)
    return cx + r * cos(a), cy - r * sin(a)


def arc_path(cx, cy, r, a0, a1):
    """Arc from angle a0 to a1 (math degrees, counter-clockwise positive) as an SVG path 'd'."""
    x0, y0 = pt(cx, cy, r, a0)
    x1, y1 = pt(cx, cy, r, a1)
    large = 1 if abs(a1 - a0) > 180 else 0
    sweep = 0 if a1 > a0 else 1  # screen y is down: CCW on screen needs sweep=0
    return f"M{num(x0)},{num(y0)} A{num(r)},{num(r)} 0 {large} {sweep} {num(x1)},{num(y1)}"


def arc_arrow(cx, cy, r, a0, a1, fill, sw=14, head=26, **kw):
    d = arc_path(cx, cy, r, a0, a1)
    end = pt(cx, cy, r, a1)
    tangent = a1 + 90 if a1 > a0 else a1 - 90  # math direction of travel
    return path(d, stroke=fill, sw=sw, **kw) + arrow_head(end[0], end[1], -tangent, head, fill)


def rays(cx, cy, r0, r1, n=8, color=ORANGE, sw=7, start=-90, span=360):
    out = []
    for i in range(n):
        a = start + span * i / (n if span == 360 else n - 1)
        x0, y0 = pt(cx, cy, r0, a)
        x1, y1 = pt(cx, cy, r1, a)
        out.append(line(x0, y0, x1, y1, color, sw))
    return "".join(out)


# ---- scene furniture -------------------------------------------------------
def bg(sky, halo=WHITE, ground=True):
    """Pastel sky, a soft halo behind the subject and a light ground ellipse."""
    out = rect(0, 0, W, H, sky) + circ(200, 196, 150, halo, opacity=0.5)
    if ground:
        out += ell(200, 318, 140, 22, halo, opacity=0.75)
    return out


def shadow(cx=200, cy=318, rx=100, ry=12):
    return ell(cx, cy, rx, ry, INK, opacity=0.10)


def confetti(colors=(RED, YELLOW, TEAL, BLUE, ORANGE, PURPLE), seed=(3, 7, 1, 5, 9, 2, 4, 8), n=12):
    """A deterministic scatter of small dots and sparkles around the frame (avoids the centre)."""
    out = []
    for i in range(n):
        k = seed[i % len(seed)]
        x = 34 + ((i * 97 + k * 31) % 332)
        y = 34 + ((i * 61 + k * 53) % 332)
        if 95 < x < 305 and 95 < y < 305:
            y = 345 - (i % 3) * 14 if y > 200 else 40 + (i % 3) * 14
        c = colors[i % len(colors)]
        out.append(spark(x, y, 7 if i % 3 == 0 else 4.5, c) if i % 2 else circ(x, y, 4.5, c, opacity=0.9))
    return "".join(out)


def bubble(x, y, w, h, fill=WHITE, tail="bl", dots=0, dot_color=GRAY_D, **kw):
    """Speech bubble; tail on the bottom-left ('bl') or bottom-right ('br')."""
    if tail == "bl":
        tri = [(x + w * 0.22, y + h - 4), (x + w * 0.08, y + h + 24), (x + w * 0.42, y + h - 4)]
    else:
        tri = [(x + w * 0.78, y + h - 4), (x + w * 0.92, y + h + 24), (x + w * 0.58, y + h - 4)]
    out = poly(tri, fill) + rect(x, y, w, h, fill, rx=min(h, w) * 0.35, **kw)
    if dots:
        gap = w / (dots + 1)
        for i in range(dots):
            out += circ(x + gap * (i + 1), y + h / 2, min(6, gap * 0.28), dot_color)
    return out


def coin(cx, cy, r=22, fill=GOLD, ring=GOLD_D, glyph=True):
    out = circ(cx, cy, r, fill) + circ(cx, cy, r * 0.74, "none", stroke=ring, stroke_width=3)
    if glyph:
        k = r / 22
        d = (f"M{cx + 6*k},{cy - 8*k} C{cx + 3*k},{cy - 14*k} {cx - 9*k},{cy - 12*k} {cx - 8*k},{cy - 4*k} "
             f"C{cx - 7*k},{cy + 3*k} {cx + 9*k},{cy + 1*k} {cx + 8*k},{cy + 9*k} "
             f"C{cx + 7*k},{cy + 16*k} {cx - 6*k},{cy + 15*k} {cx - 8*k},{cy + 9*k}")
        out += path(d, stroke=ring, sw=3.2 * k) + line(cx, cy - 13 * k, cx, cy + 13 * k, ring, 3.2 * k)
    return out


def heart(cx, cy, s=1.0, fill=RED, **kw):
    return path(
        f"M{num(cx)},{num(cy + 58*s)} "
        f"C{num(cx - 80*s)},{num(cy - 2*s)} {num(cx - 100*s)},{num(cy - 52*s)} {num(cx - 70*s)},{num(cy - 92*s)} "
        f"C{num(cx - 40*s)},{num(cy - 132*s)} {num(cx)},{num(cy - 102*s)} {num(cx)},{num(cy - 72*s)} "
        f"C{num(cx)},{num(cy - 102*s)} {num(cx + 40*s)},{num(cy - 132*s)} {num(cx + 70*s)},{num(cy - 92*s)} "
        f"C{num(cx + 100*s)},{num(cy - 52*s)} {num(cx + 80*s)},{num(cy - 2*s)} {num(cx)},{num(cy + 58*s)} Z",
        fill=fill, **kw)


def check(x, y, s=1.0, color=WHITE, sw=16):
    return path(f"M{num(x - 28*s)},{num(y)} L{num(x - 8*s)},{num(y + 22*s)} L{num(x + 32*s)},{num(y - 28*s)}",
                stroke=color, sw=sw * s)


def person(cx, ground, s=1.0, shirt=BLUE, pants=INK, skin=SKIN, hair=HAIR, hair_style="short",
           arm_l=(-30, -60), arm_r=(30, -60), bow=0, flip=False, face=True, shoes=INK, mood="smile"):
    """Front-facing figure with its feet at (cx, ground); ~170*s tall.

    Hands end at arm_l / arm_r in local coordinates (origin between the feet, y up is negative).
    `bow` rotates the whole upper body around the hips, so positive values lean it to the right.
    """
    sx = -s if flip else s
    # legs and shoes
    legs = (line(-12, -58, -16, -6, pants, 16) + line(12, -58, 16, -6, pants, 16)
            + ell(-19, -4, 13, 7, shoes) + ell(19, -4, 13, 7, shoes))
    body = path("M-27,-104 Q-27,-116 -16,-116 L16,-116 Q27,-116 27,-104 L23,-60 Q23,-52 15,-52 L-15,-52 Q-23,-52 -23,-60 Z", fill=shirt)
    arms = (line(-24, -102, arm_l[0], arm_l[1], shirt, 13) + circ(arm_l[0], arm_l[1], 7.5, skin)
            + line(24, -102, arm_r[0], arm_r[1], shirt, 13) + circ(arm_r[0], arm_r[1], 7.5, skin))
    head_parts = [rect(-7, -124, 14, 12, skin)]
    if hair_style == "long":
        head_parts.append(path("M-25,-140 Q-30,-104 -22,-96 L22,-96 Q30,-104 25,-140 Z", fill=hair))
    head_parts.append(circ(0, -140, 23.5, hair))
    head_parts.append(circ(0, -136, 21, skin))
    if hair_style == "bun":
        head_parts.append(circ(0, -166, 9, hair))
    if face:
        mouth = {"smile": path("M-7,-128 Q0,-121 7,-128", stroke=INK, sw=2.6),
                 "frown": path("M-7,-123 Q0,-130 7,-123", stroke=INK, sw=2.6),
                 "flat": line(-7, -126, 7, -126, INK, 2.6),
                 "wow": circ(0, -126, 4.5, INK)}[mood]
        head_parts.append(circ(-8, -138, 2.6, INK) + circ(8, -138, 2.6, INK) + mouth)
    head = "".join(head_parts)
    torso = g(body + arms + head, transform=f"rotate({bow})")
    return g(legs + torso, transform=f"translate({num(cx)},{num(ground)}) scale({num(sx)},{num(s)})")


def avatar(cx, ground, s=1.0, color=BLUE, skin=SKIN, hair=HAIR):
    """Head and shoulders only, feet (invisible) at (cx, ground)."""
    return g(rect(-34, -62, 68, 62, color, rx=26) + rect(-7, -86, 14, 30, skin) + circ(0, -102, 23.5, hair)
             + circ(0, -98, 21, skin) + circ(-8, -100, 2.6, INK) + circ(8, -100, 2.6, INK)
             + path("M-7,-90 Q0,-83 7,-90", stroke=INK, sw=2.6),
             transform=f"translate({num(cx)},{num(ground)}) scale({num(s)})")


def burst(cx, cy, r, fill, inner=0.62, n=12, rot=0):
    """Jagged explosion shape with irregular spikes."""
    pts = []
    wobble = (1.0, 0.84, 0.94, 0.78, 1.0, 0.88)
    for i in range(n * 2):
        a = radians(rot + 180 * i / n)
        rr = r * (wobble[i % len(wobble)] if i % 2 == 0 else inner)
        pts.append((cx + rr * cos(a), cy + rr * sin(a)))
    return poly(pts, fill)


def brain(cx, cy, s=1.0, fill=PINK, fold=PINK_D):
    parts = [
        circ(-42, -26, 40, fill) + circ(4, -40, 44, fill) + circ(46, -18, 36, fill)
        + circ(-50, 18, 34, fill) + circ(0, 22, 42, fill) + circ(46, 20, 32, fill),
        line(0, -78, 0, 60, WHITE, 5),
        path("M-54,-34 q16,-14 30,2 M12,-58 q18,-10 30,6 M22,6 q16,-12 30,2 "
             "M-52,14 q14,-10 26,4 M-20,36 q14,-12 28,0", stroke=fold, sw=5),
    ]
    return g("".join(parts), transform=f"translate({num(cx)},{num(cy)}) scale({num(s)})")


def boat(cx, cy, s=1.0, hull=BROWN, sail=WHITE, rot=0):
    parts = [path("M-86,0 H86 L58,50 H-58 Z", fill=hull), line(0, 0, 0, -124, INK_SOFT, 6),
             poly([(6, -120), (86, -12), (6, -12)], fill=sail), poly([(-6, -102), (-62, -12), (-6, -12)], fill=sail)]
    return g("".join(parts), transform=f"translate({num(cx)},{num(cy)}) rotate({rot}) scale({num(s)})")


def quote(cx, cy, r=20, fill=RED_D, flip=False):
    """Closing quotation mark (a 9 shape) with its head centred at (cx, cy); flipped = opening mark."""
    tail = (f"M{num(r)},0 C{num(r)},{num(1.7*r)} {num(0.1*r)},{num(2.5*r)} {num(-1.0*r)},{num(2.6*r)} "
            f"C{num(0.15*r)},{num(1.8*r)} {num(0.35*r)},{num(1.3*r)} {num(0.25*r)},{num(0.9*r)} Z")
    return g(circ(0, 0, r, fill) + path(tail, fill=fill),
             transform=f"translate({num(cx)},{num(cy)}) scale(1,{-1 if flip else 1})")


def hand(x, y, s=1.0, skin=SKIN, rot=0, sleeve=BLUE):
    """Pointing hand whose fingertip is at (x, y); the index finger points up before `rot`."""
    parts = [
        rect(-30, 40, 60, 54, skin, rx=20),          # palm
        rect(-34, 44, 20, 34, skin, rx=10),          # folded fingers
        rect(-12, 38, 20, 40, skin, rx=10),
        rect(10, 42, 20, 36, skin, rx=10),
        rect(-9, 0, 18, 52, skin, rx=9),             # index finger
        rect(-30, 84, 60, 34, sleeve, rx=6),         # sleeve
        line(-32, 66, -14, 50, skin, 13),            # thumb
    ]
    return g("".join(parts), transform=f"translate({num(x)},{num(y)}) rotate({rot}) scale({num(s)})")


def laptop(x, y, w=130, body=GRAY_D, screen=ICE_D):
    """Laptop seen from the front, base at (x, y) bottom-left."""
    h = w * 0.68
    return (rect(x + w * 0.06, y - h, w * 0.88, h, body, rx=8)
            + rect(x + w * 0.11, y - h + 6, w * 0.78, h - 14, screen, rx=4)
            + rect(x, y - 6, w, 10, body, rx=5))


def phone(x, y, w=100, h=190, body=INK, screen=WHITE):
    return (rect(x, y, w, h, body, rx=20) + rect(x + 7, y + 18, w - 14, h - 36, screen, rx=8)
            + rect(x + w * 0.35, y + 8, w * 0.3, 5, screen, rx=2.5))


def magnifier(cx, cy, r=75, color=PURPLE, glass=WHITE, glass_opacity=0.55, handle=50):
    hx, hy = cx + r * 0.78, cy + r * 0.78
    ex, ey = hx + handle * 0.707, hy + handle * 0.707
    return (circ(cx, cy, r, glass, opacity=glass_opacity)
            + circ(cx, cy, r, "none", stroke=color, sw=14)
            + line(hx, hy, ex, ey, color, 20))


def shield(cx, cy, s=1.0, fill=BLUE):
    return path(
        f"M{num(cx)},{num(cy - 96*s)} L{num(cx + 82*s)},{num(cy - 68*s)} L{num(cx + 82*s)},{num(cy + 10*s)} "
        f"Q{num(cx + 82*s)},{num(cy + 70*s)} {num(cx)},{num(cy + 100*s)} "
        f"Q{num(cx - 82*s)},{num(cy + 70*s)} {num(cx - 82*s)},{num(cy + 10*s)} "
        f"L{num(cx - 82*s)},{num(cy - 68*s)} Z", fill=fill)


def lightbulb(cx, cy, r=70, glass=YELLOW, glow=ORANGE):
    return (circ(cx, cy, r, glass)
            + path(f"M{num(cx - 22)},{num(cy + 14)} Q{num(cx)},{num(cy - 24)} {num(cx + 22)},{num(cy + 14)}",
                   stroke=glow, sw=5)
            + rect(cx - 24, cy + r - 8, 48, 24, GRAY_D, rx=8)
            + line(cx - 24, cy + r, cx + 24, cy + r, INK_SOFT, 3)
            + line(cx - 24, cy + r + 9, cx + 24, cy + r + 9, INK_SOFT, 3)
            + rect(cx - 17, cy + r + 16, 34, 10, GRAY_D, rx=5))


def trophy(cx, cy, s=1.0, gold=GOLD, dark=GOLD_D):
    cup = (path(f"M{num(cx - 70*s)},{num(cy - 80*s)} H{num(cx + 70*s)} V{num(cy - 10*s)} "
                f"Q{num(cx + 70*s)},{num(cy + 50*s)} {num(cx)},{num(cy + 50*s)} "
                f"Q{num(cx - 70*s)},{num(cy - 10*s)} {num(cx - 70*s)},{num(cy - 80*s)} Z", fill=gold))
    handles = (path(f"M{num(cx - 70*s)},{num(cy - 66*s)} H{num(cx - 100*s)} V{num(cy - 26*s)} "
                    f"Q{num(cx - 100*s)},{num(cy + 6*s)} {num(cx - 68*s)},{num(cy + 6*s)}", stroke=dark, sw=11*s)
               + path(f"M{num(cx + 70*s)},{num(cy - 66*s)} H{num(cx + 100*s)} V{num(cy - 26*s)} "
                      f"Q{num(cx + 100*s)},{num(cy + 6*s)} {num(cx + 68*s)},{num(cy + 6*s)}", stroke=dark, sw=11*s))
    stem = rect(cx - 13 * s, cy + 46 * s, 26 * s, 26 * s, dark)
    base = rect(cx - 50 * s, cy + 70 * s, 100 * s, 18 * s, dark, rx=6)
    return cup + handles + stem + base + star(cx, cy - 20 * s, 26 * s, WHITE)


def rocket(cx, cy, s=1.0, body=WHITE, accent=RED):
    parts = [
        path("M0,-120 C46,-76 50,-10 42,52 H-42 C-50,-10 -46,-76 0,-120 Z", fill=body),
        path("M0,-120 C20,-98 30,-70 34,-40 L-34,-40 C-30,-70 -20,-98 0,-120 Z", fill=accent),
        circ(0, 0, 22, ICE) , circ(0, 0, 22, "none", stroke=accent, sw=6),
        poly([(-42, 10), (-78, 64), (-42, 56)], fill=accent),
        poly([(42, 10), (78, 64), (42, 56)], fill=accent),
        path("M-26,56 Q0,130 26,56 Z", fill=ORANGE),
        path("M-13,56 Q0,96 13,56 Z", fill=YELLOW),
    ]
    return g("".join(parts), transform=f"translate({num(cx)},{num(cy)}) scale({num(s)})")


def pin(cx, cy, s=1.0, rot=0):
    """Bowling pin, centred on (cx, cy)."""
    parts = [
        path("M0,-46 C18,-46 22,-28 13,-10 C7,2 11,18 11,30 Q11,38 0,38 Q-11,38 -11,30 C-11,18 -7,2 -13,-10 "
             "C-22,-28 -18,-46 0,-46 Z", fill=WHITE),
        path("M-14,-18 Q0,-10 14,-18", stroke=RED, sw=6),
        path("M-11,-6 Q0,1 11,-6", stroke=RED, sw=6),
    ]
    return g("".join(parts), transform=f"translate({num(cx)},{num(cy)}) rotate({rot}) scale({num(s)})")


def sprout(cx, ground, s=1.0, leaf=GREEN, leaf_d=GREEN_D):
    return g(
        line(0, 0, 0, -54, GREEN_D, 7)
        + path("M0,-34 C-6,-62 -34,-74 -52,-58 C-40,-36 -16,-30 0,-34 Z", fill=leaf)
        + path("M0,-50 C6,-78 36,-88 52,-70 C40,-48 16,-46 0,-50 Z", fill=leaf_d),
        transform=f"translate({num(cx)},{num(ground)}) scale({num(s)})")


def cloud(cx, cy, s=1.0, fill=WHITE, opacity=1.0):
    return g(circ(-30, 0, 22, fill) + circ(0, -14, 30, fill) + circ(32, 0, 24, fill)
             + rect(-30, 0, 62, 22, fill, rx=11), transform=f"translate({num(cx)},{num(cy)}) scale({num(s)})",
             opacity=opacity)


def wave(y, color=BLUE_D, sw=6, amp=8, period=50, opacity=1.0, x0=-10, x1=410):
    d = [f"M{x0},{y}"]
    x = x0
    up = True
    while x < x1:
        d.append(f"q{period/4},{-amp if up else amp} {period/2},0")
        up = not up
        x += period / 2
    return path(" ".join(d), stroke=color, sw=sw, opacity=opacity)


def gear(cx, cy, r=30, fill=GRAY_D, teeth=8):
    out = []
    for i in range(teeth):
        x, y = pt(cx, cy, r * 1.12, i * 360 / teeth)
        out.append(rect(x - 8, y - 8, 16, 16, fill, rx=3, transform=f"rotate({i * 360 / teeth} {num(x)},{num(y)})"))
    out.append(circ(cx, cy, r, fill) + circ(cx, cy, r * 0.42, WHITE))
    return "".join(out)


def book(cx, cy, w=150, h=110, cover=BLUE, pages=WHITE):
    """Open book seen from the front, centred on (cx, cy)."""
    x, y = cx - w / 2, cy - h / 2
    spine = path(f"M{cx},{y + 6} V{y + h}", stroke=INK, sw=4, opacity=0.25)
    left = path(f"M{x},{y + 10} Q{cx - w * 0.22},{y - 2} {cx},{y + 8} V{y + h} Q{cx - w * 0.22},{y + h - 12} {x},{y + h - 4} Z", fill=pages)
    right = path(f"M{x + w},{y + 10} Q{cx + w * 0.22},{y - 2} {cx},{y + 8} V{y + h} Q{cx + w * 0.22},{y + h - 12} {x + w},{y + h - 4} Z", fill=pages)
    lines = ""
    for i in range(3):
        yy = y + 34 + i * 20
        lines += line(x + 18, yy, cx - 16, yy + 3, GRAY, 4) + line(x + w - 18, yy, cx + 16, yy + 3, GRAY, 4)
    cover_sh = path(f"M{x - 6},{y + 12} Q{cx - w * 0.22},{y} {cx},{y + 10} Q{cx + w * 0.22},{y} {x + w + 6},{y + 12} "
                    f"L{x + w + 6},{y + 18} L{x - 6},{y + 18} Z", fill=cover)
    return cover_sh + left + right + spine + lines


def briefcase(x, y, w=150, h=105, fill=BLUE, dark=BLUE_D):
    """Briefcase with its top-left at (x, y)."""
    return (rect(x + w * 0.34, y - 22, w * 0.32, 30, "none", rx=10, stroke=dark, sw=10)
            + rect(x, y, w, h, fill, rx=14)
            + rect(x, y + h * 0.42, w, h * 0.12, dark)
            + rect(x + w * 0.43, y + h * 0.36, w * 0.14, h * 0.22, GOLD, rx=4))


def ladder(x, y, h=200, w=70, color=BROWN_D):
    """Ladder with its bottom-left at (x, y) (y is the ground)."""
    out = line(x + 8, y, x + 22, y - h, color, 12) + line(x + w - 8, y, x + w - 22, y - h, color, 12)
    for i in range(1, 6):
        t = i / 6
        yy = y - h * t
        dx = 14 * t
        out += line(x + 8 + dx, yy, x + w - 8 - dx, yy, color, 9)
    return out


def mask(cx, cy, s=1.0, fill=WHITE, accent=RED):
    """Domino eye mask."""
    return g(path("M-62,-10 C-62,-34 -30,-34 0,-14 C30,-34 62,-34 62,-10 C62,16 34,26 0,8 C-34,26 -62,16 -62,-10 Z", fill=fill)
             + ell(-30, -8, 11, 8, INK) + ell(30, -8, 11, 8, INK), transform=f"translate({num(cx)},{num(cy)}) scale({num(s)})")


def snake(x, y, s=1.0, body=GREEN, dark=GREEN_D):
    """Coiled snake with its head at (x, y)."""
    parts = [
        path("M0,0 C40,-10 70,30 40,60 C10,90 -60,70 -70,110 C-78,142 -20,150 20,142", stroke=body, sw=22),
        path("M-50,96 q10,-8 20,0 M-6,128 q10,-8 20,0", stroke=dark, sw=4, fill="none"),
        ell(6, -4, 24, 17, body),
        circ(14, -9, 3.2, INK),
        path("M28,0 q16,2 20,12 M28,0 q14,-8 22,-6", stroke=RED, sw=3.5),
    ]
    return g("".join(parts), transform=f"translate({num(x)},{num(y)}) scale({num(s)})")


def graduate_cap(cx, cy, s=1.0, fill=INK, tassel=YELLOW):
    return g(poly([(-70, -6), (0, -34), (70, -6), (0, 22)], fill=fill)
             + path("M-40,8 V30 Q0,50 40,30 V8", fill=fill)
             + line(62, 0, 62, 34, tassel, 4) + circ(62, 40, 6, tassel),
             transform=f"translate({num(cx)},{num(cy)}) scale({num(s)})")


def speech_lines(x, y, color=INK_SOFT, n=3, sw=6, gap=12, length=22):
    out = []
    for i in range(n):
        yy = y + (i - (n - 1) / 2) * gap
        out.append(line(x, yy, x + length, yy, color, sw))
    return "".join(out)
