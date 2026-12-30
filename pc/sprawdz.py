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
import aktualizuj  # noqa: F401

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
import os
from winrt.windows.media.control import GlobalSystemMediaTransportControlsSessionManager as M
import asyncio


async def sesja():
    return (await M.request_async()).get_current_session()
print("Muzyka: sesja", asyncio.run(sesja()))
(FOLDER / "ustawienia.json").write_text(json.dumps({"WIDZET_ZEGAR": True, "WIDZET_MUZYKA": True, "WIDZET_LISTA": True, "WIDZET_KOMPUTER": True}), encoding="utf-8")
przed = ImageGrab.grab().convert("RGB")
(FOLDER / "lista.txt").write_text("mleko\nchleb\n", encoding="utf-8")
p = subprocess.Popen([sys.executable, str(FOLDER / "widzety.py"), str(os.getpid())], stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
time.sleep(6)
po = ImageGrab.grab().convert("RGB")
from PIL import ImageChops
zmiana = ImageChops.difference(przed, po).getbbox()
ramka = po.crop((po.width - 200, 20, po.width - 10, 60))
print("ekran", po.size, "zmiana", zmiana, "kolory panelu", sorted(ramka.getcolors(99999), reverse=True)[:3], "najjasniejszy", max(ramka.getdata()))
zyje = p.poll() is None
p.kill()
blad = p.stderr.read().decode("utf-8", "replace")
print("widzety", "dzialaja" if zyje else "PADLY", blad[-800:])
assert zyje and "Traceback" not in blad
import motyw  # noqa: E402
import winreg  # noqa: E402
def stan():
    return [motyw.obecna_tapeta()] + [motyw.czytaj(k, n) for k, n, _, _ in motyw.nowe_wartosci()]
def pasek():
    o = ImageGrab.grab().convert("RGB")
    return o.getpixel((o.width // 2, o.height - 8)), o.getpixel((o.width // 2, o.height // 3))
stare = stan()
print("motyw przed:", stare[0], pasek())
for co in ("sylwester", "zwykly"):          # drugi raz nie moze zapamietac motywu jako starego wygladu
    w = subprocess.run([sys.executable, str(FOLDER / "motyw.py"), co], capture_output=True, timeout=180)
    assert not w.returncode, w.stderr.decode("utf-8", "replace")[-1500:]
time.sleep(4)
print("motyw wlaczony:", motyw.obecna_tapeta(), pasek(), [n for (k, n, t, v) in motyw.nowe_wartosci() if motyw.czytaj(k, n) != [t, v.hex() if isinstance(v, bytes) else v]])
assert "zwykly_" in motyw.obecna_tapeta()
w = subprocess.run([sys.executable, str(FOLDER / "motyw.py"), "wylacz"], capture_output=True, timeout=180)
assert not w.returncode, w.stderr.decode("utf-8", "replace")[-1500:]
time.sleep(3)
roznice = [(a, b) for a, b in zip(stare, stan()) if a != b]
print("motyw przywrocony, roznice:", roznice, pasek())
assert not roznice
import shutil  # noqa: E402
shutil.rmtree(FOLDER / "motyw")
import laczenie  # noqa: E402
import socket  # noqa: E402
import struct  # noqa: E402
kod = laczenie.nowy_kod()
most, k = laczenie.Most(kod, lambda d: {"echo": d["x"]}), laczenie.klucze(kod)
ramka = laczenie.zamknij(k, "do-pc", {"x": "ż", "czas": time.time() * 1000})
with socket.create_connection(("127.0.0.1", laczenie.PORT)) as g:
    g.sendall(struct.pack(">I", len(ramka)) + ramka)
    assert laczenie.otworz(k, "do-tel", laczenie.czytaj_ramke(g), ramka[:16]) == {"echo": "ż"}
most.zamknij()
print("most dziala, mac:", bool(laczenie.adres_mac()))
jarvis.pilnuj_grania() if jarvis.karta else None
print(jarvis.lokalna_komenda("jak się czujesz"))
for smiec in ("karta.json", "ustawienia.json", "tozsamosc.json", "napisane.txt", "lista.txt", "zycie.json", "czas_gier.json", "widzety_panel.json", "widzety.json", "obecna.txt"):
    (FOLDER / smiec).unlink(missing_ok=True)
print("OK")
