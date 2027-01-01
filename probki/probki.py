"""Próbki uczuć lektora: urwane zdanie, krzyk i pytanie, głosem numer 4. Mierzy, czy naprawdę brzmią inaczej."""
import os
import subprocess
import urllib.request
from pathlib import Path

import numpy as np
import sherpa_onnx
import soundfile

os.makedirs("wynik", exist_ok=True)
n = "vits-piper-pl_PL-meski_wg_glos-medium"
urllib.request.urlretrieve(f"https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/{n}.tar.bz2", "m.tar.bz2")
subprocess.run(["tar", "xf", "m.tar.bz2"], check=True)
f = Path(n)


def silnik(szum=.667, rytm=.8):
    v = sherpa_onnx.OfflineTtsVitsModelConfig(model=str(next(f.glob("*.onnx"))), tokens=str(f / "tokens.txt"), data_dir=str(f / "espeak-ng-data"), noise_scale=szum, noise_scale_w=rytm)
    return sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(vits=v, num_threads=2)))


T = silnik()
HZ = T.sample_rate


def surowe(t, tempo):
    x = np.array(T.generate(t, sid=0, speed=tempo).samples, dtype=float)
    x = x / max(.01, np.abs(x).max())
    gdzie = np.where(np.abs(x) > .02)[0]
    return x[max(0, gdzie[0] - HZ // 50):gdzie[-1] + HZ // 12]


def ton(x):
    """Wysokość głosu co 10 ms tam, gdzie jest dźwięczny."""
    w = []
    for i in range(0, len(x) - 1024, HZ // 100):
        r = x[i:i + 1024] * np.hanning(1024)
        if np.sqrt((r ** 2).mean()) < .02:
            continue
        a = np.correlate(r, r, "full")[1023:]
        lo, hi = HZ // 300, HZ // 60
        k = lo + int(a[lo:hi].argmax())
        if a[k] > .45 * a[0]:
            w.append(HZ / k)
    return np.array(w)


def okresy(x):
    """Dla każdych 5 ms długość jednego drgania strun głosowych albo 0, gdy głoska jest bezdźwięczna."""
    krok, okno = HZ // 200, 1024
    y, w = np.pad(x, (okno // 2, okno)), []
    for i in range(0, len(x), krok):
        r = y[i:i + okno] * np.hanning(okno)
        if np.sqrt((r ** 2).mean()) < .012:
            w.append(0)
            continue
        f2 = np.fft.irfft(np.abs(np.fft.rfft(r, 2 * okno)) ** 2)[:okno]
        lo, hi = HZ // 260, HZ // 65
        k = lo + int(f2[lo:hi].argmax())
        w.append(k if f2[k] > .4 * f2[0] else 0)
    w = np.array(w)
    for i in range(2, len(w) - 2):                    # pojedyncze skoki o oktawę
        s = np.sort(w[i - 2:i + 3][w[i - 2:i + 3] > 0])
        if w[i] and len(s) > 2 and not .75 < w[i] / s[len(s) // 2] < 1.33:
            w[i] = s[len(s) // 2]
    return w, krok


def zmien_ton(x, krzywa):
    """Zmienia wysokość, a nie długość ani barwę (PSOLA). krzywa(ulamek 0-1) -> mnożnik."""
    w, krok = okresy(x)
    znaki, i = [], 0
    while i < len(x):                                  # znaczniki kolejnych drgań
        o = int(w[min(len(w) - 1, i // krok)])
        if not o:
            znaki.append((i, 0))
            i += HZ // 200
            continue
        lewo = max(0, i - o // 4) if znaki and znaki[-1][1] else max(0, i - o // 2)
        lewo = max(lewo, znaki[-1][0] + o // 2 if znaki else 0)
        kaw = x[lewo:min(len(x), i + max(2, o // 4 if znaki and znaki[-1][1] else o // 2))]
        m = lewo + int(kaw.argmax()) if len(kaw) else i
        znaki.append((m, o))
        i = m + o
    wy, suma = np.zeros(len(x) + 2 * HZ // 10), np.zeros(len(x) + 2 * HZ // 10)
    poz = np.array([m for m, _ in znaki])
    t = float(poz[0])
    while t < len(x):
        j = int(np.abs(poz - t).argmin())
        m, o = znaki[j]
        d = o or HZ // 200
        g0, g1 = max(0, m - d), min(len(x), m + d)
        ok = np.hanning(2 * d + 1)[g0 - m + d:g1 - m + d]
        p = int(t) - (m - g0)
        if p >= 0:
            wy[p:p + g1 - g0] += x[g0:g1] * ok
            suma[p:p + g1 - g0] += ok
        t += d / krzywa(t / len(x)) if o else d
    return (wy / np.maximum(suma, .35))[:len(x)]


def jasniej(x, ile):
    """Przy krzyku wysokie tony rosną bardziej niż niskie."""
    F = np.fft.rfft(x)
    hz = np.fft.rfftfreq(len(x), 1 / HZ)
    return np.fft.irfft(F * (1 + ile / (1 + np.exp(-(hz - 1400) / 250)) * (hz < 7000)), len(x))


def koncowka(ile_s, dlugosc, do, od=1.0):
    """Ton idzie od 'od' do 'do' w ostatnich ile_s sekundach."""
    pocz = max(0, 1 - ile_s / dlugosc)
    return lambda u: od if u < pocz else od + (do - od) * ((u - pocz) / max(1e-6, 1 - pocz)) ** 1.3


def powiedz(t, uczucie="", sila=0.0):
    """sila: .5 delikatnie, 1 mocno"""
    s = sila
    tempo = {"urwane": 1.18 - .2 * s, "krzyk": 1.18 + .05 * s, "smutek": 1.18 - .22 * s, "groza": 1.18 - .18 * s}.get(uczucie, 1.18)
    x = surowe(t, tempo)
    dl, glosno = len(x) / HZ, .6
    if not uczucie:
        return x * glosno
    if uczucie == "urwane":
        x = zmien_ton(x, koncowka(.6, dl, 1 + .16 * s))
        ile = min(len(x), int(HZ * .45))
        x[-ile:] *= np.linspace(1, 1 - .6 * s, ile)
        x = np.concatenate([x, np.zeros(int(HZ * .35 * s))])
        glosno = .6 - .06 * s
    elif uczucie == "pytanie":                          # Idziesz ze mną?
        x = zmien_ton(x, koncowka(.45, dl, 1 + .45 * s))
    elif uczucie == "pytajnik":                         # Gdzie on jest? Akcent na początku
        x = zmien_ton(x, lambda u: 1 + s * (.22 * np.exp(-((u * dl - .15) / .2) ** 2) + .14 * max(0, u - .75) / .25))
    elif uczucie == "zdziwienie":
        x = zmien_ton(x, koncowka(.5, dl, 1 + .7 * s, 1 + .1 * s))
        x, glosno = jasniej(x, .4 * s), .6 + .2 * s
    elif uczucie == "krzyk":
        x = jasniej(zmien_ton(x, lambda u: 1 + s * (.3 + .1 * np.sin(np.pi * min(1, u * 1.3)))), 1.3 * s)
        x = x / np.abs(x).max()
        x, glosno = np.tanh(x * (1 + 1.6 * s)) / np.tanh(1 + 1.6 * s), .6 + .37 * s
    elif uczucie == "smutek":
        x, glosno = zmien_ton(x, lambda u: 1 - s * (.05 + .08 * u)), .6 - .15 * s
    elif uczucie == "groza":
        x = zmien_ton(x, lambda u: 1 - .14 * s)
    return x / max(.01, np.abs(x).max()) * glosno


def opis(x):
    q = ton(x)
    return f"ton {np.median(q):.0f}, koniec {np.median(q[-10:]):.0f}, najwyzszy {np.percentile(q, 95):.0f}, glosnosc {np.sqrt((x ** 2).mean()):.2f}, {len(x) / HZ:.1f} s"


def cisza(s):
    return np.zeros(int(HZ * s))


UCZUCIA = [("Jeden. Urwane zdanie.", "urwane", "Ja tylko...", "Ja tylko.", "Chciałem ci powiedzieć, że..."), ("Dwa. Pytanie.", "pytanie", "Idziesz ze mną?", "Idziesz ze mną?", None),
           ("Trzy. Pytanie ze słowem gdzie.", "pytajnik", "Gdzie on teraz jest?", "Gdzie on teraz jest?", None), ("Cztery. Zdziwienie.", "zdziwienie", "Co ty wyprawiasz?", "Co ty wyprawiasz?", "Naprawdę?"),
           ("Pięć. Krzyk.", "krzyk", "Uciekaj stąd!", "Uciekaj stąd!", "Zostaw go w spokoju!"), ("Sześć. Smutek.", "smutek", "Przepraszam, tato. Żegnaj.", "Przepraszam, tato. Żegnaj.", None),
           ("Siedem. Groźba.", "groza", "Jeszcze raz to zrobisz, a pożałujesz.", "Jeszcze raz to zrobisz, a pożałujesz.", None)]
razem = []
for nazwa, u, t, teraz, drugie in UCZUCIA:
    razem += [powiedz(nazwa), cisza(.7)]
    for etykieta, tresc, k, s in (("Jak jest teraz.", teraz, "", 0), ("Delikatnie.", t, u, .5), ("Mocno.", t, u, 1.0)):
        x = powiedz(tresc, k, s)
        print("proba", u, s, opis(x))
        razem += [powiedz(etykieta) * .6, cisza(.35), x, cisza(.7)]
        if drugie and s:
            x = powiedz(drugie, k, s)
            print("proba", u, s, "drugie", opis(x))
            razem += [x, cisza(.7)]
    razem.append(cisza(.6))
soundfile.write("wynik/Glosy lektora.mp3", np.clip(np.concatenate(razem), -1, 1), HZ)
import time  # noqa: E402
x = surowe("Gdzie on teraz jest?", 1.18)
start = time.time()
zmien_ton(x, lambda u: 1.2)
print("proba czas zmiany tonu", round(time.time() - start, 3), "s na", round(len(x) / HZ, 1), "s glosu")
