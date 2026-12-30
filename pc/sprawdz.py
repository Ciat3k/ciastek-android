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
import shutil  # noqa: E402
import winreg  # noqa: E402
def stan():
    return [motyw.obecna_tapeta()] + [motyw.czytaj(k, n) for k, n, _, _ in motyw.nowe_wartosci()]
def pasek():
    o = ImageGrab.grab().convert("RGB")
    return o.getpixel((o.width // 2, o.height - 8)), o.getpixel((o.width // 2, o.height // 3))
def stan():
    return [motyw.obecna_tapeta()] + [motyw.czytaj(k, n) for g in (motyw.nowe_wartosci(), motyw.ikony(), motyw.kursory()) for k, n, _, _ in g]
KOLOR = r"""
Add-Type -ReferencedAssemblies System.Drawing @"
using System; using System.Drawing; using System.Runtime.InteropServices;
public static class Ik {
  [StructLayout(LayoutKind.Sequential, CharSet=CharSet.Unicode)] public struct I { public IntPtr h; public int i; public uint a; [MarshalAs(UnmanagedType.ByValTStr, SizeConst=260)] public string d; [MarshalAs(UnmanagedType.ByValTStr, SizeConst=80)] public string t; }
  [DllImport("shell32.dll", CharSet=CharSet.Unicode)] public static extern IntPtr SHGetFileInfo(string p, uint a, ref I i, uint c, uint f);
  [ComImport, Guid("bcc18b79-ba16-442f-80c4-8a59c30c463b"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)] public interface F { [PreserveSig] int GetImage(Size s, int f, out IntPtr h); }
  [DllImport("shell32.dll", CharSet=CharSet.Unicode, PreserveSig=false)] public static extern void SHCreateItemFromParsingName(string p, IntPtr b, [In] ref Guid g, [MarshalAs(UnmanagedType.Interface)] out F o);
  static string S(Bitmap b) { long r=0,g=0,l=0,n=0; for(int x=0;x<b.Width;x++) for(int y=0;y<b.Height;y++){ var c=b.GetPixel(x,y); if(c.A<200||c.R+c.G+c.B<40) continue; r+=c.R; g+=c.G; l+=c.B; n++; } if(n==0) return "pusto"; return (r/n)+","+(g/n)+","+(l/n); }
  public static string Ma(string p) { var i=new I(); SHGetFileInfo(p,0,ref i,(uint)Marshal.SizeOf(i),0x100); return S(Icon.FromHandle(i.h).ToBitmap()); }
  public static string Du(string p, int s) { var g=new Guid("bcc18b79-ba16-442f-80c4-8a59c30c463b"); F o; SHCreateItemFromParsingName(p,IntPtr.Zero,ref g,out o); IntPtr h; int k=o.GetImage(new Size(s,s),0,out h); if(k!=0) return "blad "+k; return S(Image.FromHbitmap(h)); }
}
"@
foreach ($p in $args) { Write-Output ("" + $p + " | " + $(if ($p.StartsWith("::")) {"-"} else {[Ik]::Ma($p)}) + " | " + [Ik]::Du($p,48) + " | " + [Ik]::Du($p,96)) }
"""
def kolory(*co):
    p = Path(tempfile.gettempdir()) / "kolor.ps1"
    p.write_text(KOLOR, encoding="utf-8-sig")
    w = subprocess.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", str(p), *co], capture_output=True, timeout=120)
    print(w.stdout.decode("utf-8", "replace").strip(), w.stderr.decode("utf-8", "replace")[-700:])
    return w.stdout.decode("utf-8", "replace")
import tempfile  # noqa: E402
from pathlib import Path  # noqa: E402
PROBNY, ZPLIKIEM = Path.home() / "Desktop/Probny", Path.home() / "Desktop/Z plikiem"
for x in (PROBNY, ZPLIKIEM):
    x.mkdir(parents=True, exist_ok=True)
(ZPLIKIEM / "a.txt").write_text("a")
def zwykly_uzytkownik():
    """Ten sam odczyt bez praw administratora, tak jak dziala Explorer. Tylko dla wiadomosci."""
    wyj, bat = Path(tempfile.gettempdir()) / "kolor.txt", Path(tempfile.gettempdir()) / "kolor.bat"
    wyj.unlink(missing_ok=True)
    inny = Path.home() / "Documents/Inny"
    inny.mkdir(parents=True, exist_ok=True)
    bat.write_text(f'powershell -NoProfile -ExecutionPolicy Bypass -File "{Path(tempfile.gettempdir()) / "kolor.ps1"}" "{inny}" > "{wyj}" 2>&1', encoding="mbcs")
    subprocess.run(["runas", "/trustlevel:0x20000", str(bat)], capture_output=True, timeout=60)
    time.sleep(12)
    print("folder poza pulpitem, bez administratora:", wyj.read_text(encoding="utf-16" if wyj.read_bytes()[:2] == b"\xff\xfe" else "mbcs", errors="replace")[:400] if wyj.exists() else "brak")
def ikony():
    return kolory(str(PROBNY), str(ZPLIKIEM), "shell:RecycleBinFolder" if False else "::{645FF040-5081-101B-9F08-00AA002F954E}", "::{20D04FE0-3AEA-1069-A2D8-08002B30309D}")
def fioletowe(t):
    wynik = []
    for linia in t.strip().splitlines():
        for k in linia.split(" | ")[1:]:
            if k.strip() == "-":
                continue
            r, g, b = (int(x) for x in k.split(",")) if k.count(",") == 2 else (0, 0, 0)
            wynik.append(b > g + 25 and b >= r)
    return wynik
stare = stan()
print("motyw przed:", stare[0], pasek())
assert not any(fioletowe(ikony())[:6])
for co in ("sylwester", "zwykly"):          # drugi raz nie moze zapamietac motywu jako starego wygladu
    w = subprocess.run([sys.executable, str(FOLDER / "motyw.py"), co], capture_output=True, timeout=180)
    assert not w.returncode, w.stderr.decode("utf-8", "replace")[-1500:]
time.sleep(4)
print("motyw wlaczony:", motyw.obecna_tapeta(), pasek())
assert "zwykly_" in motyw.obecna_tapeta()
f = fioletowe(ikony())
print("fioletowe:", f)
zwykly_uzytkownik()
nowy = Path.home() / "Desktop/Nowy pozniej"
nowy.mkdir()
print("nowy folder:", motyw.ubierz_foldery(), kolory(str(nowy)))
assert (nowy / "desktop.ini").exists()
w = subprocess.run([sys.executable, str(FOLDER / "motyw.py"), "zwykly", "bez_ikon", "bez_kursora"], capture_output=True, timeout=180)
time.sleep(2)
print("bez ikon:", [(a, b) for a, b in list(zip(stare, stan()))[-10:] if a != b])
bez = fioletowe(ikony())
w = subprocess.run([sys.executable, str(FOLDER / "motyw.py"), "wylacz"], capture_output=True, timeout=180)
assert not w.returncode, w.stderr.decode("utf-8", "replace")[-1500:]
time.sleep(3)
roznice = [(a, b) for a, b in zip(stare, stan()) if a != b]
print("motyw przywrocony, roznice:", roznice, pasek())
assert not roznice
assert all(f), "ikony sie nie zmienily"
assert not any(bez[:6]), "ikony nie wrocily"
assert not (nowy / 'desktop.ini').exists() and not motyw.atrybuty(nowy) & 1
for x in (PROBNY, ZPLIKIEM, nowy):
    shutil.rmtree(x)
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
