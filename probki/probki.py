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


def mow(t, tempo=1.18, ton=1.0, glosno=.62, cichnie=False):
    x = np.array(T.generate(t, sid=0, speed=tempo / ton).samples)
    x = np.interp(np.arange(0, len(x) - 1, ton), np.arange(len(x)), x)
    x = x / max(.01, np.abs(x).max())
    gdzie = np.where(np.abs(x) > .02)[0]
    x = x[max(0, gdzie[0] - HZ // 50):gdzie[-1] + HZ // 12]
    if glosno > .9:
        x = np.tanh(x * 1.8) / np.tanh(1.8)
    if cichnie:
        ile = min(len(x), int(HZ * .5))
        x[-ile:] *= np.linspace(1, .45, ile)
    return x * glosno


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


for t in ("Ja tylko", "Nie wiem, czy powinienem", "Gdybyś wtedy nie wyszedł"):
    for z in (".", ",", "...", "…", ":", " -", ", "):
        p = [ton(mow(t + z, 1.05)) for _ in range(4)]
        kon = [np.median(q[-12:]) / np.median(q) for q in p if len(q) > 20]
        print("koniec", repr(t + z), "ton na koncu wzgledem sredniej", np.round(kon, 2), "srednio", round(float(np.mean(kon)), 2))
for t in ("Uciekaj", "Zostaw go w spokoju"):
    for z in (".", "!", "?"):
        x = mow(t + z)
        print("znak", repr(t + z), "ton", round(float(np.median(ton(x)))), "najwyzszy", round(float(np.percentile(ton(x), 95))))
cisza = lambda s: np.zeros(int(HZ * s))  # noqa: E731
razem = []
for t in ("Teraz po staremu.",):
    razem += [mow(t), cisza(.5)]
razem += [mow("Ja tylko."), cisza(.35), mow("Uciekaj stąd!", glosno=.62), cisza(.35), mow("Zostaw go!", glosno=.62), cisza(1)]
razem += [mow("A teraz z uczuciem."), cisza(.5)]
razem += [mow("Ja tylko,", 1.0, .99, .55, True), cisza(.6), mow("Uciekaj stąd!", 1.24, 1.08, .97), cisza(.35), mow("Zostaw go!", 1.24, 1.08, .97), cisza(.6)]
razem += [mow("Nie wiem, czy powinienem,", 1.0, .99, .55, True), cisza(.6), mow("Co ty wyprawiasz?", 1.22, 1.07, .9), cisza(.3)]
soundfile.write("wynik/Glosy lektora.mp3", np.concatenate(razem), HZ)
