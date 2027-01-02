"""Podmienia pliki Ciastka na nowa wersje. Gdy nowa sie nie uruchomi, sam przywraca stara. Uruchamia to jarvis.py z kopii w folderze tymczasowym."""
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

WZORY = ("*_dane.txt", "slowa.txt", "kwestie.txt", "*.py")      # obrazy, slowa i program; klucze, notatki i ustawienia zostaja
BEZ_OKNA = getattr(subprocess, "CREATE_NO_WINDOW", 0)


def podmien(skad, dokad, kopia):
    """Najpierw kopia starych plikow, potem nowe. Zwraca nazwy podmienionych."""
    kopia.mkdir(parents=True, exist_ok=True)
    nazwy = [p.name for w in WZORY for p in sorted(skad.glob(w))]
    for n in nazwy:
        if (dokad / n).exists():
            shutil.copy2(dokad / n, kopia / n)
        elif (kopia / n).exists():
            (kopia / n).unlink()
    for n in nazwy:
        shutil.copy2(skad / n, dokad / (n + ".nowy"))
    for n in nazwy:
        os.replace(dokad / (n + ".nowy"), dokad / n)
    return nazwy


def cofnij(kopia, dokad):
    for w in WZORY:
        for p in kopia.glob(w):
            shutil.copy2(p, dokad / p.name)


def uruchom(folder, dodatek=()):
    python = Path(sys.executable)
    okienkowy = python.with_name("pythonw.exe")
    return subprocess.Popen([str(okienkowy if okienkowy.exists() else python), str(folder / "jarvis.py"), *dodatek], cwd=folder, creationflags=BEZ_OKNA)


def czekaj_na_koniec(pid, sekundy=60):
    """Stary Ciastek musi sie najpierw zamknac."""
    if sys.platform != "win32":
        time.sleep(1)
        return
    import ctypes
    k = ctypes.windll.kernel32
    k.OpenProcess.restype = ctypes.c_void_p
    p = k.OpenProcess(0x00100000, False, int(pid))      # SYNCHRONIZE
    if p:
        k.WaitForSingleObject(ctypes.c_void_p(p), sekundy * 1000)
        k.CloseHandle(ctypes.c_void_p(p))
    time.sleep(1)


def main(skad, dokad, pid, sekundy=40):
    dokad, skad = Path(dokad), Path(skad)
    kopia = dokad / "poprzednia_wersja"
    czekaj_na_koniec(pid)
    podmien(skad, dokad, kopia)
    p = uruchom(dokad, ["--po-aktualizacji"])
    for _ in range(sekundy):
        time.sleep(1)
        if p.poll() == 0:                       # ktos po prostu wylaczyl Ciastka
            return 0
        if p.poll() is not None:                # nowa wersja padla od razu po starcie
            cofnij(kopia, dokad)
            (dokad / "aktualizacja_nieudana.txt").write_text(f"Nowa wersja zamknela sie z kodem {p.poll()}. Wrocila poprzednia.\n", encoding="utf-8")
            uruchom(dokad, ["--cofnieta"])
            return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], sys.argv[2], sys.argv[3]))
