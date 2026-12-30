"""Foldery, kosz, komputer i kursory motywu. Rysowane duze (1024), potem zmniejszane."""
import io, struct, sys
import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter
S = 1024
B = Image.Resampling


def maska(f, s=2):
    m = Image.new("L", (S * s, S * s), 0); f(ImageDraw.Draw(m), s); return m.resize((S, S), B.LANCZOS)
def zaokr(x0, y0, x1, y1, r): return maska(lambda d, s: d.rounded_rectangle([x0 * s, y0 * s, x1 * s, y1 * s], r * s, fill=255))
def wielokat(p): return maska(lambda d, s: d.polygon([(a * s, b * s) for a, b in p], fill=255))
def pion(gora, dol, y0=0, y1=S):
    a = np.clip((np.arange(S) - y0) / (y1 - y0), 0, 1)[:, None, None]; k = np.array(gora) * (1 - a) + np.array(dol) * a
    return Image.fromarray(np.broadcast_to(k, (S, S, 3)).astype(np.uint8))
def naloz(o, m, kolor, sila=1.):
    if not isinstance(kolor, Image.Image): kolor = Image.new("RGB", (S, S), kolor)
    w = kolor.convert("RGBA"); w.putalpha(m.point(lambda v: round(v * sila))); return Image.alpha_composite(o, w)
def cien(o, m, dx, dy, roz, sila, w=None):
    c = ImageChops.offset(m, dx, dy).filter(ImageFilter.GaussianBlur(roz))
    if w is not None: c = ImageChops.multiply(c, w)
    return naloz(o, c, (8, 3, 16), sila)
def krawedz(m, gr, dx=0, dy=0): return ImageChops.subtract(m, ImageChops.offset(m.filter(ImageFilter.MinFilter(3)), dx, dy)) if gr == 0 else ImageChops.subtract(m, ImageChops.offset(m, dx, dy).filter(ImageFilter.GaussianBlur(gr)))


def ugryz(m, zeby):
    d = maska(lambda d, s: [d.ellipse([(x - r) * s, (y - r) * s, (x + r) * s, (y + r) * s], fill=255) for x, y, r in zeby]); return ImageChops.subtract(m, d)


ZEBY = ((952, 372, 86), (884, 318, 66), (968, 474, 58))


def folder():
    """Sliwkowy folder z ugryzionym rogiem, pod spodem jasne kartki."""
    o = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    tyl = ImageChops.lighter(zaokr(76, 196, 948, 836, 58), wielokat([(76, 260), (76, 214), (134, 156), (372, 156), (420, 176), (470, 224), (520, 300), (76, 300)]))
    tyl = ImageChops.lighter(tyl, zaokr(76, 150, 440, 330, 56))
    calosc = ImageChops.lighter(tyl, zaokr(60, 330, 964, 872, 64)); o = cien(o, calosc, 0, 20, 24, .50)
    o = naloz(o, tyl, pion((104, 66, 158), (66, 40, 106), 150, 620)); o = naloz(o, krawedz(tyl, 0, 0, 7), (186, 148, 236), .55)
    for y, kol, w in ((236, (216, 200, 224), 60), (268, (250, 242, 246), 34)):                      # kartki
        k = zaokr(112 + w * .6, y, 912 - w * .6, 700, 26); o = cien(o, k, 0, -6, 9, .35, tyl); o = naloz(o, k, kol)
    prz = ugryz(zaokr(60, 330, 964, 872, 64), ZEBY)
    o = cien(o, prz, 0, -10, 15, .62, ImageChops.lighter(tyl, zaokr(60, 330, 964, 872, 64)))
    o = naloz(o, prz, pion((170, 122, 232), (100, 62, 164), 330, 872))
    sw = Image.new("L", (S, S), 0); ImageDraw.Draw(sw).ellipse([-260, -120, 900, 640], fill=255)
    o = naloz(o, ImageChops.multiply(sw.filter(ImageFilter.GaussianBlur(120)), prz), (214, 178, 255), .30)
    o = naloz(o, krawedz(prz, 0, 0, 9), (232, 208, 255), .85); o = naloz(o, krawedz(prz, 0, 0, -8), (54, 28, 96), .55)
    # krawedz ugryzienia: jak wnetrze ciastka
    duza = maska(lambda d, s: [d.ellipse([(x - r - 15) * s, (y - r - 15) * s, (x + r + 15) * s, (y + r + 15) * s], fill=255) for x, y, r in ZEBY])
    o = naloz(o, ImageChops.multiply(duza, prz), (228, 172, 112)); o = naloz(o, ImageChops.multiply(ImageChops.subtract(duza, duza.filter(ImageFilter.MinFilter(7))), prz), (150, 92, 54), .8)
    r = np.random.default_rng(2)
    for x, y, q in ((958, 556, 15), (912, 596, 9), (978, 612, 7), (846, 402, 0)):
        if q: o = naloz(o, wielokat([(x + q * r.uniform(.75, 1.2) * np.cos(a), y + q * r.uniform(.75, 1.2) * np.sin(a)) for a in np.linspace(0, 5.6, 8)]), (236, 184, 124))
    return o


def male(f):
    """Na 16-32 px szczegoly znikaja, wiec mocniejszy kontrast."""
    return f


def kosz(pelny):
    o = Image.new("RGBA", (S, S), (0, 0, 0, 0)); g, d_ = 300, 900
    sc = wielokat([(212, g), (812, g), (748, d_ - 34), (716, d_), (308, d_), (276, d_ - 34)]); o = cien(o, sc, 0, 20, 24, .5)
    el = maska(lambda d, s: d.ellipse([198 * s, (g - 66) * s, 826 * s, (g + 66) * s], fill=255)); wn = maska(lambda d, s: d.ellipse([232 * s, (g - 46) * s, 792 * s, (g + 46) * s], fill=255))
    if pelny:
        r = np.random.default_rng(4)
        for x, y, q, k in ((392, 238, 104, (248, 240, 246)), (628, 232, 112, (226, 212, 234)), (512, 176, 116, (255, 250, 252))):
            p = [(x + q * r.uniform(.80, 1.10) * np.cos(a), y + q * r.uniform(.80, 1.10) * np.sin(a)) for a in np.linspace(0, 5.9, 13)]; m = wielokat(p); o = cien(o, m, 0, 8, 10, .35); o = naloz(o, m, k)
            for i in range(5):
                a = r.uniform(0, 6.3); o = naloz(o, wielokat([(x, y), (x + q * .8 * np.cos(a), y + q * .8 * np.sin(a)), (x + q * .7 * np.cos(a + .35), y + q * .7 * np.sin(a + .35))]), (150, 128, 176), .28)
        c = maska(lambda d, s: d.ellipse([560 * s, 120 * s, 730 * s, 290 * s], fill=255)); c = ugryz(c, ((716, 142, 44), (742, 200, 34))); o = cien(o, c, 0, 8, 10, .4); o = naloz(o, c, pion((236, 184, 122), (196, 134, 80), 120, 290))
        for x, y, q in ((610, 180, 17), (660, 226, 20), (604, 244, 14), (664, 166, 10)): o = naloz(o, maska(lambda d, s: d.ellipse([(x - q) * s, (y - q) * s, (x + q) * s, (y + q) * s], fill=255)), (70, 38, 28))
        przod = maska(lambda d, s: d.rectangle([0, g * s, S * s, S * s], fill=255)); el2 = ImageChops.multiply(ImageChops.subtract(el, wn), przod)
    else:
        o = naloz(o, el, pion((206, 172, 250), (140, 100, 200), g - 66, g + 66)); o = naloz(o, wn, pion((34, 20, 54), (74, 46, 112), g - 46, g + 46)); el2 = None
    o = naloz(o, sc if not pelny else ImageChops.subtract(sc, ImageChops.multiply(wn, maska(lambda d, s: d.rectangle([0, 0, S * s, g * s], fill=255)))), pion((156, 112, 218), (88, 54, 146), g, d_)) if pelny else naloz(o, ImageChops.subtract(sc, el), pion((156, 112, 218), (88, 54, 146), g, d_))
    for i in range(5):
        t = i / 4; x0, x1 = 300 + 424 * t, 346 + 332 * t; o = naloz(o, wielokat([(x0 - 13, g + 120), (x0 + 13, g + 120), (x1 + 11, d_ - 80), (x1 - 11, d_ - 80)]).filter(ImageFilter.GaussianBlur(2)), (58, 32, 100), .60)
    o = naloz(o, ImageChops.multiply(wielokat([(230, g), (330, g), (356, d_), (300, d_)]).filter(ImageFilter.GaussianBlur(26)), sc), (226, 196, 255), .38)
    if pelny: o = naloz(o, el2, pion((206, 172, 250), (170, 128, 230), g - 66, g + 66))
    else: o = naloz(o, ImageChops.multiply(ImageChops.subtract(el, wn), maska(lambda d, s: d.rectangle([0, g * s, S * s, S * s], fill=255))), (190, 152, 240))
    return o


def komputer():
    o = Image.new("RGBA", (S, S), (0, 0, 0, 0)); nog = ImageChops.lighter(wielokat([(436, 700), (588, 700), (616, 848), (408, 848)]), zaokr(318, 832, 706, 880, 24)); ra = zaokr(66, 150, 958, 746, 56)
    o = cien(o, ImageChops.lighter(nog, ra), 0, 18, 22, .5); o = naloz(o, nog, pion((132, 92, 192), (84, 52, 138), 700, 880)); o = naloz(o, krawedz(nog, 0, 0, 6), (210, 180, 250), .5)
    o = naloz(o, ra, pion((64, 42, 98), (38, 24, 60), 150, 746)); o = naloz(o, krawedz(ra, 0, 0, 7), (196, 160, 244), .7); ek = zaokr(106, 190, 918, 706, 26)
    t = Image.open("/tmp/m/n_zwykly.png").convert("RGB").crop((900, 60, 2360, 990)).resize((812, 516), B.LANCZOS).point(lambda v: min(255, round(v * 1.35 + 10))); w = Image.new("RGB", (S, S)); w.paste(t, (106, 190)); o = naloz(o, ek, w)
    return naloz(o, ImageChops.multiply(wielokat([(106, 190), (520, 190), (300, 706), (106, 706)]), ek), (255, 255, 255), .06)


def ico(o):
    roz = (16, 20, 24, 32, 40, 48, 64, 96, 128, 256); cz = []
    for r in roz:
        i = o.resize((r, r), B.LANCZOS)
        if r <= 48: a = i.getchannel("A"); i = i.filter(ImageFilter.UnsharpMask(.7, 70, 0)); i.putalpha(a)
        b = io.BytesIO()
        if r == 256: i.save(b, "PNG"); cz.append(b.getvalue()); continue
        p = np.asarray(i)[::-1, :, [2, 1, 0, 3]].tobytes(); linia = (r + 31) // 32 * 4
        cz.append(struct.pack("<IiiHHIIiiII", 40, r, 2 * r, 1, 32, 0, len(p), 0, 0, 0, 0) + p + bytes(linia * r))
    g, dane, poz = struct.pack("<HHH", 0, 1, len(roz)), b"", 6 + 16 * len(roz)
    for r, c in zip(roz, cz): g += struct.pack("<BBBBHHII", r % 256, r % 256, 0, 0, 1, 32, len(c), poz + len(dane)); dane += c
    return g + dane


# ===== KURSORY =====
def cur(rysuj, hx, hy, rozm=(32, 48, 64)):
    """rysuj(o, r) maluje w ukladzie 0-32."""
    cz = []
    for r in rozm:
        i = rysuj(r); p = np.asarray(i)[::-1, :, [2, 1, 0, 3]].tobytes(); linia = (r + 31) // 32 * 4
        cz.append(struct.pack("<IiiHHIIiiII", 40, r, 2 * r, 1, 32, 0, len(p), 0, 0, 0, 0) + p + bytes(linia * r))
    g, dane, poz = struct.pack("<HHH", 0, 2, len(rozm)), b"", 6 + 16 * len(rozm)
    for r, c in zip(rozm, cz): g += struct.pack("<BBBBHHII", r, r, 0, 0, round(hx * r / 32), round(hy * r / 32), len(c), poz + len(dane)); dane += c
    return g + dane


def ksztalt(p, r, dodatek=None):
    s = 12; n = r * s; k = n / 32; m = Image.new("L", (n, n), 0); d = ImageDraw.Draw(m); q = [(a * k, b * k) for a, b in p]; d.polygon(q, fill=255); d.line(q + q[:2], fill=255, width=round(1.5 * k), joint="curve")
    for a, b in q: d.ellipse([a - .75 * k, b - .75 * k, a + .75 * k, b + .75 * k], fill=255)
    wn = Image.new("L", (n, n), 0); ImageDraw.Draw(wn).polygon(q, fill=255); wn = wn.filter(ImageFilter.MinFilter(3))
    o = Image.new("RGBA", (n, n), (0, 0, 0, 0)); c = Image.new("RGBA", (n, n), (6, 2, 14, 255)); c.putalpha(ImageChops.offset(m, round(.5 * k), round(.9 * k)).filter(ImageFilter.GaussianBlur(.8 * k)).point(lambda v: v * 5 // 10)); o = Image.alpha_composite(o, c)
    j = Image.new("RGBA", (n, n), (246, 236, 255, 255)); j.putalpha(m); o = Image.alpha_composite(o, j); y = np.linspace(0, 1, n)[:, None, None]; g = np.array((120, 78, 188)) * (1 - y) + np.array((44, 26, 76)) * y
    f = Image.fromarray(np.broadcast_to(g, (n, n, 3)).astype(np.uint8)).convert("RGBA"); f.putalpha(wn); o = Image.alpha_composite(o, f)
    if dodatek: dodatek(o, k)
    return o.resize((r, r), B.LANCZOS)


STRZALKA = [(2, 1.6), (2, 21.4), (6.9, 17.2), (10.2, 24.6), (13.6, 23.1), (10.4, 15.9), (16.6, 15.6)]
REKA = [(10.2, 2.6), (12.4, 2.6), (13.3, 3.6), (13.3, 10.4), (15.6, 10.2), (16.8, 11.2), (19, 11), (20.2, 12.2), (22.2, 12.2), (23.6, 13.8), (23.6, 20), (21.6, 25.2), (21.6, 28), (11.4, 28), (11.2, 25.6), (4.4, 18.2), (4.6, 16.2), (6.6, 15.8), (9.2, 17.8), (9.2, 3.6)]
def male_ciastko(o, k, cx, cy, R, zjedzone, obrot=0):
    d = ImageDraw.Draw(o); n = o.width; m = Image.new("L", o.size, 0); ImageDraw.Draw(m).ellipse([(cx - R) * k, (cy - R) * k, (cx + R) * k, (cy + R) * k], fill=255)
    e = ImageDraw.Draw(m)
    for i in range(zjedzone):
        a = -1.0 + i * .72; 
        for f, q in ((1.02, .44), (.52, .40), (.15, .36)): e.ellipse([(cx + R * f * np.cos(a) - R * q) * k, (cy + R * f * np.sin(a) - R * q) * k, (cx + R * f * np.cos(a) + R * q) * k, (cy + R * f * np.sin(a) + R * q) * k], fill=0)
    ob = m.filter(ImageFilter.MaxFilter(2 * round(.55 * k) + 1)); z = Image.new("RGBA", o.size, (52, 28, 24, 255)); z.putalpha(ob); o.alpha_composite(z); z = Image.new("RGBA", o.size, (232, 178, 114, 255)); z.putalpha(m); o.alpha_composite(z)
    c = Image.new("L", o.size, 0); d = ImageDraw.Draw(c)
    for x, y, q in ((-.42, -.38, .19), (.24, -.50, .15), (.02, .06, .20), (-.50, .30, .16), (.50, .18, .17), (.08, .60, .17)): d.ellipse([(cx + R * (x - q)) * k, (cy + R * (y - q)) * k, (cx + R * (x + q)) * k, (cy + R * (y + q)) * k], fill=255)
    z = Image.new("RGBA", o.size, (72, 38, 28, 255)); z.putalpha(ImageChops.multiply(c, m)); o.alpha_composite(z)
def puste(r): return Image.new("RGBA", (r * 12, r * 12), (0, 0, 0, 0))
def zajety(i):
    def f(r): o = puste(r); male_ciastko(o, r * 12 / 32, 16, 16, 11.5, i); return o.resize((r, r), B.LANCZOS)
    return f
def w_tle(i): return lambda r: ksztalt(STRZALKA, r, lambda o, k: male_ciastko(o, k, 22.5, 22.5, 7.2, i))
def ani(klatki, jif):
    ram = b"".join(b"icon" + struct.pack("<I", len(c)) + c + bytes(len(c) % 2) for c in klatki); n = len(klatki)
    tr = b"ACON" + b"anih" + struct.pack("<IIIIIIIIII", 36, 36, n, n, 0, 0, 0, 0, jif, 1) + b"LIST" + struct.pack("<I", len(ram) + 4) + b"fram" + ram
    return b"RIFF" + struct.pack("<I", len(tr)) + tr


if __name__ == "__main__":
    import pathlib
    K = pathlib.Path("/tmp/m/ik"); K.mkdir(exist_ok=True)
    f, k0, k1, pc = folder(), kosz(False), kosz(True), komputer()
    for n, o in (("folder", f), ("kosz", k0), ("kosz_pelny", k1), ("komputer", pc)): (K / f"{n}.ico").write_bytes(ico(o)); o.save(K / f"{n}.png")
    (K / "strzalka.cur").write_bytes(cur(lambda r: ksztalt(STRZALKA, r), 1.6, 1.2)); (K / "reka.cur").write_bytes(cur(lambda r: ksztalt(REKA, r), 11.2, 2.2))
    kol = [0, 1, 2, 3, 4, 5, 6]
    (K / "zajety.ani").write_bytes(ani([cur(zajety(i), 16, 16, (32, 48)) for i in kol], 14)); (K / "w_tle.ani").write_bytes(ani([cur(w_tle(i), 1.6, 1.2, (32, 48)) for i in kol], 14))
    # arkusz do obejrzenia na jego tapecie
    t = Image.open("/tmp/m/n_zwykly.png").convert("RGBA").crop((300, 200, 1700, 1100)); x = 20
    for o in (f, k0, k1, pc): t.alpha_composite(o.resize((320, 320), B.LANCZOS), (x, 10)); x += 340
    x = 30
    for o in (f, k0, k1, pc):
        for r in (96, 48, 32, 16): t.alpha_composite(o.resize((r, r), B.LANCZOS), (x, 360)); x += r + 14
        x += 40
    x = 30
    for q in [ksztalt(STRZALKA, 128), ksztalt(REKA, 128)] + [zajety(i)(128) for i in (0, 2, 5)] + [w_tle(1)(128)]: t.alpha_composite(q, (x, 500)); x += 150
    x = 30
    for q in [ksztalt(STRZALKA, 32), ksztalt(REKA, 32)] + [zajety(i)(32) for i in kol] + [w_tle(1)(32)]: t.alpha_composite(q, (x, 680)); x += 60
    t.convert("RGB").save("/tmp/m/ikony.png"); print({p.name: p.stat().st_size for p in K.glob("*.*") if p.suffix != ".png"})
