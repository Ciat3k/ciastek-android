"""Wyglad Windowsa w stylu Ciastka: tapeta, ciemny tryb, fioletowy kolor, foldery, kosz i kursor. Przed zmiana zapisuje stare ustawienia i umie je przywrocic.

Zmienia tylko ustawienia Twojego konta, te same, ktore sa w Personalizacji. Plikow systemu nie rusza.
"""
import base64
import ctypes
import datetime
import io
import json
import shutil
import sys
import os
import zipfile
from pathlib import Path

from PIL import Image

FOLDER = Path(__file__).resolve().parent
KATALOG = FOLDER / "motyw"
STARE = KATALOG / "przedtem.json"
WERSJE = {"zwykly": "zwykły", "swieta": "świąteczny", "sylwester": "sylwestrowy", "halloween": "na Halloween", "urodziny": "urodzinowy"}
DANE = FOLDER / "motyw_dane.txt"           # obrazy, ikony i kursory w jednym pliku
RYSUNEK = 2                 # zwiekszyc po zmianie obrazow, wtedy powstana od nowa


def z_paczki(nazwa):
    with zipfile.ZipFile(io.BytesIO(base64.b64decode(DANE.read_text(encoding="ascii")))) as p:
        return p.read(nazwa)


def tapeta(w, h, wersja):
    """Gotowy obraz docięty do ekranu. Gdy ekran jest wezszy, obcina glownie lewa strone, bo ciastko jest po prawej."""
    o = Image.open(io.BytesIO(z_paczki(wersja + ".jpg"))).convert("RGB")
    s = max(w / o.width, h / o.height)
    o = o.resize((max(w, round(o.width * s)), max(h, round(o.height * s))), Image.Resampling.LANCZOS)
    x, y = round((o.width - w) * .66), (o.height - h) // 2
    return o.crop((x, y, x + w, y + h))


def dodatek(nazwa):
    """Sciezka ikony albo kursora, wypakowuje przy pierwszym uzyciu."""
    trzon, _, koncowka = nazwa.partition(".")
    p = KATALOG / "ikony" / f"{trzon}_{RYSUNEK}.{koncowka}"
    if not p.exists():
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_bytes(z_paczki(nazwa))
    return str(p)


def plik_tapety(w, h, wersja):
    p = KATALOG / f"{wersja}_{w}x{h}_{RYSUNEK}.png"
    if not p.exists():
        KATALOG.mkdir(exist_ok=True)
        for stary in KATALOG.glob(f"{wersja}_*.png"):
            stary.unlink(missing_ok=True)
        tymczasowy = KATALOG / "rysuje.tmp"
        tapeta(w, h, wersja).save(tymczasowy, "PNG")
        os.replace(tymczasowy, p)
    return p


def wersja_na_dzis(urodziny="", dzis=None):
    """urodziny: 'DD.MM' albo ''."""
    d = dzis or datetime.date.today()
    if urodziny == f"{d:%d.%m}":
        return "urodziny"
    if (d.month, d.day) >= (12, 30) or (d.month, d.day) == (1, 1):
        return "sylwester"
    if (d.month, d.day) >= (12, 6) or d.month == 1 and d.day <= 6:
        return "swieta"
    if d.month == 10 and d.day >= 25:
        return "halloween"
    return "zwykly"


# ===== USTAWIENIA WINDOWSA =====

PERS = r"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize"
AKC = r"Software\Microsoft\Windows\CurrentVersion\Explorer\Accent"
DWM = r"Software\Microsoft\Windows\DWM"
PULPIT = r"Control Panel\Desktop"
KLASY = r"Software\Classes"
ZNACZKI = r"Software\Microsoft\Windows\CurrentVersion\Explorer\CLSID"
KOSZ, KOMPUTER = ZNACZKI + r"\{645FF040-5081-101B-9F08-00AA002F954E}\DefaultIcon", ZNACZKI + r"\{20D04FE0-3AEA-1069-A2D8-08002B30309D}\DefaultIcon"
KURSORY = r"Control Panel\Cursors"
ODCIENIE = [(214, 192, 240), (178, 146, 218), (146, 110, 194), (112, 78, 158), (74, 51, 106), (44, 31, 63), (27, 19, 39), (206, 156, 108)]     # od jasnego do ciemnego


def abgr(k, a=255):
    return a << 24 | k[2] << 16 | k[1] << 8 | k[0]


def nowe_wartosci():
    glowny, pasek = ODCIENIE[3], ODCIENIE[5]
    return [(PERS, "AppsUseLightTheme", 4, 0), (PERS, "SystemUsesLightTheme", 4, 0), (PERS, "EnableTransparency", 4, 1), (PERS, "ColorPrevalence", 4, 1),
            (AKC, "AccentPalette", 3, b"".join(bytes((*k, 0)) for k in ODCIENIE)), (AKC, "AccentColorMenu", 4, abgr(glowny)), (AKC, "StartColorMenu", 4, abgr(pasek)),
            (DWM, "AccentColor", 4, abgr(ODCIENIE[4])), (DWM, "AccentColorInactive", 4, abgr(ODCIENIE[6])), (DWM, "ColorPrevalence", 4, 1),
            (DWM, "ColorizationColor", 4, 0xC4 << 24 | glowny[0] << 16 | glowny[1] << 8 | glowny[2]), (DWM, "ColorizationAfterglow", 4, 0xC4 << 24 | glowny[0] << 16 | glowny[1] << 8 | glowny[2]),
            (PULPIT, "WallpaperStyle", 1, "10"), (PULPIT, "TileWallpaper", 1, "0"), (PULPIT, "AutoColorization", 4, 0), (PULPIT, "JPEGImportQuality", 4, 100)]


def ikony():
    pelny = kosz_pelny()
    return [(KLASY + r"\Directory\DefaultIcon", "", 1, dodatek("folder.ico")), (KLASY + r"\Folder\DefaultIcon", "", 1, dodatek("folder.ico")),
            (KOSZ, "", 2, dodatek("kosz_pelny.ico" if pelny else "kosz.ico") + ",0"), (KOSZ, "empty", 2, dodatek("kosz.ico") + ",0"), (KOSZ, "full", 2, dodatek("kosz_pelny.ico") + ",0"),
            (KOMPUTER, "", 2, dodatek("komputer.ico") + ",0")]


def kursory():
    return [(KURSORY, n, 2, dodatek(p)) for n, p in (("Arrow", "strzalka.cur"), ("Hand", "reka.cur"), ("Wait", "zajety.ani"), ("AppStarting", "w_tle.ani"))]


def kosz_pelny():
    class Info(ctypes.Structure):
        _fields_ = [("rozmiar", ctypes.c_ulong), ("bajty", ctypes.c_longlong), ("ile", ctypes.c_longlong)]
    i = Info(ctypes.sizeof(Info))
    return ctypes.windll.shell32.SHQueryRecycleBinW(None, ctypes.byref(i)) == 0 and i.ile > 0


def czytaj(klucz, nazwa):
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, klucz) as k:
            wartosc, typ = winreg.QueryValueEx(k, nazwa)
            return [typ, wartosc.hex() if isinstance(wartosc, bytes) else wartosc]
    except OSError:
        return None


def zapisz(klucz, nazwa, typ, wartosc):
    import winreg
    with winreg.CreateKeyEx(winreg.HKEY_CURRENT_USER, klucz, 0, winreg.KEY_SET_VALUE) as k:
        winreg.SetValueEx(k, nazwa, 0, typ, wartosc)


def usun(klucz, nazwa):
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, klucz, 0, winreg.KEY_SET_VALUE) as k:
            winreg.DeleteValue(k, nazwa)
    except OSError:
        pass
    while klucz.startswith(KLASY + "\\"):     # pusty klucz moglby zaslonic systemowy, wiec znika razem z wartoscia
        try:
            with winreg.OpenKey(winreg.HKEY_CURRENT_USER, klucz) as k:
                if any(winreg.QueryInfoKey(k)[:2]):
                    return
            winreg.DeleteKey(winreg.HKEY_CURRENT_USER, klucz)
        except OSError:
            return
        klucz = klucz.rpartition("\\")[0]


def obecna_tapeta():
    b = ctypes.create_unicode_buffer(600)
    ctypes.windll.user32.SystemParametersInfoW(0x73, 600, b, 0)
    return b.value


def ustaw_tapete(sciezka):
    if not ctypes.windll.user32.SystemParametersInfoW(20, 0, str(sciezka), 3):
        raise OSError("Windows nie przyjął tapety")


def odswiez():
    """Mowi Windowsowi, ze zmienily sie kolory."""
    wynik = ctypes.c_size_t()
    for co in ("ImmersiveColorSet", "WindowsThemeElement"):
        ctypes.windll.user32.SendMessageTimeoutW(ctypes.c_void_p(0xFFFF), 0x1A, ctypes.c_void_p(0), ctypes.c_wchar_p(co), 2, 2000, ctypes.byref(wynik))
    ctypes.windll.user32.SystemParametersInfoW(0x57, 0, None, 0)               # kursory
    ctypes.windll.shell32.SHChangeNotify(0x08000000, 0x1000, None, None)       # ikony
    ctypes.windll.shell32.SHUpdateRecycleBinIcon()


def wlaczony():
    return STARE.exists()


# ===== FOLDERY NA PULPICIE =====

def pulpit():
    """Prawdziwy folder pulpitu, takze przeniesiony na inny dysk."""
    b = ctypes.create_unicode_buffer(600)
    ctypes.windll.shell32.SHGetFolderPathW(None, 0x10, None, 0, b)
    return Path(b.value)


def atrybuty(p, nowe=None):
    k = ctypes.windll.kernel32
    if nowe is not None:
        return k.SetFileAttributesW(str(p), nowe or 0x80)
    return k.GetFileAttributesW(str(p)) & 0xFFFFFFFF


def odswiez_folder(p):
    ctypes.windll.shell32.SHChangeNotify(0x1000, 5, ctypes.c_wchar_p(str(p)), None)
    ctypes.windll.shell32.SHChangeNotify(0x2000, 5, ctypes.c_wchar_p(str(p)), None)


def foldery_do_zmiany():
    """Foldery z pulpitu bez wlasnej ikony. Tych, ktore maja juz desktop.ini, nie rusza."""
    wynik = []
    for d in os.scandir(pulpit()):
        try:
            if d.is_dir(follow_symlinks=False) and not atrybuty(d.path) & 0x406 and not os.path.exists(os.path.join(d.path, "desktop.ini")):     # 0x406: ukryte, systemowe, skroty
                wynik.append(d.path)
        except OSError:
            pass
    return wynik


def ubierz_foldery():
    """Robi to samo co 'Zmien ikone' we wlasciwosciach folderu. Zapisuje, co zmienil. Zwraca liczbe nowych."""
    nowe = foldery_do_zmiany()
    if not nowe or not wlaczony():
        return 0
    dane = json.loads(STARE.read_text(encoding="utf-8"))
    lista, znane = dane.setdefault("foldery", []), {x[0] for x in dane.get("foldery", [])}
    lista += [[p, atrybuty(p)] for p in nowe if p not in znane]
    zapisz_stare(dane)
    ile = 0
    for p in nowe:
        ini = Path(p) / "desktop.ini"
        try:
            ini.write_text(f"[.ShellClassInfo]\nIconResource={dodatek('folder.ico')},0\n", encoding="utf-16")
            atrybuty(ini, 0x26)             # ukryty, systemowy, archiwalny
            atrybuty(p, atrybuty(p) | 1)    # bez tego Windows nie czyta desktop.ini
            odswiez_folder(p)
            ile += 1
        except OSError:                     # brak uprawnien do tego folderu
            pass
    return ile


def rozbierz_foldery(dane):
    for p, stare in dane.pop("foldery", []):
        ini = Path(p) / "desktop.ini"
        try:
            if ini.exists() and str(KATALOG) in ini.read_text(encoding="utf-16"):       # tylko nasz plik
                atrybuty(ini, 0x80)
                ini.unlink()
                if not stare & 1:
                    atrybuty(p, atrybuty(p) & ~1)
                odswiez_folder(p)
        except (OSError, UnicodeError):
            pass


def przywroc(wartosci):
    for k, n, stara in wartosci:
        if stara is None:
            usun(k, n)
        else:
            zapisz(k, n, stara[0], bytes.fromhex(stara[1]) if stara[0] == 3 else stara[1])


def zapisz_stare(dane):
    tymczasowy = STARE.with_suffix(".tmp")
    tymczasowy.write_text(json.dumps(dane, ensure_ascii=False, indent=1), encoding="utf-8")
    os.replace(tymczasowy, STARE)


def wlacz(wersja, z_ikonami=True, z_kursorem=True):
    """Zapamietuje stary wyglad i wlacza nowy. Mozna wolac wiele razy: pierwszy zapis starego wygladu zostaje."""
    u = ctypes.windll.user32
    try:
        ctypes.windll.shcore.SetProcessDpiAwareness(1)
    except (AttributeError, OSError):
        pass
    w, h = max(1024, u.GetSystemMetrics(0)), max(600, u.GetSystemMetrics(1))
    plik = plik_tapety(w, h, wersja)
    if wlaczony():
        dane = json.loads(STARE.read_text(encoding="utf-8"))
    else:
        zapas = Path(os.environ.get("APPDATA", "")) / "Microsoft/Windows/Themes/TranscodedWallpaper"
        if zapas.exists():
            shutil.copyfile(zapas, KATALOG / "stara_tapeta.jpg")
        dane = {"tapeta": obecna_tapeta(), "wartosci": []}
    grupy = [(True, nowe_wartosci()), (z_ikonami, ikony()), (z_kursorem, kursory())]
    znane = {(k, n) for k, n, _ in dane["wartosci"]}
    dane["wartosci"] += [[k, n, czytaj(k, n)] for _, g in grupy for k, n, _, _ in g if (k, n) not in znane]
    zapisz_stare(dane)                      # dopiero teraz mozna cokolwiek zmieniac
    for chce, g in grupy:
        if chce:
            for k, n, typ, wartosc in g:
                zapisz(k, n, typ, wartosc)
        else:                               # wylaczona czesc wraca do tego, co bylo
            klucze = {(k, n) for k, n, _, _ in g}
            przywroc([x for x in dane["wartosci"] if (x[0], x[1]) in klucze])
    ustaw_tapete(plik)
    if z_ikonami:
        ubierz_foldery()
    else:
        rozbierz_foldery(dane)
        zapisz_stare(dane)
    odswiez()


def wylacz():
    """Przywraca wszystko, co bylo przed motywem. False, gdy nie byl wlaczony."""
    if not wlaczony():
        return False
    dane = json.loads(STARE.read_text(encoding="utf-8"))
    przywroc(dane["wartosci"])
    rozbierz_foldery(dane)
    t, kopia = dane.get("tapeta") or "", KATALOG / "stara_tapeta.jpg"
    if t and not Path(t).exists() and kopia.exists():
        t = str(kopia)
    ustaw_tapete(t)
    odswiez()
    STARE.unlink()
    return True


if __name__ == "__main__":
    if "wylacz" in sys.argv:
        wylacz()
    else:
        wlacz(next((a for a in sys.argv[1:] if a in WERSJE), "zwykly"), "bez_ikon" not in sys.argv, "bez_kursora" not in sys.argv)
