"""Kopia zapasowa Ciastka: ustawienia, pamiec, notatki i umiejetnosci w jednym pliku zip. Nigdy nie zawiera kluczy ani kodu do telefonu."""
import json
import os
import shutil
import subprocess
import sys
import time
import zipfile
from pathlib import Path

FOLDER = Path(__file__).resolve().parent
PLIKI = ("ustawienia.json", "pamiec.txt", "notatki.txt", "lista.txt", "komendy.txt", "przypomnienia.json", "umiejetnosci.json", "wiedza.json", "zycie.json",
         "czas_gier.json", "tozsamosc.json", "rozmowy.txt", "plugin.json", "tryby.json", "uzyte.json")
NIGDY = ("klucz.txt", "cloudflare.txt", "para.json")      # sprawdza tez, czy ich tresc nie trafila do innych plikow
ZOSTAJE, NAJWIEKSZY, RAZEM = 6, 5 * 2 ** 20, 200 * 2 ** 20
WZOR = "Ciastek-kopia-*.zip"


def dokumenty():
    try:
        import winreg
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, r"Software\Microsoft\Windows\CurrentVersion\Explorer\User Shell Folders") as k:
            return Path(os.path.expandvars(winreg.QueryValueEx(k, "Personal")[0]))
    except (ImportError, OSError):
        return Path.home() / "Documents"


def miejsca(folder=FOLDER):
    """Dokumenty, a gdy leza na tym samym dysku co Ciastek, to jeszcze dysk z Windowsem. Wtedy awaria jednego dysku nie zabiera wszystkiego."""
    glowne = dokumenty() / "Kopie Ciastka"
    wynik, lokalne = [glowne], os.environ.get("LOCALAPPDATA")
    if lokalne and os.path.splitdrive(glowne)[0].lower() == os.path.splitdrive(folder)[0].lower() != os.path.splitdrive(lokalne)[0].lower():
        wynik.append(Path(lokalne) / "Ciastek" / "kopie ciastka")
    return wynik


def pendrive():
    try:
        import ctypes
        k = ctypes.windll.kernel32
        return next((Path(f"{l}:\\") for l in "DEFGHIJKLMNOPQRSTUVWXYZ" if k.GetDriveTypeW(f"{l}:\\") == 2 and os.path.isdir(f"{l}:\\")), None)
    except (ImportError, AttributeError):
        return None


def tajne(folder):
    wynik = []
    for n in NIGDY:
        try:
            tekst = (folder / n).read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        wynik += [s.encode() for s in tekst.replace('"', " ").replace(",", " ").replace("=", " ").split() if len(s) >= 12]
    return wynik


def do_kopii(folder=FOLDER):
    wynik = [folder / n for n in PLIKI if (folder / n).is_file()]
    for p in sorted((folder / "projekty").rglob("*")) if (folder / "projekty").exists() else []:
        if p.is_file() and not p.is_symlink() and "target" not in p.parts and p.name != "budowanie.txt" and p.suffix != ".kopia":
            wynik.append(p)
    return wynik


def zrob(gdzie=None, folder=FOLDER):
    """Zwraca sciezke kopii. Zip powstaje obok i dopiero gotowy dostaje swoja nazwe."""
    cele = [Path(gdzie)] if gdzie else miejsca(folder)
    cele[0].mkdir(parents=True, exist_ok=True)
    cel = cele[0] / time.strftime("Ciastek-kopia-%Y-%m-%d-%H%M.zip")
    tymcz, sekrety, razem = cel.with_suffix(".tmp"), tajne(folder), 0
    with zipfile.ZipFile(tymcz, "w", zipfile.ZIP_DEFLATED) as z:
        for p in do_kopii(folder):
            try:
                if p.stat().st_size > NAJWIEKSZY or razem > RAZEM:
                    continue
                dane = p.read_bytes()
            except OSError:
                continue
            if any(s in dane for s in sekrety):
                print("(kopia: pomijam", p.name + ", bo jest w nim klucz)")
                continue
            razem += len(dane)
            z.writestr(p.relative_to(folder).as_posix(), dane)
        z.writestr("ciastek-kopia.json", json.dumps({"kiedy": time.strftime("%d.%m.%Y %H:%M")}))
    os.replace(tymcz, cel)
    for inne in cele[1:]:
        try:
            inne.mkdir(parents=True, exist_ok=True)
            shutil.copy2(cel, inne / cel.name)
        except OSError as blad:
            print("(druga kopia:", repr(blad)[:150] + ")")
    for g in cele:
        for stara in sorted(g.glob(WZOR))[:-ZOSTAJE]:
            stara.unlink(missing_ok=True)
    return cel


def znajdz(folder=FOLDER):
    """Kopie od najnowszej, takze z pendrive'a i z Pobranych."""
    p = pendrive()
    gdzie = [*miejsca(folder), Path.home() / "Downloads", dokumenty().parent / "Downloads"] + ([p, p / "Kopie Ciastka"] if p else [])
    lokalne = os.environ.get("LOCALAPPDATA")
    if lokalne:
        gdzie.append(Path(lokalne) / "Ciastek" / "kopie ciastka")
    kopie = {k.name: k for g in gdzie if g.exists() for k in g.glob(WZOR)}
    return sorted(kopie.values(), key=lambda k: k.name, reverse=True)


def data(plik):
    """'2027-01-01' z nazwy pliku."""
    c = plik.stem.split("-")
    return f"{c[4]}.{c[3]}.{c[2]}" if len(c) >= 5 else plik.stem


def wczytaj(plik, folder=FOLDER):
    """Przywraca dane. Bierze tylko znane nazwy, wiec kopia nie moze podmienic programu ani klucza. Zwraca liczbe plikow."""
    with zipfile.ZipFile(plik) as z:
        if "ciastek-kopia.json" not in z.namelist():
            raise ValueError("to nie jest kopia Ciastka")
        wpisy = []
        for i in z.infolist():
            n = i.filename
            czesci = n.split("/")
            if n in PLIKI or czesci[0] == "projekty" and len(czesci) > 1 and not any(c in ("", ".", "..") or ":" in c or "\\" in c for c in czesci):
                if i.file_size > NAJWIEKSZY * 2:
                    raise ValueError("za duży plik w kopii")
                wpisy.append(i)
        if sum(i.file_size for i in wpisy) > RAZEM * 2:
            raise ValueError("za duża kopia")
        for i in wpisy:
            if i.filename.endswith(".json") and i.filename in PLIKI:
                json.loads(z.read(i).decode("utf-8-sig"))      # zepsuta kopia nie moze nadpisac dobrych danych
        for i in wpisy:
            cel = folder / i.filename
            cel.parent.mkdir(parents=True, exist_ok=True)
            tymcz = cel.with_name(cel.name + ".wczytywany")
            tymcz.write_bytes(z.read(i))
            os.replace(tymcz, cel)
    return len(wpisy)


def wczytaj_po_zamknieciu(plik, pid):
    """Ciastek musi sie najpierw wylaczyc, bo przy zamykaniu zapisuje swoje dane."""
    import aktualizuj
    aktualizuj.czekaj_na_koniec(pid)
    try:
        zrob(FOLDER / "przed_wczytaniem")
        ile = wczytaj(plik)
        dodatek = ("--kopia", str(ile))
    except (OSError, ValueError, zipfile.BadZipFile) as blad:
        (FOLDER / "kopia_blad.txt").write_text(repr(blad), encoding="utf-8")
        dodatek = ("--kopia", "0")
    aktualizuj.uruchom(FOLDER, dodatek)


def wczytaj_i_wlacz(plik):
    return subprocess.Popen([sys.executable, str(FOLDER / "kopia.py"), "--wczytaj", str(plik), str(os.getpid())], cwd=FOLDER, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))


if __name__ == "__main__" and "--wczytaj" in sys.argv:
    wczytaj_po_zamknieciu(Path(sys.argv[-2]), sys.argv[-1])
