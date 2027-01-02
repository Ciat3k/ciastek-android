"""Sprawdza na prawdziwym Windowsie, czy wszystko sie wczytuje i czy okienka sie rysuja. Uruchamia to GitHub Actions."""
import json
import os
import subprocess
import sys
import tempfile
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
print("nowy folder:", motyw.ubierz_foldery("zwykly"), kolory(str(nowy)))
print("na halloween:", motyw.ubierz_foldery("halloween"), kolory(str(nowy)), "| drugi raz:", motyw.ubierz_foldery("halloween"))
assert "folder_halloween" in motyw.nasz(nowy / "desktop.ini")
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
import ctypes  # noqa: E402
import base64  # noqa: E402
u = ctypes.windll.user32
u.FindWindowW.restype = u.GetForegroundWindow.restype = ctypes.c_void_p
def pokaz(nazwa, o, szer=900):
    b = io.BytesIO()
    o.resize((szer, round(o.height * szer / o.width))).save(b, "JPEG", quality=62)
    t = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(t), 1800):
        print(f"OBRAZ {nazwa} {i:06} {t[i:i + 1800]}")
import io  # noqa: E402
subprocess.Popen(["explorer.exe", str(Path.home() / "Desktop")])
time.sleep(8)
h = u.FindWindowW("CabinetWClass", None)
print("okno folderu:", h)
assert h
u.SetWindowPos(ctypes.c_void_p(h), None, 90, 130, 820, 420, 0x40)
time.sleep(2)
goly = ImageGrab.grab().convert("RGB")
def kadr():
    return ImageGrab.grab().convert("RGB")
for wersja in ("swieta", "zwykly", "halloween", "sylwester", "urodziny"):
    p = subprocess.Popen([sys.executable, str(FOLDER / "okna.py"), wersja, str(os.getpid())], stderr=subprocess.PIPE)
    time.sleep(4)
    o = kadr()
    roz = ImageChops.difference(goly.crop((70, 60, 930, 180)), o.crop((70, 60, 930, 180))).getbbox()
    print(wersja, "roznica", roz, "zyje", p.poll() is None)
    assert p.poll() is None and roz, p.stderr.read().decode("utf-8", "replace")[-1500:]
    pokaz(wersja, o.crop((60, 60, 940, 260)))
    u.SetForegroundWindow(ctypes.c_void_p(h))
    time.sleep(1)
    a = kadr().crop((70, 60, 930, 180))
    time.sleep(.7)
    print(wersja, "ruch:", ImageChops.difference(a, kadr().crop((70, 60, 930, 180))).getbbox(), "na wierzchu:", u.GetForegroundWindow() == h)
    if wersja == "swieta":
        u.SetWindowPos(ctypes.c_void_p(h), None, 40, 300, 600, 300, 0x40)        # przesuniete i zwezone
        time.sleep(1)
        o = kadr()
        gora = ImageChops.difference(goly.crop((70, 60, 930, 100)), o.crop((70, 60, 930, 100))).getbbox()
        print("po przesunieciu, stare miejsce czyste:", gora is None)
        pokaz("przesuniete", o.crop((20, 230, 700, 420)))
        n = subprocess.Popen(["notepad.exe"])
        time.sleep(3)
        hn = u.FindWindowW("Notepad", None)
        u.SetWindowPos(ctypes.c_void_p(hn), None, 200, 240, 300, 200, 0x40)
        u.SetForegroundWindow(ctypes.c_void_p(hn))
        time.sleep(2)
        pokaz("notatnik_nad", kadr().crop((20, 200, 700, 480)))
        n.kill()
        u.ShowWindow(ctypes.c_void_p(h), 6)
        time.sleep(2)
        print("ozdoba po zminimalizowaniu widoczna:", bool(u.IsWindowVisible(ctypes.c_void_p(u.FindWindowW("CiastekOzdoba", None)))))
        u.ShowWindow(ctypes.c_void_p(h), 9)
        u.SetWindowPos(ctypes.c_void_p(h), None, 90, 130, 820, 420, 0x40)
        time.sleep(1)
    p.terminate()
    p.wait(10)
    time.sleep(1)
u.PostMessageW(ctypes.c_void_p(h), 0x10, 0, 0)
shutil.rmtree(FOLDER / "motyw")
import nauka  # noqa: E402
import uiautomation as auto  # noqa: E402
film = "aqz-KE-bpKQ"                        # Big Buck Bunny, wolna licencja
print("o filmie:", nauka.o_filmie(film))
strona = nauka._pobierz(nauka.adres(film), 3_000_000)
print("strona filmu:", len(strona), {x: x in strona for x in ("lengthSeconds", "approxDurationMs", 'itemprop="duration"', "consent.youtube", "LOGIN_REQUIRED", "captcha")})
subprocess.Popen(["cmd", "/c", "start", "msedge", "--no-first-run", "--new-window", nauka.adres(film)])
for _ in range(12):
    time.sleep(3)
    okna = [o for o in jarvis.lista_okien() if jarvis.OKNA_PRZEGLADAREK.search(o[1])]
    adresy = [nauka.pasek_adresu(auto, auto.ControlFromHandle(o[0])) for o in okna]
    if any(map(nauka.numer_filmu, adresy)):
        break
from importlib.metadata import version  # noqa: E402
print("uiautomation", version("uiautomation"), "| stary sposob dziala:", hasattr(auto, "_AutomationClient"), "| klient:", bool(jarvis.klient_uia(auto)))
# Okno, ktore przestalo odpowiadac: wczesniej Ciastek wisial przez nie minute
zawis = subprocess.Popen([sys.executable, "-c", "import tkinter,time; o=tkinter.Tk(); o.title('Zawieszone'); o.geometry('200x100+5+500'); o.update(); time.sleep(300)"])
time.sleep(8)


def ile(nazwa, f):
    start = time.time()
    try:
        w = f()
    except Exception as blad:
        w = repr(blad)
    print(f"czas {nazwa}: {time.time() - start:.1f} s", str(w)[:300])
    return w, time.time() - start


def stary():
    return len([o.Name for o in auto.GetRootControl().GetChildren()])


ile("stary sposob przy zawieszonym oknie", lambda: jarvis.przy_oknach(stary, 80))
przyciski, _ = ile("przyciski w przegladarce", lambda: jarvis.przy_oknach(lambda: [n for n, _, _ in jarvis.elementy_okna(auto, auto.ControlFromHandle(okna[0][0]), 50000)][:8]))
assert isinstance(przyciski, list) and przyciski
jarvis.ai_wlaczone = lambda: []
odp, trwalo = ile("pilnuj tego czatu", lambda: jarvis.pilnowany.zacznij(""))
assert trwalo < 26 and "zajrzeć" not in odp
odp, trwalo = ile("pilnuj Claude", lambda: jarvis.pilnowany.zacznij("Claude"))
assert trwalo < 26 and "zajrzeć" not in odp
jarvis.pilnowany.przestan()
tekst, trwalo = ile("tekst z okna", jarvis.tekst_z_okna)
assert isinstance(tekst, list) and trwalo < 21
ile("szukanie przycisku", lambda: jarvis.znajdz_w_oknie("start"))
start = time.time()
numer = nauka.z_przegladarki(auto, okna, okna[0][0] if okna else 0, jarvis.OKNA_PRZEGLADAREK)
zawis.kill()
print("przegladarka:", [o[1] for o in okna], adresy, "->", numer, f"{time.time() - start:.1f} s")
ImageGrab.grab().save(zdjecia / "film.png")
subprocess.run(["taskkill", "/f", "/im", "msedge.exe"], capture_output=True)
assert numer == film
import sprzatanie  # noqa: E402
pobrane, foldery = sprzatanie.foldery_uzytkownika()
print("foldery:", pobrane, foldery)
Path(pobrane).mkdir(exist_ok=True)
os.makedirs(os.path.join(pobrane, "paczka"), exist_ok=True)
dawno = time.time() - 300 * 86400
for nazwa, ile in (("instalator_gry.exe", 3), ("paczka.zip", 2), ("film.mp4", 9), ("film (1).mp4", 9)):
    sciezka = os.path.join(pobrane, nazwa)
    Path(sciezka).write_bytes((nazwa[:4] * 2 ** 18).encode() * ile)
    subprocess.run(["powershell", "-NoProfile", "-c", f"$f=Get-Item -LiteralPath '{sciezka}'; $f.CreationTime=$f.LastWriteTime=(Get-Date).AddDays(-300)"], check=True)
tymcz = Path(tempfile.mkdtemp()) / "temp"
(tymcz / "wolny").mkdir(parents=True)
(tymcz / "zajety").mkdir()
(tymcz / "wolny" / "a.txt").write_text("a")
uzywany = open(tymcz / "zajety" / "b.txt", "w")
assert sprzatanie.stare_w(str(tymcz)) == [] and len(sprzatanie.stare_w(str(tymcz), time.time() + 9 * 86400)) == 2
assert sprzatanie.usun_tymczasowe(str(tymcz / "wolny"), str(tymcz)) and not sprzatanie.usun_tymczasowe(str(tymcz / "zajety"), str(tymcz))
assert (tymcz / "zajety" / "b.txt").exists() and not (tymcz / "wolny").exists()
uzywany.close()
start = time.time()
znalezione = sprzatanie.szukaj()
print(f"sprzatanie: {time.time() - start:.1f} s", {k: [(p["nazwa"], sprzatanie.rozmiar(p["rozmiar"]), sprzatanie.kiedy_slownie(p["kiedy"])) for p in v[:6]] for k, v in znalezione.items()})
assert {p["nazwa"] for p in znalezione["pobrane"]} >= {"instalator_gry.exe", "paczka.zip"} and [p["nazwa"] for p in znalezione["duplikaty"]] == ["film (1).mp4"]
okno = subprocess.Popen([sys.executable, str(FOLDER / "sprzatanie.py")])
time.sleep(25)
ImageGrab.grab().save(zdjecia / "sprzatanie.png")
from io import BytesIO  # noqa: E402
import base64  # noqa: E402
bufor = BytesIO()
ImageGrab.grab().convert("RGB").save(bufor, "JPEG", quality=70)
kod64 = base64.b64encode(bufor.getvalue()).decode()
for i in range(0, len(kod64), 1800):
    print(f"OBRAZ sprzatanie {i:06} {kod64[i:i + 1800]}")
assert okno.poll() is None
okno.kill()
przed = sprzatanie.kosz()
wynik = sprzatanie.usun(znalezione["pobrane"] + znalezione["duplikaty"])
print("kosz:", przed, "->", sprzatanie.kosz(), "wynik", wynik)
assert wynik[1] and not wynik[2] and sprzatanie.kosz()[1] >= przed[1] + 3 and os.path.exists(os.path.join(pobrane, "film.mp4")) and not os.path.exists(os.path.join(pobrane, "film (1).mp4"))
assert sprzatanie.oproznij_kosz() and sprzatanie.kosz()[1] == 0
import kopia  # noqa: E402
import kurs  # noqa: E402
import tlumacz  # noqa: E402


def obraz_do_logu(nazwa):
    b = BytesIO()
    ImageGrab.grab().convert("RGB").save(b, "JPEG", quality=70)
    k = base64.b64encode(b.getvalue()).decode()
    for i in range(0, len(k), 1800):
        print(f"OBRAZ {nazwa} {i:06} {k[i:i + 1800]}")


(FOLDER / "notatki.txt").write_text("proba", encoding="utf-8")
k1 = kopia.zrob()
print("kopia:", k1, kopia.znajdz()[:2], "| wczytane", kopia.wczytaj(k1, Path(tempfile.mkdtemp())), "| pendrive", kopia.pendrive())
print("log:", jarvis.przygotuj_log()[:60], (FOLDER / "do_wyslania" / "ciastek-log.txt").read_text(encoding="utf-8-sig")[:120])
print("glosnosc:", jarvis.glosnosc_teraz())
w = subprocess.run([sys.executable, "-m", "pip", "download", "--no-deps", "--only-binary=:all:", "--python-version", "3.14", "-d", tempfile.mkdtemp(), "winrt-Windows.Media.Ocr", "winrt-Windows.Graphics.Imaging",
                    "winrt-Windows.Globalization", "soundcard", "pycaw", "psutil"], capture_output=True, text=True)
print("dodatki dla Pythona 3.14:", w.returncode, w.stderr[-300:])
okno = subprocess.Popen([sys.executable, "-c", "import tkinter as t; o=t.Tk(); o.title('Kurs testowy'); o.geometry('900x420+60+200'); o.configure(bg='white'); "
                         "t.Label(o,text='You have to find the golden key\\nbefore the door closes forever',font=('Segoe UI',26),bg='white').pack(pady=60); "
                         "t.Label(o,text='Musisz znaleźć klucz do zamku',font=('Segoe UI',20),bg='white').pack(); o.attributes('-topmost',True); o.focus_force(); o.mainloop()"])
time.sleep(5)
uch = next(h for h, t, _ in jarvis.lista_okien() if t == "Kurs testowy")
start = time.time()
linie = tlumacz.sklej(tlumacz.czytaj(kurs.zdjecie(uch)))
print(f"ocr: {time.time() - start:.2f} s", linie, [t for t in linie if tlumacz.obce(t)])
assert any("golden key" in t and "before" in t and tlumacz.obce(t) for t in linie)
jarvis._tlumacz_okno = subprocess.Popen([sys.executable, str(FOLDER / "tlumacz.py"), "--okno", "--widoczne"])
tlumacz.pokaz(["Musisz znaleźć złoty klucz, zanim drzwi zamkną się na zawsze"], 60)
time.sleep(5)
assert jarvis._tlumacz_okno.poll() is None
widac = ctypes.windll.user32.FindWindowW("TkTopLevel", "tk")
print("napisy: okno", bool(widac))
obraz_do_logu("napisy")
jarvis._schowaj_tlumacza()
kurs.CO_ILE, kurs.KAWALEK = 1, 6
o = kurs.Ogladanie(uch, "Kurs testowy", lambda: uch, lambda h: next((t for x, t, _ in jarvis.lista_okien() if x == h), ""), print)
o.zacznij()
time.sleep(9)
o.koniec.set()
m = o.gotowe.get(timeout=10)
print("kurs: zdjec", len(m[0]), "dzwiek", len(m[1]), "blad dzwieku:", o.bez_dzwieku)
assert m[0]
okno.kill()
import lektor  # noqa: E402
import queue  # noqa: E402
film = subprocess.Popen([sys.executable, "-c", """import tkinter as t
o=t.Tk(); o.title('Film testowy'); o.geometry('960x540+20+60'); o.configure(bg='black')
l=t.Label(o,text='',font=('Segoe UI',20),bg='black',fg='white'); l.place(relx=.5,rely=.85,anchor='center')
t.Label(o,text='HD',font=('Segoe UI',10),bg='black',fg='white').place(x=900,y=500)
k=['','Where are you going tonight?','','I have to find my brother\\nbefore the sun comes up','','He is waiting for us','']
def n(i=0):
    if i<len(k): l.configure(text=k[i]); o.after(2200 if k[i] else 1200,n,i+1)
o.attributes('-topmost',True); o.after(6000,n); o.mainloop()"""])
time.sleep(4)
uch = next(h for h, t, _ in jarvis.lista_okien() if t == "Film testowy")
czytane, tlumaczone, koniec_l = [], [], []


def wycinek():
    o = kurs.zdjecie(uch)
    return o.crop((int(o.width * .1), int(o.height * .6), int(o.width * .9), o.height))


patrz = lektor.Widok(wycinek, lambda o: tlumacz.czytaj(o, "pl"))


l = lektor.Lektor(patrz, lambda n, p: (tlumaczone.extend(n), ["Kwestia numer " + str(len(tlumaczone))] * len(n))[1], tlumacz.obce, lambda: "brian", koniec_l.append,
                  graj=lambda plik, stop: czytane.append((round(plik[1], 2), round(plik[2], 2), os.path.getsize(plik[0]))))
l.zacznij()
time.sleep(18)
l.koniec.set()
time.sleep(1)
print("lektor:", tlumaczone, czytane, "opoznienia", [round(x, 1) for x in l.opoznienia], tlumacz.jezyk_czytania("pl"), koniec_l, "| przyciszanie dziala:", l.przyciszanie.dziala)
print("lektor, odczytow:", patrz.ile, "calosc:", patrz.caly_obraz, "odczyt", [round(x, 2) for x in l.odczyty])
from PIL import Image, ImageChops, ImageDraw, ImageFont
czcionka = ImageFont.truetype("arial.ttf", 34)
for nazwa_tla, tlo in (("jasne", (225, 230, 235)), ("ciemne", (20, 20, 30)), ("wzor", None)):
    o = Image.effect_noise((1000, 270), 90).convert("RGB") if tlo is None else Image.new("RGB", (1000, 270), tlo)
    r = ImageDraw.Draw(o)
    for x in range(0, 1000, 70):
        r.rectangle((x, 0, x + 30, 120), fill=(255, 255, 250))
    r.text((230, 190), "Zabieraj się stąd, zanim cię rozwalę!", font=czcionka, fill="white", stroke_width=3, stroke_fill="black")
    start = time.time()
    caly = lektor.wybierz(tlumacz.czytaj(o, "pl"), 1000, 270)[0]
    t1 = time.time()
    m1, t2 = lektor.Widok.litery(o).tobytes(), time.time()
    r.rectangle((500, 0, 1000, 150), fill=(120, 30, 30))
    m2, suma = lektor.Widok.litery(o).tobytes(), sum(m1)
    pusto = Image.new("RGB", (1000, 270), tlo or (100, 100, 100))
    print("lektor, tlo", nazwa_tla, "| odczyt:", caly, f"{t1 - start:.2f} s | wykrywanie {t2 - t1:.3f} s, zmiana po ruchu tla {sum(abs(x - y) for x, y in zip(m1, m2)) / max(1, suma):.2f}, po zniknieciu napisu",
          f"{sum(abs(x - y) for x, y in zip(m1, lektor.Widok.litery(pusto).tobytes())) / max(1, suma):.2f}", "jasnosc", round(suma / len(m1), 1))
assert [x.split()[0] for x in tlumaczone] == ["Where", "I", "He"] and len(czytane) >= 2
film.kill()
probka_mp3 = lektor.nagraj(lektor.PROBKA, "brian", os.path.join(tempfile.mkdtemp(), "y.mp3"))


def w_watku(tryb):
    def f():
        print(f"lektor, watek COM {tryb}:", hex(ctypes.windll.ole32.CoInitializeEx(None, tryb) & 0xffffffff), end=" ")
        try:
            import pycaw.pycaw  # noqa: F401
            lektor._sesje()
            print("pycaw ok", end=" ")
        except Exception as blad:
            print("pycaw", repr(blad)[:90], end=" ")
        try:
            lektor._graj_mci(probka_mp3, lambda: False)
            print("mp3 ok")
        except OSError as blad:
            print(blad)
    import threading
    w = threading.Thread(target=f)
    w.start()
    w.join(30)


for g in ("brian", "marek"):
    start = time.time()
    print("lektor, czas nagrania", g, lektor.nagraj("Nie wiem, gdzie on jest, ale musimy go znaleźć.", g, os.path.join(tempfile.mkdtemp(), "c.mp3"), 20)[1:], f"{time.time() - start:.1f} s")
for zapas in (False, True):
    czasy = []
    org = lektor._z_zapasem
    if not zapas:
        lektor._z_zapasem = lambda _: org(False)
    for n in range(6):
        start = time.time()
        lektor.nagraj(f"To jest zdanie numer {n}, a potem zobaczymy, co będzie dalej.", "marek", os.path.join(tempfile.mkdtemp(), "c.mp3"), 20)
        czasy.append(round(time.time() - start, 2))
        time.sleep(1.5)
    lektor._z_zapasem = org
    kom = lektor._edge()
    print("lektor, zapas" if zapas else "lektor, bez zapasu", czasy, getattr(kom.aiohttp, "trafione", "-"))
import edge_tts.communicate  # noqa: E402
import aiohttp  # noqa: E402
assert edge_tts.communicate.aiohttp is aiohttp and not hasattr(edge_tts.communicate, "_mkssml_ciastek")
for n in range(4):      # zwykly glos i lektor na przemian: w wersji 44 zwykly glos wtedy padal
    jarvis._zapisz_edge(f"Lektor wyłączony {n}", os.path.join(tempfile.mkdtemp(), "j.mp3"))
    lektor.nagraj(f"Kwestia numer {n}.", "marek", os.path.join(tempfile.mkdtemp(), "l.mp3"))
print("lektor i zwykly glos na przemian: ok")
print("lektor, slownik:", len(lektor.slownik().miejsce), lektor.slownik().popraw("Zabieraj sieștąd, Nozco?"))
w_watku(0)
w_watku(2)
try:
    lektor.graj(lektor.nagraj(lektor.PROBKA, "brian", os.path.join(tempfile.mkdtemp(), "x.mp3")), lambda: False)
    print("lektor, odtwarzanie: ok")
except OSError as blad:
    print("lektor, odtwarzanie:", blad)
import pluginy  # noqa: E402
start = time.time()
pluginy.pobierz_narzedzia(lambda t: None)
assert pluginy.narzedzia_sa()
print(f"plugin, narzedzia: {time.time() - start:.0f} s, {sum(f.stat().st_size for f in pluginy.NARZEDZIA.rglob('*') if f.is_file()) // 2 ** 20} MB")
KOD = """package pl.ciastek.proba;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
public class Proba extends JavaPlugin implements Listener {
    @Override public void onEnable() { saveDefaultConfig(); getServer().getPluginManager().registerEvents(this, this); getCommand("proba").setExecutor(this); }
    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) { s.sendMessage("Zażółć gęślą jaźń"); return true; }
    @EventHandler public void smierc(EntityDeathEvent e) { if (e.getEntity() instanceof Zombie) e.getDrops().add(new ItemStack(Material.DIAMOND, getConfig().getInt("ile"))); }
}"""
odp = {"nazwa": "Próba", "opis": "Test: \"cudzysłów\"", "klasa": "pl.ciastek.proba.Proba", "pliki": [{"nazwa": "Proba.java", "kod": KOD}], "komendy": {"proba": {"opis": "a: b"}}, "uprawnienia": {"proba.x": {"kto": "op"}}, "config": "ile: 1", "jak": "x"}
import zipfile  # noqa: E402
baza = Path(tempfile.mkdtemp()) / "Zażółć folder"
najnowsza = max(pluginy.wersje("Paper"), key=pluginy.krotka)
print("plugin, wersje:", sorted(pluginy.wersje("Paper"), key=pluginy.krotka)[-8:], sorted(pluginy.wersje("Spigot"), key=pluginy.krotka)[-6:])
for silnik, wersja in (("Paper", najnowsza), ("Paper", "1.21.4"), ("Purpur", "1.20.1"), ("Paper", "1.16.5"), ("Spigot", "1.8.8"), ("Spigot", "1.12.2"), ("Spigot", "1.14.4"), ("Spigot", "1.21.4"), ("Spigot", max(pluginy.wersje("Spigot"), key=pluginy.krotka))):
    p = pluginy.rozbierz(json.dumps(odp))
    folder = baza / (silnik + wersja)
    folder.mkdir(parents=True)
    start = time.time()
    api = pluginy.zapisz_projekt(folder, p, "1.0", silnik, wersja)
    jar, bledy = pluginy.zbuduj(folder, p)
    print(f"plugin {silnik} {wersja} (api {api}): {jar and jar.name} {time.time() - start:.0f} s", bledy[:300])
    assert jar
print("plugin.yml:", zipfile.ZipFile(jar).read("plugin.yml").decode().replace("\n", " | "))
p = pluginy.rozbierz(json.dumps(odp | {"pliki": [{"nazwa": "Proba.java", "kod": KOD.replace("Material.DIAMOND", "Material.NIE_MA")}]}))
pluginy.zapisz_projekt(folder, p, "1.0", silnik, wersja)
jar, bledy = pluginy.zbuduj(folder, p)
print("plugin z bledem:", jar, bledy.replace("\n", " | "))
assert not jar and "NIE_MA" in bledy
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

# ----- wersja 50: glos i czytnik na tym komputerze -----
import array  # noqa: E402
import wave  # noqa: E402
import czytnik  # noqa: E402
import glos_lektora  # noqa: E402
import nagrywarka  # noqa: E402
from PIL import ImageFilter  # noqa: E402
start = time.time()
jarvis._wczytaj_czytnik()
assert jarvis._czytnik, "nowy czytnik sie nie wczytal"
assert jarvis._czytnik.wybierz
t1 = time.time()
glos_lektora.wczytaj()
print("nowy lektor: czytnik", round(t1 - start, 1), "s, glos", round(time.time() - t1, 1), "s", sorted(p.name for p in czytnik.MODELE.iterdir()))
for zd in ("Co ty tu robisz? Ja tylko...", "Idziesz ze mną? Gdzie jest Wayne?", "Nie wiem, czy to dobry pomysł, ale innego wyjścia nie mamy."):
    start = time.time()
    p, _, dl = lektor.nagraj(zd, "czwarty", os.path.join(tempfile.mkdtemp(), "x.mp3"), 18)
    print("nowy lektor, glos:", p[-4:], round(time.time() - start, 2), "s na", round(dl, 2), "s |", glos_lektora.podziel(glos_lektora.wymowa(zd)))
kwestie_t = nagrywarka.kwestie()[11:24]
random_tla = __import__("random").Random(5)
male = Image.new("RGB", (9, 5))
male.putdata([tuple(random_tla.randrange(256) for _ in range(3)) for _ in range(45)])
klatki, poczatek_t = [], time.time() + 1
for i, zd in enumerate(kwestie_t):
    o = male.rotate(180 * (i % 2)).resize((1536, 432), Image.BICUBIC)
    sl = zd.split()
    l2 = [zd] if len(zd) < 36 else [" ".join(sl[:len(sl) // 2]), " ".join(sl[len(sl) // 2:])]
    dr = ImageDraw.Draw(o)
    cz = ImageFont.truetype("arial.ttf", 46)
    for k, linia in enumerate(l2):
        dr.text(((1536 - dr.textlength(linia, font=cz)) / 2, 320 - 56 * (len(l2) - 1 - k)), linia, font=cz, fill="white", stroke_width=2, stroke_fill="black")
    klatki.append(o)
graneczas = []


def udaj(nagranie, stop):
    graneczas.append(nagranie)
    time.sleep(nagranie[2])


def ekran():
    i = int((time.time() - poczatek_t) / 2.6)
    return klatki[i] if 0 <= i < len(klatki) else Image.new("RGB", (1536, 432))


l = lektor.Lektor(lektor.Widok(ekran, jarvis._czytnik), lambda n, p: n, tlumacz.obce, lambda: "czwarty", lambda p: None, graj=udaj)
mowione = []
org_wym = glos_lektora.wymowa
glos_lektora.wymowa = lambda t, c=lambda s: False: (mowione.append(t), org_wym(t, c))[1]
l.zacznij()
time.sleep(2.6 * len(klatki) + 4)
l.koniec.set()
ok = sum(a == lektor.do_czytania(b) for a, b in zip(mowione, kwestie_t))
print("nowy lektor, calosc: przeczytane", len(graneczas), "z", len(kwestie_t), "pominiete", l.pominiete, "opoznienia", [round(x, 2) for x in l.opoznienia])
print("nowy lektor, slowo w slowo:", sum(z.strip(".?!…") in {m.strip(".?!…") for m in mowione} for z in kwestie_t), "z", len(kwestie_t), "| inne:", [m for m in mowione if m not in kwestie_t][:8])
h = 44100
cisza_p = array.array("h", [3, -3] * (h // 4))
glosne_p = array.array("h", [int(9000 * __import__("math").sin(i / 30)) for i in range(h * 2)])
print("nagrywarka:", len(nagrywarka.kwestie()), nagrywarka.ocen(cisza_p + glosne_p + cisza_p, h, "a" * 25), nagrywarka.ocen(cisza_p * 3, h, "abc")[0], nagrywarka.ocen(array.array("h", [32767, -32768] * h), h, "abc" * 8)[0])
okno_n = nagrywarka.Okno()
okno_n.o.update()
okno_n.idz(1)
okno_n.nagraj()
okno_n.o.update()
print("nagrywarka, okno: ok,", okno_n.tekst.cget("text"), "|", okno_n.stan.cget("text")[:80])
okno_n.zamknij()
