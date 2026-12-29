#!/usr/bin/env python3
"""Illustrations for the deck 「金融时报·高认知家庭 C1+词汇」 (33 words)."""
from math import cos, radians, sin

from lib import *


def cognitive():
    out = bg(LILAC) + brain(184, 178, 1.05) + gear(300, 286, 30, GRAY_D) + gear(96, 286, 22, GRAY)
    return out + spark(322, 96, 10, ORANGE) + circ(84, 92, 6, BLUE)


def trajectory():
    out = bg(SKY) + circ(70, 312, 16, INK)
    out += path("M84,300 Q150,60 318,236", stroke=BLUE_D, sw=7, stroke_dasharray="1 16")
    out += g(rocket(0, 0, 0.42), transform="translate(318,232) rotate(125)")
    return out + star(110, 150, 10, YELLOW) + star(250, 110, 8, ORANGE)


def analogy():
    out = bg(CREAM) + circ(150, 200, 80, BLUE, opacity=0.75) + circ(250, 200, 80, ORANGE, opacity=0.75)
    out += poly([(108, 214), (138, 158), (168, 214)], fill=WHITE) + circ(274, 200, 24, WHITE) + star(200, 200, 22, WHITE)
    return out + spark(84, 90, 10, ORANGE) + spark(318, 310, 9, BLUE)


def profound():
    out = bg(SKY) + rect(0, 76, 400, 324, BLUE, opacity=0.28) + rect(0, 220, 400, 180, BLUE_D, opacity=0.30)
    out += wave(76, WHITE, 6, 7, 60) + line(200, 84, 200, 300, WHITE, 5, stroke_dasharray="4 12")
    out += poly([(178, 300), (222, 300), (200, 342)], fill=GOLD_D)
    for y in (140, 200, 260, 320):
        out += line(50, y, 80, y, WHITE, 4)
    out += ell(300, 270, 18, 10, ORANGE) + poly([(316, 270), (330, 260), (330, 280)], fill=ORANGE) + circ(294, 268, 2.2, INK)
    return out + spark(120, 330, 9, WHITE) + circ(330, 150, 5, WHITE)


def deference():
    out = bg(MINT)
    out += person(122, 318, 0.95, shirt=TEAL, pants=INK, bow=44, arm_l=(-22, -56), arm_r=(16, -56))
    out += person(288, 318, 1.04, shirt=PURPLE, pants=INK, skin=SKIN_2, hair_style="bun")
    return out + spark(72, 110, 10, ORANGE) + spark(330, 150, 8, ORANGE)


def mastery():
    out = bg(CREAM)
    out += line(194, 256, 184, 312, RED_D, 7) + line(206, 256, 216, 312, RED_D, 7)
    out += rect(104, 140, 192, 116, SAND, rx=8) + rect(92, 128, 24, 140, BROWN, rx=12) + rect(284, 128, 24, 140, BROWN, rx=12)
    for w, y in ((100, 172), (70, 198), (120, 224)):
        out += line(136, y, 136 + w, y, BROWN_D, 5)
    out += circ(200, 248, 19, GOLD) + circ(200, 248, 12, "none", stroke=GOLD_D, sw=3) + star(200, 248, 8, GOLD_D)
    return out + spark(82, 80, 10, ORANGE) + spark(322, 300, 9, ORANGE)


def anecdote():
    out = bg(PEACH)
    out += line(164, 318, 236, 296, BROWN_D, 12) + line(164, 296, 236, 318, BROWN_D, 12)
    out += path("M200,286 C170,258 184,232 200,204 C216,232 230,258 200,286 Z", fill=ORANGE)
    out += path("M200,282 C188,264 194,248 200,236 C206,248 212,264 200,282 Z", fill=YELLOW)
    out += person(96, 318, 0.72, shirt=BLUE, pants=INK, arm_r=(40, -70))
    out += person(304, 318, 0.72, shirt=TEAL, pants=INK, skin=SKIN_2, hair_style="bun", arm_l=(-40, -70))
    return out + bubble(128, 80, 150, 92, WHITE, "bl", dots=3) + star(330, 96, 10, YELLOW)


def insidious():
    out = bg(MOSS) + snake(232, 150, 1.15)
    for x in range(60, 360, 28):
        out += path(f"M{x},318 q6,-26 12,0 q6,-30 12,0 q6,-22 12,0", fill=GREEN_D)
    return out + spark(86, 96, 10, ORANGE)


def exploitative():
    out = bg(ROSE)
    out += person(140, 318, 0.86, shirt=TEAL, pants=INK, arm_r=(58, -112), mood="frown") + coin(206, 222, 20)
    out += hand(246, 214, 1.35, skin=SKIN_2, rot=-96, sleeve=INK)
    out += path("M262,170 q18,-10 36,-2 M270,250 q18,8 36,2", stroke=GRAY_D, sw=4)
    return out + spark(80, 110, 10, ORANGE)


def candid():
    out = bg(SKY) + person(112, 318, 0.9, shirt=ORANGE, pants=INK, arm_r=(40, -104))
    out += bubble(168, 70, 176, 128, WHITE, "bl") + heart(232, 134, 0.42, RED)
    return out + spark(320, 220, 9, ORANGE) + spark(140, 230, 7, TEAL)


def affinity():
    out = bg(CREAM)
    out += path("M156,118 H124 A58,58 0 0 0 124,234 H156", stroke=BLUE, sw=28)
    out += path("M244,118 H276 A58,58 0 0 1 276,234 H244", stroke=RED, sw=28)
    out += rect(142, 104, 26, 28, WHITE, rx=4) + rect(142, 220, 26, 28, WHITE, rx=4)
    out += rect(232, 104, 26, 28, WHITE, rx=4) + rect(232, 220, 26, 28, WHITE, rx=4)
    return out + spark(200, 118, 12, ORANGE) + spark(200, 234, 12, ORANGE) + spark(200, 176, 9, ORANGE)


def resilience():
    out = bg(SKY) + circ(326, 74, 28, YELLOW) + rays(326, 74, 38, 54, n=8, color=YELLOW, sw=6)
    out += rect(0, 262, 176, 138, GRAY) + rect(216, 262, 184, 138, GRAY)
    out += poly([(176, 262), (216, 262), (206, 400), (170, 400)], fill=GRAY_D)
    out += path("M40,262 l20,30 l-10,40 M320,262 l-18,26 l14,44", stroke=GRAY_D, sw=4)
    return out + sprout(194, 276, 1.25) + spark(84, 150, 10, GREEN) + spark(310, 200, 9, ORANGE)


def quote_unquote():
    out = bg(LILAC)
    out += quote(96, 182, 18, PURPLE_D, flip=True) + quote(142, 182, 18, PURPLE_D, flip=True)
    out += quote(258, 76, 18, PURPLE_D) + quote(304, 76, 18, PURPLE_D)
    out += circ(200, 262, 70, SKIN) + path("M130,262 A70,70 0 0 1 270,262 Z", fill=HAIR) + circ(200, 270, 62, SKIN)
    out += circ(176, 264, 4.5, INK) + circ(224, 264, 4.5, INK)
    out += line(162, 246, 188, 244, INK, 4) + line(212, 236, 238, 246, INK, 4)
    return out + path("M180,294 q20,14 40,-2", stroke=INK, sw=4)


def seamlessly():
    out = bg(SKY) + rect(30, 30, 170, 340, BLUE, rx=10) + rect(200, 30, 170, 340, PURPLE, rx=10)
    for i, y in enumerate(range(50, 345, 30)):
        out += rect(166 if i % 2 == 0 else 200, y, 34, 20, WHITE, rx=7)
    out += circ(200, 262, 13, "none", stroke=GRAY_D, sw=8)
    out += rect(172, 180, 56, 64, GRAY_D, rx=14) + rect(186, 196, 28, 32, GRAY, rx=8)
    return out


def exemption():
    out = bg(CREAM) + path("M150,170 V124 A50,50 0 0 1 244,110", stroke=GRAY_D, sw=22)
    out += rect(112, 168, 150, 120, GOLD, rx=18) + check(176, 226, 0.9, WHITE, 16)
    return out + spark(312, 250, 10, GREEN) + circ(84, 240, 6, GREEN)


def path_of_least_resistance():
    out = bg(MINT) + circ(200, 338, 14, INK)
    out += path("M192,326 C150,280 110,240 100,190 C92,150 96,110 110,80", stroke=GRAY, sw=16)
    for x, y, r in ((152, 262, 17), (118, 214, 15), (128, 160, 17), (108, 112, 13)):
        out += circ(x, y, r, GRAY_D)
    out += path("M74,56 l30,30 M104,56 l-30,30", stroke=RED, sw=9)
    out += path("M208,326 C244,280 290,262 300,210 C310,160 272,130 296,96", stroke=TEAL, sw=16)
    return out + arrow_head(306, 66, -75, 28, TEAL)


def rock_the_boat():
    out = bg(SKY) + boat(196, 210, 0.9, rot=-22)
    out += path("M0,250 Q50,220 100,250 T200,250 T300,250 T400,250 V400 H0 Z", fill=BLUE, opacity=0.92)
    out += path("M0,300 Q50,272 100,300 T200,300 T300,300 T400,300 V400 H0 Z", fill=BLUE_D, opacity=0.85)
    out += path("M60,190 q-10,-20 0,-40 M340,200 q10,-20 0,-40", stroke=WHITE, sw=6)
    return out + spark(84, 96, 10, WHITE) + spark(330, 100, 9, WHITE)


def class_ceiling():
    out = bg(PEACH) + rect(36, 56, 328, 22, GRAY_D, rx=6)
    out += rect(36, 112, 328, 26, ICE_D, rx=6, stroke=BLUE_D, sw=4)
    out += person(200, 318, 1.05, shirt=BLUE, pants=INK, arm_l=(-14, -176), arm_r=(14, -176))
    return out + burst(200, 140, 26, YELLOW, inner=0.5, n=8) + path("M236,138 l14,-18 M262,146 l22,-12", stroke=BLUE_D, sw=4)


def staggering():
    out = bg(ROSE)
    out += g(person(0, 0, 1.0, shirt=ORANGE, pants=INK, arm_l=(-60, -110), arm_r=(56, -96), mood="wow"),
             transform="rotate(-14 200 318) translate(200,318)")
    out += path("M120,110 A86,86 0 0 1 276,92", stroke=GRAY_D, sw=4, stroke_dasharray="2 10")
    out += star(118, 118, 12, YELLOW_D) + star(200, 82, 14, YELLOW_D) + star(282, 96, 12, YELLOW_D)
    return out + rect(318, 60, 12, 40, RED, rx=6) + circ(324, 114, 7, RED)


def studied_informality():
    out = bg(LILAC) + path("M70,300 Q70,230 130,230 H270 Q330,230 330,300 Z", fill=PURPLE_D)
    out += person(200, 300, 0.92, shirt=INK, pants=PINK, arm_r=(48, -76), arm_l=(-40, -80))
    by = 300 - 117 * 0.92
    out += (poly([(184, by), (197, by + 7), (184, by + 14)], fill=RED) + poly([(216, by), (203, by + 7), (216, by + 14)], fill=RED)
            + circ(200, by + 7, 4, RED_D))
    out += rect(232, 222, 30, 34, WHITE, rx=5) + path("M262,230 q14,4 0,18", stroke=WHITE, sw=5)
    out += path("M238,216 q4,-8 0,-12 M250,216 q4,-8 0,-12", stroke=GRAY, sw=3)
    # the bean bag swallows the legs: only fluffy slippers peek out in front
    out += rect(84, 262, 232, 58, PURPLE, rx=26)
    out += ell(182, 312, 22, 11, PINK) + ell(226, 312, 22, 11, PINK)
    return out + spark(84, 150, 10, ORANGE)


def poise():
    out = bg(MINT) + line(30, 324, 370, 324, INK, 4)
    out += person(200, 320, 1.0, shirt=PURPLE, pants=INK, arm_l=(-66, -100), arm_r=(66, -100), hair_style="bun")
    return out + book(200, 128, 120, 70, cover=ORANGE) + spark(84, 110, 10, ORANGE) + spark(322, 180, 9, BLUE)


def gravitas():
    out = bg(CREAM) + rect(124, 296, 152, 26, GRAY_D, rx=6) + rect(146, 268, 108, 30, GRAY, rx=4)
    out += path("M104,270 Q104,206 200,206 Q296,206 296,270 Z", fill=INK)
    out += poly([(168, 208), (232, 208), (200, 262)], fill=WHITE) + poly([(194, 210), (206, 210), (211, 250), (200, 264), (189, 250)], fill=RED)
    out += rect(184, 178, 32, 36, SKIN) + circ(200, 146, 46, HAIR_2) + circ(200, 152, 43, SKIN)
    out += circ(192, 150, 3, INK) + circ(208, 150, 3, INK)
    out += line(180, 138, 196, 138, INK, 3.5) + line(204, 138, 220, 138, INK, 3.5) + line(190, 174, 210, 174, INK, 3.5)
    for side in (1, -1):
        for i in range(5):
            th = (140 + i * 20) if side == 1 else (40 - i * 20)
            x, y = 200 + 72 * cos(radians(th)), 146 + 72 * sin(radians(th))
            out += ell(x, y, 15, 7, GREEN, transform=f"rotate({th + 90 * side} {num(x)},{num(y)})")
    return out


def shibboleth():
    out = bg(SKY) + rect(116, 84, 170, 236, BROWN, rx=10)
    out += rect(136, 104, 130, 90, BROWN_D, rx=6, opacity=0.35) + rect(136, 210, 130, 90, BROWN_D, rx=6, opacity=0.35)
    out += circ(262, 200, 8, GOLD) + rect(296, 150, 34, 62, GRAY_D, rx=6)
    for r in range(3):
        for c in range(2):
            out += circ(307 + c * 13, 164 + r * 17, 3.5, WHITE)
    return out + bubble(196, 20, 150, 74, WHITE, "bl", dots=3) + spark(86, 300, 10, ORANGE)


def banter():
    out = bg(CREAM) + bubble(56, 70, 160, 104, WHITE, "br")
    out += circ(108, 112, 5, INK) + circ(160, 112, 5, INK) + path("M112,134 q22,18 44,0", stroke=INK, sw=4)
    out += bubble(190, 220, 164, 104, YELLOW, "bl")
    out += circ(242, 262, 5, INK) + path("M288,262 h16", stroke=INK, sw=4) + path("M246,284 q22,18 44,0", stroke=INK, sw=4)
    out += path("M236,200 Q200,120 150,96", stroke=GRAY_D, sw=4, stroke_dasharray="2 10") + circ(196, 132, 14, ORANGE)
    return out + spark(330, 150, 9, ORANGE)


def nepotism():
    out = bg(PEACH)
    out += person(104, 318, 0.95, shirt=PURPLE, pants=INK, arm_r=(70, -96)) + coin(186, 236, 18)
    out += person(236, 318, 0.64, shirt=PURPLE, pants=INK, arm_l=(-56, -104))
    out += path("M124,172 Q172,120 222,206", stroke=RED, sw=5) + heart(172, 150, 0.16, RED)
    out += person(334, 318, 0.64, shirt=GRAY, pants=GRAY_D)
    return out + path("M290,60 Q276,190 292,330", stroke=GRAY_D, sw=4, stroke_dasharray="3 12")


def friending_bias():
    out = bg(SKY) + circ(180, 206, 104, "none", stroke=BLUE_D, sw=4, stroke_dasharray="4 12")
    for x, y in ((136, 214), (224, 214), (180, 282), (180, 176)):
        out += avatar(x, y, 0.62, BLUE)
    return out + avatar(334, 318, 0.66, ORANGE) + spark(70, 80, 10, ORANGE)


def gravitate_toward():
    out = bg(LILAC) + circ(200, 200, 62, PURPLE) + circ(184, 184, 18, PURPLE_D, opacity=0.6)
    out += ell(200, 200, 104, 30, "none", stroke=ORANGE, sw=9, transform="rotate(-18 200 200)")
    out += arrow(70, 90, 132, 150, TEAL, sw=9, head=18) + arrow(330, 80, 274, 142, TEAL, sw=9, head=18)
    out += arrow(60, 320, 126, 262, TEAL, sw=9, head=18) + arrow(340, 330, 280, 268, TEAL, sw=9, head=18)
    return out + circ(52, 200, 7, ORANGE) + spark(350, 200, 9, ORANGE)


def imposter_syndrome():
    out = bg(MINT) + person(150, 318, 1.0, shirt=BLUE, pants=INK, mood="frown", arm_r=(58, -90))
    out += line(198, 232, 232, 212, BROWN_D, 5)
    out += ell(258, 196, 34, 42, WHITE)
    out += path("M244,186 q6,-8 12,0 M262,186 q6,-8 12,0 M244,208 q14,12 28,0", stroke=INK, sw=4)
    out += path("M300,110 C300,86 336,86 336,110 C336,124 320,124 320,138", stroke=ORANGE, sw=10) + circ(320, 150, 6, ORANGE)
    return out + path("M108,170 q-8,14 0,18 q8,-4 0,-18 Z", fill=BLUE)


def cognitive_bandwidth():
    out = bg(LILAC) + brain(200, 160, 0.95)
    out += rect(84, 272, 232, 22, GRAY_L, rx=11) + rect(84, 272, 170, 22, BLUE, rx=11)
    for x in (142, 200, 258):
        out += line(x, 262, x, 284, WHITE, 4)
    out += path("M150,52 q50,-40 100,0 M170,66 q30,-26 60,0", stroke=GREEN, sw=6)
    return out + spark(326, 110, 10, ORANGE)


def self_elimination():
    out = bg(GRAY_L)
    out += person(116, 318, 0.8, shirt=BLUE, pants=INK) + person(200, 318, 0.8, shirt=GRAY_L, pants=GRAY, mood="frown")
    out += person(284, 318, 0.8, shirt=TEAL, pants=INK)
    out += path("M160,196 l80,80 M240,196 l-80,80", stroke=RED, sw=12)
    return out + arrow(246, 150, 330, 96, RED, sw=9, head=20)


def emotional_labor():
    out = bg(ROSE) + heart(178, 190, 0.8, RED)      # a heavy heart worn on the back
    out += person(186, 318, 0.95, shirt=TEAL, pants=INK, bow=12, arm_l=(-40, -46), arm_r=(30, -62), mood="flat")
    out += path("M136,196 q-8,14 0,18 q8,-4 0,-18 Z", fill=BLUE) + path("M226,176 q-8,14 0,18 q8,-4 0,-18 Z", fill=BLUE)
    return out + path("M64,300 l-14,-10 M72,324 l-18,-2", stroke=GRAY_D, sw=4)


def sponsorship():
    out = bg(SKY) + ladder(132, 318, 230, 76) + hand(206, 96, 1.15, rot=180, sleeve=PURPLE)
    return out + person(170, 242, 0.72, shirt=ORANGE, pants=INK, arm_r=(50, -172)) + spark(300, 200, 10, ORANGE)


def pull_strings():
    out = bg(CREAM) + line(104, 70, 296, 124, BROWN_D, 10) + line(124, 130, 276, 64, BROWN_D, 10)
    for x0, y0, x1, y1 in ((276, 68, 212, 178), (124, 126, 188, 178), (104, 74, 150, 255), (296, 120, 250, 255)):
        out += line(x0, y0, x1, y1, INK_SOFT, 2.5)
    out += person(200, 318, 0.9, shirt=RED, pants=INK, arm_l=(-56, -70), arm_r=(56, -70))
    return out + spark(70, 200, 9, ORANGE) + spark(334, 200, 9, ORANGE)


SCENES = {
    "cognitive": cognitive, "trajectory": trajectory, "analogy": analogy, "profound": profound,
    "deference": deference, "mastery": mastery, "anecdote": anecdote, "insidious": insidious,
    "exploitative": exploitative, "candid": candid, "affinity": affinity, "resilience": resilience,
    "quote_unquote": quote_unquote, "seamlessly": seamlessly, "exemption": exemption,
    "path_of_least_resistance": path_of_least_resistance, "rock_the_boat": rock_the_boat,
    "class_ceiling": class_ceiling, "staggering": staggering, "studied_informality": studied_informality,
    "poise": poise, "gravitas": gravitas, "shibboleth": shibboleth, "banter": banter, "nepotism": nepotism,
    "friending_bias": friending_bias, "gravitate_toward": gravitate_toward,
    "imposter_syndrome": imposter_syndrome, "cognitive_bandwidth": cognitive_bandwidth,
    "self_elimination": self_elimination, "emotional_labor": emotional_labor, "sponsorship": sponsorship,
    "pull_strings": pull_strings,
}
