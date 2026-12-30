"""Wyglad Windowsa w stylu Ciastka: tapeta, ciemny tryb i fioletowy kolor. Przed zmiana zapisuje stare ustawienia i umie je przywrocic.

Zmienia tylko ustawienia Twojego konta, te same, ktore sa w Personalizacji. Plikow systemu nie rusza.
"""
import ctypes
import datetime
import json
import math
import random
import shutil
import sys
import os
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

FOLDER = Path(__file__).resolve().parent
KATALOG = FOLDER / "motyw"
STARE = KATALOG / "przedtem.json"
WERSJE = {"zwykly": "zwykły", "swieta": "świąteczny", "sylwester": "sylwestrowy", "halloween": "na Halloween", "urodziny": "urodzinowy"}
RYSUNEK = 1                 # zwiekszyc po zmianie rysunku, wtedy tapety powstana od nowa


# ===== TAPETA =====

def gradient(w, h, kolory):
    """Pionowe przejscie: [(polozenie 0-1, kolor)]."""
    pasek = Image.new("RGB", (1, 1024))
    for y in range(1024):
        p = y / 1023
        for (a, ka), (b, kb) in zip(kolory, kolory[1:]):
            if a <= p <= b:
                t = (p - a) / (b - a)
                pasek.putpixel((0, y), tuple(round(x + (z - x) * t) for x, z in zip(ka, kb)))
                break
    return pasek.resize((w, h), Image.Resampling.BICUBIC)


def poswiata(obraz, x, y, r, kolor, sila):
    """Miekkie swiatlo, dodawane do obrazu."""
    m = Image.radial_gradient("L").point(lambda v: round(max(0, 1 - v / 180) ** 2 * 255 * sila))         # 180: tyle ma srodek boku
    m = m.resize((round(2 * r), round(2 * r)), Image.Resampling.BICUBIC)
    warstwa = Image.new("L", obraz.size, 0)
    warstwa.paste(m, (round(x - r), round(y - r)))
    swiatlo = Image.merge("RGB", [warstwa.point(lambda v, k=k: v * k // 255) for k in kolor])
    return ImageChops.screen(obraz, swiatlo)


def ciastko(r, los):
    """Ciastko zamiast ksiezyca, oswietlone z gory z prawej. Zwraca RGBA o boku 2r."""
    s = 3
    n, R = round(2 * r * s), r * s
    maska = Image.new("L", (n, n), 0)
    brzeg = []
    fazy = [(k, los.uniform(0, 6.28), a) for k, a in ((3, .012), (5, .010), (9, .006), (14, .004))]
    for i in range(360):
        kat = i * math.pi / 180
        p = R * (.955 + sum(a * math.sin(k * kat + f) for k, f, a in fazy))
        brzeg.append((R + p * math.cos(kat), R + p * math.sin(kat)))
    d = ImageDraw.Draw(maska)
    d.polygon(brzeg, fill=255)
    for x, y, q in ((1.60, .20, .21), (1.84, .42, .20), (1.92, .70, .15)):                    # ugryzienie
        d.ellipse([(x - q) * R, (y - q) * R, (x + q) * R, (y + q) * R], fill=0)
    maska = maska.filter(ImageFilter.GaussianBlur(s * .5))
    baza = Image.new("RGB", (n, n), (208, 154, 100))
    for rozmiar, sila in ((26, .30), (9, .26), (3, .16)):                                  # nierowna powierzchnia
        szum = Image.effect_noise((max(4, n // (rozmiar * s) * 2), ) * 2, 60).resize((n, n), Image.Resampling.BICUBIC)
        ciemniejsze, jasniejsze = szum.point(lambda v: round(max(0, 118 - v) * 2.4 * sila)), szum.point(lambda v: round(max(0, v - 138) * 2.4 * sila))
        baza.paste((150, 92, 54), mask=ciemniejsze)         # wypieczone miejsca sa cieplobrazowe
        baza.paste((236, 196, 142), mask=jasniejsze)
    d = ImageDraw.Draw(baza, "RGBA")
    miejsca = [(.62, .52, .125), (1.12, .42, .10), (.38, .95, .115), (.92, .92, .14), (1.42, .98, .12), (.66, 1.40, .13), (1.18, 1.46, .115), (1.55, 1.38, .075),
               (.98, 1.76, .07), (.30, 1.32, .06), (1.30, .74, .05), (.88, .20, .06)]
    cienie = Image.new("L", (n, n), 0)
    dc = ImageDraw.Draw(cienie)
    ksztalty = []
    for x, y, q in miejsca:
        f = los.uniform(0, 6.28)
        ksztalty.append([(x * R + q * R * (1 + .16 * math.sin(3 * a + f)) * math.cos(a), y * R + q * R * (.88 + .12 * math.sin(2 * a + f)) * math.sin(a))
                         for a in (i * math.pi / 20 for i in range(40))])
        dc.polygon([(a - .02 * R, b + .03 * R) for a, b in ksztalty[-1]], fill=150)
    baza.paste((92, 56, 34), mask=cienie.filter(ImageFilter.GaussianBlur(R * .022)))
    d = ImageDraw.Draw(baza, "RGBA")
    for w in ksztalty:
        d.polygon(w, fill=(58, 34, 26, 255))
    blask = Image.new("L", (n, n), 0)
    db = ImageDraw.Draw(blask)
    for x, y, q in miejsca:
        db.ellipse([(x + q * .05) * R, (y - q * .62) * R, (x + q * .62) * R, (y - q * .12) * R], fill=95)
    baza.paste((176, 124, 92), mask=blask.filter(ImageFilter.GaussianBlur(R * .025)))
    # cien kuli: jasno z prawej u gory, ciemno i fioletowo z lewej u dolu
    kula = Image.new("L", (n, n), 0)
    ImageDraw.Draw(kula).ellipse([.42 * R, -.34 * R, 2.42 * R, 1.66 * R], fill=255)
    kula = ImageChops.invert(kula.resize((n // 8, n // 8)).filter(ImageFilter.GaussianBlur(n / 8 * .13)).resize((n, n), Image.Resampling.BICUBIC))
    ciemne = ImageChops.multiply(baza, Image.new("RGB", (n, n), (74, 48, 88)))
    baza = Image.composite(ciemne, baza, kula.point(lambda v: round(v * .88)))
    rgba = baza.convert("RGBA")
    rgba.putalpha(maska)
    return rgba.resize((round(2 * r),) * 2, Image.Resampling.LANCZOS)


def grzbiet(los, w, y, wysokosc, ostrosc):
    """Linia gor metoda dzielenia odcinkow na pol."""
    p = [los.uniform(-1, 1) for _ in range(5)]
    skala = .55
    while len(p) < 600:
        q = []
        for a, b in zip(p, p[1:]):
            q += [a, (a + b) / 2 + los.uniform(-1, 1) * skala]
        p, skala = q + [p[-1]], skala * ostrosc
    return [(i * w / (len(p) - 1), y - v * wysokosc) for i, v in enumerate(p)]


def tapeta(w, h, wersja="zwykly"):
    los = random.Random(41)
    s = 2 if w <= 2000 else 1               # rysuje wieksza i zmniejsza, zeby krawedzie byly gladkie
    W, H, u = w * s, h * s, h * s / 1080    # u: jeden piksel projektu 1080p
    swiatlo = {"halloween": (196, 104, 52), "sylwester": (150, 104, 150)}.get(wersja, (150, 98, 116))
    o = gradient(W, H, [(0, (15, 11, 25)), (.34, (30, 21, 45)), (.60, (62, 42, 84)), (.76, (112, 74, 104) if wersja != "halloween" else (128, 70, 74)), (1, (60, 40, 78))])
    # gwiazdy
    g = Image.new("L", (W, H), 0)
    dg = ImageDraw.Draw(g)
    for _ in range(230):
        x, y, r = los.uniform(0, W), los.uniform(0, H * .62) ** 1.0, los.choice((.6, .6, .8, 1.0, 1.4)) * u
        dg.ellipse([x - r, y - r, x + r, y + r], fill=round(los.uniform(50, 210) * (1 - y / (H * .72))))
    o.paste((236, 222, 238), mask=g.filter(ImageFilter.GaussianBlur(.5 * u)))
    kx, ky, kr = W * .600, H * .335, 118 * u
    o = poswiata(o, kx, ky, 900 * u, swiatlo, .55)
    o = poswiata(o, kx, ky, 360 * u, (214, 156, 122), .50)
    if wersja == "sylwester":
        o = fajerwerki(o, los, u, W, H)
    k = ciastko(kr, los)
    o.paste(k, (round(kx - kr), round(ky - kr)), k)
    dk = ImageDraw.Draw(o, "RGBA")
    for i in range(16):                     # okruchy odlatuja od ugryzienia
        t = i / 15
        x, y, r = kx + kr * (.98 + 1.5 * t) + los.uniform(-9, 9) * u, ky - kr * (.52 + .55 * t) + los.uniform(-26, 26) * u * (.4 + t), (4.6 - 3.4 * t) * u
        dk.polygon([(x + r * los.uniform(.6, 1.1) * math.cos(a), y + r * los.uniform(.6, 1.1) * math.sin(a)) for a in (j * 1.047 for j in range(6))],
                   fill=(206, 156, 108, round(235 - 150 * t)))
    if wersja == "halloween":
        for x, y, r in ((.655, .245, 25), (.70, .30, 17), (.545, .235, 14), (.735, .215, 11)):
            nietoperz(dk, x * W, y * H, r * u)
    # gory, od najdalszych, kazda tonie w lekkiej mgle
    warstwy = [(.660, 60, .56, (88, 60, 100)), (.715, 74, .55, (68, 46, 86)), (.790, 82, .54, (47, 32, 65)), (.880, 78, .53, (31, 21, 46)), (.975, 62, .52, (18, 13, 28))]
    for nr, (y, wys, ostrosc, kolor) in enumerate(warstwy):
        linia = grzbiet(los, W, y * H, wys * u, ostrosc)
        maska = Image.new("L", (W, H), 0)
        ImageDraw.Draw(maska).polygon([(0, H)] + linia + [(W, H)], fill=255)
        jasniej = tuple(min(255, round(x * 1.0 + z * .26)) for x, z in zip(kolor, swiatlo))
        gora = y * H - wys * u * 1.6
        tlo = gradient(W, H, [(0, kolor), (max(.01, gora / H), kolor), (min(.998, gora / H + .17), jasniej), (1, jasniej)])
        if wersja == "swieta" and nr >= 1:  # snieg na grzbietach
            snieg = Image.new("L", (W, H), 0)
            ds = ImageDraw.Draw(snieg)
            for (a, b), (c, e) in zip(linia, linia[1:]):         # im wyzszy i bardziej stromy kawalek, tym dluzszy jezyk sniegu
                ile = max(0, (y * H + wys * u * .25 - (b + e) / 2)) * .42 + los.uniform(1, 9) * u
                ds.polygon([(a, b), (c, e), (c, e + ile), (a, b + ile * los.uniform(.55, 1.1))], fill=205)
            tlo.paste(tuple(round(a * .42 + b * .58) for a, b in zip(kolor, (204, 192, 228))), mask=ImageChops.multiply(snieg.filter(ImageFilter.GaussianBlur(3.2 * u)), maska))
        o.paste(tlo, mask=maska)
        if nr == 3 and wersja in ("swieta", "zwykly", "sylwester", "urodziny"):
            domek(o, linia, u, W)
    if wersja == "swieta":
        pada(o, los, u, W, H)
    if wersja == "urodziny":
        konfetti(o, los, u, W, H)
    # ciemniejsze rogi i drobne ziarno, zeby na przejsciach nie bylo pasow
    rogi = Image.radial_gradient("L").resize((W, H), Image.Resampling.BICUBIC).point(lambda v: max(0, v - 120) * 2 // 3)
    o = Image.composite(Image.new("RGB", (W, H), (10, 7, 17)), o, rogi)
    if s > 1:
        o = o.resize((w, h), Image.Resampling.LANCZOS)
    ziarno = Image.effect_noise((w, h), 6)
    return Image.blend(o, ImageChops.overlay(o, Image.merge("RGB", (ziarno,) * 3)), .5)


def domek(o, linia, u, W):
    """Male swiatelko w oknie na zboczu, jedyny cieply punkt w dole obrazu."""
    x, y = min(linia, key=lambda p: abs(p[0] - W * .285))
    warstwa = poswiata(o, x + 9 * u, y - 3 * u, 70 * u, (240, 160, 84), .5)
    o.paste(warstwa)
    d = ImageDraw.Draw(o)
    ciemny = (22, 15, 33)
    d.rectangle([x, y - 9 * u, x + 20 * u, y + 12 * u], fill=ciemny)
    d.polygon([(x - 3.5 * u, y - 8 * u), (x + 4 * u, y - 17 * u), (x + 16 * u, y - 17 * u), (x + 23.5 * u, y - 8 * u)], fill=ciemny)
    d.rectangle([x + 14 * u, y - 22 * u, x + 16.5 * u, y - 14 * u], fill=ciemny)
    d.rectangle([x + 4 * u, y - 5 * u, x + 8.5 * u, y - .5 * u], fill=(255, 204, 128))
    d.rectangle([x + 12 * u, y - 5 * u, x + 16 * u, y - .5 * u], fill=(236, 170, 96))


def nietoperz(d, x, y, r):
    p = [(0, -.10), (.10, -.30), (.17, -.12), (.45, -.38), (1.0, -.22), (.80, .02), (.62, -.04), (.48, .16), (.30, .06), (.14, .26)]
    d.polygon([(x + a * r, y + b * r) for a, b in p] + [(x - a * r, y + b * r) for a, b in reversed(p)], fill=(20, 13, 28, 255))


def pada(o, los, u, W, H):
    for ile, r0, r1, alfa, rozmycie in ((260, .8, 1.5, 120, .4), (90, 1.8, 3.0, 130, 1.0), (22, 5, 9, 60, 3.5)):
        m = Image.new("L", (W, H), 0)
        d = ImageDraw.Draw(m)
        for _ in range(ile):
            x, y, r = los.uniform(0, W), los.uniform(0, H), los.uniform(r0, r1) * u
            d.ellipse([x - r, y - r, x + r, y + r], fill=round(alfa * los.uniform(.5, 1)))
        o.paste((240, 234, 250), mask=m.filter(ImageFilter.GaussianBlur(rozmycie * u)))


def fajerwerki(o, los, u, W, H):
    for x, y, r, kolor in ((.265, .285, 150, (236, 176, 108)), (.405, .160, 96, (190, 140, 236)), (.835, .420, 118, (226, 130, 158))):
        x, y = x * W, y * H
        o = poswiata(o, x, y, r * 1.7 * u, kolor, .20)
        m = Image.new("L", (W, H), 0)
        d = ImageDraw.Draw(m)
        ile = 38
        for i in range(ile):
            kat, dl = i * 2 * math.pi / ile + los.uniform(-.05, .05), r * u * los.uniform(.72, 1)
            for j in range(70):             # iskra slabnie i opada
                t = .22 + .78 * j / 69
                px, py, q = x + dl * t * math.cos(kat), y + dl * t * math.sin(kat) + 26 * u * t ** 3, (.5 + .9 * t) * u
                d.ellipse([px - q, py - q, px + q, py + q], fill=round(225 * t ** 1.6))
        o.paste(kolor, mask=m.filter(ImageFilter.GaussianBlur(.6 * u)))
    return o


def konfetti(o, los, u, W, H):
    d = ImageDraw.Draw(o, "RGBA")
    for _ in range(120):
        x, y, r, a = los.uniform(0, W), los.uniform(0, H * .66), los.uniform(2.6, 6) * u, los.uniform(0, 3.14)
        c, z, p = math.cos(a), math.sin(a), los.uniform(.35, .7)
        d.polygon([(x + r * c - r * p * z, y + r * z + r * p * c), (x - r * c - r * p * z, y - r * z + r * p * c), (x - r * c + r * p * z, y - r * z - r * p * c), (x + r * c + r * p * z, y + r * z - r * p * c)],
                  fill=los.choice(((226, 170, 112), (176, 134, 226), (222, 136, 160), (238, 224, 240))) + (round(los.uniform(90, 200)),))


def plik_tapety(w, h, wersja):
    p = KATALOG / f"{wersja}_{w}x{h}_{RYSUNEK}.png"
    if not p.exists():
        KATALOG.mkdir(exist_ok=True)
        for stary in KATALOG.glob(f"{wersja}_*.png"):
            stary.unlink(missing_ok=True)
        tymczasowy = KATALOG / "rysuje.tmp"
        tapeta(w, h, wersja).save(tymczasowy, "PNG")
        os.replace(tymczasowy, p)
    return p


def wersja_na_dzis(urodziny="", dzis=None):
    """urodziny: 'DD.MM' albo ''."""
    d = dzis or datetime.date.today()
    if urodziny == f"{d:%d.%m}":
        return "urodziny"
    if (d.month, d.day) >= (12, 30) or (d.month, d.day) == (1, 1):
        return "sylwester"
    if (d.month, d.day) >= (12, 6) or d.month == 1 and d.day <= 6:
        return "swieta"
    if d.month == 10 and d.day >= 25:
        return "halloween"
    return "zwykly"


# ===== USTAWIENIA WINDOWSA =====

PERS = r"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize"
AKC = r"Software\Microsoft\Windows\CurrentVersion\Explorer\Accent"
DWM = r"Software\Microsoft\Windows\DWM"
PULPIT = r"Control Panel\Desktop"
ODCIENIE = [(214, 192, 240), (178, 146, 218), (146, 110, 194), (112, 78, 158), (74, 51, 106), (44, 31, 63), (27, 19, 39), (206, 156, 108)]     # od jasnego do ciemnego


def abgr(k, a=255):
    return a << 24 | k[2] << 16 | k[1] << 8 | k[0]


def nowe_wartosci():
    glowny, pasek = ODCIENIE[3], ODCIENIE[5]
    return [(PERS, "AppsUseLightTheme", 4, 0), (PERS, "SystemUsesLightTheme", 4, 0), (PERS, "EnableTransparency", 4, 1), (PERS, "ColorPrevalence", 4, 1),
            (AKC, "AccentPalette", 3, b"".join(bytes((*k, 0)) for k in ODCIENIE)), (AKC, "AccentColorMenu", 4, abgr(glowny)), (AKC, "StartColorMenu", 4, abgr(pasek)),
            (DWM, "AccentColor", 4, abgr(ODCIENIE[4])), (DWM, "AccentColorInactive", 4, abgr(ODCIENIE[6])), (DWM, "ColorPrevalence", 4, 1),
            (DWM, "ColorizationColor", 4, 0xC4 << 24 | glowny[0] << 16 | glowny[1] << 8 | glowny[2]), (DWM, "ColorizationAfterglow", 4, 0xC4 << 24 | glowny[0] << 16 | glowny[1] << 8 | glowny[2]),
            (PULPIT, "WallpaperStyle", 1, "10"), (PULPIT, "TileWallpaper", 1, "0"), (PULPIT, "AutoColorization", 4, 0)]


def czytaj(klucz, nazwa):
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, klucz) as k:
            wartosc, typ = winreg.QueryValueEx(k, nazwa)
            return [typ, wartosc.hex() if isinstance(wartosc, bytes) else wartosc]
    except OSError:
        return None


def zapisz(klucz, nazwa, typ, wartosc):
    import winreg
    with winreg.CreateKeyEx(winreg.HKEY_CURRENT_USER, klucz, 0, winreg.KEY_SET_VALUE) as k:
        winreg.SetValueEx(k, nazwa, 0, typ, wartosc)


def usun(klucz, nazwa):
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, klucz, 0, winreg.KEY_SET_VALUE) as k:
            winreg.DeleteValue(k, nazwa)
    except OSError:
        pass


def obecna_tapeta():
    b = ctypes.create_unicode_buffer(600)
    ctypes.windll.user32.SystemParametersInfoW(0x73, 600, b, 0)
    return b.value


def ustaw_tapete(sciezka):
    if not ctypes.windll.user32.SystemParametersInfoW(20, 0, str(sciezka), 3):
        raise OSError("Windows nie przyjął tapety")


def odswiez():
    """Mowi Windowsowi, ze zmienily sie kolory."""
    wynik = ctypes.c_size_t()
    for co in ("ImmersiveColorSet", "WindowsThemeElement"):
        ctypes.windll.user32.SendMessageTimeoutW(ctypes.c_void_p(0xFFFF), 0x1A, ctypes.c_void_p(0), ctypes.c_wchar_p(co), 2, 2000, ctypes.byref(wynik))


def wlaczony():
    return STARE.exists()


def wlacz(wersja):
    """Rysuje tapete, zapamietuje stary wyglad i wlacza nowy."""
    u = ctypes.windll.user32
    try:
        ctypes.windll.shcore.SetProcessDpiAwareness(1)
    except (AttributeError, OSError):
        pass
    w, h = max(1024, u.GetSystemMetrics(0)), max(600, u.GetSystemMetrics(1))
    plik = plik_tapety(w, h, wersja)
    if not wlaczony():
        tapeta_teraz = obecna_tapeta()
        kopia = KATALOG / "stara_tapeta.jpg"
        zapas = Path(os.environ.get("APPDATA", "")) / "Microsoft/Windows/Themes/TranscodedWallpaper"
        if zapas.exists():
            shutil.copyfile(zapas, kopia)
        dane = {"tapeta": tapeta_teraz, "wartosci": [[k, n, czytaj(k, n)] for k, n, _, _ in nowe_wartosci()]}
        tymczasowy = STARE.with_suffix(".tmp")
        tymczasowy.write_text(json.dumps(dane, ensure_ascii=False, indent=1), encoding="utf-8")
        os.replace(tymczasowy, STARE)       # dopiero teraz mozna cokolwiek zmieniac
    for k, n, typ, wartosc in nowe_wartosci():
        zapisz(k, n, typ, wartosc)
    ustaw_tapete(plik)
    odswiez()


def wylacz():
    """Przywraca wszystko, co bylo przed motywem. False, gdy nie byl wlaczony."""
    if not wlaczony():
        return False
    dane = json.loads(STARE.read_text(encoding="utf-8"))
    for k, n, stara in dane["wartosci"]:
        if stara is None:
            usun(k, n)
        else:
            zapisz(k, n, stara[0], bytes.fromhex(stara[1]) if stara[0] == 3 else stara[1])
    t, kopia = dane.get("tapeta") or "", KATALOG / "stara_tapeta.jpg"
    if t and not Path(t).exists() and kopia.exists():
        t = str(kopia)
    ustaw_tapete(t)
    odswiez()
    STARE.unlink()
    return True


if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "wylacz":
        wylacz()
    else:
        wlacz(sys.argv[1] if len(sys.argv) > 1 and sys.argv[1] in WERSJE else "zwykly")
