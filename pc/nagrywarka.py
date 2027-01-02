"""Nagrywarka glosu: pokazuje kwestie po kolei i zapisuje kazda osobno, zeby dalo sie z nich zrobic wlasny glos lektora.

Nagrania zostaja tylko na tym komputerze, w folderze moj_glos. Niczego nie wysyla.
"""
import array
import math
import os
import sys
import threading
import time
import wave
import zipfile
from pathlib import Path

FOLDER = Path(__file__).resolve().parent
NAGRANIA = FOLDER / "moj_glos"
PROBKA = 10


def kwestie():
    return [l.strip() for l in (FOLDER / "kwestie.txt").read_text(encoding="utf-8").splitlines() if l.strip()]


def plik(nr):
    return NAGRANIA / f"{nr + 1:04}.wav"


def _db(x):
    return 20 * math.log10(max(1e-5, x))


def ocen(probki, hz, tekst):
    """(uwagi, liczby). Mierzy glosnosc, przester, szum tla i to, czy nagranie nie jest uciete."""
    f = [x / 32768 for x in probki]
    okno = hz // 50
    ramki = [math.sqrt(sum(v * v for v in f[i:i + okno]) / okno) for i in range(0, len(f) - okno, okno)]
    if len(ramki) < 15:
        return ["Za krótkie, nagraj jeszcze raz"], {}
    kolejno = sorted(ramki)
    szum, mowa, szczyt = _db(kolejno[len(ramki) // 12]), _db(kolejno[int(len(ramki) * .9)]), max(map(abs, f))
    prog = 10 ** ((szum + max(szum + 8, mowa - 22)) / 40)
    glosne = [i for i, r in enumerate(ramki) if r > prog]
    uwagi = []
    if mowa < -45 or mowa - szum < 8:
        return ["Prawie nic nie słychać. Sprawdź mikrofon"], {"mowa": mowa, "szum": szum, "szczyt": szczyt}
    if sum(abs(x) > 32600 for x in probki) > 3:
        uwagi.append("Przesterowane, odsuń się albo ścisz mikrofon")
    elif mowa < -32:
        uwagi.append("Za cicho, podejdź bliżej")
    if mowa - szum < 28:
        uwagi.append("Słychać szum w tle")
    if glosne[0] < 3 or glosne[-1] > len(ramki) - 4:
        uwagi.append("Ucięty początek albo koniec, zrób chwilę ciszy")
    czas = (glosne[-1] - glosne[0] + 1) / 50
    litery = sum(c.isalpha() for c in tekst)
    if czas > 1 and not 6 < litery / czas < 24:
        uwagi.append("Dziwna długość, sprawdź, czy to ta kwestia")
    return uwagi, {"mowa": mowa, "szum": szum, "szczyt": szczyt, "czas": czas}


def spakuj(ile, cel):
    """Paczka do wyslania albo do uczenia glosu: nagrania i spis, co w nich jest."""
    l = [(i, t) for i, t in enumerate(kwestie()[:ile]) if plik(i).exists()]
    with zipfile.ZipFile(cel, "w", zipfile.ZIP_DEFLATED) as z:
        for i, _ in l:
            z.write(plik(i), f"wavs/{plik(i).name}")
        z.writestr("metadata.csv", "".join(f"{plik(i).stem}|{t}\n" for i, t in l))
    return len(l)


class Okno:
    def __init__(self, mikrofon=None):
        import tkinter as tk
        import sounddevice as sd
        self.tk, self.sd, self.lista = tk, sd, kwestie()
        NAGRANIA.mkdir(exist_ok=True)
        self.mikrofon, self.strumien, self.dane, self.poziom = mikrofon, None, [], 0
        try:
            self.hz = int(sd.query_devices(mikrofon, "input")["default_samplerate"])
        except Exception:
            self.mikrofon, self.hz = None, 44100
        self.nr = next((i for i in range(len(self.lista)) if not plik(i).exists()), len(self.lista) - 1)
        o = self.o = tk.Tk()
        o.title("Nagrywanie głosu lektora")
        o.geometry("860x560")
        o.configure(bg="#221a14")
        napis = lambda **k: tk.Label(o, bg="#221a14", fg=k.pop("fg", "#f3e6d3"), **k)
        self.gora = napis(font=("Segoe UI", 12), fg="#c9ad8a")
        self.gora.pack(pady=(18, 0))
        self.tekst = napis(font=("Segoe UI", 26), wraplength=780, justify="center")
        self.tekst.pack(expand=True)
        self.miernik = tk.Canvas(o, width=500, height=14, bg="#3a2c20", highlightthickness=0)
        self.miernik.pack()
        self.stan = napis(font=("Segoe UI", 13), wraplength=780)
        self.stan.pack(pady=10)
        rzad = tk.Frame(o, bg="#221a14")
        rzad.pack(pady=(0, 8))
        self.guzik = self._guzik(rzad, "Nagraj (spacja)", self.nagraj, "#b5523b")
        for t, f in (("Odsłuchaj (O)", self.odsluchaj), ("◀ Wstecz", lambda: self.idz(-1)), ("Dalej ▶", lambda: self.idz(1)), ("Pierwsza brakująca", self.brakujaca)):
            self._guzik(rzad, t, f)
        rzad = tk.Frame(o, bg="#221a14")
        rzad.pack(pady=(0, 16))
        self._guzik(rzad, f"Spakuj próbkę ({PROBKA} kwestii)", lambda: self.paczka(PROBKA))
        self._guzik(rzad, "Spakuj wszystko", lambda: self.paczka(len(self.lista)))
        self._guzik(rzad, "Otwórz folder", lambda: os.startfile(NAGRANIA))
        o.bind("<space>", lambda e: self.nagraj())
        o.bind("<Key-o>", lambda e: self.odsluchaj())
        o.bind("<Right>", lambda e: self.idz(1))
        o.bind("<Left>", lambda e: self.idz(-1))
        o.protocol("WM_DELETE_WINDOW", self.zamknij)
        self.pokaz("Naciśnij spację, odczekaj pół sekundy, przeczytaj i znowu naciśnij spację. Mów spokojnie, jak lektor.")
        self.odswiez()

    def _guzik(self, gdzie, tekst, co, kolor="#5a4330"):
        g = self.tk.Button(gdzie, text=tekst, command=co, font=("Segoe UI", 11), bg=kolor, fg="white", relief="flat", padx=14, pady=8, takefocus=0)
        g.pack(side="left", padx=5)
        return g

    def pokaz(self, stan=""):
        ile = sum(plik(i).exists() for i in range(len(self.lista)))
        self.gora.config(text=f"Kwestia {self.nr + 1} z {len(self.lista)}" + ("  ✓ nagrana" if plik(self.nr).exists() else "") + f"     Gotowe: {ile}")
        self.tekst.config(text=self.lista[self.nr])
        self.stan.config(text=stan)

    def odswiez(self):
        self.miernik.delete("all")
        self.miernik.create_rectangle(0, 0, 500 * max(0, min(1, (_db(self.poziom) + 60) / 60)), 14, fill="#e0a458" if self.poziom < .9 else "#d9483b", width=0)
        self.o.after(60, self.odswiez)

    def _slucha(self, dane, ile, czas, stan):
        a = array.array("h", bytes(dane))
        self.dane.append(a)
        self.poziom = max(map(abs, a), default=0) / 32768

    def nagraj(self):
        if self.strumien:
            time.sleep(.25)                 # ostatnia gloska czasem jeszcze wybrzmiewa
            self.strumien.stop()
            self.strumien.close()
            self.strumien, self.poziom = None, 0
            self.guzik.config(text="Nagraj (spacja)")
            return self._zapisz()
        self.sd.stop()
        self.dane = []
        try:
            self.strumien = self.sd.RawInputStream(samplerate=self.hz, channels=1, dtype="int16", device=self.mikrofon, callback=self._slucha)
            self.strumien.start()
        except Exception as blad:
            self.strumien = None
            return self.stan.config(text=f"Mikrofon nie działa: {blad}")
        self.guzik.config(text="■ Stop (spacja)")
        self.stan.config(text="Nagrywam...")

    def _zapisz(self):
        p = array.array("h")
        for a in self.dane:
            p.extend(a)
        uwagi, _ = ocen(p, self.hz, self.lista[self.nr])
        if p:
            with wave.open(str(plik(self.nr)), "wb") as w:
                w.setnchannels(1)
                w.setsampwidth(2)
                w.setframerate(self.hz)
                w.writeframes(p.tobytes())
        if uwagi:
            return self.pokaz("⚠ " + ". ".join(uwagi) + ". Spacja nagrywa jeszcze raz, strzałka w prawo zostawia tak")
        if self.nr + 1 < len(self.lista):
            self.nr += 1
            self.pokaz("Dobrze! Następna")
        else:
            self.pokaz("To była ostatnia. Dziękuję!")

    def odsluchaj(self):
        if self.strumien:
            return
        nr = self.nr if plik(self.nr).exists() else self.nr - 1
        if nr < 0 or not plik(nr).exists():
            return self.stan.config(text="Tu jeszcze nic nie ma")
        import winsound
        winsound.PlaySound(str(plik(nr)), winsound.SND_FILENAME | winsound.SND_ASYNC)
        self.stan.config(text=f"Odtwarzam kwestię {nr + 1}")

    def idz(self, ile):
        if not self.strumien:
            self.nr = max(0, min(len(self.lista) - 1, self.nr + ile))
            self.pokaz()

    def brakujaca(self):
        if not self.strumien:
            self.nr = next((i for i in range(len(self.lista)) if not plik(i).exists()), self.nr)
            self.pokaz()

    def paczka(self, ile):
        cel = NAGRANIA / ("moj glos probka.zip" if ile == PROBKA else "moj glos.zip")
        self.stan.config(text="Pakuję...")

        def rob():
            n = spakuj(ile, cel)
            self.o.after(0, lambda: self.stan.config(text=f"Spakowane: {n}. Plik „{cel.name}” jest w folderze moj_glos"))
        threading.Thread(target=rob, daemon=True).start()

    def zamknij(self):
        if self.strumien:
            self.strumien.abort()
        self.o.destroy()


if __name__ == "__main__":
    try:
        import ctypes
        ctypes.windll.shcore.SetProcessDpiAwareness(1)
    except (AttributeError, OSError):
        pass
    Okno(int(sys.argv[1]) if len(sys.argv) > 1 and sys.argv[1].isdigit() else None).o.mainloop()
