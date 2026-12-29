#!/usr/bin/env python3
"""Illustrations for the deck 「英语播客 p01 · B2+词汇」 (34 words)."""
from math import cos, radians, sin

from lib import *


def booming():
    out = bg(CREAM)
    base = 312
    for x, h, c in ((96, 70, BLUE), (150, 115, TEAL), (204, 165, ORANGE), (258, 215, PURPLE)):
        out += rect(x, base - h, 40, h, c, rx=8)
    out += line(68, base, 332, base, INK, 7)
    out += arrow(80, 240, 322, 90, RED, sw=16, head=30)
    out += coin(112, 96, 18) + coin(302, 170, 15) + spark(72, 122, 11, ORANGE) + spark(334, 246, 9, TEAL)
    return out


def freelancing():
    out = bg(MINT)
    out += circ(84, 84, 30, YELLOW) + rays(84, 84, 40, 56, n=8, color=YELLOW, sw=6)
    out += path("M292,322 C284,262 270,206 282,150", stroke=BROWN, sw=16)
    for a, c in ((-162, GREEN), (-118, GREEN_D), (-62, GREEN), (-18, GREEN_D)):
        x, y = 282 + 46 * cos(radians(a)), 150 + 46 * sin(radians(a))
        out += ell(x, y, 56, 16, c, transform=f"rotate({a} {num(x)},{num(y)})")
    out += laptop(60, 318, 140)
    out += coin(262, 286, 16) + spark(140, 150, 10, TEAL)
    return out


def workforce():
    out = bg(SKY)
    out += person(108, 318, 0.92, shirt=BLUE, pants=INK)
    out += person(200, 318, 1.06, shirt=ORANGE, pants=INK_SOFT, skin=SKIN_2, hair_style="bun")
    out += person(292, 318, 0.92, shirt=TEAL, pants=INK, hair=HAIR_3, hair_style="long")
    out += spark(66, 110, 10, BLUE) + spark(338, 96, 8, ORANGE)
    return out


def flexibility():
    out = bg(LILAC)
    for i, yy in enumerate((104, 136, 168, 200, 232)):
        out += ell(200, yy, 64, 20, "none", stroke=TEAL if i % 2 == 0 else TEAL_D, stroke_width=11)
    out += rect(124, 70, 152, 16, GRAY_D, rx=8) + rect(124, 250, 152, 16, GRAY_D, rx=8)
    out += arrow(200, 60, 200, 12, PURPLE, sw=12, head=22)
    out += arrow(200, 276, 200, 334, PURPLE, sw=12, head=22)
    return out


def independence():
    out = bg(PEACH)
    out += circ(334, 66, 26, YELLOW)
    out += poly([(24, 330), (170, 150), (230, 150), (376, 330)], fill=GRAY_D)
    out += poly([(146, 182), (170, 150), (230, 150), (254, 182), (238, 172), (214, 188), (192, 172)], fill=WHITE)
    out += person(194, 152, 0.6, shirt=RED, pants=INK, arm_l=(-40, -150), arm_r=(40, -150))
    out += line(226, 70, 226, 152, INK, 5) + poly([(226, 70), (296, 88), (226, 108)], fill=BLUE)
    return out


def marketplace():
    out = bg(CREAM)
    out += line(92, 150, 92, 322, BROWN_D, 12) + line(308, 150, 308, 322, BROWN_D, 12)
    for x, c in ((100, ORANGE), (228, GREEN)):
        for i in range(3):
            out += circ(x + 14 + i * 22, 198, 11, c)
        out += rect(x, 200, 70, 38, SAND, rx=4)
        out += line(x + 10, 214, x + 60, 214, BROWN, 4) + line(x + 10, 226, x + 60, 226, BROWN, 4)
    out += rect(74, 236, 252, 22, BROWN, rx=6)
    for i in range(6):
        x, c = 80 + i * 40, RED if i % 2 == 0 else WHITE
        out += rect(x, 108, 40, 46, c) + circ(x + 20, 152, 20, c)
    out += rect(74, 96, 252, 16, RED_D, rx=8)
    out += spark(74, 196, 9, ORANGE) + spark(330, 196, 8, TEAL)
    return out


def handmade():
    out = bg(BLUSH)
    out += line(112, 262, 306, 104, GRAY_D, 7) + circ(104, 269, 7, GRAY_D)
    out += line(150, 292, 334, 148, GRAY_D, 7) + circ(142, 299, 7, GRAY_D)
    out += circ(168, 236, 64, PINK)
    out += path("M116,204 Q168,150 224,214 M110,244 Q168,196 230,250 M132,276 Q178,242 212,276", stroke=PINK_D, sw=6)
    out += path("M222,268 C268,282 296,300 268,318 C246,332 238,312 262,304", stroke=PINK_D, sw=6)
    out += heart(318, 100, 0.22, RED) + spark(78, 112, 10, RED)
    return out


def unique():
    out = bg(GRAY_L)
    for gx in (112, 200, 288):
        for gy in (128, 200, 272):
            if (gx, gy) != (200, 200):
                out += circ(gx, gy, 26, GRAY)
    return out + star(200, 200, 52, GOLD) + spark(146, 128, 10, ORANGE) + spark(262, 272, 9, ORANGE)


def passion():
    out = bg(ROSE) + rays(200, 196, 150, 184, n=10, color=RED, sw=7)
    out += heart(200, 206, 1.0, RED)
    out += path("M200,136 C176,110 190,86 200,62 C206,86 224,106 214,126 C210,134 206,138 200,136 Z", fill=ORANGE)
    out += path("M200,128 C190,114 196,102 200,92 C204,102 210,114 206,124 Z", fill=YELLOW)
    return out


def tutoring():
    out = bg(MINT)
    out += rect(84, 100, 232, 152, BROWN, rx=10) + rect(96, 112, 208, 128, "#2F5D50", rx=6)
    out += poly([(126, 214), (158, 150), (190, 214)], fill="none", stroke=WHITE, sw=5)
    out += circ(232, 182, 24, "none", stroke=YELLOW, sw=5)
    out += line(272, 160, 272, 200, WHITE, 5) + line(252, 180, 292, 180, WHITE, 5)
    out += arrow(302, 320, 262, 206, BROWN_D, sw=9, head=18)
    out += graduate_cap(126, 296, 0.62)
    return out


def spare():
    key = (circ(0, 0, 34, "none", stroke=GOLD, sw=18) + line(32, 0, 150, 0, GOLD, 18)
           + rect(106, 0, 14, 18, GOLD, rx=3) + rect(128, 0, 16, 24, GOLD, rx=3))
    return (bg(SKY) + circ(104, 104, 19, "none", stroke=GRAY_D, sw=8)
            + g(key, transform="translate(150,150) rotate(45)")
            + spark(318, 190, 10, BLUE) + circ(86, 250, 6, BLUE) + circ(322, 120, 5, ORANGE))


def reliable():
    return (bg(SKY) + shield(200, 200, 1.0, BLUE) + check(196, 206, 1.0, WHITE, 18)
            + spark(96, 108, 11, BLUE) + spark(312, 252, 9, ORANGE))


def inspire():
    return (bg(CREAM) + rays(200, 196, 112, 146, n=8, color=ORANGE, sw=8) + lightbulb(200, 178, 74)
            + spark(116, 96, 12, YELLOW) + spark(292, 262, 9, ORANGE))


def boost():
    return (bg(MINT) + cloud(92, 300, 0.8) + cloud(308, 296, 0.9) + cloud(200, 326, 1.0)
            + line(100, 226, 100, 290, TEAL, 7) + line(300, 226, 300, 290, TEAL, 7)
            + rocket(200, 194, 1.0) + star(96, 108, 11, YELLOW) + star(316, 150, 9, ORANGE))


def rewarding():
    return bg(CREAM) + trophy(200, 200, 1.0) + confetti(n=14)


def productive():
    out = bg(SKY) + rect(118, 92, 164, 222, WHITE, rx=14) + rect(168, 78, 64, 28, GRAY_D, rx=10)
    for i, yy in enumerate((150, 204, 258)):
        out += rect(144, yy - 16, 28, 28, GRAY_L, rx=6) + path(f"M150,{yy-2} l7,8 l13,-16", stroke=GREEN, sw=5)
        out += line(186, yy, 236 if i == 2 else 256, yy, GRAY, 7)
    return out + spark(318, 118, 10, ORANGE)


def dust_off():
    out = bg(CREAM)
    out += rect(76, 214, 160, 104, BROWN, rx=10) + rect(76, 214, 160, 26, BROWN_D, rx=10)
    out += rect(146, 214, 20, 104, BROWN_D) + rect(144, 262, 24, 20, GOLD, rx=4)
    for x, y, r in ((96, 196, 9), (120, 184, 6), (150, 198, 8), (184, 186, 6), (212, 198, 9), (166, 170, 5)):
        out += circ(x, y, r, GRAY, opacity=0.55)
    out += line(322, 118, 292, 196, BROWN_D, 10)
    out += ell(278, 226, 30, 46, TEAL, transform="rotate(-22 278 226)")
    out += ell(272, 236, 14, 26, TEAL_D, transform="rotate(-22 272 236)")
    return out + spark(300, 290, 11, ORANGE) + spark(246, 300, 8, TEAL)


def win_win():
    out = bg(LILAC)
    for cx, ribbon in ((134, BLUE), (266, RED)):
        out += (poly([(cx - 34, 96), (cx - 12, 96), (cx + 8, 180), (cx - 16, 188)], fill=ribbon)
                + poly([(cx + 34, 96), (cx + 12, 96), (cx - 8, 180), (cx + 16, 188)], fill=ribbon))
        out += circ(cx, 226, 46, GOLD) + circ(cx, 226, 36, "none", stroke=GOLD_D, sw=3) + star(cx, 226, 20, WHITE)
    return out + spark(200, 300, 11, ORANGE) + spark(200, 60, 8, PURPLE)


def gig_economy():
    out = bg(SKY) + phone(150, 96)
    for i, yy in enumerate((136, 176, 216)):
        out += circ(174, yy, 9, GREEN if i < 2 else GRAY)
        if i < 2:
            out += path(f"M169,{yy} l4,4 l7,-8", stroke=WHITE, sw=3)
        out += line(192, yy, 232, yy, GRAY_L, 7)
    return out + coin(270, 128, 24) + coin(120, 186, 16) + coin(128, 300, 18) + spark(320, 222, 10, ORANGE) + spark(90, 108, 8, TEAL)


def side_hustle():
    out = bg(PEACH) + briefcase(60, 200, 150, 105)
    out += line(262, 286, 326, 286, RED, 9)
    out += circ(256, 298, 13, INK) + circ(256, 298, 5, GRAY) + circ(330, 298, 13, INK) + circ(330, 298, 5, GRAY)
    out += line(326, 286, 314, 206, RED, 9) + line(298, 206, 330, 206, INK, 8)
    return out + coin(290, 262, 18) + spark(322, 150, 10, ORANGE)


def at_your_fingertips():
    out = bg(MINT)
    for r, o in ((34, 0.9), (58, 0.6), (84, 0.35)):
        out += circ(200, 142, r, "none", stroke=TEAL, sw=7, opacity=o)
    return out + hand(200, 142, 1.05, sleeve=BLUE) + spark(294, 116, 11, ORANGE) + spark(104, 168, 9, ORANGE)


def mind_blowing():
    out = bg(LILAC)
    out += burst(200, 152, 106, ORANGE, inner=0.66, n=13, rot=8) + burst(200, 152, 74, YELLOW, inner=0.6, n=11, rot=20)
    out += rays(200, 152, 112, 136, n=7, color=RED_D, sw=6, start=10, span=160)
    out += star(318, 82, 16, ORANGE) + circ(84, 84, 8, ORANGE) + circ(330, 196, 7, YELLOW_D) + circ(72, 190, 6, YELLOW_D)
    out += path("M118,250 A82,82 0 0 0 282,250 Z", fill=HAIR)
    out += path("M134,250 A66,66 0 0 0 266,250 Z", fill=SKIN)
    out += path("M168,270 q7,7 14,0 M218,270 q7,7 14,0", stroke=INK, sw=4)
    out += circ(200, 292, 9, INK)
    out += rect(182, 316, 36, 28, SKIN) + path("M124,362 Q124,318 200,318 Q276,318 276,362 Z", fill=BLUE)
    return out


def the_tip_of_the_iceberg():
    out = bg(SKY) + circ(326, 70, 26, YELLOW)
    out += poly([(96, 238), (176, 120), (214, 150), (258, 104), (316, 238)], fill=WHITE)
    out += rect(0, 236, 400, 164, BLUE, opacity=0.9)
    out += poly([(70, 236), (330, 236), (372, 300), (290, 372), (150, 384), (56, 318)], fill=ICE, opacity=0.92)
    return out + wave(236, WHITE, 6, 7, 60)


def dive_into():
    out = bg(MINT) + rect(0, 262, 400, 138, BLUE, opacity=0.85) + wave(262, WHITE, 6, 7, 60)
    out += line(40, 150, 232, 150, GRAY_D, 12) + line(64, 150, 64, 262, GRAY_D, 10)
    # the diver is one clean diagonal from the board into the water
    out += line(204, 138, 246, 146, INK, 13) + line(244, 147, 272, 166, ORANGE, 16)
    out += circ(288, 184, 16, SKIN)
    out += line(296, 194, 322, 258, SKIN, 9) + line(302, 188, 336, 250, SKIN, 9)
    out += path("M296,262 q12,-22 24,0 q12,-22 24,0", stroke=WHITE, sw=6)
    out += path("M250,110 q30,-18 60,4", stroke=GRAY, sw=4, stroke_dasharray="2 10")
    return out + circ(318, 300, 6, WHITE) + circ(338, 322, 4, WHITE) + spark(80, 84, 10, YELLOW)


def declutter():
    out = bg(MINT)
    for x, y, r, c in ((86, 300, 20, GRAY), (124, 306, 22, GRAY_D), (160, 302, 18, GRAY), (104, 268, 18, GRAY_D), (142, 272, 16, GRAY)):
        out += circ(x, y, r, c)
    out += arrow(190, 270, 240, 270, TEAL, sw=12, head=22)
    for i, c in enumerate((TEAL, BLUE, PURPLE)):
        out += rect(262, 296 - i * 36, 92, 30, c, rx=6)
    return out + spark(246, 190, 12, ORANGE) + spark(334, 158, 9, TEAL)


def overwhelmed():
    out = bg(ROSE)
    out += person(200, 320, 0.78, shirt=BLUE, arm_l=(-44, -150), arm_r=(44, -150), mood="wow")
    for x, y, w, h, c, rot in ((150, 56, 100, 34, GRAY_L, -6), (144, 92, 112, 34, WHITE, 5),
                               (156, 128, 96, 34, GRAY_L, -4), (148, 164, 104, 32, WHITE, 3)):
        out += g(rect(x, y, w, h, c, rx=5) + line(x + 14, y + 12, x + w - 14, y + 12, GRAY, 4)
                 + line(x + 14, y + 22, x + w - 30, y + 22, GRAY, 4), transform=f"rotate({rot} 200 {y + h})")
    out += path("M146,190 q-8,14 0,18 q8,-4 0,-18 Z", fill=BLUE) + path("M256,186 q-8,14 0,18 q8,-4 0,-18 Z", fill=BLUE)
    return out


def right_up_my_alley():
    out = bg(MINT) + poly([(60, 350), (170, 90), (300, 90), (420, 350)], fill=SAND)
    out += line(120, 350, 205, 90, BROWN, 3, opacity=0.4) + line(360, 350, 265, 90, BROWN, 3, opacity=0.4)
    out += circ(150, 286, 34, PURPLE) + circ(142, 274, 4, INK) + circ(154, 270, 4, INK) + circ(150, 284, 4, INK)
    out += line(70, 268, 96, 276, WHITE, 5) + line(66, 292, 98, 296, WHITE, 5)
    out += pin(236, 150, 1.0, -28) + pin(296, 150, 1.0, 34) + pin(266, 180, 1.0, 70)
    return out + spark(212, 92, 11, ORANGE) + spark(322, 96, 9, ORANGE)


def scratch_the_surface():
    out = bg(CREAM)
    out += rect(96, 276, 208, 48, PURPLE, rx=8) + rect(96, 234, 208, 48, BLUE, rx=8) + rect(96, 192, 208, 48, TEAL, rx=8)
    out += path("M128,214 q14,-12 28,0 t28,0 M204,216 q12,-10 24,0 t24,0", stroke=WHITE, sw=5)
    out += hand(204, 196, 1.0, rot=-135, sleeve=ORANGE)
    return out + spark(318, 160, 9, TEAL) + circ(78, 300, 5, GRAY_D)


def intrigued():
    out = bg(LILAC) + magnifier(186, 176, 82, PURPLE)
    out += path("M150,166 C150,122 222,122 222,164 C222,188 192,190 192,214", stroke=INK, sw=17) + circ(192, 240, 10, INK)
    return out + spark(322, 118, 11, ORANGE) + circ(92, 84, 6, ORANGE) + circ(330, 282, 6, PURPLE)


def sponsorships():
    out = bg(CREAM)
    out += poly([(96, 186), (252, 112), (252, 282), (96, 214)], fill=ORANGE) + rect(244, 100, 24, 194, ORANGE_D, rx=11)
    out += rect(112, 214, 26, 66, INK, rx=8)
    out += path("M292,170 q26,26 0,52 M312,150 q46,46 0,92", stroke=ORANGE_D, sw=8)
    return out + coin(332, 112, 22) + spark(80, 104, 10, ORANGE)


def engaging():
    out = bg(SKY) + rect(76, 118, 248, 164, INK, rx=18) + poly([(178, 162), (178, 238), (242, 200)], fill=WHITE)
    out += rect(100, 316, 200, 12, GRAY_L, rx=6) + rect(100, 316, 128, 12, RED, rx=6)
    return out + heart(320, 100, 0.3, RED) + heart(86, 88, 0.22, PINK) + spark(334, 300, 9, ORANGE)


def fulfilling():
    out = bg(BLUSH) + rect(142, 128, 116, 26, BROWN, rx=9)
    out += rect(132, 150, 136, 166, WHITE, rx=26, stroke=GRAY_D, sw=5)
    for x, y, s in ((172, 290, 0.2), (228, 292, 0.22), (200, 262, 0.24), (164, 238, 0.2), (236, 236, 0.2), (200, 204, 0.22)):
        out += heart(x, y, s, RED)
    return out + heart(200, 106, 0.26, RED) + spark(302, 180, 11, ORANGE) + spark(96, 220, 9, ORANGE)


def the_world_is_your_oyster():
    out = bg(SKY) + circ(140, 176, 82, BLUE)
    out += path("M92,140 Q110,104 150,112 Q170,132 150,150 Q120,160 118,186 Q96,176 92,140 Z", fill=GREEN)
    out += path("M176,200 Q206,190 212,220 Q196,246 172,238 Q162,216 176,200 Z", fill=GREEN)
    out += circ(140, 176, 82, "none", stroke=BLUE_D, sw=6)
    out += ell(140, 176, 34, 82, "none", stroke=WHITE, sw=3, opacity=0.6) + line(58, 176, 222, 176, WHITE, 3, opacity=0.6)
    out += path("M206,300 Q286,352 366,300 Q338,268 286,262 Q234,268 206,300 Z", fill=PURPLE_D)
    out += path("M226,296 Q286,328 346,296 M244,284 Q286,304 328,284", stroke=PURPLE, sw=5)
    return out + circ(286, 258, 20, WHITE) + circ(280, 252, 6, ICE_D) + spark(286, 210, 10, ORANGE) + spark(348, 220, 8, ORANGE)


def recap():
    out = bg(CREAM) + rect(128, 128, 144, 160, WHITE, rx=14)
    for i, yy in enumerate((164, 206, 248)):
        out += path(f"M146,{yy-2} l6,7 l11,-13", stroke=GREEN, sw=5) + line(172, yy, 226 if i == 1 else 246, yy, GRAY, 7)
    return out + arc_arrow(200, 208, 140, -40, 250, BLUE, sw=14, head=28)


SCENES = {
    "booming": booming, "freelancing": freelancing, "workforce": workforce, "flexibility": flexibility,
    "independence": independence, "marketplace": marketplace, "handmade": handmade, "unique": unique,
    "passion": passion, "tutoring": tutoring, "spare": spare, "reliable": reliable, "inspire": inspire,
    "boost": boost, "rewarding": rewarding, "productive": productive, "dust_off": dust_off,
    "win_win": win_win, "gig_economy": gig_economy, "side_hustle": side_hustle,
    "at_your_fingertips": at_your_fingertips, "mind_blowing": mind_blowing,
    "the_tip_of_the_iceberg": the_tip_of_the_iceberg, "dive_into": dive_into, "declutter": declutter,
    "overwhelmed": overwhelmed, "right_up_my_alley": right_up_my_alley,
    "scratch_the_surface": scratch_the_surface, "intrigued": intrigued, "sponsorships": sponsorships,
    "engaging": engaging, "fulfilling": fulfilling, "the_world_is_your_oyster": the_world_is_your_oyster,
    "recap": recap,
}
