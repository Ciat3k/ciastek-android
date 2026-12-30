"""Rysuje tapety motywu (tylko u nas, Ciastek dostaje gotowe obrazy). Prawdziwy teren 3D, ciastko z wypuklosciami, jezioro z odbiciem."""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
W, H = 2560, 1440
rng = np.random.default_rng(12)


def lerp(a, b, t): return a + (b - a) * t
def gladko(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)


class Szum:
    """Szum gradientowy (Perlin), powtarzalny."""
    def __init__(s, ziarno):
        r = np.random.default_rng(ziarno); s.p = np.concatenate([r.permutation(512)] * 3).astype(np.int32)
        a = r.uniform(0, 2 * np.pi, 512); s.gx, s.gy = np.cos(a).astype(np.float32), np.sin(a).astype(np.float32)
    def __call__(s, x, y):
        xi, yi = np.floor(x).astype(np.int32), np.floor(y).astype(np.int32)
        xf, yf = (x - xi).astype(np.float32), (y - yi).astype(np.float32); xi &= 511; yi &= 511
        u, v = xf ** 3 * (xf * (xf * 6 - 15) + 10), yf ** 3 * (yf * (yf * 6 - 15) + 10)
        def g(a, b, dx, dy):
            h = s.p[s.p[xi + a] + yi + b] & 511; return s.gx[h] * dx + s.gy[h] * dy
        return lerp(lerp(g(0, 0, xf, yf), g(1, 0, xf - 1, yf), u), lerp(g(0, 1, xf, yf - 1), g(1, 1, xf - 1, yf - 1), u), v) * 1.45
    def fbm(s, x, y, n=6, z=.5):
        o, a = 0, 1.
        for i in range(n): o = o + a * s(x + 17.3 * i, y - 9.1 * i); x, y, a = x * 2.03, y * 2.03, a * z
        return o
    def grzbiety(s, x, y, n=8):
        """Ostre granie i zleby, jak w prawdziwych gorach."""
        o, a, w = 0, .5, 1.
        for i in range(n):
            v = (1 - np.abs(s(x + 5.7 * i, y + 3.3 * i))) ** 2 * w
            w = np.clip(v * 1.9, 0, 1); o = o + v * a; x, y, a = x * 2.07, y * 2.07, a * .49
        return o


def rozmyj(a, r):
    if a.ndim == 3: return np.dstack([rozmyj(a[..., i], r) for i in range(a.shape[2])])
    m = max(1e-6, float(a.max()))
    k = max(1, int(r / 6))
    im = Image.fromarray((a / m).astype(np.float32), "F")
    if k > 1: im = im.resize((a.shape[1] // k, a.shape[0] // k), Image.BOX)
    x = np.asarray(im)
    s = r / k; n = int(3 * s) + 1; j = np.exp(-.5 * (np.arange(-n, n + 1) / s) ** 2); j /= j.sum()
    for os in (0, 1):
        p = np.pad(x, [(n, n) if i == os else (0, 0) for i in (0, 1)], "edge"); c = 0
        for i, w in enumerate(j): c = c + w * (p[i:i + x.shape[0]] if os == 0 else p[:, i:i + x.shape[1]])
        x = c
    return np.asarray(Image.fromarray(x.astype(np.float32), "F").resize((a.shape[1], a.shape[0]), Image.BICUBIC)) * m


NASTROJE = {      # niebo: gora, srodek, horyzont; ksiezyc: kolor poswiaty; mgla
    "zwykly": dict(niebo=[(9, 7, 20), (31, 21, 54), (92, 58, 104), (176, 108, 122)], blask=(255, 196, 150), mgla=(118, 76, 122), snieg=.30, sila=1.),
    "swieta": dict(niebo=[(8, 9, 24), (28, 26, 62), (84, 66, 122), (160, 124, 156)], blask=(255, 212, 176), mgla=(126, 104, 156), snieg=1., sila=1.05),
    "sylwester": dict(niebo=[(8, 6, 19), (28, 18, 52), (82, 48, 100), (146, 86, 122)], blask=(255, 190, 150), mgla=(104, 66, 122), snieg=.55, sila=.95),
    "halloween": dict(niebo=[(10, 6, 16), (36, 18, 40), (112, 48, 62), (206, 104, 58)], blask=(255, 158, 84), mgla=(136, 66, 66), snieg=0., sila=1.1),
    "urodziny": dict(niebo=[(10, 7, 22), (36, 22, 60), (108, 62, 114), (206, 122, 130)], blask=(255, 200, 156), mgla=(132, 80, 128), snieg=.25, sila=1.05),
}
HOR = .640                       # horyzont (czesc wysokosci)
KX, KY, KR = .660, .270, 74      # ciastko: srodek i promien w pikselach 1440p


def niebo(n, sz):
    y = np.linspace(0, 1, H)[:, None] / HOR; x = np.linspace(0, 1, W)[None]
    pts = [0, .42, .80, 1.0]
    o = np.dstack([np.interp(y[:, 0], pts, [k[i] for k in n["niebo"]])[:, None].repeat(W, 1) for i in range(3)]).astype(np.float32) / 255
    o = o ** 2.2
    X, Y = np.meshgrid(np.arange(W) / H, np.arange(H) / H)
    X, Y = X.astype(np.float32), Y.astype(np.float32)
    # droga mleczna, skosnie od lewego dolu do prawej gory
    d = (Y - .36 + (X - .75) * .42); wid = np.exp(-(d / .15) ** 2)
    c = sz.fbm(X * 3.2 + 3, Y * 3.2, 7, .55); c2 = sz.fbm(X * 7 + 9, Y * 7 + sz(X * 3, Y * 3) * .6, 6, .55)
    ml = wid * np.clip(.42 + .75 * c, 0, 1.4) * (1 - .75 * gladko(.02, .5, c2) * np.exp(-(d / .07) ** 2))
    wys = np.clip(1 - Y / HOR, 0, 1) ** .6
    o += (ml * wys)[..., None] * np.array([.030, .022, .052], np.float32)
    # gwiazdy
    g = np.zeros((H, W), np.float32)
    ile = 5200; gx, gy = rng.uniform(0, W, ile), rng.uniform(0, H * HOR, ile)
    jas = rng.pareto(1.7, ile) * .035 + .02
    wm = wid[gy.astype(int), gx.astype(int)]; ok = rng.uniform(0, 1, ile) < .35 + .8 * wm
    for a, b, j in zip(gx[ok], gy[ok], np.clip(jas[ok], 0, 1.3)):
        a0, b0 = int(a), int(b); fa, fb = a - a0, b - b0
        if a0 < W - 1 and b0 < H - 1:
            j *= max(0, 1 - b / (H * HOR)) ** .7
            g[b0:b0 + 2, a0:a0 + 2] += j * np.outer((1 - fb, fb), (1 - fa, fa))
    g = g * .75 + rozmyj(g, 1.1) * 3.2 + rozmyj(np.clip(g - .25, 0, 9), 5) * 26
    o += g[..., None] * np.array([1., .93, 1.05], np.float32)
    return o, X, Y


def ciastko(R, sz):
    """Kula splaszczona, z chropowata skorka, peknieciami, czekolada i ugryzieniem. Zwraca (kolor liniowo, alfa)."""
    s = 4; n = int(2.3 * R * s); u = (np.arange(n) / n * 2.3 - 1.15).astype(np.float32); x, y = np.meshgrid(u, u); r = np.hypot(x, y); kat = np.arctan2(y, x)
    brzeg = .96 + .018 * np.sin(3 * kat + .6) + .012 * np.sin(5 * kat + 2) + .02 * sz.fbm(np.cos(kat) * 2.2 + 5, np.sin(kat) * 2.2, 4)
    q = r / brzeg
    h = .30 * np.sqrt(np.clip(1 - q ** 3.2, 0, 1))
    h += .026 * sz.fbm(x * 2.6 + 2, y * 2.6, 4, .50) + .0042 * sz.fbm(x * 13, y * 13 + 4, 3, .5)
    pek = 1 - np.abs(sz.fbm(x * 2.4 + 11, y * 2.4 + 6, 4, .55)); h -= .034 * gladko(.965, 1, pek) * gladko(.95, .5, q)
    al = gladko(1.0, .985, q)
    # ugryzienie: trzy zeby
    ug = np.ones_like(r) * 9
    for a, b, c in ((.60, -.86, .30), (.88, -.56, .27), (1.02, -.24, .22)):
        ug = np.minimum(ug, np.hypot(x - a, y - b) - c - .018 * sz.fbm(x * 11, y * 11, 3))
    al = al * gladko(-.004, .012, ug); wn = np.exp(-np.clip(ug, 0, 9) / .045); h -= .10 * wn
    czek = np.zeros_like(r); r2 = np.random.default_rng(5)
    for a, b, c in ((-.36, -.50, .145), (.18, -.56, .115), (-.62, .02, .135), (-.06, -.04, .165), (.48, .02, .14), (-.34, .46, .155), (.20, .50, .135), (.60, .42, .10), (-.02, .80, .085),
                    (-.70, .40, .07), (.27, -.24, .06), (-.10, -.80, .075), (-.78, -.32, .06)):
        t = r2.uniform(0, 6.3); dx, dy = x - a, y - b; e, f = dx * np.cos(t) + dy * np.sin(t), -dx * np.sin(t) + dy * np.cos(t)
        k = (np.abs(e / (c * 1.10)) ** 2.1 + np.abs(f / (c * .88)) ** 2.1) ** (1 / 2.1) + .17 * sz(x * 5 + a * 30, y * 5)
        k = np.maximum(k, 0); m = gladko(1.04, .92, k); czek = np.maximum(czek, m); h = lerp(h, h * .85 + .040 + .060 * np.sqrt(np.clip(1 - k ** 2.2, 0, 1)), m); h -= .012 * gladko(.20, .0, np.abs(k - 1.08)) * (1 - m)
    dy_, dx_ = np.gradient(h, 2.3 / n); N = np.dstack([-dx_, -dy_, np.ones_like(h) * .80]); N /= np.linalg.norm(N, axis=2, keepdims=True)
    L = np.array([.58, -.50, .64]); L /= np.linalg.norm(L)
    dif = np.clip((N * L).sum(2), 0, 1); hv = L + [0, 0, 1]; hv = hv / np.linalg.norm(hv); sp = np.clip((N * hv).sum(2), 0, 1)
    pie = .5 + .5 * sz.fbm(x * 3 + 7, y * 3 + 7, 5)
    kol = lerp(np.array([.60, .30, .115]), np.array([.80, .50, .235]), np.clip(pie, 0, 1)[..., None]) * (1 - .45 * gladko(.70, 1, q))[..., None]
    kol = lerp(kol, np.array([.88, .62, .36]), (wn * .55)[..., None])
    kol = lerp(kol, np.array([.050, .020, .013]), czek[..., None])
    ao = 1 - .35 * np.clip(rozmyj(h, 10) - h, 0, .05)[..., None] / .05
    o = kol * (dif[..., None] * np.array([1.25, 1.08, .90]) + np.array([.10, .060, .125])) * ao
    o += (czek * sp ** 26 * .30 + (1 - czek) * sp ** 14 * .035)[..., None] * np.array([1, .86, .74])
    kr = (np.clip(1 - N[..., 2], 0, 1) ** 2.2 * gladko(.55, 1, q) * np.clip(-(x * .4 - y * .5) + .3, 0, 1))[..., None] * np.array([.24, .12, .34]); o += kr * .8
    o = np.dstack([o * al[..., None], al]); m = n // s
    return o[:m * s, :m * s].reshape(m, s, m, s, 4).mean((1, 3))


def chmury(o, X, Y, sz, n, przed):
    """Cienkie pasma chmur podswietlone przez ciastko."""
    dk = np.hypot(X - KX * W / H, (Y - KY) * 1.0)
    w = sz.fbm(X * 1.1 + 4, Y * 3.0 + 1, 3) * .13
    if przed: c = sz.fbm(X * 1.5 + 21, Y * 9.5 + w * 3 + 3, 7, .55); pas = np.exp(-((Y - .335) / .050) ** 2)
    else: c = sz.fbm(X * 1.25 + 2, Y * 6.0 + w * 3, 7, .55); pas = np.exp(-((Y - .46) / .11) ** 2) + .35 * np.exp(-((Y - .20) / .08) ** 2)
    a = gladko(.02, .85, c) * pas * (.55 if przed else .62) * lerp(.55, 1, gladko(.2, 1.0, X))
    sw = np.exp(-dk / .11) * .55 + np.exp(-dk / .38) * .085
    b = np.array(n["blask"], np.float32) / 255; m = (np.array(n["mgla"], np.float32) / 255) ** 2.2
    kol = m * .40 + sw[..., None] * lerp(b ** 1.6, m * 3, .35) * .62
    return o * (1 - a[..., None]) + kol * a[..., None]


def teren(o, X, Y, n, nazwa):
    """Kazda kolumna to promien w glab: teren 3D z jeziorem, oswietlony zza prawego gornego rogu."""
    s = Szum(77); s2 = Szum(5); ilz = 1500
    z = 1.15 * (60 / 1.15) ** (np.linspace(0, 1, ilz)) ; kol = np.arange(W); ux = (kol / W - .5) * 1.62
    Z, U = np.meshgrid(z, ux, indexing="ij"); P = (U * Z).astype(np.float32); Q = Z.astype(np.float32)
    def wysokosc(p, q):
        g = s.grzbiety(p * .125 + 3.1, q * .125 + 1.7, 9) - .56
        daleko = gladko(7, 26, q)
        dol = np.exp(-((p - .10 * q - .5) / (1.6 + .20 * q)) ** 2)                 # dolina prowadzi wzrok pod ciastko
        b = lerp(.55, 5.2, daleko) * np.clip(g + .30, 0, 2) * (1 - .86 * dol * (1 - .55 * gladko(24, 52, q)))
        szcz = 3.6 * np.exp(-(((p + 7.5) / 5.5) ** 2 + ((q - 25) / 7) ** 2)) + 4.4 * np.exp(-(((p - 15.5) / 5.5) ** 2 + ((q - 30) / 7) ** 2)) + 2.0 * np.exp(-(((p - 4) / 9) ** 2 + ((q - 50) / 9) ** 2))
        brz = .62 * gladko(1.2, 4.2, np.abs(p - .55) - .05 * q) + .10 * s2.fbm(p * .7, q * .7, 5)
        return b + szcz * (.55 + .9 * g) + brz - .30
    h = wysokosc(P, Q); e = .012 * Q
    hx, hz = (wysokosc(P + e, Q) - h) / e, (wysokosc(P, Q + e) - h) / e
    KAM = .80; wod = 0.0
    ekran = HOR * H - (np.maximum(h, wod) - KAM) / Q * H * .78                      # rzut na ekran
    naj = np.minimum.accumulate(ekran, 0)
    N = np.dstack([-hx, np.ones_like(h), -hz]); N /= np.linalg.norm(N, axis=2, keepdims=True)
    # cien rzucany: czy cos po prawej, w strone swiatla, jest wyzej
    L = np.array([.62, .50, .60]); L /= np.linalg.norm(L); cien = np.ones_like(h)
    for t in np.geomspace(.12, 9, 16): cien = np.minimum(cien, 1 - gladko(-.05, .35, (wysokosc(P + L[0] * t, Q + L[2] * t) - (h + L[1] * t)) / (.25 + .12 * t)))
    dif = np.clip((N * L).sum(2), 0, 1) * cien
    skala = np.dstack([.115 + .03 * s2.fbm(P * 3, Q * 3, 4)] * 3) * np.array([1.0, .86, 1.12])
    las = gladko(.62, .85, N[..., 1]) * gladko(1.5, .5, h + .35 * s2.fbm(P * 1.6, Q * 1.6, 4)); skala = lerp(skala, np.array([.0125, .0115, .0235]) * (1 + .45 * s2.fbm(P * 9, Q * 9, 4) * np.exp(-Q / 16) + .25 * s2.fbm(P * 3, Q * 3, 3))[..., None], las[..., None])
    sn = np.clip(gladko(.52, .80, N[..., 1] + .10 * s2.fbm(P * 2.2, Q * 2.2, 4)) * gladko(lerp(2.3, -1.2, n["snieg"]), lerp(3.4, .2, n["snieg"]), h + .5 * s2.fbm(P, Q, 4)), 0, 1) * min(1, n["snieg"] * 1.6)
    skala = lerp(skala, (np.array([.70, .68, .80]) if n["snieg"] < 1 else np.array([.34, .36, .58]) * lerp(.55, 1, gladko(4, 16, Q))[..., None]), (sn * (1 - .55 * las))[..., None])
    bl = (np.array(n["blask"], np.float32) / 255) ** 2.0; m = (np.array(n["mgla"], np.float32) / 255) ** 2.2
    swiatlo = dif[..., None] * bl * 1.55 + (np.clip(N[..., 1], 0, 1) * .5 + .5)[..., None] * np.array([.075, .054, .150])
    kolor = skala * swiatlo
    przy = np.exp(-((ux - (KX - .5) * 1.62) / .34) ** 2)[None, :, None]
    mgla = 1 - np.exp(-(np.clip(Q - 4, 0, 99) / 30) ** 1.25 - .85 * np.exp(-np.clip(h, 0, 9) / .45) * gladko(5, 24, Q)); kolor = lerp(kolor, m * (.52 + .70 * przy), mgla[..., None])
    woda = h < wod
    obr, zz = o.copy(), np.full((H, W), 1e9, np.float32); maska_w = np.zeros((H, W), bool)
    wiersze = np.arange(H) + .5
    for c in range(W):
        idx = np.searchsorted(-naj[:, c], -wiersze, "left")                          # pierwszy punkt, ktory zaslania ten wiersz
        ok = idx < ilz; i = idx[ok]; i0 = np.maximum(i - 1, 0); a, b = naj[i0, c], naj[i, c]
        t = np.clip((a - wiersze[ok]) / np.maximum(a - b, 1e-4), 0, 1)[:, None]
        obr[ok, c] = kolor[i0, c] * (1 - t) + kolor[i, c] * t; zz[ok, c] = z[i]; maska_w[ok, c] = woda[i, c]
    return obr, zz, maska_w


def jezioro(o, zz, mw, n, sz):
    """Odbicie: obraz znad brzegu odwrocony, rozmyty pionowo i zmarszczony."""
    hy = int(HOR * H); yy, xx = np.nonzero(mw); q = zz[yy, xx]
    f1 = sz.fbm(xx / H * 9 * (1 + 0), q * 7, 4); f2 = sz.fbm(xx / H * 34, 60 / np.maximum(q, .5) * 5.5, 3)
    sil = np.clip((yy - hy) / (H - hy), 0, 1)
    zr = np.clip(2 * hy - yy - 4 + (f1 * 26 + f2 * 20) * (.25 + sil), 0, H - 1).astype(int); xr = np.clip(xx + f2 * 5 * (.3 + sil), 0, W - 1).astype(int)
    r = rozmyj(o, 2.6)[zr, xr]
    fres = (.86 - .44 * sil)[:, None]
    dx = (xx - KX * W) / H; szer = .022 + .085 * sil
    lsni = gladko(.10, .62, sz.fbm(xx / H * 26, 60 / np.maximum(q, .5) * 7.5 + 3, 4, .6) + .30 * np.exp(-(dx / szer) ** 2)) * np.exp(-(dx / szer) ** 2) * (1 - .55 * sil) * gladko(0, .06, sil)
    w = o.copy(); w[yy, xx] = r * fres * .86 + np.array([.0016, .0012, .0042]) + lsni[:, None] * (np.array(n["blask"], np.float32) / 255) ** 2.1 * .30
    return w


def sosny(o, n):
    """Ciemne swierki na pierwszym planie, po bokach, zeby nic nie przeszkadzalo ikonom."""
    r = np.random.default_rng(8); s = 2; m = Image.new("L", (W * s, H * s), 0); d = ImageDraw.Draw(m)
    def drzewo(x, y, h):
        """Pieterka galezi: cienki czubek, na dole szeroko i nierowno."""
        d.polygon([(x - h * .009, y), (x + h * .009, y), (x + .6, y - h * .99), (x - .6, y - h * .99)], fill=255)
        k = int(h / 9) + 12; gest = r.uniform(.80, 1.1)
        for i in range(k):
            t = (i / k) ** .92; yy = y - h * (.05 + .93 * t); baza = h * (.185 * (1 - t) ** .95 + .004) * gest
            for zn in (-1, 1):
                q = baza * r.uniform(.55, 1.18); op = q * r.uniform(.28, .52); g = h * .012 * (1 - t * .6)
                p = [(x, yy - g * 1.6)]
                for f in np.linspace(.2, 1, 6): p.append((x + zn * q * f, yy - g + op * f ** 1.35 + r.uniform(-1, 1) * g * .35))
                for f in np.linspace(.92, .1, 7): p.append((x + zn * q * f, yy + op * f ** 1.2 + g * r.uniform(.5, 2.6) * (1.1 - f)))
                d.polygon(p, fill=255)
    zie = [(W * s * t, H * s * (1.012 - .070 * np.exp(-(t / .20) ** 2) - .125 * np.exp(-((1 - t) / .16) ** 2)) - 6 * np.sin(t * 31)) for t in np.linspace(0, 1, 200)]
    d.polygon([(0, H * s + 9)] + zie + [(W * s, H * s + 9)], fill=255)
    for strona, ile in ((0, 11), (1, 17)):
        for _ in range(ile):
            t = min(abs(r.normal(0, .058 if strona == 0 else .075)), .15); x = t if strona == 0 else 1 - t
            y = np.interp(x * W * s, [a for a, _ in zie], [b for _, b in zie]); drzewo(x * W * s, y + 14, H * s * r.uniform(.09, .24) * (1 - 2.6 * t) * (.85 if strona == 0 else 1.25) + 60)
    a = np.asarray(m.resize((W, H), Image.LANCZOS), np.float32) / 255
    kr = np.clip(a - np.roll(np.roll(a, -2, 1), 2, 0), 0, 1) * np.linspace(0, 1, W)[None] ** 3                     # delikatny brzeg od swiatla
    k = np.array([.0040, .0028, .0082]) + kr[..., None] * (np.array(n["blask"]) / 255) ** 2 * .035
    if n["snieg"] >= 1:
        g = np.clip(a - np.roll(a, 5, 0), 0, 1); k = k + (rozmyj(g, .8) * .22)[..., None] * np.array([.62, .58, .80])
    return o * (1 - a[..., None]) + k * a[..., None]


def iskry(o, n, nazwa):
    """Fajerwerki tylko nad jeziorem po prawej."""
    r = np.random.default_rng(3); a = np.zeros((H, W, 3), np.float32)
    def rysuj(px, py, kol, j):
        xi, yi = px.astype(int), py.astype(int); ok = (xi >= 0) & (yi >= 0) & (xi < W) & (yi < H)
        np.add.at(a, (yi[ok], xi[ok]), (np.asarray(kol)[None] * j[ok, None]).astype(np.float32))
    for x, y, R, k1, k2 in ((.812, .335, 158, (1., .62, .26), (1., .32, .22)), (.545, .150, 125, (.62, .36, 1.), (.95, .5, 1.)), (.905, .490, 74, (1., .42, .56), (1., .7, .5))):
        ile = int(R * .72); kat = r.uniform(0, 2 * np.pi, ile); co = r.uniform(-1, 1, ile); dl = R * np.sqrt(1 - co ** 2) * r.uniform(.90, 1.06, ile)
        for ka, dd in zip(kat, dl):
            t = np.linspace(.10, 1, int(max(30, dd * 3))); e = 1 - np.exp(-2.6 * t); e /= e[-1]
            px, py = x * W + dd * e * np.cos(ka), y * H + dd * e * np.sin(ka) + 34 * R / 175 * t ** 2.4
            mig = np.where(r.uniform(0, 1, len(t)) < .6 + .4 * t, 1, .15); j = (.05 + 1. * t ** 2.4) * mig * (.8 if dd > R * .5 else .5) * .42
            rysuj(px, py, np.array(k2) * .5 + np.array(k1) * .5, j); rysuj(px[-3:], py[-3:], (1.6, 1.3, 1.1), np.ones(3) * .7)
    return o + a * .34 + rozmyj(a, 1.2) * .62 + rozmyj(a, 9) * .55 + rozmyj(a, 60) * 1.1


def dodatki_nieba(o, n, nazwa):
    r = np.random.default_rng(21)
    if nazwa == "urodziny":                                      # lampiony puszczone nad jeziorem
        w = np.zeros((H, W, 3), np.float32)
        for i in range(34):
            t = r.uniform(0, 1); x = W * (.69 + .20 * np.sin(t * 5 + 1) * t + r.normal(0, .035 + .07 * t)); y = H * (.60 - .55 * t + r.normal(0, .015)); s = (4.0 + 15 * t * r.uniform(.5, 1.0)) * (1 if t > .1 else .7)
            yy, xx = np.mgrid[max(0, int(y - 2 * s)):min(H, int(y + 2 * s)), max(0, int(x - 2 * s)):min(W, int(x + 2 * s))]
            if xx.size == 0: continue
            u, v = (xx - x) / s, (yy - y) / s; sz_ = .62 + .16 * (-v); m = gladko(1.06, .90, np.maximum(np.abs(u) / sz_, np.abs(v) / .95)) * gladko(1.35, 1.1, np.hypot(u / .75, np.clip(-v, 0, 9) / .85))
            j = (.38 + .95 * np.exp(-((v - .75) / .55) ** 2 - (u / .5) ** 2)); k = np.array([1., .43, .14]) if i % 4 else np.array([.95, .34, .42])
            w[yy, xx] = np.maximum(w[yy, xx], (m * j)[..., None] * k)
        o = o * (1 - np.clip(w.max(2) * 3, 0, 1)[..., None]) + w * .85 + rozmyj(w, 14) * 1.5 + rozmyj(w, 50) * 1.6
    if nazwa == "halloween":
        s = 3; m = Image.new("L", (W * s, H * s), 0); d = ImageDraw.Draw(m)
        for x, y, R, f in ((.705, .205, 40, .2), (.752, .275, 25, -.3), (.600, .185, 22, .1), (.775, .160, 17, .3), (.560, .300, 14, -.2), (.805, .235, 11, 0)):
            p = [(0, -.06), (.05, -.20), (.09, -.10), (.20, -.13), (.42, -.40), (.72, -.36), (1.0, -.06), (.80, -.10), (.68, .06), (.52, -.03), (.38, .13), (.24, .03), (.10, .20), (0, .26)]
            p = p + [(-a, b) for a, b in reversed(p)]; c_, s_ = np.cos(f), np.sin(f)
            d.polygon([((x * W + R * (a * c_ - b * s_)) * s, (y * H + R * (a * s_ + b * c_)) * s) for a, b in p], fill=255)
        a = np.asarray(m.resize((W, H), Image.LANCZOS), np.float32)[..., None] / 255; o = o * (1 - a) + np.array([.004, .002, .005]) * a
    return o


def snieg(o):
    r = np.random.default_rng(4)
    for ile, r0, r1, j, roz in ((900, .7, 1.3, .30, .5), (240, 1.6, 2.8, .34, 1.0), (46, 6, 12, .10, 4)):
        s = 1; m = Image.new("L", (W, H), 0); d = ImageDraw.Draw(m)
        for _ in range(ile):
            x, y, q = r.uniform(0, W), r.uniform(0, H), r.uniform(r0, r1); d.ellipse([x - q, y - q, x + q, y + q], fill=int(255 * r.uniform(.35, 1)))
        a = np.asarray(m.filter(ImageFilter.GaussianBlur(roz)), np.float32)[..., None] / 255 * j; o = o * (1 - a) + a * np.array([.82, .78, .95])
    return o


def dynie(o):
    """Trzy swiecace dynie na prawym brzegu."""
    for x, y, R in ((.842, .925, 34), (.872, .945, 24), (.815, .950, 20)):
        n = R * 3; yy, xx = np.mgrid[int(y * H - n):min(H, int(y * H + n)), int(x * W - n):int(x * W + n)]; u, v = (xx - x * W) / R, (yy - y * H) / R / .82
        q = np.hypot(u, v); a = gladko(1.03, .97, q); zeb = .72 + .28 * np.abs(np.cos(u * 5.2 / (1.02 + .3 * np.sqrt(np.clip(1 - v * v, 0, 1)))))
        kol = (zeb * (.35 + .65 * np.sqrt(np.clip(1 - q * q, 0, 1))))[..., None] * np.array([.30, .075, .012])
        def tr(cx, cy, w, h): return (np.abs(u - cx) < w * np.clip((v - cy + h) / (2 * h), 0, 1)) & (np.abs(v - cy) < h)
        tw = tr(-.36, -.18, .22, .17) | tr(.36, -.18, .22, .17) | ((np.abs(u) < .62) & (v > .20 + .10 * u * u * 0) & (v < .56 - .55 * u * u) & ~((np.abs(np.abs(u) - .2) < .08) & (v < .34)))
        kol = np.where(tw[..., None], np.array([1.7, .85, .20]), kol); og = (np.abs(u - .05 - .1 * (v + 1)) < .09) & (v < -.9) & (v > -1.25)
        wyc = o[yy[0, 0]:yy[-1, 0] + 1, xx[0, 0]:xx[0, -1] + 1]; bl = np.exp(-(q / 1.5) ** 2)[..., None] * np.array([.10, .030, .004]) * (1 - a[..., None]); wyc[:] = np.where(og[..., None], np.array([.02, .02, .008]), wyc * (1 - a[..., None]) + kol * a[..., None] + bl)
    return o


def rob(nazwa):
    global rng
    rng = np.random.default_rng(12); n = NASTROJE[nazwa]; sz = Szum(31)
    o, X, Y = niebo(n, sz); b = (np.array(n["blask"], np.float32) / 255) ** 1.8
    dk = np.hypot(X - KX * W / H, Y - KY); R = KR / H
    dal = (np.array(n["mgla"], np.float32) / 255) ** 1.7
    o += ((np.exp(-np.clip(dk - R, 0, 9) / .030) * .26 + np.exp(-np.clip(dk - R, 0, 9) / .10) * .085)[..., None] * b + (np.exp(-dk / .22) * .24 + np.exp(-dk / .60) * .030)[..., None] * dal) * n["sila"]
    o = chmury(o, X, Y, sz, n, False)
    c = ciastko(KR, sz); m = c.shape[0]; x0, y0 = int(KX * W - m / 2), int(KY * H - m / 2); f = o[y0:y0 + m, x0:x0 + m]; f[:] = f * (1 - c[..., 3:]) + c[..., :3] * 1.10 + f * c[..., 3:] * .10
    r = np.random.default_rng(6)                                                      # okruchy
    for i in range(60):
        t = r.uniform(0, 1) ** 1.1; px, py = KX * W + KR * (.72 + 1.9 * t) + r.normal(0, 7 + 9 * t), KY * H - KR * (.62 + .50 * t) + r.normal(0, 6 + 17 * t); q = (3.3 * (1 - t) ** 1.8 + .6) * r.uniform(.5, 1.1)
        yy, xx = np.mgrid[int(py - 7):int(py + 8), int(px - 7):int(px + 8)]; ka = np.arctan2(yy - py, xx - px); a = np.clip(q * (1 + .28 * np.sin(3 * ka + i) + .14 * np.sin(5 * ka + 2 * i)) - np.hypot(xx - px, yy - py) + .5, 0, 1)[..., None]
        sw = np.clip(.62 + .5 * ((xx - px) - (yy - py)) / (q + 1), .18, 1.2)[..., None]; w = o[int(py - 7):int(py + 8), int(px - 7):int(px + 8)]; w[:] = w * (1 - a) + a * sw * np.array([.66, .335, .150])
    o = chmury(o, X, Y, sz, n, True)
    if nazwa == "sylwester": o = iskry(o, n, nazwa)
    o = dodatki_nieba(o, n, nazwa)
    o, zz, mw = teren(o, X, Y, n, nazwa); o = jezioro(o, zz, mw, n, sz)
    o = sosny(o, n)
    if nazwa == "halloween": o = dynie(o)
    if nazwa == "swieta": o = snieg(o)
    o = o + rozmyj(np.clip(o - .55, 0, 3), 16) * .35                                    # jasne miejsca lekko swieca
    # spokojna lewa strona i rogi, zeby podpisy ikon byly czytelne
    vx, vy = X / (W / H), Y; win = 1 - .34 * gladko(.52, .0, vx) - .30 * gladko(.55, 1.05, np.hypot((vx - .60) * 1.15, (vy - .48) * 1.1)); o = o * win[..., None]
    o = np.nan_to_num(o); o = np.clip(o * 1.22 - .0012, 0, None); o = o * (1 + o / 6) / (1 + o * .55) * 1.02; o = np.clip(o, 0, 1) ** (1 / 2.2); o = lerp(o, o * o * (3 - 2 * o), .30); sz_ = o.mean(2, keepdims=True); o = sz_ + (o - sz_) * 1.12
    o = o + np.random.default_rng(1).normal(0, 1.1 / 255, o.shape[:2])[..., None]
    return Image.fromarray((np.clip(o, 0, 1) * 255 + .5).astype(np.uint8))


if __name__ == "__main__":
    for x in sys.argv[1:]: rob(x).save(f"/tmp/m/n_{x}.png"); print(x)
