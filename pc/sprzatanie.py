"""Sprzatanie komputera: okienko z lista rzeczy do usuniecia. Uruchamia je jarvis.py po "posprzataj komputer".

Zasady: nic nie znika bez klikniecia. Pliki uzytkownika ida do Kosza. Na stale znikaja tylko pliki tymczasowe i zawartosc Kosza.
"""
import ctypes
import hashlib
import json
import os
import re
import shutil
import stat
import struct
import sys
import threading
import time
from pathlib import Path

FOLDER = Path(__file__).resolve().parent
WYNIK = FOLDER / "sprzatanie.json"
DZIEN, MB = 86400, 2 ** 20
STARY_TEMP, STARY_INSTALATOR, STARY_PLIK, DUZY_PLIK = 7, 30, 180, 200 * MB
OMIJAJ = {"appdata", "windows", "program files", "program files (x86)", "programdata", "node_modules", "venv", ".venv", "__pycache__", "$recycle.bin",
          "system volume information", "saved games", "my games", "saves", ".minecraft", "steamapps", "steamlibrary", "kopie", "kopie projektów", "kopie ciastka", "kopie_projektow"}
# Folder z takim plikiem to czyjs projekt, zapis gry albo program: nie wchodzi tam wcale
PROJEKT = re.compile(r"(\.git|project\.godot|package\.json|level\.dat|pack\.mcmeta|requirements\.txt|unins\d+\.exe|.+\.(uproject|sln|csproj|blend|rbxl|rbxlx|aep|prproj|flp|py|dll))", re.I)
# Takich plikow nie proponuje nigdy
ZOSTAW = re.compile(r".+\.(rbxlx?|rbxmx?|blend\d*|psd|kra|aep|prproj|flp|bbmodel|litematic|schem|nbt|sav|kdbx?|key|pem|pfx|wallet|lnk|url|ini|sys|dll|vhdx?|vmdk|vdi|ost|pst)", re.I)
INSTALATOR = re.compile(r".+\.(exe|msi|msix|msixbundle|appx)", re.I)
PACZKA = re.compile(r".+\.(zip|rar|7z)", re.I)
URWANE = re.compile(r".+\.(crdownload|part|opdownload|download)", re.I)
KATEGORIE = [("smieci", "Śmieci systemu (znikają na stałe)"), ("pobrane", "Pobrane: stare instalatory i rozpakowane paczki"), ("duplikaty", "Powtórzone pliki (jedna kopia zostaje)"),
             ("stare", "Pobrane: dawno nieruszane"), ("duze", "Największe pliki"), ("programy", "Duże programy i gry (odinstalujesz je w Ustawieniach Windowsa)")]


def rozmiar(b):
    for ile, nazwa in ((2 ** 30, "GB"), (MB, "MB")):
        if b >= ile:
            return f"{b / ile:.1f} {nazwa}".replace(".", ",")
    return f"{max(1, round(b / 1024))} KB" if b else "0 KB"


def nowszy(s):
    """Kiedy plik sie tu pojawil albo zmienil. Rozpakowany plik ma stara date zmiany, ale swieza date utworzenia."""
    return max(s.st_mtime, getattr(s, "st_birthtime", s.st_ctime))


def zwykly(s):
    """Nie skrot, nie plik systemowy i nie plik, ktory lezy tylko w chmurze (czytanie by go pobralo)."""
    a = getattr(s, "st_file_attributes", 0)
    return not stat.S_ISLNK(s.st_mode) and not a & (0x4 | 0x400 | 0x1000 | 0x40000 | 0x400000)


def w_srodku(sciezka, folder):
    a, b = os.path.normcase(os.path.abspath(sciezka)), os.path.normcase(os.path.abspath(folder))
    return a == b or a.startswith(b.rstrip("\\/") + os.sep)


# ----- pliki tymczasowe -----

def foldery_smieci():
    lokalne = os.environ.get("LOCALAPPDATA", "")
    if not lokalne:
        return []
    wer = os.path.join(lokalne, "Microsoft", "Windows", "WER")
    return [("Pliki tymczasowe", os.path.join(lokalne, "Temp")),
            ("Raporty błędów programów", os.path.join(lokalne, "CrashDumps")), ("Raporty błędów Windowsa", os.path.join(wer, "ReportArchive")),
            ("Raporty błędów Windowsa", os.path.join(wer, "ReportQueue"))]


def stare_w(folder, teraz=None, dni=STARY_TEMP):
    """[(sciezka, rozmiar)] rzeczy, w ktorych nic sie nie zmienilo od kilku dni."""
    granica, wynik = (teraz or time.time()) - dni * DZIEN, []
    try:
        wpisy = list(os.scandir(folder))
    except OSError:
        return []
    for w in wpisy:
        try:
            s = w.stat(follow_symlinks=False)
            if not zwykly(s) or w_srodku(FOLDER, w.path):
                continue
            ile, najnowszy = s.st_size, nowszy(s)
            if w.is_dir(follow_symlinks=False):
                ile = 0
                for gdzie, foldery, pliki in os.walk(w.path, onerror=_rzuc):
                    for n in foldery + pliki:
                        s = os.lstat(os.path.join(gdzie, n))
                        if not zwykly(s):
                            raise OSError("skrot w srodku")
                        ile, najnowszy = ile + (s.st_size if n in pliki else 0), max(najnowszy, nowszy(s))
            if najnowszy < granica:
                wynik.append((w.path, ile))
        except OSError:
            continue
    return wynik


def _rzuc(blad):
    raise blad


def usun_tymczasowe(sciezka, folder):
    """Usuwa na stale. Najpierw zmienia nazwe: gdy jakis program uzywa czegos w srodku, Windows odmowi i nic sie nie zepsuje."""
    if os.path.normcase(os.path.dirname(os.path.abspath(sciezka))) != os.path.normcase(os.path.abspath(folder)):
        return False
    nowa = sciezka + ".ciastek"
    try:
        os.rename(sciezka, nowa)
        if os.path.isdir(nowa):
            shutil.rmtree(nowa, onerror=_odblokuj)
        else:
            try:
                os.remove(nowa)
            except PermissionError:
                os.chmod(nowa, stat.S_IWRITE)
                os.remove(nowa)
        return True
    except OSError:
        return False


def _odblokuj(funkcja, sciezka, _):
    os.chmod(sciezka, stat.S_IWRITE)
    funkcja(sciezka)


# ----- Kosz -----

def kosz():
    """(bajty, ile rzeczy)"""
    class Info(ctypes.Structure):
        _fields_ = [("cb", ctypes.c_uint32), ("bajty", ctypes.c_int64), ("ile", ctypes.c_int64)]
    i = Info(ctypes.sizeof(Info))
    return (i.bajty, i.ile) if ctypes.windll.shell32.SHQueryRecycleBinW(None, ctypes.byref(i)) == 0 else (0, 0)


def oproznij_kosz():
    return ctypes.windll.shell32.SHEmptyRecycleBinW(None, None, 7) == 0


def do_kosza(sciezka, okno=None):
    """Gdy plik nie miesci sie w Koszu, Windows sam zapyta, czy usunac go na stale."""
    class Dzialanie(ctypes.Structure):
        _fields_ = [("hwnd", ctypes.c_void_p), ("co", ctypes.c_uint), ("z", ctypes.c_wchar_p), ("do", ctypes.c_wchar_p), ("flagi", ctypes.c_ushort),
                    ("przerwane", ctypes.c_int), ("mapa", ctypes.c_void_p), ("tytul", ctypes.c_wchar_p)]
    bufor = ctypes.create_unicode_buffer(os.path.abspath(sciezka) + "\0")       # lista sciezek konczy sie dwoma zerami
    d = Dzialanie(okno, 3, ctypes.cast(bufor, ctypes.c_wchar_p), None, 0x40 | 0x10 | 0x4 | 0x4000, 0, None, None)
    return ctypes.windll.shell32.SHFileOperationW(ctypes.byref(d)) == 0 and not d.przerwane and not os.path.exists(sciezka)


# ----- pliki uzytkownika -----

def foldery_uzytkownika():
    """(Pobrane, [wszystkie foldery]). Sciezki z rejestru, bo mozna je przeniesc na inny dysk."""
    dane = {}
    try:
        import winreg
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, r"Software\Microsoft\Windows\CurrentVersion\Explorer\User Shell Folders") as k:
            for i in range(winreg.QueryInfoKey(k)[1]):
                nazwa, wartosc, _ = winreg.EnumValue(k, i)
                dane[nazwa] = os.path.expandvars(str(wartosc))
    except (ImportError, OSError):
        pass
    dom = str(Path.home())
    pobrane = dane.get("{374DE290-123F-4565-9164-39C4925E467B}") or os.path.join(dom, "Downloads")
    wszystkie = [pobrane] + [dane.get(n) or os.path.join(dom, z) for n, z in (("Desktop", "Desktop"), ("Personal", "Documents"), ("My Pictures", "Pictures"), ("My Video", "Videos"), ("My Music", "Music"))]
    wynik = []
    for f in wszystkie:                     # bez calych dyskow i bez folderu w folderze
        if os.path.isdir(f) and os.path.dirname(os.path.abspath(f)) != os.path.abspath(f) and not any(w_srodku(f, x) for x in wynik):
            wynik = [x for x in wynik if not w_srodku(x, f)] + [f]
    return pobrane, wynik


def pliki(foldery, stop=lambda: False, czas=120):
    """Przechodzi foldery i zwraca [{sciezka, nazwa, rozmiar, kiedy, znak}]."""
    koniec, wynik, kolejka = time.time() + czas, [], [(f, True) for f in foldery]
    while kolejka and time.time() < koniec and not stop():
        folder, glowny = kolejka.pop()
        try:
            wpisy = list(os.scandir(folder))
        except OSError:
            continue
        if not glowny and any(PROJEKT.fullmatch(w.name) for w in wpisy):
            continue
        for w in wpisy:
            try:
                s = w.stat(follow_symlinks=False)
                if not zwykly(s):
                    continue
                if w.is_dir(follow_symlinks=False):
                    if w.name.lower() not in OMIJAJ and not w.name.startswith(".") and not w_srodku(w.path, FOLDER):
                        kolejka.append((w.path, False))
                elif s.st_size and not ZOSTAW.fullmatch(w.name) and not w_srodku(w.path, FOLDER):
                    wynik.append({"sciezka": w.path, "nazwa": w.name, "rozmiar": s.st_size, "kiedy": nowszy(s), "znak": [s.st_size, s.st_mtime_ns]})
            except OSError:
                continue
    return wynik


def skrot(sciezka, ile=0):
    h = hashlib.sha256()
    with open(sciezka, "rb") as f:
        if ile:
            h.update(f.read(ile))
        else:
            while kawalek := f.read(4 * MB):
                h.update(kawalek)
    return h.hexdigest()


def duplikaty(lista, pobrane, stop=lambda: False, czas=180, najmniej=MB):
    """Kopie do usuniecia. 'druga' to plik, ktory zostaje."""
    koniec, grupy, wynik = time.time() + czas, {}, []
    for p in lista:
        if p["rozmiar"] >= najmniej:
            grupy.setdefault(p["rozmiar"], []).append(p)

    def dziel(grupa, ile):
        nowe = {}
        for p in grupa:
            if stop() or time.time() > koniec:
                return []
            try:
                nowe.setdefault(skrot(p["sciezka"], ile), []).append(p)
            except OSError:
                continue
        return [g for g in nowe.values() if len(g) > 1]
    for _, grupa in sorted(grupy.items(), key=lambda g: -g[0]):
        if len(grupa) < 2:
            continue
        for g in (x for y in dziel(grupa, 65536) for x in dziel(y, 0)):
            # Zostaje ten spoza Pobranych, bez "(1)" w nazwie i najstarszy
            g.sort(key=lambda p: (w_srodku(p["sciezka"], pobrane), bool(re.search(r"\(\d+\)|kopia|copy", p["nazwa"], re.I)), p["kiedy"]))
            zajete = set()
            for p in g:
                s = os.stat(p["sciezka"])
                if (s.st_dev, s.st_ino) in zajete:      # dwie nazwy jednego pliku, nic by to nie zwolnilo
                    continue
                zajete.add((s.st_dev, s.st_ino))
                if len(zajete) > 1:
                    wynik.append(p | {"druga": g[0]["sciezka"], "druga_znak": g[0]["znak"]})
    return wynik


def podziel(lista, pobrane, kopie, teraz=None):
    """{kategoria: [plik]}. Kazdy plik trafia tylko do jednej."""
    teraz, uzyte = teraz or time.time(), set()
    wynik = {"pobrane": [], "duplikaty": [], "stare": [], "duze": []}

    def dodaj(kat, p, opis=""):
        if p["sciezka"] not in uzyte:
            uzyte.add(p["sciezka"])
            wynik[kat].append(p | {"opis": opis})
    for p in lista:
        if not w_srodku(p["sciezka"], pobrane):
            continue
        dni = (teraz - p["kiedy"]) / DZIEN
        if URWANE.fullmatch(p["nazwa"]) and dni > STARY_TEMP:
            dodaj("pobrane", p, "niedokończone pobieranie")
        elif INSTALATOR.fullmatch(p["nazwa"]) and dni > STARY_INSTALATOR:
            dodaj("pobrane", p, "instalator albo program")
        elif PACZKA.fullmatch(p["nazwa"]) and dni > STARY_TEMP and os.path.isdir(os.path.splitext(p["sciezka"])[0]):
            dodaj("pobrane", p, "obok leży rozpakowany folder")
    for p in kopie:
        dodaj("duplikaty", p, "zostaje: " + p["druga"])
    for p in lista:
        if w_srodku(p["sciezka"], pobrane) and teraz - p["kiedy"] > STARY_PLIK * DZIEN and p["rozmiar"] >= 5 * MB:
            dodaj("stare", p)
    for p in lista:
        if p["rozmiar"] >= DUZY_PLIK:
            dodaj("duze", p)
    for kat in wynik:
        wynik[kat].sort(key=lambda p: -p["rozmiar"])
    return wynik


# ----- programy i gry -----

def ostatnie_uruchomienia():
    """{sciezka exe: kiedy}. Windows liczy tak programy odpalane z pulpitu i menu Start."""
    import codecs
    import winreg
    wynik, baza = {}, r"Software\Microsoft\Windows\CurrentVersion\Explorer\UserAssist"
    foldery = {"{6D809377-6AF0-444B-8957-A3773F02200E}": os.environ.get("ProgramW6432", r"C:\Program Files"),
               "{7C5A40EF-A0FB-4BFC-874A-C0F2E0B9FA8E}": os.environ.get("ProgramFiles(x86)", r"C:\Program Files (x86)")}
    with winreg.OpenKey(winreg.HKEY_CURRENT_USER, baza) as k:
        for i in range(winreg.QueryInfoKey(k)[0]):
            try:
                with winreg.OpenKey(k, winreg.EnumKey(k, i) + r"\Count") as c:
                    for j in range(winreg.QueryInfoKey(c)[1]):
                        nazwa, dane, _ = winreg.EnumValue(c, j)
                        if not isinstance(dane, bytes) or len(dane) < 68:
                            continue
                        kiedy = struct.unpack_from("<Q", dane, 60)[0] / 1e7 - 11644473600
                        nazwa = codecs.decode(nazwa, "rot13")
                        for g, f in foldery.items():
                            nazwa = nazwa.replace(g, f)
                        if kiedy > 0 and nazwa.lower().endswith(".exe"):
                            wynik[nazwa] = max(kiedy, wynik.get(nazwa, 0))
            except OSError:
                continue
    return wynik


def steam():
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, r"Software\Valve\Steam") as k:
            glowny = winreg.QueryValueEx(k, "SteamPath")[0]
        biblioteki = re.findall(r'"path"\s+"(.+?)"', Path(glowny, "steamapps", "libraryfolders.vdf").read_text(encoding="utf-8", errors="replace"))
    except OSError:
        return []
    return gry_steam([b.replace("\\\\", "\\") for b in biblioteki] or [glowny])


def gry_steam(biblioteki):
    wynik = []
    for b in biblioteki:
        for plik in Path(b, "steamapps").glob("appmanifest_*.acf"):
            try:
                dane = dict(re.findall(r'"(name|SizeOnDisk|LastPlayed)"\s+"(.*?)"', plik.read_text(encoding="utf-8", errors="replace")))
                wynik.append({"nazwa": dane["name"], "rozmiar": int(dane.get("SizeOnDisk") or 0), "kiedy": int(dane.get("LastPlayed") or 0), "opis": "gra ze Steama, ostatnie granie"})
            except (OSError, KeyError, ValueError):
                continue
    return wynik


def programy():
    """Duze programy. 'kiedy' to ostatnie uruchomienie, a 0 znaczy, ze nie wiadomo."""
    import winreg
    try:
        uruchomienia = ostatnie_uruchomienia()
    except OSError:
        uruchomienia = {}
    wynik, klucz = {g["nazwa"]: g for g in steam()}, r"Software\Microsoft\Windows\CurrentVersion\Uninstall"
    for galaz, widok in ((winreg.HKEY_LOCAL_MACHINE, 0x100), (winreg.HKEY_LOCAL_MACHINE, 0x200), (winreg.HKEY_CURRENT_USER, 0)):
        try:
            k = winreg.OpenKey(galaz, klucz, 0, winreg.KEY_READ | widok)
        except OSError:
            continue
        for i in range(winreg.QueryInfoKey(k)[0]):
            dane = {}
            try:
                with winreg.OpenKey(k, winreg.EnumKey(k, i)) as p:
                    for j in range(winreg.QueryInfoKey(p)[1]):
                        nazwa, wartosc, _ = winreg.EnumValue(p, j)
                        dane[nazwa] = wartosc
            except OSError:
                continue
            nazwa, ile = str(dane.get("DisplayName") or ""), dane.get("EstimatedSize")
            if not nazwa or dane.get("SystemComponent") or dane.get("ParentKeyName") or not isinstance(ile, int) or nazwa in wynik:
                continue
            folder = str(dane.get("InstallLocation") or "").strip('" ')
            kiedy = max([t for s, t in uruchomienia.items() if len(folder) > 4 and w_srodku(s, folder)], default=0)
            wynik[nazwa] = {"nazwa": nazwa, "rozmiar": ile * 1024, "kiedy": kiedy, "opis": "program, ostatnie uruchomienie"}
    return sorted((p for p in wynik.values() if p["rozmiar"] >= 300 * MB), key=lambda p: -p["rozmiar"])


# ----- calosc -----

def smieci():
    wynik = []
    for nazwa, folder in foldery_smieci():
        lista = stare_w(folder)
        ile = sum(r for _, r in lista)
        if ile >= MB:
            wynik.append({"nazwa": nazwa, "sciezka": folder, "rozmiar": ile, "kiedy": 0, "lista": [s for s, _ in lista], "opis": f"starsze niż {STARY_TEMP} dni", "sposob": "trwale"})
    try:
        bajty, ile = kosz()
    except (AttributeError, OSError):
        bajty, ile = 0, 0
    if ile:
        wynik.append({"nazwa": f"Kosz, rzeczy: {ile}", "sciezka": "", "rozmiar": bajty, "kiedy": 0, "opis": "tego już nie odzyskasz", "sposob": "kosz"})
    return wynik


def szukaj(stan=lambda t: None, stop=lambda: False):
    stan("Szukam plików tymczasowych...")
    wynik = {"smieci": smieci()}
    stan("Przeglądam Twoje foldery...")
    pobrane, foldery = foldery_uzytkownika()
    lista = pliki(foldery, stop)
    stan(f"Porównuję pliki ({len(lista)})...")
    wynik |= podziel(lista, pobrane, duplikaty(lista, pobrane, stop))
    stan("Sprawdzam programy...")
    try:
        wynik["programy"] = programy()
    except (ImportError, OSError):
        wynik["programy"] = []
    return wynik


def bez_zmian(sciezka, znak):
    try:
        s = os.stat(sciezka)
        return [s.st_size, s.st_mtime_ns] == list(znak)
    except OSError:
        return False


def usun(wybrane, okno=None, stan=lambda t: None, kosz_na=do_kosza):
    """Usuwa wybrane rzeczy. Zwraca (zwolnione od razu, przeniesione do Kosza, pominiete)."""
    zwolnione = w_koszu = pominiete = 0
    znikaja = {os.path.normcase(p["sciezka"]) for p in wybrane if not p.get("sposob")}
    # Kosz najpierw, zeby pliki z tego sprzatania dalo sie jeszcze odzyskac
    for p in sorted(wybrane, key=lambda p: {"kosz": 0, "trwale": 1}.get(p.get("sposob"), 2)):
        stan("Usuwam: " + p["nazwa"])
        if p.get("sposob") == "kosz":
            if oproznij_kosz():
                zwolnione += p["rozmiar"]
            else:
                pominiete += 1
        elif p.get("sposob") == "trwale":
            for s in p["lista"]:
                try:
                    ile = os.lstat(s).st_size if not os.path.isdir(s) else sum(os.lstat(os.path.join(g, n)).st_size for g, _, pl in os.walk(s) for n in pl)
                except OSError:
                    continue
                if usun_tymczasowe(s, p["sciezka"]):
                    zwolnione += ile
        else:
            druga = p.get("druga")
            if not bez_zmian(p["sciezka"], p["znak"]) or druga and (os.path.normcase(druga) in znikaja or not bez_zmian(druga, p["druga_znak"])):
                pominiete += 1              # plik sie zmienil albo zniknelaby ostatnia kopia
            elif kosz_na(p["sciezka"], okno):
                w_koszu += p["rozmiar"]
            else:
                pominiete += 1
    return zwolnione, w_koszu, pominiete


def ile_smieci():
    """Do comiesiecznego przypomnienia: bajty smieci razem z Koszem."""
    return sum(p["rozmiar"] for p in smieci())


def kiedy_slownie(t, teraz=None):
    if not t:
        return "nie wiadomo"
    dni = int(((teraz or time.time()) - t) / DZIEN)
    if dni < 1:
        return "dziś"
    if dni < 60:
        return "wczoraj" if dni == 1 else f"{dni} dni temu"
    if dni < 730:
        mies = dni // 30
        return f"{mies} " + ("miesiące" if mies % 10 in (2, 3, 4) and mies not in (12, 13, 14) else "miesięcy") + " temu"
    lata = dni // 365
    return f"{lata} " + ("lata" if lata % 10 in (2, 3, 4) and lata not in (12, 13, 14) else "lat") + " temu"


class Okno:
    NAJWIECEJ = 80

    def __init__(self):
        import tkinter as tk
        from tkinter import messagebox, ttk
        self.pytaj, self.zamkniete, self.zajety = messagebox.askyesno, False, False
        self.okno = o = tk.Tk()
        o.title("Ciastek sprząta")
        szer, wys = min(980, o.winfo_screenwidth() - 40), min(600, o.winfo_screenheight() - 140)
        o.geometry(f"{szer}x{wys}+{(o.winfo_screenwidth() - szer) // 2}+{max(10, (o.winfo_screenheight() - wys) // 2 - 40)}")
        o.minsize(700, 400)
        o.columnconfigure(0, weight=1)
        o.rowconfigure(1, weight=1)
        ttk.Label(o, padding=(14, 12, 14, 8), text="Kliknij, żeby zaznaczyć. Dwa kliknięcia pokazują plik w folderze. Twoje pliki trafią do Kosza, więc możesz je odzyskać.").grid(row=0, column=0, columnspan=2, sticky="w")
        self.lista = ttk.Treeview(o, columns=("rozmiar", "kiedy", "opis"), selectmode="browse")
        for k, nazwa, szer in (("#0", "Co", 400), ("rozmiar", "Zajmuje", 90), ("kiedy", "Ostatnio", 120), ("opis", "Uwagi", 330)):
            self.lista.heading(k, text=nazwa)
            self.lista.column(k, width=szer, anchor="e" if k == "rozmiar" else "w", stretch=k in ("#0", "opis"))
        self.lista.grid(row=1, column=0, sticky="nsew", padx=(14, 0))
        pasek = ttk.Scrollbar(o, command=self.lista.yview)
        pasek.grid(row=1, column=1, sticky="ns", padx=(0, 14))
        self.lista.configure(yscrollcommand=pasek.set)
        self.lista.bind("<ButtonRelease-1>", self.klik)
        self.lista.bind("<space>", lambda e: self.przelacz(self.lista.focus()))
        self.lista.bind("<Double-1>", self.pokaz)
        dol = ttk.Frame(o, padding=14)
        dol.grid(row=2, column=0, columnspan=2, sticky="ew")
        dol.columnconfigure(0, weight=1)
        self.stan = ttk.Label(dol, text="Szukam...")
        self.stan.grid(row=0, column=0, sticky="w")
        ttk.Button(dol, text="Programy w Windowsie", command=lambda: os.startfile("ms-settings:appsfeatures")).grid(row=0, column=1, padx=8)
        self.guzik = ttk.Button(dol, text="Usuń zaznaczone", command=self.usun, state="disabled")
        self.guzik.grid(row=0, column=2)
        self.rzeczy, self.zaznaczone, self.komunikaty = {}, set(), []
        o.protocol("WM_DELETE_WINDOW", self.zamknij)
        o.attributes("-topmost", True)
        o.after(1500, lambda: o.attributes("-topmost", False))
        self.w_tle(lambda: szukaj(self.powiedz, lambda: self.zamkniete), self.wypelnij)

    def powiedz(self, tekst):
        self.komunikaty.append(tekst)       # z watku nie wolno ruszac okna

    def w_tle(self, funkcja, potem):
        wynik, self.zajety = [], True
        self.guzik.configure(state="disabled")

        def zrob():
            try:
                wynik.append(funkcja())
            except Exception as blad:
                wynik.append(blad)

        def czekaj():
            if self.komunikaty:
                self.stan.configure(text=self.komunikaty[-1][:110])
                self.komunikaty.clear()
            if not wynik:
                self.okno.after(150, czekaj)
                return
            self.zajety = False
            if isinstance(wynik[0], Exception):
                self.stan.configure(text="Coś poszło nie tak: " + str(wynik[0])[:90])
            else:
                potem(wynik[0])
        threading.Thread(target=zrob, daemon=True).start()
        self.okno.after(150, czekaj)

    def wypelnij(self, wynik):
        self.rzeczy.clear()
        self.zaznaczone.clear()
        self.lista.delete(*self.lista.get_children())
        for kat, tytul in KATEGORIE:
            rzeczy = wynik.get(kat) or []
            if not rzeczy:
                continue
            reszta = len(rzeczy) - self.NAJWIECEJ
            self.lista.insert("", "end", kat, text=tytul, open=kat in ("smieci", "pobrane"),
                              values=(rozmiar(sum(p["rozmiar"] for p in rzeczy)), "", f"Ile: {len(rzeczy)}" + (f", widać {self.NAJWIECEJ} największych" if reszta > 0 else "")))
            for p in rzeczy[:self.NAJWIECEJ]:
                i = self.lista.insert(kat, "end", text="", values=(rozmiar(p["rozmiar"]), "" if p.get("sposob") else kiedy_slownie(p["kiedy"]), p.get("opis") or os.path.dirname(p.get("sciezka", ""))))
                self.rzeczy[i] = p | {"kat": kat}
                if p.get("sposob") == "trwale":
                    self.zaznaczone.add(i)
        self.odswiez()
        if not self.rzeczy:
            self.stan.configure(text="Czysto! Nic nie znalazłem")

    def odswiez(self):
        for i, p in self.rzeczy.items():
            self.lista.item(i, text=("" if p["kat"] == "programy" else "☑ " if i in self.zaznaczone else "☐ ") + p["nazwa"])
        ile = sum(self.rzeczy[i]["rozmiar"] for i in self.zaznaczone)
        self.stan.configure(text=f"Zaznaczone: {len(self.zaznaczone)}, razem {rozmiar(ile)}" if self.zaznaczone else "Nic nie jest zaznaczone")
        self.guzik.configure(state="normal" if self.zaznaczone and not self.zajety else "disabled")

    def klik(self, e):
        if self.lista.identify_region(e.x, e.y) in ("tree", "cell") and "indicator" not in str(self.lista.identify_element(e.x, e.y)):
            self.przelacz(self.lista.identify_row(e.y))

    def przelacz(self, i):
        if self.zajety or i not in self.rzeczy or self.rzeczy[i]["kat"] == "programy":
            return
        self.zaznaczone ^= {i}
        self.odswiez()

    def pokaz(self, e):
        p = self.rzeczy.get(self.lista.identify_row(e.y))
        if p and p["kat"] == "programy":
            os.startfile("ms-settings:appsfeatures")
        elif p and p.get("sciezka"):
            import subprocess
            if p.get("sposob"):
                os.startfile(p["sciezka"])
            else:
                subprocess.Popen(f'explorer /select,"{p["sciezka"]}"')
        return "break"

    def usun(self):
        wybrane = [self.rzeczy[i] for i in self.zaznaczone]
        stale = [p for p in wybrane if p.get("sposob")]
        reszta = [p for p in wybrane if not p.get("sposob")]
        pytanie = (f"Do Kosza: {len(reszta)} plików, {rozmiar(sum(p['rozmiar'] for p in reszta))}.\n" if reszta else "") + (
            "Na stałe: " + ", ".join(p["nazwa"] for p in stale) + f", {rozmiar(sum(p['rozmiar'] for p in stale))}.\n" if stale else "")
        if not wybrane or self.zajety or not self.pytaj("Ciastek sprząta", pytanie + "\nUsunąć?", parent=self.okno, default="no"):
            return
        self.w_tle(lambda: usun(wybrane, self.okno.winfo_id(), self.powiedz), self.po_usunieciu)

    def po_usunieciu(self, wynik):
        zwolnione, w_koszu, pominiete = wynik
        try:
            stare = json.loads(WYNIK.read_text(encoding="utf-8"))
            stare = stare if isinstance(stare, dict) else {}
        except (OSError, ValueError):
            stare = {}
        WYNIK.write_text(json.dumps({"kiedy": time.time(), "zwolnione": zwolnione + (stare.get("zwolnione", 0) if stare.get("sesja") == os.getpid() else 0),
                                     "w_koszu": w_koszu + (stare.get("w_koszu", 0) if stare.get("sesja") == os.getpid() else 0), "sesja": os.getpid()}), encoding="utf-8")
        tekst = f"Zwolnione: {rozmiar(zwolnione)}" + (f", do Kosza: {rozmiar(w_koszu)}" if w_koszu else "") + (f", pominięte: {pominiete}" if pominiete else "")
        self.w_tle(lambda: szukaj(self.powiedz, lambda: self.zamkniete), lambda w: (self.wypelnij(w), self.stan.configure(text=tekst)))

    def zamknij(self):
        if self.zajety and self.stan.cget("text").startswith("Usuwam"):
            return
        self.zamkniete = True
        self.okno.destroy()


if __name__ == "__main__":
    try:
        ctypes.windll.shcore.SetProcessDpiAwareness(1)
    except (AttributeError, OSError):
        pass
    Okno().okno.mainloop()
