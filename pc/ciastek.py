"""
Ciastek: animowana postac na pulpicie dla Jarvisa (Windows).

Instalacja (raz):  py -m pip install pillow
Uruchamia sie sam razem z jarvis.py.
Test bez Jarvisa:  py ciastek.py --demo
Reczne sterowanie: py ciastek.py    (wpisuj np. skocz, tancz, duzy, maly)
"""
import datetime
import json
import math
import os
import queue
import random
import sys
import tempfile
import threading
import time
from pathlib import Path

try:
    from PIL import Image, ImageDraw, ImageFont, ImageOps
except ImportError:
    sys.exit("Ciastek potrzebuje Pillow. Wpisz: py -m pip install pillow")

# ===== USTAWIENIA =====

MALY = 0.21          # wielkosc w rogu (czesc wysokosci ekranu)
DUZY = 0.60          # wielkosc na srodku ekranu
DYMEK = True         # pokazuje w dymku to, co mowi

# Ten kolor Windows robi przezroczystym. Jest prawie taki jak kontur,
# dzieki czemu wygladzone krawedzie nie maja brzydkiej obwodki.
TLO = (43, 22, 12)
KONTUR = (60, 31, 18)
CZEKOLADA = (84, 46, 26)
BUTY = (214, 64, 58)

SPACER = False        # czasem sam przejdzie sie po dole ekranu (na prosbe: "pospaceruj")
USTAWIENIA = Path(__file__).resolve().parent / "ustawienia.json"
_ustawienia_z = 0


def wczytaj_ustawienia():
    """Bierze z panelu to, co dotyczy wygladu. Sprawdza tylko, gdy plik sie zmienil."""
    global MALY, DUZY, DYMEK, SPACER, _ustawienia_z
    try:
        kiedy = USTAWIENIA.stat().st_mtime
        if kiedy == _ustawienia_z:
            return
        d = json.loads(USTAWIENIA.read_text(encoding="utf-8"))
        MALY = min(.5, max(.1, float(d.get("MALY", MALY))))
        DUZY = min(.95, max(.3, float(d.get("DUZY", DUZY))))
        DYMEK, SPACER = bool(d.get("DYMEK", DYMEK)), bool(d.get("SPACER", SPACER))
        _ustawienia_z = kiedy
    except (OSError, ValueError, TypeError):
        pass


# ===== RYSOWANIE (uklad 400x400, srodek ciastka w 200,190) =====

SX, SY, R = 200, 190, 112
UGRYZIENIA = [(282, 92, 30), (308, 124, 22)]
KAWALKI = [(128, 128, 15), (182, 100, 13), (232, 112, 12), (105, 188, 13),
           (128, 250, 14), (180, 280, 12), (236, 274, 14), (284, 232, 13),
           (294, 176, 12), (268, 140, 6), (268, 262, 6), (146, 274, 6)]


class Rysownik:
    def __init__(self):
        self.cialo = self._zrob_cialo(3.0)
        self._pamiec = (None, None)

    @staticmethod
    def _ksztalt(skala, mniej):
        maska = Image.new("L", (int(400 * skala),) * 2, 0)
        rys = ImageDraw.Draw(maska)
        punkty = []
        for i in range(180):
            kat = i / 180 * math.tau
            r = R - mniej + 2.6 * math.sin(kat * 7) + 1.8 * math.sin(kat * 11 + 1)
            punkty.append(((SX + r * math.cos(kat)) * skala, (SY + r * math.sin(kat)) * skala))
        rys.polygon(punkty, fill=255)
        for x, y, r in UGRYZIENIA:
            r += mniej
            rys.ellipse([(x - r) * skala, (y - r) * skala, (x + r) * skala, (y + r) * skala], fill=0)
        return maska

    def _zrob_cialo(self, s):
        bok = int(400 * s)
        cialo = Image.new("RGBA", (bok, bok), KONTUR + (0,))
        cialo.paste(KONTUR + (255,), mask=self._ksztalt(s, 0))

        # Wypieczone ciasto: jasne u gory po lewej, ciemniejsze na brzegach
        g = int(330 * s)
        gradient = Image.new("L", (bok, bok), 255)
        gradient.paste(Image.radial_gradient("L").resize((g, g)),
                       (int((SX - 26) * s) - g // 2, int((SY - 32) * s) - g // 2))
        ciasto = ImageOps.colorize(gradient, (252, 210, 140), (176, 100, 42), mid=(228, 160, 84))
        rys = ImageDraw.Draw(ciasto)
        los = random.Random(7)
        for _ in range(130):
            x, y, r = los.uniform(85, 315), los.uniform(75, 305), los.uniform(0.8, 2.4)
            kolor = los.choice([(250, 212, 150), (190, 118, 56), (206, 134, 68)])
            rys.ellipse([(x - r) * s, (y - r) * s, (x + r) * s, (y + r) * s], fill=kolor)
        for x, y, r in KAWALKI:
            def kolko(dx, dy, rr, kolor):
                rys.ellipse([(x + dx - rr) * s, (y + dy - rr * .9) * s,
                             (x + dx + rr) * s, (y + dy + rr * .9) * s], fill=kolor)
            kolko(0, 1.5, r + 1.5, (158, 90, 40))
            kolko(0, 0, r, KONTUR)
            kolko(-0.5, -0.8, r * .84, CZEKOLADA)
            kolko(-r * .28, -r * .36, r * .26, (150, 96, 64))
        cialo.paste(ciasto, mask=self._ksztalt(s, 4.5))
        return cialo

    def ikona(self):
        """Obrazek 256x256 z przezroczystym tlem, na ikonke skrotu."""
        animator = Animator(0)
        animator.ruch = None
        obraz = self.rysuj(512, animator.poza(.5)[0] | {"usta": .6})
        maska = Image.new("L", obraz.size)
        maska.putdata([0 if x == TLO else 255 for x in zip(*[iter(obraz.tobytes())] * 3)])
        obraz.putalpha(maska)
        return obraz.crop((26, 34, 486, 494)).resize((256, 256), Image.Resampling.LANCZOS)

    def rysuj(self, bok, p):
        """Zwraca obrazek RGB bok x bok. p to slownik z poza postaci."""
        # Duza postac rysuje sie w stalej wielkosci i dopiero potem skaluje, bo tak jest plynniej
        duzy = bok * 2 if bok <= 240 else 840
        s = duzy / 400
        if self._pamiec[0] != duzy:
            self._pamiec = (duzy, self.cialo.resize((duzy, duzy), Image.Resampling.BILINEAR))
        obraz = Image.new("RGBA", (duzy, duzy), KONTUR + (0,))
        rys = ImageDraw.Draw(obraz)

        def linia(punkty, grubosc, kolor):
            pkt = [(x * s, y * s) for x, y in punkty]
            rys.line(pkt, fill=kolor, width=max(1, int(grubosc * s)), joint="curve")
            r = grubosc * s / 2
            for x, y in pkt:
                rys.ellipse([x - r, y - r, x + r, y + r], fill=kolor)

        def elipsa(x, y, rx, ry, kolor):
            rys.ellipse([(x - rx) * s, (y - ry) * s, (x + rx) * s, (y + ry) * s], fill=kolor)

        # Nogi i buty
        for strona, uniesienie in ((-1, p["noga_l"]), (1, p["noga_p"])):
            x, y = SX + strona * 36, 338 - uniesienie
            linia([(SX + strona * 32, 290), (x, y)], 13, KONTUR)
            elipsa(x + strona * 7, y + 3, 24, 15, KONTUR)
            elipsa(x + strona * 7, y + 2, 20, 11, BUTY)
            elipsa(x + strona * 3, y - 2, 8, 3.5, (240, 128, 116))

        # Rece: kat 0 = w bok, dodatni = w gore
        for strona, kat in ((-1, p["reka_l"]), (1, p["reka_p"])):
            a = math.radians(kat)
            bx, by = SX + strona * 102, 206
            lx, ly = bx + strona * 24 * math.cos(a * .6), by - 24 * math.sin(a * .6)
            dx, dy = lx + strona * 25 * math.cos(a), ly - 25 * math.sin(a)
            linia([(bx - strona * 8, by), (lx, ly), (dx, dy)], 12, KONTUR)
            if p["pedzel"] and strona > 0:
                linia([(dx - 14, dy + 22), (dx + 24, dy - 38)], 11, KONTUR)
                linia([(dx - 14, dy + 22), (dx + 24, dy - 38)], 6, (222, 178, 110))
                elipsa(dx + 29, dy - 47, 12, 14, KONTUR)
                elipsa(dx + 29, dy - 47, 8.5, 10.5, (139, 77, 255))
            elipsa(dx, dy, 16, 16, KONTUR)
            elipsa(dx, dy, 12, 12, (255, 250, 240))

        if p["kupa"]:                       # kupka z czekolady
            k, x, y = p["kupa"], 330, 352
            for dy, rx, ry in ((0, 40, 17), (-20, 29, 14), (-37, 18, 11), (-50, 8, 9)):
                elipsa(x, y + dy * k, rx * k + 4, ry * k + 4, KONTUR)
            for dy, rx, ry in ((0, 40, 17), (-20, 29, 14), (-37, 18, 11), (-50, 8, 9)):
                elipsa(x, y + dy * k, rx * k, ry * k, (112, 64, 34))
                elipsa(x - rx * .35 * k, y + dy * k - ry * .35 * k, rx * .3 * k, ry * .22 * k, (160, 104, 66))
            for i in (-1, 1):               # zapaszek
                fala = [(x + i * 22 + 5 * math.sin(p["czas"] * 5 + j), y - 66 - j * 9) for j in range(4)]
                linia(fala, 5, (120, 160, 70))
        obraz.alpha_composite(self._pamiec[1])

        # Oczy
        gx, gy = p["patrzy"]
        for strona in (-1, 1):
            x, y = SX + strona * 34, 178
            if p["oczy"] == "radosne":
                rys.arc([(x - 19) * s, (y - 14) * s, (x + 19) * s, (y + 22) * s], 195, 345,
                        fill=KONTUR, width=int(7 * s))
            elif p["powieki"] > 0.85:
                rys.arc([(x - 19) * s, (y - 16) * s, (x + 19) * s, (y + 12) * s], 20, 160,
                        fill=KONTUR, width=int(6 * s))
            else:
                h = 29 * (1 - p["powieki"])
                elipsa(x, y, 25, h + 4, KONTUR)
                elipsa(x, y, 21.5, h, (255, 255, 255))
                zr = min(14, h)
                elipsa(x + gx * 7 - strona * 2, y + gy * 9, 14, zr, (48, 26, 18))
                if h > 14:
                    elipsa(x + gx * 7 - strona * 2 - 5, y + gy * 9 - 6, 5, 5, (255, 255, 255))
                    elipsa(x + gx * 7 - strona * 2 + 5, y + gy * 9 + 5, 2.5, 2.5, (230, 210, 200))
            if p["okulary"]:                # znak, ze widzi ekran
                rys.ellipse([(x - 32) * s, (y - 35) * s, (x + 32) * s, (y + 35) * s],
                            outline=(38, 92, 170), width=int(8 * s))
                if strona == 1:
                    rys.arc([(SX - 9) * s, 168 * s, (SX + 9) * s, 186 * s], 200, 340,
                            fill=(38, 92, 170), width=int(6 * s))
            b, mina = p["brwi"] + (6 if p["okulary"] else 0), p["mina"]
            skos = {"smutny": -8, "zly": 9}.get(mina, 0)
            if skos:                        # wewnetrzne konce brwi w gore albo w dol
                linia([(x + strona * 17, 135 - b - skos), (x - strona * 14, 135 - b + skos)], 6, KONTUR)
                elipsa(x + strona * 25, 214, 13, 8, (240, 134, 104))
                continue
            rys.arc([(x - 18) * s, (130 - b) * s, (x + 18) * s, (156 - b) * s], 215, 325,
                    fill=KONTUR, width=int(6 * s))
            elipsa(x + strona * 25, 214, 13, 8, (240, 134, 104))

        # Usta
        u = p["usta"]
        if u > 0.08:
            szer, wys = 24 - 4 * u, 8 + 26 * u
            x0, y0, x1, y1 = [int(v * s) for v in (SX - szer, 216, SX + szer, 216 + wys)]
            # Gora ust plaska, dol okragly
            maska = Image.new("L", (x1 - x0, y1 - y0), 0)
            ImageDraw.Draw(maska).ellipse([0, y0 - y1, x1 - x0 - 1, y1 - y0 - 1], fill=255)
            srodek = Image.new("RGBA", maska.size, (116, 26, 30, 255))
            r2 = ImageDraw.Draw(srodek)
            w, h = maska.size
            r2.ellipse([w * .18, h * .58, w * .82, h * 1.5], fill=(238, 110, 108, 255))
            r2.rectangle([w * .16, 0, w * .84, h * .2], fill=(255, 255, 255, 255))
            obrys = int(4 * s)
            maska2 = maska.resize((w + 2 * obrys, h + 2 * obrys))
            obraz.paste(KONTUR + (255,), (x0 - obrys, y0 - obrys), maska2)
            obraz.paste(srodek, (x0, y0), maska)
        elif p["mina"] in ("smutny", "zly"):
            rys.arc([(SX - 20) * s, 222 * s, (SX + 20) * s, 254 * s], 205, 335,
                    fill=KONTUR, width=int(6 * s))
        elif p["oczy"] == "spi" or p["mina"] == "zdziwiony":
            elipsa(SX, 226, 7, 6, KONTUR)
        else:
            rys.arc([(SX - 24) * s, 194 * s, (SX + 24) * s, 236 * s], 25, 155,
                    fill=KONTUR, width=int(6 * s))

        if p["sluchawki"]:
            rys.arc([84 * s, 66 * s, 316 * s, 300 * s], 200, 340, fill=KONTUR, width=int(17 * s))
            rys.arc([87 * s, 69 * s, 313 * s, 297 * s], 200, 340, fill=(70, 76, 96), width=int(10 * s))
            for strona in (-1, 1):
                elipsa(SX + strona * 110, 182, 21, 32, KONTUR)
                elipsa(SX + strona * 110, 182, 16, 27, (52, 178, 160))
        if p["czapka"] and p["stroj"] not in ("korona", "impreza", "dynia"):      # czapka Mikolaja
            def wielokat(punkty, kolor):
                rys.polygon([(x * s, y * s) for x, y in punkty], fill=kolor)
            wielokat([(124, 108), (150, 58), (196, 30), (262, 34), (306, 72), (272, 62), (262, 92)], KONTUR)
            wielokat([(131, 104), (155, 62), (198, 36), (258, 40), (290, 60), (262, 56), (254, 90)], (208, 44, 48))
            linia([(128, 112), (190, 92), (262, 88)], 32, KONTUR)
            linia([(128, 112), (190, 92), (262, 88)], 24, (252, 250, 246))
            elipsa(304, 76, 18, 18, KONTUR)
            elipsa(304, 76, 14, 14, (252, 250, 246))

        def wielobok(punkty, kolor):
            rys.polygon([(x * s, y * s) for x, y in punkty], fill=kolor)
        stroj = p["stroj"]
        if stroj == "muszka":
            for k, kolor in ((4, KONTUR), (0, (139, 77, 255))):
                for i in (-1, 1):
                    wielobok([(SX, 284), (SX + i * (36 + k), 266 - k), (SX + i * (36 + k), 302 + k)], kolor)
                elipsa(SX, 284, 9 + k, 10 + k, kolor)
            elipsa(SX - 3, 281, 3, 3, (200, 170, 255))
        elif stroj == "szalik":
            for g, kolor in ((36, KONTUR), (27, (46, 140, 126))):
                linia([(112, 262), (155, 283), (200, 289), (245, 283), (288, 262)], g, kolor)
                linia([(250, 284), (264, 326)], g, kolor)
            for x, y in ((140, 276), (182, 287), (226, 286), (266, 273)):
                linia([(x - 3, y - 9), (x + 3, y + 9)], 7, (250, 226, 170))
            linia([(251, 314), (273, 308)], 7, (250, 226, 170))
        elif stroj == "ciemne":
            linia([(110, 158), (290, 158)], 12, KONTUR)
            for i in (-1, 1):
                elipsa(SX + i * 36, 178, 36, 37, KONTUR)
                elipsa(SX + i * 36, 178, 31, 32, (44, 40, 58))
                linia([(SX + i * 36 - 17, 170), (SX + i * 36 - 5, 160)], 6, (150, 150, 180))
        elif stroj == "korona":
            wielobok([(134, 106), (124, 34), (164, 66), (200, 20), (236, 66), (276, 34), (266, 106)], KONTUR)
            wielobok([(141, 98), (134, 50), (166, 77), (200, 34), (234, 77), (266, 50), (259, 98)], (250, 200, 66))
            for x, y, kolor in ((160, 88, (224, 68, 74)), (200, 84, (90, 190, 240)), (240, 88, (224, 68, 74))):
                elipsa(x, y, 9, 9, KONTUR)
                elipsa(x, y, 6, 6, kolor)
        elif stroj == "impreza":
            wielobok([(142, 106), (208, 14), (262, 100)], KONTUR)
            wielobok([(151, 100), (208, 26), (252, 95)], (255, 94, 150))
            for x, y, kolor in ((186, 82, (255, 226, 90)), (216, 62, (110, 220, 250)), (222, 88, (255, 226, 90)), (205, 46, (190, 130, 255))):
                elipsa(x, y, 8, 8, kolor)
            for g, kolor in ((22, KONTUR), (14, (255, 250, 240))):
                linia([(142, 106), (200, 100), (262, 100)], g, kolor)
            for r, kolor in ((15, KONTUR), (11, (255, 226, 90))):
                elipsa(208, 20, r, r, kolor)
        elif stroj == "dynia":
            for i, rx in ((-1, 26), (1, 26), (0, 24)):
                elipsa(SX + i * 28, 72, rx + 4, 36, KONTUR)
                elipsa(SX + i * 28, 72, rx, 32, (240, 134, 40) if i else (252, 156, 56))
            linia([(200, 42), (208, 24)], 15, KONTUR)
            linia([(200, 42), (208, 24)], 8, (96, 150, 70))
            for i in (-1, 1):
                wielobok([(SX + i * 18 - 9, 72), (SX + i * 18 + 9, 72), (SX + i * 18, 58)], KONTUR)
            linia([(178, 84), (190, 92), (200, 85), (210, 92), (222, 84)], 5, KONTUR)

        # Dodatki nad glowa
        if p["kropki"] is not None:
            for i in range(3):
                y = 42 - 9 * max(0, math.sin(p["kropki"] * 5 - i * .8))
                elipsa(172 + i * 28, y, 11, 11, KONTUR)
                elipsa(172 + i * 28, y, 7.5, 7.5, (255, 250, 240))
        if p["zzz"] is not None:
            for i in range(3):
                f = (p["zzz"] * .45 + i / 3) % 1
                x, y, r = 290 + 45 * f + 5 * math.sin(f * 9), 110 - 85 * f, 5 + 9 * f
                zet = [(x - r, y - r), (x + r, y - r), (x - r, y + r), (x + r, y + r)]
                linia(zet, 9, KONTUR)
                linia(zet, 4.5, (255, 250, 240))

        if p["okulary"]:                    # znaczek "widze ekran"
            x, y, r = 84, 76, 34 + 2.5 * math.sin(p["czas"] * 4)
            elipsa(x, y, r, r, KONTUR)
            elipsa(x, y, r - 5, r - 5, (38, 92, 170))
            elipsa(x, y, 21, 13, (255, 255, 255))
            elipsa(x + 5 * math.sin(p["czas"] * 1.7), y, 9, 9, (48, 26, 18))

        # Zgniatanie, obrot i zmniejszenie w jednym kroku. Stopy (y=356) zostaja na ziemi.
        a = math.radians(p["kat"])
        c, z, k = math.cos(a), math.sin(a), duzy / bok
        ox, oy, ziemia = SX * s, (SY + 15) * s, 356 * s
        # punkt na wyniku -> obrot wokol srodka -> rozciagniecie -> punkt na rysunku
        a1, b1, c1 = c * k, -z * k, ox - c * ox + z * oy
        d1, e1, f1 = z * k, c * k, oy - z * ox - c * oy
        sx, sy = p["sx"], p["sy"]
        obraz = obraz.transform(
            (bok, bok), Image.Transform.AFFINE,
            (a1 / sx, b1 / sx, (c1 - ox) / sx + ox, d1 / sy, e1 / sy, (f1 - ziemia) / sy + ziemia),
            Image.Resampling.BILINEAR, fillcolor=KONTUR + (0,))
        wynik = Image.new("RGB", (bok, bok), TLO)
        wynik.paste(obraz, mask=obraz.getchannel("A"))
        return wynik


# ===== ANIMACJE =====

CZASY = {"skocz": 1.5, "salto": 1.3, "obrot": 1.1, "tancz": 6.0, "pomachaj": 2.4, "smiej": 2.2,
         "kupa": 8.0}


def plynnie(x):
    x = min(1, max(0, x))
    return x * x * (3 - 2 * x)


class Animator:
    """Zamienia polecenia i czas na poze. Nie wie nic o oknie."""

    def __init__(self, teraz):
        self.ruch, self.start = "pomachaj", teraz
        self.mowi = self.slucha = self.mysli = self.spi = False
        self.mruga = teraz + 2
        self.patrzy, self.cel_patrzenia, self.zmiana_wzroku = [0, 0], (0, 0), teraz
        self.kursor = None                  # kierunek do myszki, gdy sie rusza
        self.mina, self.mina_do = "", 0
        self.nuda = teraz + 60
        self.okulary, self.zamkniete_do = False, 0
        dzis = datetime.date.today()
        self.czapka = (dzis.month, dzis.day) >= (12, 6) or (dzis.month, dzis.day) <= (1, 6)
        self.sluchawki = self.pedzel = False
        self.stroj = ""
        self.idzie = 0                      # -1 w lewo, 1 w prawo

    def polecenie(self, co, teraz):
        if co in CZASY:
            self.spi = False
            self.ruch, self.start = co, teraz
        elif co in ("maluj", "niemaluj"):
            self.pedzel = co == "maluj"
        elif co.startswith("stroj "):
            self.stroj = "" if co == "stroj brak" else co[6:]
        elif co in ("czapka", "bezczapki"):
            self.czapka = co == "czapka"
        elif co in ("sluchawki", "bezsluchawek"):
            self.sluchawki = co == "sluchawki"
        elif co == "zdejmij":
            self.okulary = False
        elif co in ("patrz", "niepatrz"):
            if co == "niepatrz" and self.okulary:
                self.zamkniete_do = teraz + 3       # na chwile zaciska oczy
            self.okulary = co == "patrz"
        elif co in ("wesoly", "smutny", "zdziwiony", "zly"):
            self.mina, self.mina_do = co, teraz + 30
        elif co == "mow":
            if self.mina:
                self.mina_do = teraz + 30
            self.mowi, self.spi, self.slucha, self.mysli = True, False, False, False
        elif co == "cicho":
            if self.mowi and self.mina:
                self.mina_do = teraz + 2    # mina zostaje jeszcze chwile po zdaniu
            self.mowi = False
        elif co == "sluchaj":
            self.slucha, self.mysli, self.spi = True, False, False
        elif co == "mysl":
            self.mysli, self.slucha, self.spi = True, False, False
        elif co == "normalnie":
            self.slucha = self.mysli = False
        elif co == "spij":
            self.spi, self.ruch = True, None
            self.slucha = self.mysli = False
        elif co == "obudz":
            self.spi = False

    def zajety(self):
        return bool(self.ruch or self.mowi or self.mysli or self.idzie or self.pedzel)

    def poza(self, t):
        """Zwraca (poza, wysokosc_skoku), gdzie wysokosc to czesc rozmiaru postaci."""
        oddech = math.sin(t * 2.2)
        p = dict(usta=0, powieki=0, oczy="", patrzy=(0, 0), brwi=0, kat=0,
                 sx=1 - .008 * oddech, sy=1 + .012 * oddech, reka_l=-48 + 3 * oddech,
                 reka_p=-48 + 3 * oddech, noga_l=0, noga_p=0, kropki=None, zzz=None, mina="",
                 okulary=self.okulary, stroj=self.stroj, czas=t,
                 czapka=self.czapka, sluchawki=self.sluchawki, kupa=0, pedzel=self.pedzel and not self.spi)
        w_gore = 0

        # Mruganie i rozgladanie sie
        if t > self.mruga + .16:
            self.mruga = t + random.uniform(1.8, 5)
        elif t > self.mruga:
            p["powieki"] = math.sin((t - self.mruga) / .16 * math.pi)
        if t > self.zmiana_wzroku:
            self.zmiana_wzroku = t + random.uniform(1.5, 4)
            self.cel_patrzenia = random.choice([(0, 0), (0, 0), (-1, 0), (.8, -.3), (-.6, .4), (-.7, -.5)])
        cel = self.kursor or self.cel_patrzenia
        if self.mowi or self.slucha:
            cel = (0, 0)
        if self.mysli:
            cel = (.6, -.9)
        for i in (0, 1):
            self.patrzy[i] += (cel[i] - self.patrzy[i]) * .3
        p["patrzy"] = tuple(self.patrzy)

        if t < self.zamkniete_do:
            p["powieki"] = 1
        if self.spi:
            p.update(powieki=1, oczy="spi", zzz=t, brwi=-4, reka_l=-70, reka_p=-70, kat=-5,
                     sy=.96 + .02 * math.sin(t * 1.4), sx=1.02 - .012 * math.sin(t * 1.4))
        if self.slucha:
            p.update(brwi=9, reka_p=62, kat=-4)
        if self.mysli:
            p.update(kropki=t, brwi=6, reka_l=-20)
        if self.mowi:
            p["usta"] = .12 + .88 * abs(math.sin(t * 10.5) * math.sin(t * 6.1 + 1))
            p["reka_l"] = -30 + 22 * math.sin(t * 3.1)
            p["reka_p"] = -30 + 22 * math.sin(t * 3.7 + 2)
            p["brwi"] = 3 + 3 * math.sin(t * 2.7)
            p["kat"] = 2 * math.sin(t * 2.3)

        if self.idzie and not self.spi:
            r = t * 9
            p.update(noga_l=24 * max(0, math.sin(r)), noga_p=24 * max(0, -math.sin(r)), patrzy=(self.idzie, .1),
                     reka_l=-45 + 28 * math.sin(r), reka_p=-45 - 28 * math.sin(r), kat=-6 * self.idzie + 3 * math.sin(r),
                     sy=1 - .03 * abs(math.cos(r)))
            w_gore = .025 * abs(math.sin(r))
        if p["pedzel"]:
            p.update(kropki=None, reka_p=35 + 28 * math.sin(t * 5), patrzy=(.8, -.2 - .4 * math.sin(t * 5)))
        if t > self.mina_do:
            self.mina = ""
        if self.mina and not self.spi and not self.mysli:
            p["mina"] = self.mina
            if self.mina == "wesoly":
                p["oczy"] = "radosne"
            elif self.mina == "zdziwiony":
                p["brwi"] += 12
            elif self.mina == "smutny":
                p.update(kat=3, reka_l=-72, reka_p=-72)

        # Z nudow czasem cos zrobi sam
        if self.spi or self.zajety() or self.slucha:
            self.nuda = t + random.uniform(60, 150)
        elif t > self.nuda:
            self.ruch, self.start = random.choice(["skocz", "pomachaj", "obrot"]), t

        if self.ruch:
            f = (t - self.start) / CZASY[self.ruch]
            if f >= 1:
                self.ruch = None
            else:
                w_gore = max(w_gore, self._ruch(p, f, t))
        return p, w_gore

    def _ruch(self, p, f, t):
        radosc = dict(oczy="radosne") if not self.mowi else {}
        if self.ruch in ("skocz", "salto"):
            ile = 2 if self.ruch == "skocz" else 1
            q = (f * ile) % 1
            if q < .18:                                 # przysiad
                g = math.sin(q / .18 * math.pi / 2)
                p.update(sy=1 - .2 * g, sx=1 + .12 * g, reka_l=-75, reka_p=-75)
                return 0
            if q > .86:                                 # ladowanie
                g = math.sin((q - .86) / .14 * math.pi)
                p.update(sy=1 - .16 * g, sx=1 + .1 * g)
                return 0
            lot = (q - .18) / .68
            p.update(sy=1.05, sx=.96, reka_l=62, reka_p=62, noga_l=12, noga_p=12, **radosc)
            p["usta"] = max(p["usta"], .7)
            if self.ruch == "salto":
                p["kat"] = -360 * plynnie(lot)
            return (.8 if self.ruch == "salto" else .55) * 4 * lot * (1 - lot)
        if self.ruch == "obrot":
            p.update(kat=-360 * plynnie(f), reka_l=20, reka_p=20, **radosc)
        elif self.ruch == "tancz":
            r = (t - self.start) * 7.5
            p.update(kat=11 * math.sin(r), reka_l=25 + 50 * math.sin(r), reka_p=25 - 50 * math.sin(r),
                     noga_l=20 * max(0, math.sin(r)), noga_p=20 * max(0, -math.sin(r)),
                     sy=1 - .05 * abs(math.cos(r)), sx=1 + .03 * abs(math.cos(r)), **radosc)
            p["usta"] = max(p["usta"], .35)
            return .05 * abs(math.sin(r))
        elif self.ruch == "pomachaj":
            p.update(reka_p=58 + 28 * math.sin((t - self.start) * 13), kat=-3, brwi=5)
            p["usta"] = max(p["usta"], .4)
        elif self.ruch == "kupa":
            s = t - self.start
            if s < 1.7:                                 # kuca i sie wysila
                g = min(1, s / .4)
                p.update(sy=1 - .16 * g + .012 * math.sin(s * 60), sx=1 + .1 * g, reka_l=-15, reka_p=-15,
                         mina="zly", powieki=.55 * g, patrzy=(0, .3))
            else:
                p["kupa"] = min(1, (s - 1.7) / .25)
                if s < 2.1:
                    p.update(sy=1.07, sx=.95)
                p.update(mina="zdziwiony", patrzy=(.9, .8) if s < 5.5 else (0, 0), kat=-3)
        elif self.ruch == "smiej":
            r = (t - self.start) * 22
            p.update(sy=1 - .035 * abs(math.sin(r)), sx=1 + .02 * abs(math.sin(r)),
                     reka_l=-15, reka_p=-15, kat=4 * math.sin(r / 4), oczy="radosne")
            p["usta"] = .55 + .3 * abs(math.sin(r))
        return 0


# ===== DYMEK =====

def czcionka(rozmiar):
    for nazwa in ("seguisb.ttf", "segoeui.ttf", "arial.ttf", "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(nazwa, rozmiar)
        except OSError:
            pass
    return ImageFont.load_default(rozmiar)


def rysuj_dymek(tekst, wys_ekranu):
    """Zwraca obrazek RGB z tekstem w chmurce i ogonkiem na dole po prawej."""
    if len(tekst) > 340:
        tekst = tekst[:337].rsplit(" ", 1)[0] + "..."
    roz = max(14, int(wys_ekranu * .0175))
    font, maks = czcionka(roz * 2), roz * 2 * 17
    linie, linia = [], ""
    for slowo in tekst.split():
        proba = (linia + " " + slowo).strip()
        if linia and font.getlength(proba) > maks:
            linie.append(linia)
            linia = slowo
        else:
            linia = proba
    linie.append(linia)
    odstep, margines, ogon = int(roz * 2.7), int(roz * 1.5), int(roz * 1.4)
    szer = int(max(max(font.getlength(x) for x in linie), roz * 5)) + 2 * margines
    wys = odstep * len(linie) + int(margines * 1.4)
    szer, wys = szer + szer % 2, wys + wys % 2
    obraz = Image.new("RGB", (szer, wys + ogon + ogon % 2), TLO)
    rys = ImageDraw.Draw(obraz)
    k, r = max(4, roz // 3), roz + 6
    x = szer - int(roz * 4)
    rys.polygon([(x, wys - k), (x + ogon * 2, wys - k), (x + ogon * 2, wys + ogon - 1)], fill=KONTUR)
    rys.rounded_rectangle([0, 0, szer - 1, wys - 1], r, fill=KONTUR)
    rys.rounded_rectangle([k, k, szer - 1 - k, wys - 1 - k], r - k, fill=(255, 250, 240))
    rys.polygon([(x + 2 * k, wys - 2 * k), (x + ogon * 2 - k, wys - 2 * k),
                 (x + ogon * 2 - k, wys + ogon - 3 * k)], fill=(255, 250, 240))
    for i, tekst_linii in enumerate(linie):
        rys.text((margines, int(margines * .55) + i * odstep), tekst_linii, font=font, fill=KONTUR)
    return obraz.reduce(2)


# ===== OKNO =====

def obszar_ekranu(okno):
    """Ekran bez paska zadan: (lewo, gora, prawo, dol)."""
    if sys.platform == "win32":
        import ctypes
        from ctypes import wintypes
        r = wintypes.RECT()
        if ctypes.windll.user32.SystemParametersInfoW(48, 0, ctypes.byref(r), 0):
            return r.left, r.top, r.right, r.bottom
    return 0, 0, okno.winfo_screenwidth(), okno.winfo_screenheight()


STOP = Path(tempfile.gettempdir()) / "ciastek_stop"
POZA_EKRANEM = "+-6000+-6000"


class Okno:
    def __init__(self, polecenia):
        if sys.platform == "win32":
            import ctypes
            try:
                ctypes.windll.shcore.SetProcessDpiAwareness(1)
            except (AttributeError, OSError):
                pass
        import tkinter as tk
        self.tk, self.polecenia = tk, polecenia
        self.okno = tk.Tk()
        self.okno.title("Ciastek")
        self.okno.overrideredirect(True)
        self.okno.attributes("-topmost", True)
        kolor = "#%02x%02x%02x" % TLO
        self.okno.configure(bg=kolor)
        if sys.platform == "win32":
            self.okno.attributes("-transparentcolor", kolor)
        self.napis = tk.Label(self.okno, bd=0, bg=kolor, highlightthickness=0)
        self.napis.place(x=0, y=0)
        self.napis.bind("<Button-1>", self._zlap)
        self.napis.bind("<B1-Motion>", self._ciagnij)
        self.napis.bind("<Button-3>", lambda _: otworz_panel("--pisz"))
        self.napis.bind("<Double-Button-1>", lambda _: polecenia.put("skocz"))

        self.okno_dymka = tk.Toplevel(self.okno)
        self.okno_dymka.overrideredirect(True)
        self.okno_dymka.attributes("-topmost", True)
        self.okno_dymka.geometry("10x10" + POZA_EKRANEM)
        self.okno_dymka.configure(bg=kolor)
        if sys.platform == "win32":
            self.okno_dymka.attributes("-transparentcolor", kolor)
        self.napis_dymka = tk.Label(self.okno_dymka, bd=0, bg=kolor, highlightthickness=0)
        self.napis_dymka.place(x=0, y=0)
        self.napis_dymka.bind("<Button-1>", lambda _: STOP.touch())
        self.dymek, self.dymek_do = None, 0
        self._nie_zabieraj_fokusu()

        self.lewo, self.gora, self.prawo, self.dol = obszar_ekranu(self.okno)
        self.wys = self.dol - self.gora
        self.rog = None                     # wlasne miejsce, jesli ktos go przeciagnie
        self.powieksz, self.cel, self.ukryty = 0.0, 0.0, False
        self.spacer, self.odejscie, self.nastepny_spacer = False, 0.0, time.time() + 240
        self.mysz, self.mysz_do, self.wychodzi = None, 0, False
        wczytaj_ustawienia()
        self.rysownik, self.animator = Rysownik(), Animator(time.time())
        self.ostatnio, self.klatka_nr = time.time(), 0
        self.klatka()

    def _nie_zabieraj_fokusu(self):
        """Klikniecia i dymki nie moga przelaczac okna, w ktorym piszesz albo grasz."""
        if sys.platform != "win32":
            return
        import ctypes
        for okno in (self.okno, self.okno_dymka):
            okno.update_idletasks()
            uchwyt = ctypes.c_void_p(int(okno.wm_frame(), 16))
            styl = ctypes.windll.user32.GetWindowLongW(uchwyt, -20)
            # WS_EX_NOACTIVATE i WS_EX_TOOLWINDOW
            ctypes.windll.user32.SetWindowLongW(uchwyt, -20, styl | 0x08000000 | 0x80)

    def _miejsce(self):
        """Aktualny rozmiar i pozycja: plynnie miedzy rogiem a srodkiem."""
        f = plynnie(self.powieksz)
        maly, duzy = int(self.wys * MALY), int(self.wys * DUZY)
        bok = int(maly + (duzy - maly) * f) // 2 * 2
        rx, ry = self.rog or (self.prawo - maly - 8, self.dol - maly)
        rx = max(self.lewo, rx - self.odejscie)
        sx = (self.lewo + self.prawo - duzy) / 2
        sy = self.gora + (self.wys - duzy) / 2
        return bok, rx + (sx - rx) * f, ry + (sy - ry) * f

    def _zlap(self, zdarzenie):
        self.chwyt = (zdarzenie.x, zdarzenie.y)
        STOP.touch()                        # klikniecie w Ciastka przerywa mowienie i zadania

    def _ciagnij(self, zdarzenie):
        if self.cel == 0 and self.powieksz == 0:
            self.rog = (zdarzenie.x_root - self.chwyt[0], zdarzenie.y_root - self.chwyt[1])

    def _obrazek(self, obraz):
        return self.tk.PhotoImage(data=b"P6 %d %d 255 " % obraz.size + obraz.tobytes(), format="PPM")

    def _pokaz_dymek(self, tekst, t):
        if not DYMEK or self.ukryty or not tekst:
            return
        obraz = rysuj_dymek(tekst, self.wys)
        self.dymek, self.obrazek_dymka = obraz.size, self._obrazek(obraz)
        self.dymek_do = t + 60              # zniknie chwile po "cicho"
        self.napis_dymka.configure(image=self.obrazek_dymka)

    def _schowaj_dymek(self):
        self.dymek = None
        self.okno_dymka.geometry(POZA_EKRANEM)

    def _polecenie(self, co, t):
        if co.startswith("dymek "):
            self._pokaz_dymek(co[6:], t)
            return
        if co == "cicho" and self.dymek:
            self.dymek_do = t + 1.8
        if co == "zniknij" and self.dymek:
            self._schowaj_dymek()
        if co == "duzy":
            self.cel = 1.0
        elif co == "maly":
            self.cel = 0.0
        elif co == "spacer":
            self.spacer, self.animator.idzie, self.animator.spi = True, -1, False
        elif co == "wyjdz":                 # idzie za krawedz ekranu, bo przechodzi na telefon
            self.wychodzi, self.spacer, self.animator.idzie, self.animator.spi = True, False, 1, False
        elif co == "zniknij":
            self.ukryty = True
            self.okno.geometry(POZA_EKRANEM)
        if co in ("wroc", "duzy") and (self.ukryty or self.wychodzi):
            if self.wychodzi:
                self.wychodzi, self.odejscie, self.animator.idzie = False, 0.0, 0
            self.ukryty = False
        self.animator.polecenie("pomachaj" if co == "wroc" else co, t)

    def klatka(self):
        t = time.time()
        while not self.polecenia.empty():
            co = self.polecenia.get_nowait()
            if co == "koniec":
                self.okno.destroy()
                return
            self._polecenie(co, t)

        krok = min(.1, t - self.ostatnio) / .7
        self.ostatnio = t
        if self.powieksz < self.cel:
            self.powieksz = min(self.cel, self.powieksz + krok)
        elif self.powieksz > self.cel:
            self.powieksz = max(self.cel, self.powieksz - krok)

        if self.dymek and t > self.dymek_do:
            self._schowaj_dymek()

        # Oczy ida za myszka
        bok, x, y = self._miejsce()
        mx, my = self.okno.winfo_pointerx(), self.okno.winfo_pointery()
        if (mx, my) != self.mysz:
            self.mysz, self.mysz_do = (mx, my), t + 3
        dx, dy = mx - (x + bok / 2), my - (y + bok * .45)
        d = math.hypot(dx, dy)
        self.animator.kursor = (dx / d, dy / d) if t < self.mysz_do and d > bok * .2 else None

        # Spacer po dole ekranu: w lewo za polowe i z powrotem
        a = self.animator
        if self.spacer and (self.cel or a.spi or a.mowi or a.slucha):
            a.idzie = 1 if self.odejscie else 0         # cos sie dzieje, wiec wraca na miejsce
        elif SPACER and not self.spacer and t > self.nastepny_spacer:
            self.nastepny_spacer = t + random.uniform(200, 420)
            if not (a.zajety() or a.spi or a.slucha or self.cel or self.ukryty):
                self.spacer, a.idzie = True, -1
        if self.wychodzi and not self.ukryty:
            self.cel, a.idzie = 0.0, 1
            self.odejscie -= krok * .7 * self.wys * .3
            if self.odejscie < -(self.wys * MALY + 40):
                self.ukryty, a.idzie = True, 0
                self.okno.geometry(POZA_EKRANEM)
        if self.spacer:
            self.odejscie = max(0, self.odejscie - a.idzie * krok * .7 * self.wys * .16)
            if self.odejscie > .55 * (self.prawo - self.lewo):
                a.idzie = 1
            elif self.odejscie == 0 and a.idzie >= 0:
                self.spacer, a.idzie = False, 0
        poza, w_gore = self.animator.poza(t)
        if not self.ukryty:
            y = max(self.gora - bok * .1, y - w_gore * bok)
            obraz = self.rysownik.rysuj(bok, poza)
            nowy = self._obrazek(obraz)
            self.napis.configure(image=nowy)
            self.obrazek = nowy
            self.okno.geometry(f"{bok}x{bok}+{int(x)}+{int(y)}")
            if self.dymek:
                szer, wys = self.dymek
                dx = min(max(x + bok * .42 - szer, self.lewo + 4), self.prawo - szer - 4)
                dy = max(self.gora + 4, y + bok * .1 - wys)
                self.okno_dymka.geometry(f"{szer}x{wys}+{int(dx)}+{int(dy)}")
            self.klatka_nr += 1
            if self.klatka_nr % 40 == 0:
                wczytaj_ustawienia()
            if self.klatka_nr % 100 == 0:           # inne okna lubia sie wepchnac na wierzch
                self.okno.attributes("-topmost", True)

        # Szybko tylko wtedy, gdy cos sie dzieje. W spoczynku oszczedza procesor.
        ruch = self.animator.zajety() or self.powieksz != self.cel
        odstep = 200 if self.ukryty else 25 if ruch else 70
        zuzyte = int((time.time() - t) * 1000)
        self.okno.after(max(5, odstep - zuzyte), self.klatka)


# ===== PANEL USTAWIEN =====

# (nazwa, opis, rodzaj, mozliwosci albo zakres, wartosc domyslna)
POLA_PANELU = [
    ("Rozmowa",),
    ("CHARAKTER", "Charakter", "lista", {"normalny": "normalny", "sarkastyczny": "sarkastyczny", "miły": "miły",
                                         "szalony": "szalony"}, "normalny"),
    ("TRYB", "Kiedy słucha", "lista", {"rozmowa": "imię raz, potem normalna rozmowa", "zawsze": "cały czas",
                                       "slowo": "tylko po imieniu"}, "rozmowa"),
    ("CISZA_ZDANIA", "Ile czeka, aż skończysz zdanie (s)", "suwak", (.6, 3, .1), 1.3),
    ("AI", "Które AI", "lista", {"auto": "Gemini, a gdy padnie, Ollama", "gemini": "tylko Gemini",
                                 "ollama": "tylko lokalna Ollama"}, "auto"),
    ("Głos",),
    ("GLOS_EDGE", "Głos", "lista", {"pl-PL-MarekNeural": "Marek", "pl-PL-ZofiaNeural": "Zofia"}, "pl-PL-MarekNeural"),
    ("LEKTOR_GLOS", "Lektor do filmów", "lista", {"brian": "Brian", "florian": "Florian", "remy": "Remy", "giuseppe": "Giuseppe", "andrew": "Andrew", "ava": "Ava (kobieta)",
                                                  "marek": "Marek, niższy i wolniejszy"}, "brian"),
    ("WYSOKOSC", "Wysokość (0 = naturalna)", "suwak_hz", (-40, 60, 5), 20),
    ("TEMPO", "Tempo (0 = zwykłe)", "suwak_procent", (-30, 50, 5), 8),
    ("SLUCHAWKI", "Mam słuchawki (wystarczy samo „stop”)", "tak_nie", None, False),
    ("Kto mówi i noc",),
    ("KTO_MOWI", "Czyj głos słucha", "lista", {"wyl": "wszystkich", "proba": "wszystkich, ale zapisuje raport",
                                               "wl": "tylko zapisanych osób"}, "wyl"),
    ("PROG_GLOSU", "Jak ostro sprawdza głos (%)", "suwak", (25, 85, 1), 50),
    ("NOC_SAM", "Tryb nocny włącza się sam", "tak_nie", None, False),
    ("NOC_OD", "Noc od godziny", "suwak", (18, 23, 1), 22),
    ("NOC_DO", "Noc do godziny", "suwak", (4, 11, 1), 7),
    ("Wygląd",),
    ("MALY", "Wielkość w rogu (% ekranu)", "suwak_czesc", (10, 40, 1), .21),
    ("DUZY", "Wielkość na środku (% ekranu)", "suwak_czesc", (30, 90, 5), .60),
    ("DYMEK", "Pokazuje dymek z tekstem", "tak_nie", None, True),
    ("SPACER", "Czasem sam spaceruje po dole ekranu", "tak_nie", None, False),
    ("Życie i widżety",),
    ("ZAGADUJE", "Sam zagaduje", "lista", {"wcale": "Wcale", "rzadko": "Rzadko, do 2 razy dziennie", "czesciej": "Częściej, do 5 razy dziennie"}, "rzadko"),
    ("ZAGADUJE_GLOSEM", "Zagaduje na głos, a nie tylko dymkiem", "tak_nie", None, False),
    ("LIMIT_GRANIA", "Przypomnij o przerwie po (min grania, 0 = nigdy)", "suwak", (0, 300, 15), 0),
    ("WIDZET_ZEGAR", "Na pulpicie: zegar i pogoda", "tak_nie", None, False),
    ("WIDZET_MUZYKA", "Na pulpicie: muzyka", "tak_nie", None, False),
    ("WIDZET_LISTA", "Na pulpicie: lista", "tak_nie", None, False),
    ("WIDZET_KOMPUTER", "Na pulpicie: stan komputera", "tak_nie", None, False),
    ("WIDZET_ROZMIAR", "Wielkość widżetów (%)", "suwak", (70, 150, 5), 115),
    ("MOTYW", "Wygląd Windowsa", "lista", {"": "Mój własny, nie ruszaj", "auto": "Ciastka, sam zmienia się na święta", "zwykly": "Ciastka, zawsze zwykły", "swieta": "Świąteczny",
                                                "sylwester": "Sylwestrowy", "halloween": "Halloween", "urodziny": "Urodzinowy"}, ""),
    ("MOTYW_IKONY", "Motyw zmienia foldery, kosz i komputer", "tak_nie", None, True),
    ("MOTYW_KURSOR", "Motyw zmienia kursor", "tak_nie", None, True),
    ("MOTYW_OKNA", "Motyw ozdabia okna folderów", "tak_nie", None, True),
    ("MOTYW_RUCH", "Ozdoby się ruszają", "tak_nie", None, True),
    ("Karta graficzna",),
    ("KARTA", "Ciastek może używać karty graficznej", "tak_nie", None, True),
    ("KARTA_TRYB", "Jak mocno", "lista", {"oszczednie": "Oszczędnie", "normalnie": "Normalnie", "maksa": "Na maksa"}, "normalnie"),
    ("KARTA_MOWA", "Rozpoznawanie mowy na karcie", "tak_nie", "mowa", False),
    ("KARTA_ROZMOWA", "Rozmowa bez internetu (Ollama) na karcie", "tak_nie", "rozmowa", True),
    ("KARTA_OBRAZKI", "Obrazki na karcie, gdy skończy się darmowy limit", "tak_nie", "obrazki", False),
    ("KARTA_GRY", "Schodź z karty podczas gier", "tak_nie", None, True),
    ("KARTA_TEMP", "Najwyższa temperatura (°C)", "suwak", (60, 90, 1), 80),
    ("KARTA_ZWOLNIJ", "Zwolnij pamięć karty po (min)", "suwak", (1, 60, 1), 5),
    ("Prywatność i komputer",),
    ("POWIADOMIENIA_NA_TELEFON", "Wysyła na połączony telefon to, co mówi sam z siebie", "tak_nie", None, True),
    ("AKTUALIZACJE", "Raz dziennie sprawdza, czy jest nowa wersja, i pyta o zgodę", "tak_nie", None, True),
    ("OSTRZEGA_DYSK", "Ostrzega, gdy kończy się miejsce na dysku", "tak_nie", None, True),
    ("PRZYPOMINA_SPRZATANIE", "Raz w miesiącu mówi, ile uzbierało się śmieci", "tak_nie", None, True),
    ("KOPIA_CIASTKA", "Raz w tygodniu robi kopię swoich ustawień, notatek i umiejętności", "tak_nie", None, True),
    ("PODPOWIADA", "Co dwa dni podpowiada coś, czego jeszcze nie używasz", "tak_nie", None, True),
    ("KOPIE_PROJEKTOW", "Kopie projektów z Blendera i Roblox Studio", "tak_nie", None, True),
    ("WYSYLAJ_NAGRANIE", "Gemini słucha nagrania (lepiej rozumie)", "tak_nie", None, True),
    ("PAMIEC_ROZMOW", "Zapisuje krótkie streszczenia rozmów", "tak_nie", None, True),
    ("ROZWOJ", "Prowadzi dzienniczek, a jego charakter się zmienia", "tak_nie", None, True),
    ("PILNUJ_RAM", "Pyta, co wyłączyć, gdy komputer muli", "tak_nie", None, True),
    ("MIASTO", "Miasto do pogody", "tekst", None, "Warszawa"),
]


def do_pola(rodzaj, wartosc):
    """Wartosc z pliku -> to, co pokazuje suwak."""
    if rodzaj in ("suwak_hz", "suwak_procent"):
        return int(str(wartosc).strip("Hz%+") or 0) if isinstance(wartosc, str) else wartosc
    return round(wartosc * 100) if rodzaj == "suwak_czesc" else wartosc


def z_pola(rodzaj, wartosc):
    """To, co ustawiono suwakiem -> wartosc do pliku."""
    if rodzaj == "suwak_hz":
        return f"{int(round(wartosc)):+d}Hz"
    if rodzaj == "suwak_procent":
        return f"{int(round(wartosc)):+d}%"
    return round(wartosc / 100, 3) if rodzaj == "suwak_czesc" else round(wartosc, 2)


def otworz_panel(ktory="--panel"):
    import subprocess
    subprocess.Popen([sys.executable, __file__, ktory])


def okno_pisania():
    """Male okienko do pisania. Zapisuje tekst do pliku, a jarvis.py go odbiera."""
    import tkinter as tk
    from tkinter import ttk
    cel = USTAWIENIA.parent / "napisane.txt"
    okno = tk.Tk()
    okno.title("Napisz do Ciastka")
    okno.attributes("-topmost", True)
    okno.resizable(False, False)
    ramka = ttk.Frame(okno, padding=14)
    ramka.grid()
    pole = tk.Text(ramka, width=46, height=3, font=("Segoe UI", 11), wrap="word")
    pole.grid(row=0, column=0, columnspan=3)
    stan = ttk.Label(ramka, text="Enter wysyła, Shift+Enter to nowa linia, Esc zamyka")
    stan.grid(row=1, column=0, sticky="w", pady=(8, 0))

    def wyslij(_=None):
        tekst = pole.get("1.0", "end").strip()
        if tekst:
            tymczasowy = cel.with_suffix(".tmp")
            tymczasowy.write_text(tekst, encoding="utf-8")
            os.replace(tymczasowy, cel)
            pole.delete("1.0", "end")
        return "break"
    pole.bind("<Return>", wyslij)
    pole.bind("<Shift-Return>", lambda _: None)
    okno.bind("<Escape>", lambda _: okno.destroy())
    ttk.Button(ramka, text="Ustawienia", command=otworz_panel).grid(row=1, column=1, sticky="e", pady=(8, 0), padx=(8, 0))
    ttk.Button(ramka, text="Wyślij", command=wyslij).grid(row=1, column=2, sticky="e", pady=(8, 0), padx=(8, 0))
    okno.update_idletasks()
    okno.geometry(f"+{(okno.winfo_screenwidth() - okno.winfo_width()) // 2}+{okno.winfo_screenheight() * 2 // 3}")
    okno.after(100, lambda: (okno.focus_force(), pole.focus_set()))
    okno.mainloop()


def stan_karty():
    """To, co jarvis.py wie o karcie graficznej."""
    try:
        return json.loads((USTAWIENIA.parent / "karta.json").read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return {}


def napisz(tekst):
    """Przekazuje polecenie do jarvis.py tak, jakby ktos je wpisal."""
    cel = USTAWIENIA.parent / "napisane.txt"
    tymczasowy = cel.with_suffix(".tmp")
    tymczasowy.write_text(tekst, encoding="utf-8")
    os.replace(tymczasowy, cel)


def opis_karty(s):
    k = s.get("karta")
    if not s or time.time() - s.get("kiedy", 0) > 90:
        return "Włącz Ciastka, żeby zobaczyć stan karty."
    if not k:
        return "Nie widzę karty graficznej."
    if not k["nvidia"]:
        return f"{k['nazwa']}\nTemperatury i pamięci tej karty nie umiem odczytać."
    return (f"{k['nazwa']}\nPamięć: {k['zajete']:g} z {k['vram']:g} GB    Temperatura: {k['temp']}°C    Praca: {k['praca']}%\n"
            + ("Trwa gra: " + s["gra"] if s.get("gra") else "Teraz używa modelu mowy: " + s["model"] if s.get("model") else "Ciastek teraz jej nie używa"))


def pole_karty(ramka):
    """Podglad na zywo i przyciski do dodatkow. Zwraca nastepny wolny wiersz."""
    from tkinter import ttk
    napis = ttk.Label(ramka, justify="left")
    napis.grid(row=0, column=0, columnspan=2, sticky="w", pady=(0, 10))
    guziki = ttk.Frame(ramka)
    guziki.grid(row=1, column=0, columnspan=2, sticky="w", pady=(0, 10))
    przyciski = {}
    for i, (co, opis, polecenie) in enumerate((("mowa", "Pobierz dodatek do mowy (ok. 3 GB)", "pobierz dodatek do mowy"),
                                               ("obrazki", "Pobierz dodatek do obrazków (ok. 6 GB)", "pobierz dodatek do obrazków"))):
        przyciski[co] = ttk.Button(guziki, text=opis, command=lambda p=polecenie: napisz(p))
        przyciski[co].grid(row=0, column=i, padx=(0, 8))

    def odswiez():
        s = stan_karty()
        napis.configure(text=opis_karty(s))
        for co, guzik in przyciski.items():
            if s.get("sa", {}).get(co):
                guzik.configure(text="Dodatek do " + ("mowy" if co == "mowa" else "obrazków") + ": jest", state="disabled")
            else:
                guzik.configure(state="disabled" if not s or s.get("pobiera") or s.get("niedostepne", {}).get(co) else "normal")
        ramka.after(3000, odswiez)
    odswiez()
    return 2


def okno_kodu(kod):
    import tkinter as tk
    from tkinter import ttk
    okno = tk.Tk()
    okno.title("Połącz z telefonem")
    okno.attributes("-topmost", True)
    okno.resizable(False, False)
    r = ttk.Frame(okno, padding=24)
    r.grid()
    ttk.Label(r, text="W Ciastku na telefonie otwórz „Połączenie z komputerem” i wpisz:").grid(row=0, column=0)
    ttk.Label(r, text=kod, font=("Consolas", 30, "bold")).grid(row=1, column=0, pady=14)
    ttk.Label(r, text="Telefon i komputer muszą być w tym samym Wi-Fi. Gdy Windows zapyta o zaporę, zezwól na sieci prywatne.\n"
                      "Kto zna ten kod, może sterować tym komputerem w Twojej sieci, więc nikomu go nie podawaj.", justify="center").grid(row=2, column=0)
    ttk.Button(r, text="Gotowe", command=okno.destroy).grid(row=3, column=0, pady=(16, 0))
    okno.mainloop()


def pierwszy_raz():
    """Okienko po instalacji: klucz Gemini, miejscowosc i autostart."""
    import subprocess
    import tkinter as tk
    import webbrowser
    from tkinter import ttk
    folder = USTAWIENIA.parent
    okno = tk.Tk()
    okno.title("Cześć, jestem Ciastek!")
    okno.attributes("-topmost", True)
    okno.resizable(False, False)
    r = ttk.Frame(okno, padding=18)
    r.grid()
    ttk.Label(r, text="Żebym umiał rozmawiać, potrzebuję darmowego klucza Gemini.\nZostanie tylko na tym komputerze. Nikomu go nie wysyłaj.",
              justify="left").grid(row=0, column=0, columnspan=3, sticky="w")
    ttk.Label(r, text="Klucz").grid(row=1, column=0, sticky="w", pady=(12, 0))
    klucz, miasto, autostart = tk.StringVar(okno), tk.StringVar(okno), tk.BooleanVar(okno, True)
    ttk.Entry(r, textvariable=klucz, width=44, show="•").grid(row=1, column=1, pady=(12, 0), padx=8)
    ttk.Button(r, text="Weź klucz", command=lambda: webbrowser.open("https://aistudio.google.com/apikey")).grid(row=1, column=2, pady=(12, 0))
    ttk.Label(r, text="Miejscowość").grid(row=2, column=0, sticky="w", pady=(8, 0))
    ttk.Entry(r, textvariable=miasto, width=44).grid(row=2, column=1, pady=(8, 0), padx=8)
    ttk.Checkbutton(r, text="Włączaj się razem z komputerem i czekaj uśpiony", variable=autostart).grid(row=3, column=0, columnspan=3, sticky="w", pady=(10, 0))
    ttk.Label(r, text="Potem powiedz po prostu „Ciastek”. Za pierwszym razem pobiorę model mowy, około 50 MB.").grid(
        row=4, column=0, columnspan=3, sticky="w", pady=(10, 0))

    def gotowe(z_kluczem):
        if z_kluczem and klucz.get().strip():
            (folder / "klucz.txt").write_text(klucz.get().strip(), encoding="utf-8")
        else:
            (folder / "bez_klucza").touch()
        if miasto.get().strip():
            try:
                dane = json.loads(USTAWIENIA.read_text(encoding="utf-8"))
            except (OSError, ValueError):
                dane = {}
            dane["MIASTO"] = miasto.get().strip()[:59]
            USTAWIENIA.write_text(json.dumps(dane, ensure_ascii=False, indent=1), encoding="utf-8")
        if autostart.get():
            subprocess.Popen([sys.executable, str(folder / "jarvis.py"), "--instaluj"], creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        okno.destroy()
    def z_kopii():
        """Nowy komputer albo format: najpierw dane z kopii, a klucz i tak trzeba wpisac."""
        from tkinter import filedialog, messagebox
        plik = filedialog.askopenfilename(parent=okno, title="Wybierz kopię Ciastka", filetypes=[("Kopia Ciastka", "Ciastek-kopia-*.zip")])
        if plik:
            try:
                import kopia
                messagebox.showinfo("Ciastek", f"Wczytane, plików: {kopia.wczytaj(plik)}. Teraz wpisz jeszcze klucz.", parent=okno)
            except Exception as blad:
                messagebox.showerror("Ciastek", f"Nie udało się wczytać kopii: {blad}", parent=okno)
    ttk.Button(r, text="Mam kopię", command=z_kopii).grid(row=5, column=0, sticky="w", pady=(14, 0))
    ttk.Button(r, text="Na razie bez klucza", command=lambda: gotowe(False)).grid(row=5, column=1, sticky="e", pady=(14, 0), padx=8)
    ttk.Button(r, text="Gotowe", command=lambda: gotowe(True)).grid(row=5, column=2, pady=(14, 0))
    okno.mainloop()


def panel():
    """Okienko z ustawieniami. Zapisuje ustawienia.json, a Ciastek wczytuje zmiany od razu."""
    import tkinter as tk
    from tkinter import ttk
    try:
        dane = json.loads(USTAWIENIA.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        dane = {}
    okno = tk.Tk()
    okno.title("Ustawienia Ciastka")
    okno.resizable(False, False)
    okno.attributes("-topmost", True)
    zakladki = ttk.Notebook(okno)
    zakladki.grid(padx=10, pady=(10, 0), sticky="nsew")
    pobierz, wiersz, ramka = {}, 0, None
    for pole in POLA_PANELU:
        if len(pole) == 1:
            ramka, wiersz = ttk.Frame(zakladki, padding=16), 0
            zakladki.add(ramka, text=pole[0])
            if pole[0] == "Karta graficzna":
                wiersz = pole_karty(ramka)
            continue
        nazwa, opis, rodzaj, zakres, domyslna = pole
        wartosc = dane.get(nazwa, domyslna)
        if rodzaj == "tak_nie":
            zmienna = tk.BooleanVar(okno, bool(wartosc))
            powod = stan_karty().get("niedostepne", {}).get(zakres, "") if zakres else ""
            ttk.Checkbutton(ramka, text=opis + (f"\n({powod})" if powod else ""), variable=zmienna,
                            state="disabled" if powod else "normal").grid(row=wiersz, column=0, columnspan=2, sticky="w")
            pobierz[nazwa] = zmienna.get
        else:
            ttk.Label(ramka, text=opis).grid(row=wiersz, column=0, sticky="w", padx=(0, 16), pady=2)
            if rodzaj == "lista":
                zmienna = tk.StringVar(okno, zakres.get(wartosc, zakres[domyslna]))
                ttk.Combobox(ramka, textvariable=zmienna, values=list(zakres.values()), state="readonly",
                             width=32).grid(row=wiersz, column=1, sticky="ew")
                odwrotnie = {v: k for k, v in zakres.items()}
                pobierz[nazwa] = lambda z=zmienna, o=odwrotnie: o[z.get()]
            elif rodzaj == "tekst":
                zmienna = tk.StringVar(okno, str(wartosc))
                ttk.Entry(ramka, textvariable=zmienna).grid(row=wiersz, column=1, sticky="ew")
                pobierz[nazwa] = lambda z=zmienna, d=domyslna: z.get().strip() or d
            else:
                od, do, krok = zakres
                suwak = tk.Scale(ramka, from_=od, to=do, resolution=krok, orient="horizontal", length=220)
                try:
                    suwak.set(do_pola(rodzaj, wartosc))
                except (TypeError, ValueError):
                    suwak.set(do_pola(rodzaj, domyslna))
                suwak.grid(row=wiersz, column=1, sticky="ew")
                pobierz[nazwa] = lambda x=suwak, r=rodzaj: z_pola(r, float(x.get()))
        wiersz += 1
    dol = ttk.Frame(okno, padding=(16, 8, 16, 14))
    dol.grid(sticky="ew")
    dol.columnconfigure(0, weight=1)
    stan = ttk.Label(dol, text="")

    def zapisz():
        try:
            nowe = json.loads(USTAWIENIA.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            nowe = {}
        nowe.update({nazwa: f() for nazwa, f in pobierz.items()})
        USTAWIENIA.write_text(json.dumps(nowe, ensure_ascii=False, indent=1), encoding="utf-8")
        stan.configure(text="Zapisane, już działa")
    stan.grid(row=0, column=0, sticky="w")
    ttk.Button(dol, text="Zapisz", command=zapisz).grid(row=0, column=1, sticky="e")
    okno.mainloop()


def czytaj_polecenia(kolejka):
    # Bez konsoli (pythonw) sys.stdin moze nie istniec, choc rura od Jarvisa dziala
    wejscie = sys.stdin or open(0, encoding="utf-8")
    wejscie.reconfigure(encoding="utf-8", errors="replace")
    for linia in wejscie:
        if linia.strip():
            kolejka.put(linia.strip())
    kolejka.put("koniec")           # Jarvis sie wylaczyl


def demo(kolejka):
    for co, ile in (("", 3), ("skocz", 2),
                    ("dymek Cześć! Jestem Ciastek i umiem też pisać w dymku.", 0), ("mow", 4), ("cicho", 2),
                    ("smutny", 2), ("zly", 2), ("zdziwiony", 2), ("wesoly", 2),
                    ("patrz", 3), ("niepatrz", 4),
                    ("spacer", 9), ("sluchawki", 2), ("bezsluchawek", 1), ("kupa", 8), ("duzy", 2), ("tancz", 6),
                    ("salto", 2), ("smiej", 3), ("mysl", 3), ("normalnie", 1), ("maly", 2),
                    ("spij", 4), ("obudz", 1), ("pomachaj", 3), ("koniec", 0)):
        if co:
            print("->", co)
            kolejka.put(co)
        time.sleep(ile)


if __name__ == "__main__":
    if "--kod" in sys.argv:
        okno_kodu(sys.argv[-1])
        sys.exit()
    if "--pierwszy" in sys.argv:
        pierwszy_raz()
        sys.exit()
    if "--pisz" in sys.argv:
        okno_pisania()
        sys.exit()
    if "--panel" in sys.argv:
        panel()
        sys.exit()
    kolejka = queue.Queue()
    cel = demo if "--demo" in sys.argv else czytaj_polecenia
    threading.Thread(target=cel, args=(kolejka,), daemon=True).start()
    try:
        Okno(kolejka).okno.mainloop()
    except KeyboardInterrupt:
        pass
