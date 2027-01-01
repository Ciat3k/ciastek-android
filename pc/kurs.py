"""Ogladanie kursu razem z uzytkownikiem: zdjecia jednego okna i dzwiek komputera, tylko w pamieci.

Patrzy wylacznie na okno wskazane na poczatku i tylko wtedy, gdy jest na wierzchu. Nic nie zapisuje na dysk.
"""
import base64
import ctypes
import io
import queue
import threading
import time
import wave

CO_ILE, KAWALEK, NAJDLUZEJ = 7, 180, 3 * 3600
PROBKOWANIE = 16000
PROSBA = """To fragment kursu, który użytkownik ogląda na komputerze: zdjęcia okna w kolejności co kilka sekund i nagranie dźwięku z tego samego czasu.
Zrób notatki tylko z tego, co uczy. Pomiń reklamy, menu strony, powiadomienia i wszystko, co prywatne. W nagraniu może się odezwać asystent Ciastek, jego też pomiń.
Tytuł okna: """


class Blokada(Exception):
    """Strona nie pozwala robic zdjec tego okna."""


def podobne(a, b):
    """Srednia roznica dwoch malych szarych obrazkow (0-255)."""
    return sum(abs(x - y) for x, y in zip(a, b)) / max(1, len(a)) if a and len(a) == len(b or b"") else 255


def miniatura(obraz):
    return obraz.convert("L").resize((48, 27)).tobytes()


def czarny(m):
    srednia = sum(m) / len(m)
    return srednia < 6 and max(m) - min(m) < 10


def prostokat(uchwyt):
    class R(ctypes.Structure):
        _fields_ = [(n, ctypes.c_long) for n in ("l", "t", "r", "b")]
    r = R()
    ctypes.windll.user32.GetWindowRect(ctypes.c_void_p(uchwyt), ctypes.byref(r))
    return r.l, r.t, r.r, r.b


def zdjecie(uchwyt):
    from PIL import ImageGrab
    return ImageGrab.grab(prostokat(uchwyt), all_screens=True).convert("RGB")


def jpeg(obraz, bok=1280):
    obraz = obraz.copy()
    obraz.thumbnail((bok, bok))
    b = io.BytesIO()
    obraz.save(b, "JPEG", quality=70)
    return b.getvalue()


def wav(kawalki):
    b = io.BytesIO()
    with wave.open(b, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(PROBKOWANIE)
        w.writeframes(b"".join(kawalki))
    return b.getvalue()


def zapytanie(instrukcja, zdjecia, dzwiek, tytul):
    z = lambda typ, dane: {"inline_data": {"mime_type": typ, "data": base64.b64encode(dane).decode()}}    # noqa: E731
    czesci = [z("image/jpeg", x) for x in zdjecia] + ([z("audio/wav", dzwiek)] if dzwiek else []) + [{"text": PROSBA + (tytul or "nieznany")}]
    return {"system_instruction": {"parts": [{"text": instrukcja}]}, "contents": [{"role": "user", "parts": czesci}], "generationConfig": {"responseMimeType": "application/json"}}


class Ogladanie:
    """Zbiera material w tle. Gotowe kawalki (zdjecia, wav) daje kolejka, a None oznacza koniec."""

    def __init__(self, uchwyt, tytul, na_wierzchu, tytul_okna, nowa_strona):
        self.uchwyt, self.tytul, self.tytuly, self.odrzucone = uchwyt, tytul, {tytul}, set()
        self.na_wierzchu, self.tytul_okna, self.nowa_strona = na_wierzchu, tytul_okna, nowa_strona
        self.koniec, self.patrzy, self.bez_dzwieku, self.zablokowane = threading.Event(), True, "", False
        self.gotowe, self.zdjecia, self.dzwiek, self.blokada = queue.Queue(), [], [], threading.Lock()
        self.ostatnia, self.zmiana = b"", time.time()

    def zacznij(self, z_dzwiekiem=True):
        if z_dzwiekiem:
            threading.Thread(target=self._sluchaj, daemon=True).start()
        threading.Thread(target=self._patrz, daemon=True).start()

    def wolno(self):
        """Czy teraz na wierzchu jest to okno z ta sama strona."""
        if self.na_wierzchu() != self.uchwyt:
            return False
        t = self.tytul_okna(self.uchwyt)
        if t in self.tytuly:
            return True
        if t and t not in self.odrzucone:    # inna karta moze byc prywatna, wiec najpierw pyta
            self.odrzucone.add(t)
            self.nowa_strona(t)
        return False

    def zgoda(self, tytul):
        self.odrzucone.discard(tytul)
        self.tytuly.add(tytul)

    def oddaj(self):
        with self.blokada:
            zdjecia, dzwiek, self.zdjecia, self.dzwiek = self.zdjecia, self.dzwiek, [], []
        if zdjecia or sum(map(len, dzwiek)) > PROBKOWANIE * 2 * 10:
            self.gotowe.put((zdjecia, wav(dzwiek) if dzwiek else b""))

    def _patrz(self):
        start = nastepny = time.time()
        nastepny += KAWALEK
        czarne = 0
        try:
            while not self.koniec.wait(CO_ILE if time.time() - start > 1 else .1):
                self.patrzy = self.wolno()
                if self.patrzy:
                    obraz = zdjecie(self.uchwyt)
                    m = miniatura(obraz)
                    czarne = czarne + 1 if czarny(m) else 0
                    if czarne >= 4:
                        self.zablokowane = True
                        break
                    if not czarne and podobne(m, self.ostatnia) > 1.5:
                        self.ostatnia, self.zmiana = m, time.time()
                        with self.blokada:
                            self.zdjecia.append(jpeg(obraz))
                if time.time() > nastepny:
                    self.oddaj()
                    nastepny = time.time() + KAWALEK
                if time.time() - start > NAJDLUZEJ or time.time() - self.zmiana > 900:      # zapomnial o nim
                    break
        except Exception as blad:
            print("(oglądanie:", repr(blad)[:200] + ")")
        self.koniec.set()
        self.oddaj()
        self.gotowe.put(None)

    def _sluchaj(self):
        try:
            import sys
            if "soundcard" in sys.modules:      # pierwszy import sam wlacza COM w swoim watku, a drugi raz by sie o to obrazil
                ctypes.windll.ole32.CoInitializeEx(None, 0)
            import numpy as np
            import soundcard as sc
            with sc.get_microphone(id=str(sc.default_speaker().id), include_loopback=True).recorder(samplerate=PROBKOWANIE, channels=1) as mik:
                while not self.koniec.is_set():
                    start = time.time()
                    dane = mik.record(numframes=PROBKOWANIE)
                    if self.patrzy and len(dane):
                        probki = (np.clip(dane[:, 0], -1, 1) * 32767).astype("<i2").tobytes()
                        with self.blokada:
                            self.dzwiek.append(probki)
                    if time.time() - start < .2:        # cisza w glosnikach: biblioteka wraca od razu
                        time.sleep(.5)
        except Exception as blad:
            self.bez_dzwieku = repr(blad)[:200]
            print("(oglądanie bez dźwięku:", self.bez_dzwieku + ")")
