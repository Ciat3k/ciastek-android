"""Maly panel na pulpicie: zegar z pogoda, muzyka, lista i stan komputera. Czesci wlacza sie osobno w ustawieniach Ciastka."""
import asyncio
import ctypes
import datetime
import functools
import json
import os
import sys
import threading
import time
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

FOLDER = Path(__file__).resolve().parent
CZESCI = {"WIDZET_ZEGAR": "zegar", "WIDZET_MUZYKA": "muzyka", "WIDZET_LISTA": "lista", "WIDZET_KOMPUTER": "komputer"}
KREM, CICHY, KARMEL, FIOLET, CZERWONY = (255, 246, 232), (255, 246, 232, 150), (240, 184, 108), (171, 130, 255), (255, 122, 112)
SZER, BRZEG, CIEN = 184, 13, 10                 # przy skali 1
MIES = "sty lut mar kwi maj cze lip sie wrz paź lis gru".split()
DNI = "poniedziałek wtorek środa czwartek piątek sobota niedziela".split()


def czytaj(nazwa):
    try:
        return json.loads((FOLDER / nazwa).read_text(encoding="utf-8-sig"))
    except (OSError, ValueError):
        return {}


# ===== RYSOWANIE (bez okien, wiec da sie to sprawdzic wszedzie) =====

@functools.lru_cache(maxsize=60)
def czcionka(rozmiar, gruba=False):
    for nazwa in (("seguisb.ttf", "segoeuib.ttf", "DejaVuSans-Bold.ttf") if gruba else ("segoeui.ttf", "DejaVuSans.ttf")):
        try:
            return ImageFont.truetype(nazwa, round(rozmiar))
        except OSError:
            continue
    return ImageFont.load_default(round(rozmiar))


class Plotno:
    """Rysuje w podwojnej wielkosci i zmniejsza, dzieki czemu krawedzie sa gladkie."""

    def __init__(self, skala, wysokosc):
        self.k = skala * 2
        self.obraz = Image.new("RGBA", (round(SZER * self.k), round(wysokosc * self.k)), (0, 0, 0, 0))
        self.r = ImageDraw.Draw(self.obraz)

    def tekst(self, x, y, t, rozmiar, kolor=KREM, gruba=False, prawo=False, szer=None):
        f = czcionka(rozmiar * self.k, gruba)
        if szer and f.getlength(t) > szer * self.k:
            while t and f.getlength(t + "…") > szer * self.k:
                t = t[:-1]
            t = t.rstrip() + "…"
        self.r.text((x * self.k, y * self.k), t, font=f, fill=kolor, anchor="rs" if prawo else "ls")
        return f.getlength(t) / self.k

    def kolo(self, x, y, r, kolor):
        self.r.ellipse([(x - r) * self.k, (y - r) * self.k, (x + r) * self.k, (y + r) * self.k], fill=kolor)

    def belka(self, x0, y0, x1, y1, r, kolor):
        self.r.rounded_rectangle([x0 * self.k, y0 * self.k, x1 * self.k, y1 * self.k], r * self.k, fill=kolor)

    def ksztalt(self, punkty, kolor):
        self.r.polygon([(x * self.k, y * self.k) for x, y in punkty], fill=kolor)


def ikona_pogody(p, x, y, kod):
    """Kody pogody z Open-Meteo: 0-1 slonce, 2 slonce z chmura, 3-48 chmury i mgla, dalej deszcz, snieg i burza."""
    if kod is None:
        return
    if kod <= 2:
        p.kolo(x + (2 if kod == 2 else 0), y - (2 if kod == 2 else 0), 5.2, KARMEL)
    if kod >= 2:
        for dx, dy, r in ((-4, 2, 3.6), (0.5, 0, 4.8), (5, 2.4, 3.3)):
            p.kolo(x + dx, y + dy, r, (214, 205, 230))
        p.belka(x - 5, y + 1.5, x + 6, y + 5.6, 2, (214, 205, 230))
    snieg = kod in (71, 73, 75, 77, 85, 86)
    if kod >= 51:
        for i in (-3, 1, 5):
            if snieg:
                p.kolo(x + i, y + 9, 1.1, KREM)
            else:
                p.belka(x + i - .6, y + 7, x + i + .6, y + 10.4, .6, (130, 190, 255) if kod < 95 else KARMEL)


def wysokosc(co, d):
    return {"zegar": 50, "muzyka": 42, "lista": 27 + 15 * max(1, min(5, len(d["lista"]))) + (13 if len(d["lista"]) > 5 else 0), "komputer": 57}[co]


def zegar(p, y, d, strefy):
    t = d["teraz"]
    p.tekst(BRZEG, y + 25, f"{t:%H:%M}", 23, KREM, True)
    p.tekst(BRZEG, y + 40, f"{DNI[t.weekday()]}, {t.day} {MIES[t.month - 1]}", 10, CICHY)
    if d.get("temp") is not None:
        w = p.tekst(SZER - BRZEG, y + 22, f"{d['temp']}°", 14, KREM, True, prawo=True)
        ikona_pogody(p, SZER - BRZEG - w - 13, y + 16, d.get("kod"))
        if d.get("opady") is not None:
            p.tekst(SZER - BRZEG, y + 40, f"opady {d['opady']}%", 10, CICHY, prawo=True)


def muzyka(p, y, d, strefy):
    p.tekst(BRZEG, y + 17, d["tytul"], 11, KREM, True, szer=96)
    p.tekst(BRZEG, y + 31, d["wykonawca"] or "teraz gra", 10, CICHY, szer=96)
    x, s = SZER - BRZEG - 47, y + 20
    for i, kod in enumerate((0xB1, 0xB3, 0xB0)):
        cx = x + i * 21
        strefy.append((cx - 10, s - 13, cx + 10, s + 13, kod))
        if i == 1:
            p.kolo(cx, s, 9.5, (*FIOLET, 235))
            if d.get("gra", True):
                p.belka(cx - 3.2, s - 3.8, cx - 1, s + 3.8, .5, KREM)
                p.belka(cx + 1, s - 3.8, cx + 3.2, s + 3.8, .5, KREM)
            else:
                p.ksztalt([(cx - 2.4, s - 4.2), (cx + 4.2, s), (cx - 2.4, s + 4.2)], KREM)
        else:
            k = 1 if i else -1
            p.ksztalt([(cx - 3.4 * k, s - 4), (cx + 2.4 * k, s), (cx - 3.4 * k, s + 4)], KREM)
            p.belka(min(cx + 2.6 * k, cx + 4 * k), s - 4, max(cx + 2.6 * k, cx + 4 * k), s + 4, .4, KREM)


def lista(p, y, d, strefy):
    p.tekst(BRZEG, y + 17, "Lista", 10, KARMEL, True)
    if not d["lista"]:
        p.tekst(BRZEG, y + 32, "nic tu nie ma", 11, CICHY)
    for i, x in enumerate(d["lista"][:5]):
        p.kolo(BRZEG + 2, y + 28 + 15 * i, 1.6, FIOLET)
        p.tekst(BRZEG + 9, y + 32 + 15 * i, x, 11, KREM, szer=SZER - 2 * BRZEG - 9)
    if len(d["lista"]) > 5:
        p.tekst(BRZEG + 9, y + 32 + 75, f"i jeszcze {len(d['lista']) - 5}", 10, CICHY)


def komputer(p, y, d, strefy):
    for i, (nazwa, ile, opis) in enumerate((("Procesor", d["procesor"], f"{d['procesor']:.0f}%"), ("RAM", d["ram"], f"{d['ram']:.0f}%"),
                                            ("Karta", d["karta"], f"{d['karta_temp']}°" if d.get("karta_temp") else f"{d['karta']:.0f}%"))):
        s = y + 14 + 15 * i
        p.tekst(BRZEG, s + 3.5, nazwa, 10, CICHY)
        a, b = BRZEG + 50, SZER - BRZEG - 32
        p.belka(a, s - 1.8, b, s + 1.8, 1.8, (255, 255, 255, 34))
        if ile > 1:
            p.belka(a, s - 1.8, a + max(3.6, (b - a) * min(100, ile) / 100), s + 1.8, 1.8, CZERWONY if ile > 90 else FIOLET)
        p.tekst(SZER - BRZEG, s + 3.5, opis, 10, KREM, prawo=True)


def rysuj(czesci, d, skala):
    """Zwraca (obrazek RGBA z cieniem, strefy do klikania w pikselach obrazka)."""
    czesci = [c for c in czesci if c != "muzyka" or d.get("tytul")]
    h = sum(wysokosc(c, d) for c in czesci) + 6
    p, strefy, y = Plotno(skala, h), [], 3
    p.belka(0, 0, SZER - .4, h - .4, 14, (255, 255, 255, 30))                      # cienka jasna obwodka
    p.belka(.7, .7, SZER - 1.1, h - 1.1, 13.4, (27, 19, 39, 222))
    warstwa = Plotno(skala, h)
    for i, c in enumerate(czesci):
        if i:
            warstwa.belka(BRZEG, y - .3, SZER - BRZEG, y + .3, .1, (255, 255, 255, 24))
        globals()[c](warstwa, y, d, strefy)
        y += wysokosc(c, d)
    p.obraz.alpha_composite(warstwa.obraz)
    maly = p.obraz.resize((round(SZER * skala), round(h * skala)), Image.Resampling.LANCZOS)
    c = round(CIEN * skala)
    calosc = Image.new("RGBA", (maly.width + 2 * c, maly.height + 2 * c), (0, 0, 0, 0))
    cien = Image.new("L", calosc.size, 0)
    ImageDraw.Draw(cien).rounded_rectangle([c, c + round(2 * skala), c + maly.width - 1, c + maly.height - 1 + round(2 * skala)], round(14 * skala), fill=95)
    calosc.putalpha(cien.filter(ImageFilter.GaussianBlur(4 * skala)))
    calosc.alpha_composite(maly, (c, c))
    return calosc, [(a * skala + c, b * skala + c, e * skala + c, f * skala + c, kod) for a, b, e, f, kod in strefy]


# ===== DANE =====

def zyje(pid):
    """Widzety znikaja razem z Ciastkiem."""
    if sys.platform != "win32":
        return True
    k = ctypes.windll.kernel32
    k.OpenProcess.restype = ctypes.c_void_p
    p = k.OpenProcess(0x1000, False, pid)
    if not p:
        return False
    kod = ctypes.c_ulong()
    k.GetExitCodeProcess(ctypes.c_void_p(p), ctypes.byref(kod))
    k.CloseHandle(ctypes.c_void_p(p))
    return kod.value == 259


class Muzyka:
    """Co teraz gra, z tego samego miejsca, z ktorego bierze to Windows."""

    def __init__(self):
        self.stan = ("", "", True)
        threading.Thread(target=self._pilnuj, daemon=True).start()

    def _pilnuj(self):
        try:
            from winrt.windows.media.control import GlobalSystemMediaTransportControlsSessionManager as Menedzer
        except ImportError:
            self.stan = ("Brakuje dodatku", "winrt", True)
            return

        async def sprawdz():
            sesja = (await Menedzer.request_async()).get_current_session()
            if not sesja:
                return "", "", True
            m = await sesja.try_get_media_properties_async()
            return m.title or "", m.artist or "", int(sesja.get_playback_info().playback_status) == 4
        while True:
            try:
                self.stan = asyncio.run(sprawdz())
            except Exception:                   # odtwarzacz wlasnie sie zamyka
                self.stan = ("", "", True)
            time.sleep(1.5)


def zbierz(muzyka_teraz):
    d, k = czytaj("widzety.json"), czytaj("karta.json").get("karta") or {}
    try:
        linie = [x.strip() for x in (FOLDER / "lista.txt").read_text(encoding="utf-8-sig").splitlines() if x.strip()]
    except OSError:
        linie = []
    return {"teraz": datetime.datetime.now(), "temp": d.get("temp"), "kod": d.get("kod"), "opady": d.get("opady"), "lista": linie, "procesor": d.get("procesor", 0),
            "ram": d.get("ram", 0), "karta": k.get("praca", 0), "karta_temp": k.get("temp"), "tytul": muzyka_teraz[0], "wykonawca": muzyka_teraz[1], "gra": muzyka_teraz[2]}


# ===== OKNO =====

class Panel:
    def __init__(self, pid):
        import tkinter as tk
        self.dpi = 1.0
        if sys.platform == "win32":
            try:
                ctypes.windll.shcore.SetProcessDpiAwareness(1)      # bez tego Windows rozmazuje i powieksza
                self.dpi = ctypes.windll.user32.GetDpiForSystem() / 96
            except (AttributeError, OSError):
                pass
        self.pid, self.muzyka, self.klucz, self.strefy, self.rozmiar, self.przesuwa = pid, None, None, [], (10, 10), False
        self.okno = o = tk.Tk()
        o.overrideredirect(True)
        o.geometry("10x10+-3000+-3000")
        o.update_idletasks()
        if sys.platform == "win32":
            self.uchwyt = ctypes.c_void_p(int(o.wm_frame(), 16))
            styl = ctypes.windll.user32.GetWindowLongW(self.uchwyt, -20)
            # LAYERED: prawdziwa przezroczystosc. NOACTIVATE i TOOLWINDOW: nie zabiera fokusu i nie ma go na pasku
            ctypes.windll.user32.SetWindowLongW(self.uchwyt, -20, styl | 0x80000 | 0x08000000 | 0x80)
        o.bind("<Button-1>", self._zlap)
        o.bind("<B1-Motion>", self._ciagnij)
        o.bind("<ButtonRelease-1>", self._pusc)
        self.miejsce = czytaj("widzety_panel.json").get("miejsce")
        self.odswiez()

    def _zlap(self, e):
        self.chwyt, self.przesuwa = (e.x, e.y), False

    def _ciagnij(self, e):
        if self.przesuwa or abs(e.x - self.chwyt[0]) + abs(e.y - self.chwyt[1]) > 5:
            self.przesuwa = True
            self.miejsce = [e.x_root - self.chwyt[0], e.y_root - self.chwyt[1]]
            self.okno.geometry(f"+{self.miejsce[0]}+{self.miejsce[1]}")

    def _pusc(self, e):
        if self.przesuwa:
            (FOLDER / "widzety_panel.json").write_text(json.dumps({"miejsce": self.miejsce}), encoding="utf-8")
            return
        for a, b, c, d, kod in self.strefy:
            if a <= e.x <= c and b <= e.y <= d and sys.platform == "win32":
                ctypes.windll.user32.keybd_event(kod, 0, 0, 0)
                ctypes.windll.user32.keybd_event(kod, 0, 2, 0)

    def odswiez(self):
        u = czytaj("ustawienia.json")
        czesci = [c for ust, c in CZESCI.items() if u.get(ust)]
        if not czesci or not zyje(self.pid):
            self.okno.destroy()
            return
        if "muzyka" in czesci:
            self.muzyka = self.muzyka or Muzyka()
        d = zbierz(self.muzyka.stan if self.muzyka else ("", "", True))
        skala = self.dpi * max(70, min(150, float(u.get("WIDZET_ROZMIAR", 100)))) / 100
        klucz = json.dumps([czesci, skala, {k: v for k, v in d.items() if k != "teraz"}, f"{d['teraz']:%d %H:%M}"], default=str)
        if klucz != self.klucz and not self.przesuwa:
            self.klucz = klucz
            obraz, self.strefy = rysuj(czesci, d, skala)
            self._pokaz(obraz)
        self.okno.after(700, self.odswiez)

    def _pokaz(self, obraz):
        o = self.okno
        w, h = obraz.size
        if self.miejsce is None:                # prawy gorny rog
            x, y = o.winfo_screenwidth() - w - 6, 6
        else:
            x = max(-w // 2, min(o.winfo_screenwidth() - w // 2, self.miejsce[0]))
            y = max(0, min(o.winfo_screenheight() - 40, self.miejsce[1]))
        o.geometry(f"{w}x{h}+{x}+{y}")
        o.update_idletasks()
        if sys.platform == "win32":
            nakladaj(self.uchwyt, obraz, x, y)
            ctypes.windll.user32.SetWindowPos(self.uchwyt, ctypes.c_void_p(1), 0, 0, 0, 0, 0x13)       # na spod, pod inne okna


def nakladaj(uchwyt, obraz, x, y):
    """Rysuje okno z plynna przezroczystoscia (UpdateLayeredWindow)."""
    from ctypes import wintypes as t
    u, g = ctypes.windll.user32, ctypes.windll.gdi32
    P = ctypes.c_void_p
    for f, wynik, arg in ((u.GetDC, P, [P]), (g.CreateCompatibleDC, P, [P]), (g.CreateDIBSection, P, [P, P, ctypes.c_uint, P, P, ctypes.c_uint]), (g.SelectObject, P, [P, P]),
                          (g.DeleteObject, ctypes.c_int, [P]), (g.DeleteDC, ctypes.c_int, [P]), (u.ReleaseDC, ctypes.c_int, [P, P]),
                          (u.UpdateLayeredWindow, ctypes.c_int, [P, P, P, P, P, P, ctypes.c_uint, P, ctypes.c_uint])):
        f.restype, f.argtypes = wynik, arg
    w, h = obraz.size
    r, gg, b, a = obraz.split()
    from PIL import ImageChops
    dane = Image.merge("RGBA", (ImageChops.multiply(b, a), ImageChops.multiply(gg, a), ImageChops.multiply(r, a), a)).tobytes()      # BGRA razy przezroczystosc
    naglowek = (ctypes.c_byte * 40)()
    ctypes.memmove(naglowek, (ctypes.c_int32 * 3)(40, w, -h), 12)
    ctypes.memmove(ctypes.byref(naglowek, 12), (ctypes.c_uint16 * 2)(1, 32), 4)
    ekran, bity = u.GetDC(None), P()
    pamiec = g.CreateCompatibleDC(ekran)
    mapa = g.CreateDIBSection(ekran, ctypes.byref(naglowek), 0, ctypes.byref(bity), None, 0)
    ctypes.memmove(bity, dane, len(dane))
    stara = g.SelectObject(pamiec, mapa)
    gdzie, rozmiar, zero, mieszanie = t.POINT(x, y), t.SIZE(w, h), t.POINT(0, 0), (ctypes.c_ubyte * 4)(0, 0, 255, 1)
    ok = u.UpdateLayeredWindow(uchwyt, ekran, ctypes.byref(gdzie), ctypes.byref(rozmiar), pamiec, ctypes.byref(zero), 0, ctypes.byref(mieszanie), 2)
    g.SelectObject(pamiec, stara)
    g.DeleteObject(mapa)
    g.DeleteDC(pamiec)
    u.ReleaseDC(None, ekran)
    if not ok:
        print("(widżety: Windows nie przyjął obrazka)", file=sys.stderr)


if __name__ == "__main__":
    Panel(int(sys.argv[1]) if len(sys.argv) > 1 else os.getppid()).okno.mainloop()
