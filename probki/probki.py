"""Nagrywa te same zdania kazdym darmowym polskim glosem Piper, zeby mozna bylo wybrac glos lektora na telefon."""
import hashlib
import json
import os
import subprocess
import time
import urllib.request
from pathlib import Path

import sherpa_onnx
import soundfile

print("sherpa-onnx", sherpa_onnx.__version__)
baza = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
for v in (sherpa_onnx.__version__.split("+")[0], "1.12.20", "1.12.10"):
    for n in (f"sherpa-onnx-{v}.aar", f"sherpa-onnx-static-link-onnxruntime-{v}.aar"):
        try:
            with urllib.request.urlopen(baza + f"v{v}/{n}") as o:
                d = o.read()
            print("AAR", n, len(d), hashlib.sha256(d).hexdigest())
        except Exception as blad:
            print("AAR", n, blad)
TEKST = "Co ty tu robisz? Nie wiem, co się stało, ale musimy stąd uciekać. Cholera, za późno!"
os.makedirs("wynik", exist_ok=True)
for g in ("darkman-medium", "mc_speech-medium", "jarvis_wg_glos-medium", "meski_wg_glos-medium", "bass-high", "gosia-medium", "justyna_wg_glos-medium", "zenski_wg_glos-medium"):
    for dop in ("", "-int8"):
        n = f"vits-piper-pl_PL-{g}{dop}"
        try:
            urllib.request.urlretrieve(baza + f"tts-models/{n}.tar.bz2", "m.tar.bz2")
        except Exception as blad:
            print(n, blad)
            continue
        print(n, os.path.getsize("m.tar.bz2"), hashlib.sha256(Path("m.tar.bz2").read_bytes()).hexdigest())
        subprocess.run(["tar", "xf", "m.tar.bz2"], check=True)
        f = Path(n)
        print("  ", [(p.name, p.stat().st_size if p.is_file() else "folder") for p in f.iterdir()])
        for k in ("MODEL_CARD", "README.md"):
            if (f / k).exists() and not dop:
                print("  ", " ".join((f / k).read_text(encoding="utf-8").split())[:500])
        try:
            m = next(f.glob("*.onnx"))
            k = sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=str(m), tokens=str(f / "tokens.txt"), data_dir=str(f / "espeak-ng-data")), num_threads=2))
            t = sherpa_onnx.OfflineTts(k)
            start = time.time()
            a = t.generate(TEKST, sid=0, speed=1.1)
            print(f"   {len(a.samples) / a.sample_rate:.1f} s dzwieku w {time.time() - start:.2f} s, {a.sample_rate} Hz")
            soundfile.write("x.wav", a.samples, a.sample_rate)
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", "x.wav", "-b:a", "96k", f"wynik/{g}{dop}.mp3"], check=True)
        except Exception as blad:
            print("  ", repr(blad)[:300])
