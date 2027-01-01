"""Pomoc Ciastka: co sie zepsulo (czyta log), samouczek, podpowiedzi i tryby. Wszystko dziala bez internetu."""
import json
import re
import time
from pathlib import Path

# ----- co sie zepsulo -----

# (wzor linii, co powiedziec, czy naprawia sie samo)
ZNANE = [
    (r"błąd 503|overloaded|high demand", "serwery Gemini były przeciążone. To mija samo", True),
    (r"PerDay|limit AI się skończył", "skończył się darmowy limit Gemini na dziś. Jutro wróci", True),
    (r"błąd 429", "za dużo pytań do Gemini naraz. Wystarczy chwila przerwy", True),
    (r"sprawdź klucz|API key not valid|błąd 40[13]", "Gemini nie przyjęło klucza. Sprawdź, czy jest dobrze wklejony", False),
    (r"brak odpowiedzi przez|nie odpowiedziało na czas", "Gemini odpowiadało zbyt długo", True),
    (r"Nie mam połączenia|getaddrinfo|Errno 11001|NameResolution|ConnectionReset|RemoteDisconnected", "nie było internetu albo się zrywał", True),
    (r"głos edge nie działa", "nie działał główny głos, więc mówiłem zapasowym", True),
    (r"PaErrorCode|Invalid input device|Error opening RawInputStream|MME error", "był kłopot z mikrofonem. Sprawdź, czy jest podłączony", False),
    (r"połączenie z telefonem.*(?:Error|błąd)|telefon.*nie odpowiada", "zrywało się połączenie z telefonem. Oba urządzenia muszą być w tym samym Wi-Fi", False),
    (r"okno nie odpowiada", "jedno z okien na komputerze się zawiesiło, więc nie mogłem do niego zajrzeć", True),
    (r"No space left|WinError 112", "zabrakło miejsca na dysku. Powiedz: posprzątaj komputer", False),
    (r"PermissionError|WinError 5\b|WinError 32\b", "Windows nie pozwolił mi ruszyć jednego pliku, bo używał go inny program", True),
    (r"aktualizacja.*(?:Error|błąd)|Nowa wersja się nie uruchomiła", "nie udała się aktualizacja", False),
    (r"ModuleNotFoundError|ImportError|No module named", "brakuje mi jednego dodatku do Pythona", False),
]
NIEZNANE = re.compile(r"^(?:Błąd: |\()(?:([^():]{2,60}):)?.*?\b([A-Z]\w*(?:Error|Exception))\b")


def linie_logu(*pliki):
    wynik = []
    for p in pliki:
        try:
            wynik += p.read_text(encoding="utf-8", errors="replace").splitlines()
        except OSError:
            continue
    return wynik


def diagnoza(linie):
    """(zdania o znanych klopotach, ile nieznanych bledow, ostatni nieznany)."""
    ile, nieznane = {}, []
    for l in linie:
        czas, tresc = re.match(r"(?:\[(\d\d:\d\d)[^\]]*\] )?(.*)", l).groups()
        if re.match(r"(Słyszę|Zrozumiałem|Napisane|Dokładniej|Ciastek)\b", tresc):       # to slowa ludzi i jego wlasne, a nie bledy
            continue
        for wzor, opis, samo in ZNANE:
            if re.search(wzor, tresc, re.I):
                stare = ile.get(opis, (0, "", samo))
                ile[opis] = (stare[0] + 1, czas or stare[1], samo)
                break
        else:
            m = NIEZNANE.search(tresc)
            if m:
                nieznane.append(((m.group(1) or "program").strip(" (:"), m.group(2), czas or ""))
    kolejnosc = sorted(ile.items(), key=lambda x: (x[1][2], -x[1][0]))     # najpierw to, co trzeba naprawic
    return [(o, n, kiedy) for o, (n, kiedy, _) in kolejnosc], nieznane


def opowiedz(linie):
    znane, nieznane = diagnoza(linie)
    if not znane and not nieznane:
        return "W moim dzienniku nie widzę żadnych błędów. Jeśli coś działa źle, powiedz: przygotuj log, i wyślij go razem z opisem"
    zdania = [(o[0].upper() + o[1:]) + (f". Razem {n} razy, ostatnio o {kiedy}" if n > 1 and kiedy else f", o {kiedy}" if kiedy else "") for o, n, kiedy in znane[:3]]
    if nieznane:
        co, _, kiedy = nieznane[-1]
        zdania.append(f"Jest też błąd, którego nie znam: {co}" + (f", o {kiedy}" if kiedy else "") + ". Powiedz: przygotuj log, i wyślij go temu, kto mnie naprawia")
    return ". ".join(z.rstrip(".") for z in zdania)


def wyczysc(tekst, tajne=()):
    """Log do wyslania: bez kluczy, adresow e-mail, numerow i nazwy uzytkownika Windowsa."""
    for s in tajne:
        if len(s) >= 6:
            tekst = tekst.replace(s, "[klucz]")
    tekst = re.sub(r"AIza[\w-]{20,}|AQ\.[\w-]{20,}", "[klucz]", tekst)
    tekst = re.sub(r"[\w.+-]+@[\w-]+\.[\w.]+", "[e-mail]", tekst)
    tekst = re.sub(r"(?i)([a-z]:\\+users\\+)[^\\\s\"']+", r"\1[ja]", tekst)
    tekst = re.sub(r"(?<![\d.:\[])(?:\+48[ -]?)?\d{3}[ -]?\d{3}[ -]?\d{3}(?![\d.:])", "[numer]", tekst)
    return re.sub(r"\b(?:192\.168|10\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01]))\.\d{1,3}\.\d{1,3}\b", "[adres]", tekst)


# ----- samouczek i podpowiedzi -----

# (co powiedziec, po czym poznac, ze powiedzial, pochwala)
LEKCJE = [
    ("Zacznijmy od czegoś łatwego. Powiedz: zatańcz", r"zatańcz|tańcz|potańcz", "Uwielbiam to!"),
    ("Umiem pilnować czasu. Powiedz: minutnik na jedną minutę", r"(?:ustaw |włącz )?minutnik .+", "Dam znać, gdy minie."),
    ("Pamiętam rzeczy za Ciebie. Powiedz: dodaj do listy mleko", r"dodaj (?:do listy .+|.+ do listy)", "Zapytaj kiedyś: co mam na liście."),
    ("Steruję dźwiękiem. Powiedz: ciszej, albo: głośniej", r"(?:trochę )?(?:ciszej|głośniej)", "Działa też: głośność na 50."),
    ("Znam pogodę. Powiedz: pogoda", r"(?:jaka (?:jest )?|a )?pogoda.*", "Miasto zmienisz w ustawieniach."),
    ("Wiem, co u komputera. Powiedz: stan komputera", r"stan komputera|jak komputer", "Gdy muli, powiedz: komputer muli."),
]
# (nazwa, po czym poznac, ze juz tego uzywal, podpowiedz)
PODPOWIEDZI = [
    ("nauka", r"ucz się z|notatki z", "gdy oglądasz poradnik, powiedz: ucz się z tego, a zrobię notatki"),
    ("tlumacz", r"tłumacz", "powiedz: tłumacz na żywo, a będę pokazywał polskie napisy do tego, co widać na ekranie"),
    ("lektor", r"lektor", "oglądasz film z napisami? Powiedz: lektor, a będę je czytał na głos"),
    ("tryby", r"tryb (?:nagr|gran|nauk|film)", "powiedz: tryb nagrywanie, a włączę Twoje programy i będę cicho"),
    ("sprzatanie", r"posprząt|sprząt", "powiedz: posprzątaj komputer, a pokażę, co można usunąć"),
    ("film", r"co to za (?:film|serial)", "gdy leci fragment filmu, zapytaj: co to za film"),
    ("plugin", r"plugin|wtyczk", "umiem robić pluginy na serwer Minecraft. Powiedz: zrób plugin"),
    ("ceny", r"porównaj cen", "powiedz: porównaj ceny, i nazwę rzeczy, a sprawdzę trzy sklepy"),
    ("czytanie", r"przeczytaj", "powiedz: przeczytaj to, a przeczytam na głos tekst z okna"),
    ("umiejetnosci", r"naucz się|umiejętno", "możesz mnie uczyć własnych komend. Powiedz: naucz się, i co mam robić"),
    ("pilnowanie", r"pilnuj", "powiedz: pilnuj tego czatu, a dam znać, gdy Claude albo ChatGPT skończy pisać"),
    ("widzety", r"wid[żz]et", "powiedz: włącz widżety, a na pulpicie pojawią się zegar, muzyka i lista"),
    ("telefon", r"telefon", "powiedz: połącz z telefonem, a będziesz sterować komputerem z telefonu"),
    ("rysowanie", r"narysuj|namaluj", "powiedz: narysuj, i co ma być na obrazku"),
    ("model", r"model", "powiedz: zrób model 3D, i co to ma być. Zbuduję go w Blenderze"),
    ("kopia", r"kopi", "powiedz: zrób swoją kopię, a zapiszę w jednym pliku wszystko, co o mnie ważne"),
    ("log", r"zepsuł|przygotuj log", "gdy coś nie działa, zapytaj: co się zepsuło"),
]


class Podpowiadacz:
    """Pamieta, czego uzytkownik juz uzywal, i co dwa dni podpowiada jedna nowa rzecz."""
    CO_ILE = 2 * 86400

    def __init__(self, plik):
        self.plik = plik
        try:
            d = json.loads(plik.read_text(encoding="utf-8"))
            self.dane = {"uzyte": list(d["uzyte"]), "pokazane": list(d["pokazane"]), "kiedy": float(d["kiedy"])}
        except (OSError, ValueError, KeyError, TypeError):
            self.dane = {"uzyte": [], "pokazane": [], "kiedy": time.time() - self.CO_ILE + 3600}    # pierwsza po godzinie

    def zapisz(self):
        try:
            self.plik.write_text(json.dumps(self.dane), encoding="utf-8")
        except OSError:
            pass

    def uzyl(self, k):
        for nazwa, wzor, _ in PODPOWIEDZI:
            if nazwa not in self.dane["uzyte"] and re.search(wzor, k):
                self.dane["uzyte"].append(nazwa)
                self.zapisz()

    def nastepna(self, teraz=None):
        teraz = teraz or time.time()
        if teraz - self.dane["kiedy"] < self.CO_ILE:
            return ""
        for nazwa, _, tekst in PODPOWIEDZI:
            if nazwa not in self.dane["uzyte"] and nazwa not in self.dane["pokazane"]:
                self.dane["pokazane"].append(nazwa)
                self.dane["kiedy"] = teraz
                self.zapisz()
                return "Przy okazji: " + tekst
        return ""


# ----- tryby -----

# cisza: nie mowi, tylko pokazuje dymek. imie: reaguje tylko na imie. znika: nie widac go na ekranie
TRYBY = {"nagrywanie": {"cisza": True, "imie": True, "znika": True}, "granie": {"cisza": False, "imie": True, "znika": True},
         "nauka": {"cisza": True, "imie": True, "znika": False}, "film": {"cisza": True, "imie": True, "znika": True}}
ODMIANY = (("nagrywanie", r"nagryw\w+|nagrań|nagrania"), ("granie", r"grani\w+|gracza"), ("nauka", r"nauk\w+|do nauki"), ("film", r"film\w*|kino\w*"))


def ktory_tryb(slowo):
    return next((n for n, w in ODMIANY if re.fullmatch(w, slowo)), "")


def wczytaj_tryby(plik):
    try:
        d = json.loads(plik.read_text(encoding="utf-8"))
        return {n: t for n, t in d.items() if n in TRYBY and isinstance(t, dict) and isinstance(t.get("programy"), list)}
    except (OSError, ValueError, AttributeError):
        return {}


def zapisz_tryb(plik, nazwa, programy, glosnosc):
    plik.write_text(json.dumps(wczytaj_tryby(plik) | {nazwa: {"programy": programy, "glosnosc": glosnosc}}, ensure_ascii=False, indent=1), encoding="utf-8")


def lista_programow(k):
    """'obs i discorda' -> ['obs', 'discorda']. Pusta, gdy zadne."""
    if re.search(r"\b(żadn\w+|nic|nie trzeba|bez programów|żaden)\b", k):
        return []
    k = re.sub(r"^(?:no |to |może |włączaj |włącz |otwieraj |otwórz |uruchamiaj |programy )+", "", k)
    return [p.strip() for p in re.split(r",| i | oraz | a także | plus ", k) if p.strip()][:6]
