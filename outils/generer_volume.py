"""Dessine volume.png : haut-parleur, muet, chiffres et signe %, en blanc à teinter."""
import math, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

C, K = 64, 4
police = ImageFont.truetype(sys.argv[1], 46 * K)
police.set_variation_by_axes([800])
bande = Image.new("RGBA", (C * 13, C))

def poser(rang, dessin):
    m = Image.new("L", (C * K, C * K))
    dessin(ImageDraw.Draw(m))
    bord = m.filter(ImageFilter.MaxFilter(4 * K + 1)).resize((C, C), Image.LANCZOS)
    m = m.resize((C, C), Image.LANCZOS)
    case = Image.new("RGBA", (C, C), (0, 0, 0, 0))
    case.paste((14, 10, 8, 255), (0, 0), bord)
    case.paste((255, 255, 255, 255), (0, 0), m)
    bande.paste(case, (rang * C, 0))

def haut_parleur(d):
    p = lambda *v: [(x * K, y * K) for x, y in v]
    d.polygon(p((7, 25), (17, 25), (31, 12), (31, 52), (17, 39), (7, 39)), fill=255)

def ondes(d):
    haut_parleur(d)
    for r in (10, 19):
        d.arc([(33 - r) * K, (32 - r) * K, (33 + r) * K, (32 + r) * K], -52, 52, fill=255, width=4 * K)

def croix(d):
    haut_parleur(d)
    for a, b in (((39, 24), (55, 40)), ((55, 24), (39, 40))):
        d.line([a[0] * K, a[1] * K, b[0] * K, b[1] * K], fill=255, width=5 * K)

poser(0, ondes)
poser(1, croix)
for i, s in enumerate("0123456789%"):
    taille = police if s != "%" else police.font_variant(size=34 * K)
    if s == "%":
        taille.set_variation_by_axes([800])
    poser(2 + i, lambda d, s=s, f=taille: d.text((C * K / 2, C * K / 2 + 16 * K), s, 255, font=f, anchor="ms"))
bande.save(sys.argv[2])
