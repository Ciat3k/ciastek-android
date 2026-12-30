"""Widzety na pulpicie: zegar z pogoda, muzyka, lista i stan komputera. Kazdy wlacza sie osobno w ustawieniach Ciastka."""
import asyncio
import ctypes
import datetime
import json
import os
import sys
import threading
import time
import tkinter as tk
from pathlib import Path

FOLDER = Path(__file__).resolve().parent
TLO, RAMKA, JASNY, KARMEL, FIOLET = "#1d1428", "#3a2652", "#fff6e5", "#e8b46a", "#a777ff"
KTORE = {"WIDZET_ZEGAR": "zegar", "WIDZET_MUZYKA": "muzyka", "WIDZET_LISTA": "lista", "WIDZET_KOMPUTER": "komputer"}


def czytaj(nazwa):
    try:
        return json.loads((FOLDER / nazwa).read_text(encoding="utf-8-sig"))
    except (OSError, ValueError):
        return {}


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
        self.tytul = self.wykonawca = ""
        threading.Thread(target=self._pilnuj, daemon=True).start()

    def _pilnuj(self):
        try:
            from winrt.windows.media.control import GlobalSystemMediaTransportControlsSessionManager as Menedzer
        except ImportError:
            self.tytul = "Brakuje dodatku winrt"
            return

        async def sprawdz():
            sesja = (await Menedzer.request_async()).get_current_session()
            if not sesja:
                return "", ""
            m = await sesja.try_get_media_properties_async()
            return m.title or "", m.artist or ""
        while True:
            try:
                self.tytul, self.wykonawca = asyncio.run(sprawdz())
            except Exception:
                self.tytul = self.wykonawca = ""
            time.sleep(2)


class Widzet:
    def __init__(self, korzen, nazwa, nr, miejsca):
        self.nazwa, self.miejsca = nazwa, miejsca
        self.okno = o = tk.Toplevel(korzen)
        o.overrideredirect(True)
        o.configure(bg=RAMKA)
        try:
            o.attributes("-alpha", .93)
        except tk.TclError:
            pass
        self.srodek = tk.Frame(o, bg=TLO, padx=16, pady=12)
        self.srodek.pack(padx=2, pady=2)
        x, y = miejsca.get(nazwa, [28, 28 + nr * 150])
        o.geometry(f"+{max(0, min(o.winfo_screenwidth() - 60, x))}+{max(0, min(o.winfo_screenheight() - 60, y))}")
        o.bind("<Button-1>", lambda e: setattr(self, "chwyt", (e.x_root - o.winfo_x(), e.y_root - o.winfo_y())))
        o.bind("<B1-Motion>", lambda e: o.geometry(f"+{e.x_root - self.chwyt[0]}+{e.y_root - self.chwyt[1]}"))
        o.bind("<ButtonRelease-1>", lambda e: self._zapisz())
        self.napisy = {}
        getattr(self, "_" + nazwa)()
        o.update_idletasks()
        o.lower()                               # lezy na pulpicie, pod innymi oknami
        if sys.platform == "win32":             # bez guzika na pasku zadan i bez zabierania fokusu
            uchwyt = ctypes.c_void_p(int(o.wm_frame(), 16))
            styl = ctypes.windll.user32.GetWindowLongW(uchwyt, -20)
            ctypes.windll.user32.SetWindowLongW(uchwyt, -20, styl | 0x08000000 | 0x80)

    def _zapisz(self):
        self.miejsca[self.nazwa] = [self.okno.winfo_x(), self.okno.winfo_y()]
        (FOLDER / "widzety_miejsca.json").write_text(json.dumps(self.miejsca), encoding="utf-8")

    def _napis(self, klucz, rozmiar, kolor=JASNY, gruby=False, **k):
        n = tk.Label(k.pop("w", self.srodek), bg=TLO, fg=kolor, font=("Segoe UI", rozmiar, "bold" if gruby else "normal"), justify="left", anchor="w", **k)
        n.pack(anchor="w")
        self.napisy[klucz] = n
        return n

    def ustaw(self, klucz, tekst):
        if self.napisy[klucz].cget("text") != tekst:
            self.napisy[klucz].configure(text=tekst)

    def _zegar(self):
        self._napis("godzina", 34, gruby=True)
        self._napis("data", 12, KARMEL)
        self._napis("pogoda", 11, wraplength=260)

    def _muzyka(self):
        self._napis("tytul", 13, gruby=True, wraplength=260)
        self._napis("wykonawca", 11, KARMEL, wraplength=260)
        rzad = tk.Frame(self.srodek, bg=TLO)
        rzad.pack(anchor="w", pady=(8, 0))
        for znak, kod in (("⏮", 0xB1), ("⏯", 0xB3), ("⏭", 0xB0)):
            g = tk.Label(rzad, text=znak, bg=RAMKA, fg=JASNY, font=("Segoe UI Symbol", 14), padx=12, pady=4, cursor="hand2")
            g.pack(side="left", padx=(0, 6))
            g.bind("<Button-1>", lambda _, k=kod: (self._klawisz(k), "break")[1])

    @staticmethod
    def _klawisz(kod):
        if sys.platform == "win32":
            ctypes.windll.user32.keybd_event(kod, 0, 0, 0)
            ctypes.windll.user32.keybd_event(kod, 0, 2, 0)

    def _lista(self):
        self._napis("tytul", 12, KARMEL, True, text="Lista")
        self._napis("lista", 12, wraplength=260)

    def _komputer(self):
        self._napis("tytul", 12, KARMEL, True, text="Komputer")
        self.paski = {}
        for co in ("Procesor", "RAM", "Karta"):
            rzad = tk.Frame(self.srodek, bg=TLO)
            rzad.pack(anchor="w", pady=2)
            tk.Label(rzad, text=co, width=9, anchor="w", bg=TLO, fg=JASNY, font=("Segoe UI", 10)).pack(side="left")
            p = tk.Canvas(rzad, width=130, height=10, bg=RAMKA, highlightthickness=0)
            p.pack(side="left")
            t = tk.Label(rzad, width=11, anchor="w", bg=TLO, fg=JASNY, font=("Segoe UI", 10))
            t.pack(side="left", padx=(8, 0))
            self.paski[co] = (p, t)
        self._napis("dysk", 10, KARMEL)

    def pasek(self, co, procent, opis):
        p, t = self.paski[co]
        p.delete("all")
        p.create_rectangle(0, 0, 130 * max(0, min(100, procent)) / 100, 10, fill="#e0564e" if procent > 90 else FIOLET, width=0)
        t.configure(text=opis)


class Pulpit:
    def __init__(self, pid):
        self.pid, self.korzen = pid, tk.Tk()
        self.korzen.withdraw()
        self.miejsca, self.sa, self.muzyka = czytaj("widzety_miejsca.json"), {}, None
        self.odswiez()

    def odswiez(self):
        u, dane = czytaj("ustawienia.json"), czytaj("widzety.json")
        for nr, (ust, nazwa) in enumerate(KTORE.items()):
            if u.get(ust) and nazwa not in self.sa:
                self.sa[nazwa] = Widzet(self.korzen, nazwa, nr, self.miejsca)
            elif not u.get(ust) and nazwa in self.sa:
                self.sa.pop(nazwa).okno.destroy()
        if not self.sa or not zyje(self.pid):
            self.korzen.destroy()
            return
        for nazwa, w in self.sa.items():
            getattr(self, "_" + nazwa)(w, dane)
        self.korzen.after(1000, self.odswiez)

    def _zegar(self, w, dane):
        t = datetime.datetime.now()
        dni = "poniedziałek wtorek środa czwartek piątek sobota niedziela".split()
        mies = "stycznia lutego marca kwietnia maja czerwca lipca sierpnia września października listopada grudnia".split()
        w.ustaw("godzina", f"{t:%H:%M}")
        w.ustaw("data", f"{dni[t.weekday()]}, {t.day} {mies[t.month - 1]}")
        w.ustaw("pogoda", dane.get("pogoda", ""))

    def _muzyka(self, w, dane):
        self.muzyka = self.muzyka or Muzyka()
        w.ustaw("tytul", (self.muzyka.tytul or "Cisza")[:70])
        w.ustaw("wykonawca", self.muzyka.wykonawca[:60])

    def _lista(self, w, dane):
        try:
            linie = [x.strip() for x in (FOLDER / "lista.txt").read_text(encoding="utf-8-sig").splitlines() if x.strip()]
        except OSError:
            linie = []
        w.ustaw("lista", "\n".join("• " + x[:40] for x in linie[:10]) + (f"\ni jeszcze {len(linie) - 10}" if len(linie) > 10 else "") or "Pusta")

    def _komputer(self, w, dane):
        w.pasek("Procesor", dane.get("procesor", 0), f"{dane.get('procesor', 0):.0f}%")
        w.pasek("RAM", dane.get("ram", 0), f"{dane.get('ram', 0):.0f}%")
        k = czytaj("karta.json").get("karta") or {}
        w.pasek("Karta", k.get("praca", 0), f"{k.get('praca', 0)}%  {k['temp']}°C" if k.get("temp") else "brak danych")
        w.ustaw("dysk", f"Dysk C: wolne {dane.get('dysk', 0)} GB")


if __name__ == "__main__":
    Pulpit(int(sys.argv[1]) if len(sys.argv) > 1 else os.getppid()).korzen.mainloop()
