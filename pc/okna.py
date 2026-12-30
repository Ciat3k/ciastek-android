"""Ozdoby na gorze okien folderow: snieg, polewa, lampki. Leza nad oknem, a klikniecia przez nie przechodza. Samych okien nie zmieniaja."""
import base64
import ctypes
import io
import json
import math
import os
import random
import sys
import time
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw

FOLDER = Path(__file__).resolve().parent


class Ozdoba:
    def __init__(self, wersja, paczka=None):
        z = zipfile.ZipFile(io.BytesIO(paczka or base64.b64decode((FOLDER / "motyw_dane.txt").read_text(encoding="ascii"))))
        o = json.loads(z.read("okna.json"))
        self.gora, self.dol, self.bok, self.szer, self.s, self.klatki = o["gora"], o["dol"], o["bok"], o["szer"], o["skala"], o["klatki"]
        w = o["wersje"][wersja]
        obraz = lambda n: Image.open(io.BytesIO(z.read(n))).convert("RGBA")
        self.okres, self.snieg = w["okres"], w["snieg"]
        self.figurki = [(obraz(n), *reszta) for n, *reszta in w["figurki"]]
        self.gotowe, self.podklady = {}, {}
        if self.okres:
            self.kafle = [obraz(f"kafel_{wersja}_{i}.png") for i in range(self.klatki)]
            return
        self.pas = obraz(f"okno_{wersja}.png")
        maly = self.pas.getchannel("A").resize((self.pas.width // self.s, 40), Image.Resampling.BOX)       # wysokosci krawedzi, zeby lewa i prawa czesc do siebie pasowaly
        d = maly.tobytes()
        self.kolumny = [d[x::maly.width] for x in range(maly.width)]

    def _pas(self, w, klatka):
        """Pas dokladnie na okno o szerokosci w: konce zostaja cale, srodek jest skrocony."""
        s, wys = self.s, (self.gora + self.dol) * self.s
        o = Image.new("RGBA", ((w + 2 * self.bok) * s, wys), (0, 0, 0, 0))
        if self.okres:
            n, k = max(1, round(w / self.okres)), self.kafle[klatka]
            pas = Image.new("RGBA", (n * k.width, wys), (0, 0, 0, 0))
            for i in range(n):
                pas.paste(k, (i * k.width, 0))
            o.paste(pas.resize((w * s, wys), Image.Resampling.BICUBIC), (self.bok * s, 0))
            return o
        if w >= self.szer:
            return self.pas.resize(o.size, Image.Resampling.BICUBIC)
        if w in self.podklady:
            return self.podklady[w]
        ile, sr = self.szer - w, self.bok + w // 2
        zakres = range(max(self.bok + 6, sr - w // 4), max(self.bok + 7, sr + w // 4))
        x = min(zakres, key=lambda c: sum(abs(a - b) for k in (-1, 0, 1) for a, b in zip(self.kolumny[c + k], self.kolumny[c + k + ile])))
        o.paste(self.pas.crop((0, 0, x * s, wys)), (0, 0))
        o.paste(self.pas.crop(((x + ile) * s, 0, self.pas.width, wys)), (x * s, 0))
        if len(self.podklady) > 4:
            self.podklady.clear()
        self.podklady[w] = o
        return o

    def _platki(self, o, lw, klatka):
        """Drobny snieg sypie sie na zaspe. Po ostatniej klatce wraca dokladnie do pierwszej."""
        los, s, wys = random.Random(lw // 40), self.s, self.gora + 6
        d = ImageDraw.Draw(o)
        for _ in range(max(6, lw // 26)):
            x, y0, r, faza = los.uniform(0, lw + 2 * self.bok), los.uniform(0, wys), los.uniform(.5, 1.35), los.uniform(0, 6.28)
            y = (y0 + wys * klatka / self.klatki) % wys
            x += 2.2 * math.sin(faza + 2 * math.pi * klatka / self.klatki)
            jasno = round(235 * min(1, y / 9, (wys - y) / 5 + .1))
            d.ellipse([(x - r) * s, (y - r) * s, (x + r) * s, (y + r) * s], fill=(255, 255, 255, max(0, jasno)))

    def rysuj(self, w, dpi=1.0, klatka=0):
        """Obraz na okno o szerokosci w pikseli ekranu, przy skali dpi."""
        klucz = (w, dpi, klatka)
        if klucz in self.gotowe:
            return self.gotowe[klucz]
        lw, s, faza = max(120, round(w / dpi)), self.s, 2 * math.pi * klatka / self.klatki
        o = Image.new("RGBA", ((lw + 2 * self.bok) * s, (self.gora + self.dol) * s), (0, 0, 0, 0))
        if self.snieg:
            self._platki(o, lw, klatka)
        o.alpha_composite(self._pas(lw, klatka))
        if lw >= 420:
            for f, gdzie, x, nad, skok, przechyl, przes in self.figurki:
                if przechyl:
                    f = f.rotate(przechyl * math.sin(faza + przes * 6.28), Image.Resampling.BICUBIC)
                px = {"l": self.bok + x, "p": self.bok + lw - x, "s": self.bok + round(lw * x)}[gdzie] * s - (0 if gdzie == "l" else f.width // 2)
                py = round((self.gora - nad + skok * math.sin(faza)) * s) - (f.height // 2 if gdzie == "p" else 0)
                if gdzie == "s":            # nitka zaczyna sie dopiero pod polewa
                    ile = max(0, self.gora * s - py)
                    f, py = f.crop((0, ile, f.width, f.height)), py + ile
                o.alpha_composite(f, (px, max(0, py)))
        o = o.resize((w + 2 * round(self.bok * dpi), round((self.gora + self.dol) * dpi)), Image.Resampling.LANCZOS)
        if len(self.gotowe) > 3 * self.klatki:
            self.gotowe.clear()
        self.gotowe[klucz] = o
        return o


# ===== WINDOWS =====

class Pilnuj:
    """Trzyma jedna ozdobe nad kazdym oknem folderu."""

    def __init__(self, ozdoba, ruch=True):
        from ctypes import wintypes as t
        self.t, self.u, self.dwm, self.k, self.ozdoba, self.moje = t, ctypes.windll.user32, ctypes.windll.dwmapi, ctypes.windll.kernel32, ozdoba, {}
        try:
            ctypes.windll.shcore.SetProcessDpiAwareness(2)
        except (AttributeError, OSError):
            pass
        u, P = self.u, ctypes.c_void_p
        for f, w, a in ((u.CreateWindowExW, P, [t.DWORD, t.LPCWSTR, t.LPCWSTR, t.DWORD, ctypes.c_int, ctypes.c_int, ctypes.c_int, ctypes.c_int, P, P, P, P]), (u.GetWindow, P, [P, t.UINT]),
                        (u.SetWindowPos, t.BOOL, [P, P, ctypes.c_int, ctypes.c_int, ctypes.c_int, ctypes.c_int, t.UINT]), (u.DefWindowProcW, ctypes.c_ssize_t, [P, t.UINT, P, P]),
                        (u.SetWinEventHook, P, [t.DWORD, t.DWORD, P, P, t.DWORD, t.DWORD, t.DWORD]), (u.GetShellWindow, P, []), (u.GetForegroundWindow, P, []), (self.k.GetModuleHandleW, P, [t.LPCWSTR]),
                        (u.IsWindowVisible, t.BOOL, [P]), (u.IsIconic, t.BOOL, [P]), (u.IsZoomed, t.BOOL, [P]), (u.DestroyWindow, t.BOOL, [P]), (u.ShowWindow, t.BOOL, [P, ctypes.c_int]),
                        (u.GetClassNameW, ctypes.c_int, [P, t.LPWSTR, ctypes.c_int]), (u.GetWindowThreadProcessId, t.DWORD, [P, P]), (self.dwm.DwmGetWindowAttribute, ctypes.c_long, [P, t.DWORD, P, t.DWORD])):
            f.restype, f.argtypes = w, a
        PROC = ctypes.WINFUNCTYPE(ctypes.c_ssize_t, P, t.UINT, P, P)

        class Klasa(ctypes.Structure):
            _fields_ = [("style", t.UINT), ("proc", PROC), ("a", ctypes.c_int), ("b", ctypes.c_int), ("inst", P), ("icon", P), ("cursor", P), ("tlo", P), ("menu", t.LPCWSTR), ("nazwa", t.LPCWSTR)]
        self.proc = PROC(lambda h, m, w, l: u.DefWindowProcW(h, m, w, l))
        self.inst = self.k.GetModuleHandleW(None)
        self.klasa = Klasa(0, self.proc, 0, 0, self.inst, None, None, None, None, "CiastekOzdoba")
        u.RegisterClassW(ctypes.byref(self.klasa))
        ENUM = ctypes.WINFUNCTYPE(t.BOOL, P, P)
        self.lista = []
        self.enum = ENUM(self._zbierz)
        ZDARZENIE = ctypes.WINFUNCTYPE(None, P, t.DWORD, P, ctypes.c_long, ctypes.c_long, t.DWORD, t.DWORD)
        self.zdarzenie = ZDARZENIE(self._zdarzenie)
        pid = t.DWORD()
        u.GetWindowThreadProcessId(u.GetShellWindow(), ctypes.byref(pid))
        self.haki = [u.SetWinEventHook(0x3, 0x3, None, self.zdarzenie, 0, 0, 2), u.SetWinEventHook(0x8000, 0x800B, None, self.zdarzenie, pid.value, 0, 2), u.SetWinEventHook(0x16, 0x17, None, self.zdarzenie, pid.value, 0, 2)]
        self.sprawdz, self.ruch, self.klatka, self.przesuwane = True, ruch, 0, 0

    def _zbierz(self, h, _):
        b = ctypes.create_unicode_buffer(32)
        self.u.GetClassNameW(h, b, 32)
        if b.value == "CabinetWClass":
            self.lista.append(h)
        return True

    def _zdarzenie(self, hak, co, okno, obiekt, dziecko, watek, czas):
        if co == 0x800B and okno in self.moje and obiekt == 0:
            self.przesuwane = time.time()
            self.ustaw(okno)                # przesuwane okno: od razu, bez czekania
        elif co != 0x800B and obiekt == 0:
            self.sprawdz = True

    def _miejsce(self, h):
        """(x, y, szerokosc) widocznej ramki albo None, gdy okna nie widac."""
        ukryte, r = ctypes.c_int(), self.t.RECT()
        self.dwm.DwmGetWindowAttribute(h, 14, ctypes.byref(ukryte), 4)
        if ukryte.value or not self.u.IsWindowVisible(h) or self.u.IsIconic(h) or self.dwm.DwmGetWindowAttribute(h, 9, ctypes.byref(r), 16):
            return None
        return r.left, r.top, r.right - r.left

    def ustaw(self, h, nowa_klatka=False):
        m = self._miejsce(h)
        moja = self.moje[h]
        if not m or m[2] < 120:
            if moja["widac"]:
                self.u.ShowWindow(moja["okno"], 0)
                moja["widac"] = False
            return
        try:
            dpi = self.u.GetDpiForWindow(ctypes.c_void_p(h)) / 96 or 1.0
        except AttributeError:
            dpi = 1.0
        x, y = m[0] - round(self.ozdoba.bok * dpi), m[1] - round(self.ozdoba.gora * dpi)
        if moja["w"] != (m[2], dpi) or nowa_klatka:
            import widzety
            widzety.nakladaj(ctypes.c_void_p(moja["okno"]), self.ozdoba.rysuj(m[2], dpi, self.klatka if self.ruch else 0), x, y)
            moja["w"] = (m[2], dpi)
        nad = self.u.GetWindow(h, 3)        # okno tuz nad folderem; ozdoba wchodzi miedzy nie, wiec nie zaslania innych programow
        flagi = 0x0010 | 0x0001 | 0x0040 | 0x0200 | 0x4000      # bez aktywacji, bez zmiany rozmiaru, pokaz
        if nad == moja["okno"]:
            flagi |= 0x0004
        self.u.SetWindowPos(moja["okno"], nad, x, y, 0, 0, flagi)
        moja["widac"] = True

    def przejrzyj(self):
        self.lista = []
        self.u.EnumWindows(self.enum, 0)
        for h in [h for h in self.moje if h not in self.lista]:
            self.u.DestroyWindow(self.moje.pop(h)["okno"])
        for h in self.lista:
            if h not in self.moje:          # LAYERED, TRANSPARENT (klikniecia przechodza), NOACTIVATE, TOOLWINDOW
                o = self.u.CreateWindowExW(0x80000 | 0x20 | 0x08000000 | 0x80, "CiastekOzdoba", "", 0x80000000, 0, 0, 10, 10, None, None, self.inst, None)
                self.moje[h] = {"okno": o, "w": None, "widac": False}
            self.ustaw(h)

    def petla(self, pid):
        import widzety
        msg, nastepne, ostatnia = self.t.MSG(), 0, 0
        while True:
            while self.u.PeekMessageW(ctypes.byref(msg), None, 0, 0, 1):
                self.u.TranslateMessage(ctypes.byref(msg))
                self.u.DispatchMessageW(ctypes.byref(msg))
            if self.sprawdz or time.time() > nastepne:
                self.sprawdz, nastepne = False, time.time() + .7
                self.przejrzyj()
                if not widzety.zyje(pid):
                    return
            przod = self.u.GetForegroundWindow()
            rusza = self.ruch and przod in self.moje and self.moje[przod]["widac"]
            self.u.MsgWaitForMultipleObjects(0, None, False, 40 if rusza else 350, 0x04FF)
            if rusza and time.time() - ostatnia > .17 and time.time() - self.przesuwane > .25:
                self.klatka, ostatnia = (self.klatka + 1) % self.ozdoba.klatki, time.time()
                self.ustaw(przod, True)     # rusza sie tylko okno, na ktore patrzysz


if __name__ == "__main__":
    Pilnuj(Ozdoba(sys.argv[1]), "bez_ruchu" not in sys.argv).petla(int(sys.argv[2]))
