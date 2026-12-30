"""Sprawdza na prawdziwym Windowsie, czy wszystko sie wczytuje i czy okienka sie rysuja. Uruchamia to GitHub Actions."""
import json
import subprocess
import sys
import time
from pathlib import Path

FOLDER = Path(sys.argv[1]).resolve()
sys.path.insert(0, str(FOLDER))
import vosk, sounddevice, ddgs, edge_tts, piper, uiautomation, tkinter  # noqa: E401,F401
from PIL import ImageGrab
import ciastek
import dodatki
import jarvis

print("Python", sys.version)
print("Karta:", dodatki.Karta(lambda n: getattr(jarvis, n))._czytaj(), "| okno:", dodatki.okno_na_wierzchu())
print("Foldery projektow:", dodatki.foldery_projektow())
assert jarvis.lokalna_komenda("jakie masz umiejętności")
(FOLDER / "karta.json").write_text(json.dumps({"karta": {"nazwa": "NVIDIA GeForce RTX 3060 Laptop GPU", "vram": 6, "zajete": 1.2, "temp": 54, "praca": 7, "nvidia": True},
                                               "gra": "", "kiedy": time.time(), "model": "", "niedostepne": {}, "sa": {}, "pobiera": ""}), encoding="utf-8")
zdjecia = Path("zdjecia")
zdjecia.mkdir(exist_ok=True)
for co in ("--panel", "--pisz", "--pierwszy", "--demo"):
    p = subprocess.Popen([sys.executable, str(FOLDER / "ciastek.py"), co], stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
    time.sleep(6)
    ImageGrab.grab().save(zdjecia / f"okno{co}.png")
    zyje = p.poll() is None
    p.kill()
    blad = p.stderr.read().decode("utf-8", "replace")
    print(co, "dziala" if zyje else "PADLO", blad[-800:])
    assert zyje and "Traceback" not in blad
for smiec in ("karta.json", "ustawienia.json", "tozsamosc.json", "napisane.txt"):
    (FOLDER / smiec).unlink(missing_ok=True)
print("OK")
