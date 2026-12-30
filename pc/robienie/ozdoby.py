"""Ozdoby na gorna krawedz okien folderow: paski z ozdobnymi koncami i figurki. Wszystko w skali 2x."""
import sys, pathlib
import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter
sys.argv = sys.argv[:1]
import scena
from scena import Szum, gladko, lerp, rozmyj
S = 2; GORA, DOL, BOK = 46, 34, 10                       # nad krawedzia, pod krawedzia, poza boki okna (w pikselach okna)
SZER = 2560; W, H = (SZER + 2 * BOK) * S, (GORA + DOL) * S
Y, X = np.mgrid[0:H, 0:W].astype(np.float32); X = X / S - BOK; Y = Y / S - GORA         # wspolrzedne okna: krawedz to y=0
K = pathlib.Path("/tmp/m/oz"); K.mkdir(exist_ok=True)


def smin(a, b, k): h = np.clip(.5 + .5 * (b - a) / k, 0, 1); return lerp(b, a, h) - k * h * (1 - h)
def okno(x0, x1): return slice(max(0, int((x0 + BOK) * S)), min(W, int((x1 + BOK) * S)))
def kapsula(d, x, y0, y1, r0, r1, k):
    """Kropla: zwezajacy sie sopel albo sciekajaca polewa, doklejona miekko."""
    o = okno(x - r0 * 3 - 12, x + r0 * 3 + 12); px, py = X[:, o] - x, Y[:, o]
    t = np.clip((py - y0) / max(.01, y1 - y0), 0, 1); d[:, o] = smin(d[:, o], np.hypot(px, py - lerp(y0, y1, t)) - lerp(r0, r1, t), k)


def brzeg(x): return np.minimum(x, SZER - x)                # odleglosc od konca okna
def krawedzie(d, zapas=5, r=9):
    """Zaokraglone konce, wystajace troche poza okno."""
    return np.maximum(d, -(brzeg(X) + zapas) + 0) if r == 0 else -smin(-d, brzeg(X) + zapas, r)


def cieniuj(d, T, kolor, polysk, chropo=None, L=(.45, -.62, .64)):
    a = np.clip(.5 - d * S / 1.0, 0, 1); q = np.clip(-d / T, 0, 1); z = T * np.sqrt(1 - (1 - q) ** 2)
    if chropo is not None: z = z + chropo
    gy, gx = np.gradient(z, 1 / S); N = np.dstack([-gx, -gy, np.ones_like(z)]); N /= np.linalg.norm(N, axis=2, keepdims=True); L = np.array(L) / np.linalg.norm(L); hv = L + [0, 0, 1]; hv /= np.linalg.norm(hv)
    dif = np.clip((N * L).sum(2), 0, 1); sp = np.clip((N * hv).sum(2), 0, 1) ** polysk
    return a, dif, sp


def na_obraz(rgb, a): return Image.fromarray((np.clip(np.dstack([rgb, a]), 0, 1) * 255 + .5).astype(np.uint8), "RGBA")
def pod_cien(im, sila=.45, dy=2.2, roz=2.2):
    """Miekki cien na belce okna."""
    a = im.getchannel("A"); c = ImageChops.offset(a, 0, round(dy * S)).filter(ImageFilter.GaussianBlur(roz * S)); c = np.asarray(c, np.float32) / 255 * sila * gladko(-1.5, 1.5, Y); o = na_obraz(np.zeros((H, W, 3)), c); return Image.alpha_composite(o, im)


def snieg():
    sz = Szum(3); r = np.random.default_rng(2); x = X[0]
    g = 12.5 + 6.5 * sz.fbm(x / 95, x * 0 + 2, 3) + 1.3 * sz.fbm(x / 17, x * 0 + 5, 2) + 8 * np.exp(-((x % 470 - 230) / 85) ** 2); g = np.clip(g, 7, 30) * gladko(-9, 26, brzeg(x)) ** .55
    b = 4.0 + 2.2 * sz.fbm(x / 30, x * 0 + 9, 3); d = np.maximum(-(Y + g), Y - b) * .82
    d = krawedzie(d, 6, 8); p = 14
    while p < SZER - 8:
        bl = min(p - 0, SZER - p); mx = 6 if p < 150 else 5.5 if SZER - p < 150 else 19
        l = r.uniform(.22, 1) ** 1.6 * mx + 2; g_ = r.uniform(1.5, 2.7) * (.65 + l / 26); kapsula(d, p, 1.5, 3 + l, g_, .28, 2.4); p += r.uniform(7, 38)
    ch = .22 * sz.fbm(X / 3.2, Y / 3.2, 3); a, dif, sp = cieniuj(d, 7.5, None, 30, ch)
    lod = gladko(3.5, 8, Y)[..., None]; kol = lerp(np.array([.62, .66, .90]), np.array([1.0, .99, 1.0]), gladko(.30, .95, dif)[..., None]); kl = lerp(np.array([.42, .52, .84]), np.array([.86, .93, 1.]), gladko(.2, .95, dif)[..., None]); kol = lerp(kol, kl, lod) + sp[..., None] * lerp(.10, .8, lod)
    isk = (np.random.default_rng(1).uniform(0, 1, d.shape) > .9975) * (dif > .5) * (Y < 2); kol = kol + rozmyj(isk.astype(np.float32), .8)[..., None] * 1.6
    return pod_cien(na_obraz(kol, a * lerp(1., .90, lod[..., 0])))


def polewa(baza, jasna, polysk, sila, ziarno, posypka=None, gest=(15, 40)):
    sz = Szum(ziarno); r = np.random.default_rng(ziarno); x = X[0]
    g = (5.0 + 1.5 * sz.fbm(x / 60, x * 0 + 1, 2)) * gladko(-7, 10, brzeg(x)) ** .5; b = 5.0 + 1.4 * sz.fbm(x / 34, x * 0 + 4, 2); d = np.maximum(-(Y + g), Y - b) * .9; d = krawedzie(d, 5, 7); p = 12
    while p < SZER - 8:
        mx = 4.5 if p < 150 or SZER - p < 150 else 18; l = r.uniform(.15, 1) ** 1.3 * mx; q = r.uniform(3.2, 5.6) * (1 if mx > 9 else .85); kapsula(d, p, 1, 4 + l, q * .92, q * r.uniform(.92, 1.12), 4.5); p += r.uniform(*gest)
    a, dif, sp = cieniuj(d, 5.4, None, polysk); kol = lerp(np.array(baza), np.array(jasna), gladko(.25, 1, dif)[..., None]) + sp[..., None] * np.array([1, .92, .88]) * sila
    im = pod_cien(na_obraz(kol, a), .5)
    if posypka:
        d_ = ImageDraw.Draw(im); p = 10
        while p < SZER - 10:
            yy = r.uniform(-2.0, 2.6); t = r.uniform(0, 3.14); c, s = np.cos(t) * 2.1, np.sin(t) * 2.1; q = [((p + k * c + BOK) * S, (yy + k * s + GORA) * S) for k in (-1, 1)]; d_.line(q, fill=posypka[r.integers(len(posypka))] + (255,), width=3); p += r.uniform(5, 15)
    return im


def rysuj4(f, w, h):
    """Drobne rysunki w 4x wiekszej rozdzielczosci. f(d, k): k = piksele na piksel okna."""
    s = 4 * S; m = Image.new("RGBA", (w * s, h * s), (0, 0, 0, 0)); f(ImageDraw.Draw(m), s, m); return m.resize((w * S, h * S), Image.LANCZOS)


def kafelki(f, okres):
    """Powtarzalny wzor. Zwraca pas, w ktorym kazdy kafelek ma dokladnie `okres` pikseli okna."""
    n = SZER // okres; k = rysuj4(lambda d, s, m: f(d, s, m, okres), okres * 3, GORA + DOL); im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    for i in range(n): w = Image.new("RGBA", (W, H), (0, 0, 0, 0)); w.paste(k.crop((okres * S, 0, okres * 2 * S, H)), ((BOK + i * okres) * S, 0)); im = Image.alpha_composite(im, w) if False else ImageChops.add(im, w)
    return im, n


def lampki(d, s, m, P, f=0):
    moc = lambda j: .30 + .70 * (.5 + .5 * np.cos(2 * np.pi * (f / 8 + j / 4)))
    kol = [(255, 206, 120), (206, 150, 255), (255, 150, 186), (255, 236, 200)]
    lin = lambda x: GORA - 14 + 8.5 * (1 - ((x % P) / P * 2 - 1) ** 2)
    pk = [(x * s, lin(x + 1e-6) * s) for x in np.arange(0, P * 3 + .1, .5)]; d.line(pk, fill=(64, 40, 88, 255), width=round(1.25 * s), joint="curve"); d.line([(a, b - .3 * s) for a, b in pk], fill=(150, 112, 190, 255), width=round(.45 * s))
    gl = Image.new("RGBA", m.size, (0, 0, 0, 0)); g = ImageDraw.Draw(gl); poz = [(i, j) for i in range(-1, 5) for j in range(4)]
    for i, j in poz:
        x = (i + (j + .5) / 4) * P; y = lin(x) + 4.6; c = kol[j]; g.ellipse([(x - 6.5) * s, (y - 6.5) * s, (x + 6.5) * s, (y + 6.5) * s], fill=c + (round(190 * moc(j)),))
    m.alpha_composite(gl.filter(ImageFilter.GaussianBlur(2.6 * s)))
    for i, j in poz:
        x = (i + (j + .5) / 4) * P; y = lin(x) + 4.6; c = kol[j]; d.rounded_rectangle([(x - 1.2) * s, (y - 5) * s, (x + 1.2) * s, (y - 2) * s], .6 * s, fill=(58, 36, 80, 255)); d.ellipse([(x - 2.5) * s, (y - 3) * s, (x + 2.5) * s, (y + 3.6) * s], fill=tuple(round(v * (.42 + .58 * moc(j))) for v in c) + (255,)); d.ellipse([(x - 1.5) * s, (y - 2) * s, (x + 1.2) * s, (y + 1.4) * s], fill=tuple(round(q * (1 - moc(j)) * .55 + v * moc(j)) for q, v in zip(c, (255, 252, 240))) + (255,))
    for i in range(0, 4): x = i * P; d.rectangle([(x - .8) * s, (GORA - 14) * s, (x + .8) * s, (GORA + .5) * s], fill=(168, 116, 66, 255)); d.ellipse([(x - 2.2) * s, (GORA - 17) * s, (x + 2.2) * s, (GORA - 12.6) * s], fill=(232, 190, 110, 255), outline=(120, 80, 40, 255), width=round(.4 * s))


def choragiewki(d, s, m, P, f=0):
    wiatr = lambda i: 1.5 * np.sin(2 * np.pi * (f / 8 + i / 4))
    kol = [((190, 140, 246), (146, 96, 214)), ((255, 170, 120), (232, 124, 82)), ((255, 132, 168), (222, 88, 134)), ((250, 214, 134), (232, 176, 84))]; q = P / 4
    lin = lambda x: GORA - 15 + 4.0 * (1 - ((x % P) / P * 2 - 1) ** 2)
    c = Image.new("RGBA", m.size, (0, 0, 0, 0)); cd = ImageDraw.Draw(c)
    for prz in (0, 1):
        for i in range(-4, 17):
            x = (i + .5) * q; y = lin(x); w = q * .40; a, b = lin(x - w), lin(x + w); (j, t) = kol[i % 4]
            if prz == 0: cd.polygon([((x - w) * s, (a + 1.8) * s), ((x + w) * s, (b + 1.8) * s), ((x + wiatr(i)) * s, (y + 15.5) * s)], fill=(0, 0, 0, 120))
            else: d.polygon([((x - w) * s, a * s), ((x + w) * s, b * s), ((x + wiatr(i)) * s, (y + 13.6) * s)], fill=j + (255,)); d.polygon([(x * s, y * s), ((x + w) * s, b * s), ((x + wiatr(i)) * s, (y + 13.6) * s)], fill=t + (255,)); d.ellipse([(x - 1.2) * s, (y + 3) * s, (x + 1.2) * s, (y + 5.4) * s], fill=(255, 246, 236, 215))
        if prz == 0: m.alpha_composite(c.filter(ImageFilter.GaussianBlur(1.1 * s)))
    pk = [(x * s, lin(x + 1e-6) * s) for x in np.arange(0, P * 3 + .1, .5)]; d.line(pk, fill=(250, 238, 226, 255), width=round(1.3 * s), joint="curve")
    for i in range(0, 4): x = i * P; d.rectangle([(x - .8) * s, (GORA - 15) * s, (x + .8) * s, (GORA + .5) * s], fill=(236, 206, 176, 255)); d.ellipse([(x - 2) * s, (GORA - 17.6) * s, (x + 2) * s, (GORA - 13.6) * s], fill=(255, 226, 170, 255))


def ciasteczko(r):
    c = scena.ciastko(74, Szum(31)); a = np.clip(c[..., 3:], 0, 1); k = np.clip(c[..., :3] / np.maximum(a, .02) * 1.15, 0, 1) ** (1 / 2.2); im = na_obraz(k, a[..., 0]); n = round(r * 2.3 * S); return im.resize((n, n), Image.LANCZOS)


def dynia(r):
    n = r * 3 * S * 2; o = np.zeros((n, n, 3)); yy, xx = np.mgrid[0:n, 0:n]; old = scena.W, scena.H; scena.W = scena.H = n
    u, v = (xx - n / 2) / (n / 3), (yy - n / 2) / (n / 3) / .84; q = np.hypot(u, v); a = gladko(1.02, .97, q); ko = np.sqrt(np.clip(1 - q * q, 0, 1)); zeb = .66 + .34 * np.abs(np.cos(u * 4.6 / (.92 + .35 * ko))); kol = (zeb * (.42 + .72 * ko * np.clip(.7 + .4 * (u - v), .3, 1.2)))[..., None] * np.array([1., .50, .12])
    def tr(cx, cy, w, h): return (np.abs(u - cx) < w * np.clip((v - cy + h) / (2 * h), 0, 1)) & (np.abs(v - cy) < h)
    tw = tr(-.36, -.16, .22, .18) | tr(.36, -.16, .22, .18) | ((np.abs(u) < .62) & (v > .20) & (v < .60 - .60 * u * u) & ~((np.abs(np.abs(u) - .2) < .08) & (v < .34))); og = (np.abs(u - .04 - .16 * (v + 1)) < .10) & (v < -.86) & (v > -1.26)
    kol = np.where(tw[..., None], np.array([1., .90, .42]), kol); kol = np.where(og[..., None], np.array([.30, .40, .16]), kol); scena.W, scena.H = old; m = na_obraz(np.clip(kol, 0, 1), np.maximum(a, og)); return m.resize((n // 2, n // 2), Image.LANCZOS)


def pajeczyna(d, s, m):
    c, w = (232, 222, 246, 135), round(.55 * s); kat = [0, .30, .62, .95, 1.27, 1.57]; dl = [74, 60, 50, 44, 40, 36]
    for a, l in zip(kat, dl): d.line([(0, 0), (l * np.cos(a) * s, l * np.sin(a) * s)], fill=c, width=w)
    for t in (.24, .42, .60, .78, .95):
        for (a, l), (b, k) in zip(zip(kat, dl), zip(kat[1:], dl[1:])):
            p, q = np.array([l * t * np.cos(a), l * t * np.sin(a)]), np.array([k * t * np.cos(b), k * t * np.sin(b)]); sr = (p + q) / 2 * .86; d.line([tuple((p * (1 - u) ** 2 + 2 * sr * u * (1 - u) + q * u * u) * s) for u in np.linspace(0, 1, 9)], fill=c, width=w)


def pajak(d, s, m):
    d.line([(13 * s, 0), (13 * s, 17 * s)], fill=(226, 214, 244, 210), width=round(.6 * s))
    for zn in (-1, 1):
        for i, (a, b) in enumerate(((-7, -3.5), (-3.2, -1.4), (1.6, 1.4), (5.6, 4))): d.line([(13 * s, (20 + i * .8) * s), ((13 + zn * 5.8) * s, (20 + a * .75) * s), ((13 + zn * (9 - abs(a) * .25)) * s, (22 + a * .55 + 3) * s)], fill=(24, 14, 34, 255), width=round(1. * s), joint="curve")
    d.ellipse([8.4 * s, 18.4 * s, 17.6 * s, 27.6 * s], fill=(38, 24, 54, 255), outline=(120, 86, 160, 255), width=round(.4 * s)); d.ellipse([10.2 * s, 15.6 * s, 15.8 * s, 20.6 * s], fill=(38, 24, 54, 255))
    for zn in (-1, 1): d.ellipse([(13 + zn * 1.3 - .8) * s, 17 * s, (13 + zn * 1.3 + .8) * s, 18.6 * s], fill=(255, 190, 80, 255))
    d.polygon([(11.4 * s, 21.6 * s), (14.6 * s, 21.6 * s), (13 * s, 23.4 * s)], fill=(255, 150, 60, 255)); d.polygon([(13 * s, 22.8 * s), (11.4 * s, 25.2 * s), (14.6 * s, 25.2 * s)], fill=(255, 150, 60, 255))


def balony(d, s, m):
    for x, y, r, j, t in ((13, 14, 9.5, (200, 152, 255), (132, 84, 204)), (43, 13, 9.5, (255, 156, 184), (214, 82, 130)), (28, 11, 10.5, (255, 200, 124), (226, 138, 72))):
        d.line([(x * s, (y + r) * s), ((x * .5 + 14) * s, 45 * s)], fill=(240, 230, 246, 230), width=round(.6 * s)); g = Image.new("L", m.size, 0); ImageDraw.Draw(g).ellipse([(x - r * .88) * s, (y - r) * s, (x + r * .88) * s, (y + r * 1.04) * s], fill=255)
        yy, xx = np.mgrid[0:m.size[1], 0:m.size[0]] / s; q = np.clip(np.hypot(xx - x - r * .28, yy - y + r * .34) / r / 1.35, 0, 1)[..., None]; k = Image.fromarray((np.array(j) * (1 - q) + np.array(t) * q).astype(np.uint8)).convert("RGBA"); k.putalpha(g); m.alpha_composite(k)
        d.polygon([(x * s, (y + r * .96) * s), ((x - 1.6) * s, (y + r * 1.2) * s), ((x + 1.6) * s, (y + r * 1.2) * s)], fill=t + (255,)); d.ellipse([(x + r * .20) * s, (y - r * .66) * s, (x + r * .50) * s, (y - r * .22) * s], fill=(255, 255, 255, 170))


def gwiazdki(d, s, m):
    g = Image.new("RGBA", m.size, (0, 0, 0, 0)); e = ImageDraw.Draw(g); L = ((13, 28, 9, .2), (30, 33, 6.5, -.25), (41, 24, 4.5, .1))
    def p(x, y, r, f): return [((x + (r if i % 2 == 0 else r * .46) * np.sin(i * np.pi / 5 + f)) * s, (y - (r if i % 2 == 0 else r * .46) * np.cos(i * np.pi / 5 + f)) * s) for i in range(10)]
    for x, y, r, f in L: e.ellipse([(x - r * 1.3) * s, (y - r * 1.3) * s, (x + r * 1.3) * s, (y + r * 1.3) * s], fill=(255, 196, 110, 120))
    m.alpha_composite(g.filter(ImageFilter.GaussianBlur(3 * s)))
    for x, y, r, f in L:
        q = p(x, y, r, f); d.polygon(q, fill=(255, 212, 120, 255), outline=(170, 108, 48, 255), width=round(.5 * s))
        for i in range(0, 10, 2): d.polygon([(x * s, y * s), q[i], q[(i + 1) % 10]], fill=(255, 238, 178, 255))


def pajak_nitka(d, s, m):
    """Pajak na dlugiej nitce; Ciastek opuszcza go i podciaga."""
    w = Image.new("RGBA", m.size, (0, 0, 0, 0)); pajak(ImageDraw.Draw(w), s, w); m.paste(w, (0, 8 * s)); d.line([(13 * s, 0), (13 * s, 24 * s)], fill=(226, 214, 244, 210), width=round(.6 * s))


def jasniej(im, ile): a = im.getchannel("A"); o = im.convert("RGB").point(lambda v: min(255, round(v * ile))).convert("RGBA"); o.putalpha(a); return o


if __name__ == "__main__":
    import json
    for p in K.iterdir(): p.unlink()
    KL = 8; P, okres = {}, {"sylwester": 64, "urodziny": 80}
    snieg().save(K / "okno_swieta.png", optimize=True); polewa((.200, .092, .062), (.56, .300, .195), 26, .70, 5, [(206, 160, 255), (255, 214, 150), (255, 176, 196), (250, 244, 250)]).save(K / "okno_zwykly.png", optimize=True)
    polewa((.200, .085, .32), (.58, .32, .84), 24, .70, 9, None, (18, 50)).save(K / "okno_halloween.png", optimize=True)
    for n, f in (("sylwester", lampki), ("urodziny", choragiewki)):          # tu wystarczy jeden kafelek na klatke
        for i in range(KL): rysuj4(lambda d, s, m: f(d, s, m, okres[n], i), okres[n] * 3, GORA + DOL).crop((okres[n] * S, 0, okres[n] * 2 * S, H)).save(K / f"kafel_{n}_{i}.png", optimize=True)
    # [obraz, gdzie, x, nad krawedzia, kolysanie w gore i w dol, przechyl w stopniach, faza]
    F = {"zwykly": [("cz", ciasteczko(13), "p", 178, 15, 0, 9, 0)],
         "halloween": [("pa", rysuj4(pajeczyna, 78, 40), "l", 0, 0, 0, 0, 0), ("d2", dynia(8), "p", 206, 10.5, 0, 5, .3), ("d", dynia(12), "p", 176, 14.5, 0, 4, 0), ("pj", rysuj4(pajak_nitka, 26, 40), "s", .42, 9, 5, 0, 0)],
         "urodziny": [("b", rysuj4(balony, 56, 46), "p", 214, 21, 2, 3, 0)], "sylwester": [("g", rysuj4(gwiazdki, 52, 46), "p", 212, 30, 1.2, 5, 0)], "swieta": []}
    opis = {}
    for n, l in F.items():
        opis[n] = {"okres": okres.get(n, 0), "snieg": n == "swieta", "figurki": []}
        for nz, im, *reszta in l: im.save(K / f"fig_{n}_{nz}.png", optimize=True); opis[n]["figurki"].append([f"fig_{n}_{nz}.png", *reszta])
    (K / "okna.json").write_text(json.dumps({"gora": GORA, "dol": DOL, "bok": BOK, "szer": SZER, "skala": S, "klatki": KL, "wersje": opis})); print(sum(p.stat().st_size for p in K.iterdir()) // 1024, "KB")
