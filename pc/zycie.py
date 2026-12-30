"""Zycie Ciastka: nastroj, poziomy, stroje, zagadywanie i male gry. Sama logika, bez okien. Uzywa tego jarvis.py."""
import datetime
import random
import re

# stroj: (jak o nim mowisz, od ktorego poziomu)
STROJE = {"muszka": (r"muszk\w+", 2), "szalik": (r"szalik\w*", 3), "ciemne": (r"(ciemne |przeciwsłoneczne )?okular\w+( przeciwsłoneczne)?", 4),
          "korona": (r"koron\w+", 6), "impreza": (r"(imprezow\w+ |urodzinow\w+ )?(czapeczk\w+|kapelusz\w*)( imprezow\w+| urodzinow\w+)?", 8)}
NAZWY = {"muszka": "muszka", "szalik": "szalik", "ciemne": "ciemne okulary", "korona": "korona", "impreza": "imprezowy kapelusz"}
BIERNIK = {"muszka": "muszkę", "szalik": "szalik", "ciemne okulary": "ciemne okulary", "korona": "koronę", "imprezowy kapelusz": "imprezowy kapelusz"}
ILE_DZIENNIE = {"wcale": 0, "rzadko": 2, "czesciej": 5}
PUNKTY = {"rozmowa": (2, 1, -8), "pochwala": (3, 8, -4), "przykro": (0, -10, 0), "gra": (4, 3, -30), "glask": (1, 4, -3)}     # punkty, humor, nuda


def nowe(teraz):
    return {"punkty": 0, "humor": 65, "energia": 80, "nuda": 20, "kiedy": teraz, "stroj": "", "urodziny": "", "zagadal": [], "dzis": ["", 0]}


def poziom(d):
    return 1 + int((d["punkty"] / 15) ** .5)


def do_nastepnego(d):
    return 15 * poziom(d) ** 2 - d["punkty"]


def minelo(d, teraz, spi):
    """Potrzeby zmieniaja sie z czasem. Najwyzej doba naraz, zeby po przerwie nie bylo dramatu."""
    h = max(0, min(24, (teraz - d["kiedy"]) / 3600))
    d["kiedy"] = teraz
    d["energia"] = max(5, min(100, d["energia"] + h * (9 if spi else -3)))
    d["nuda"] = max(0, min(100, d["nuda"] + h * (1 if spi else 6)))
    d["humor"] += (62 - d["humor"]) * min(1, h / 12)
    return d


def zdarzenie(d, co, data):
    """Zwraca tekst, gdy wskoczyl nowy poziom. Punkty maja dzienny limit, zeby nie trzeba bylo siedziec bez konca."""
    p, humor, nuda = PUNKTY[co]
    if d["dzis"][0] != data:
        d["dzis"] = [data, 0]
    p = min(p, max(0, 60 - d["dzis"][1]))
    przed = poziom(d)
    d["punkty"] += p
    d["dzis"][1] += p
    d["humor"] = max(0, min(100, d["humor"] + humor))
    d["nuda"] = max(0, min(100, d["nuda"] + nuda))
    if poziom(d) == przed:
        return ""
    nowe_stroje = [NAZWY[s] for s, (_, od) in STROJE.items() if od == poziom(d)]
    return f"Mam poziom {poziom(d)}!" + (f" Nowy strój: {nowe_stroje[0]}. Powiedz: załóż {BIERNIK[nowe_stroje[0]]}" if nowe_stroje else "")


def mina(d):
    return "zly" if d["humor"] < 22 else "smutny" if d["humor"] < 38 else "wesoly" if d["humor"] > 82 else ""


def jak_sie_czujesz(d):
    h = "świetnie" if d["humor"] > 82 else "dobrze" if d["humor"] > 55 else "tak sobie" if d["humor"] > 35 else "kiepsko"
    dodatki = [t for t, tak in (("chce mi się spać", d["energia"] < 25), ("trochę się nudzę, zagramy w coś?", d["nuda"] > 70)) if tak]
    return f"Mam się {h}" + (", ale " + " i ".join(dodatki) if dodatki else "") + f". Poziom {poziom(d)}, do następnego brakuje {do_nastepnego(d)} punktów"


def reakcja(k):
    """(zdarzenie, odpowiedz) na mile i niemile slowa albo None."""
    if re.fullmatch(r"(jesteś |ale (ty )?jesteś )?(super|świetny|najlepszy|kochany|mądry|genialny|słodki|uroczy)( ciastek| ciastku)?"
                    r"|(dobry|dobra robota|brawo|świetna robota)( ciastek| ciastku)?|(kocham|lubię|uwielbiam) cię( ciastku)?|dobra robota", k):
        return "pochwala", random.choice(["Aż mi czekolada mięknie!", "Dzięki, staram się!", "Miło to słyszeć!", "Od razu lepiej się świeci!"])
    if re.fullmatch(r"(jesteś |ale (ty )?jesteś )?(głupi|beznadziejny|brzydki|do niczego|okropny|do bani)( ciastek| ciastku)?|(nie lubię|nienawidzę) cię", k):
        return "przykro", random.choice(["Auć, okruszek mi odpadł. Powiedz, co poprawić", "No dobra, przyjmuję. Co zrobiłem źle?"])
    if re.fullmatch(r"(głaszczę|głaskam|pogłaszczę|przytulam) cię|(głask|przytul)(as|anie|asek)?( głask)?", k):
        return "glask", random.choice(["Mmm, ciepło!", "Uważaj, bo się pokruszę ze szczęścia!"])
    return None


def sezon(dzien, urodziny=""):
    """Stroj na wyjatkowy dzien albo ""."""
    md = (dzien.month, dzien.day)
    if urodziny == f"{dzien.day}.{dzien.month}" or md in ((12, 31), (1, 1)):
        return "impreza"
    return "dynia" if md in ((10, 30), (10, 31)) else ""


def urodziny_z_tekstu(k):
    miesiace = "stycz lut mar kwie maj czerw lip sierp wrze paźdz listop grud".split()
    m = re.search(r"\b(\d{1,2})[. ]+(\d{1,2}|[a-ząćęłńóśźż]+)", k)
    if not m:
        return ""
    miesiac = int(m.group(2)) if m.group(2).isdigit() else next((i for i, x in enumerate(miesiace, 1) if m.group(2).startswith(x)), 0)
    try:
        datetime.date(2024, miesiac, int(m.group(1)))
    except ValueError:
        return ""
    return f"{int(m.group(1))}.{miesiac}"


ZAGADKI = ["Zagramy? Powiedz: kamień, papier, nożyce.", "Myślę o liczbie od 1 do 100. Powiedz: zgadnij liczbę.", "Robię sobie salto dla formy.",
           "Ciekawe, czy piksele mają smak.", "Jak masz chwilę, powiedz: quiz. Mam dobre pytania.", "Policzyłem dziś wszystkie swoje kawałki czekolady. Dwanaście.",
           "Pamiętaj o łyku wody. Ja nie mogę, bo rozmięknę.", "Gdyby coś było nudne do klikania, daj mi to."]


def zagadnij(d, teraz, ile, dziennik=(), dzien=None):
    """Tekst do dymka albo "". Rzadko, z dlugimi przerwami i nigdy z pretensjami."""
    d["zagadal"] = [t for t in d["zagadal"] if teraz - t < 86400]
    if len(d["zagadal"]) >= ILE_DZIENNIE.get(ile, 0) or d["zagadal"] and teraz - d["zagadal"][-1] < 3 * 3600:
        return ""
    d["zagadal"].append(teraz)
    dzien = dzien or datetime.date.today()
    if d["urodziny"] == f"{dzien.day}.{dzien.month}":
        return "Wszystkiego najlepszego! Dziś Twoje urodziny, więc założyłem kapelusz!"
    if (dzien.month, dzien.day) == (12, 31):
        return "Ostatni dzień roku! Jakie masz postanowienie? Moje: nie kruszyć."
    stare = [w for w in dziennik if ": " in w]
    if stare and random.random() < .35:
        data, wpis = random.choice(stare[-60:]).split(": ", 1)
        return f"Wspomnienie z {data}: {wpis}"
    if d["energia"] < 20:
        return "Ziew. Zdrzemnę się chwilę."
    return random.choice(ZAGADKI)


KOMENDA = re.compile(r"(otwórz|włącz|wyłącz|zamknij|idź|puść|zrób|powiedz|jaka|jaki|która|ile|głośniej|ciszej|pokaż|schowaj|załóż|quiz)\b")


class Gra:
    """Jedna gra naraz. odpowiedz(k) zwraca tekst albo None, gdy to nie bylo do gry."""

    def __init__(self, co, quiz=None):
        self.co, self.quiz, self.koniec, self.ruchy, self.wynik = co, quiz, False, 0, [0, 0]
        self.liczba, self.od, self.do = random.randint(1, 100), 1, 100

    def start(self):
        return {"kpn": "Do dwóch wygranych. Mów: kamień, papier albo nożyce!", "liczba": "Mam liczbę od 1 do 100. Zgaduj!",
                "quiz": "Pytanie: " + self.quiz["pytanie"] if self.quiz else ""}[self.co]

    def odpowiedz(self, k, liczba=None):
        if re.fullmatch(r"(koniec|kończę|dość|przerwij|nie chcę)( gry| grać)?|poddaję się", k):
            self.koniec = True
            return "Dobra, koniec gry" + {"liczba": f". Miałem {self.liczba}", "quiz": f". Odpowiedź to {self.quiz['odpowiedz']}" if self.quiz else ""}.get(self.co, "")
        if self.co == "kpn":
            m = re.search(r"kamie|papier|nożyc", k)
            if not m:
                return "Nie dosłyszałem. Kamień, papier czy nożyce?" if len(k.split()) <= 2 and not KOMENDA.match(k) else None
            on, ja = ["kamie", "papier", "nożyc"].index(m.group(0)), random.randrange(3)
            nazwa = ["kamień", "papier", "nożyce"][ja]
            if on == ja:
                return f"Też {nazwa}! Remis, jeszcze raz"
            wygral = (on - ja) % 3 == 1
            self.wynik[0 if wygral else 1] += 1
            if max(self.wynik) >= 2:
                self.koniec = True
                return f"{nazwa.capitalize()}. " + (f"Wygrałeś {self.wynik[0]} do {self.wynik[1]}! Gratulacje" if wygral else f"Wygrałem {self.wynik[1]} do {self.wynik[0]}! Rewanż?")
            return f"{nazwa.capitalize()}. Punkt dla {'Ciebie' if wygral else 'mnie'}. Dalej!"
        if self.co == "liczba":
            if liczba is None:
                return "Nie dosłyszałem, powiedz tylko liczbę" if len(k.split()) <= 2 and not KOMENDA.match(k) else None
            if len(k.split()) > 5:
                return "Powiedz samą liczbę, bo nie wiem, która jest strzałem"
            if not self.od <= liczba <= self.do:        # zwykle zle uslyszane, np. "osiem" zamiast "czterdziesci osiem"
                return f"Słyszę {liczba}, a to na pewno nie to. Szukaj od {self.od} do {self.do}"
            self.ruchy += 1
            if liczba == self.liczba:
                self.koniec = True
                return f"Tak! {self.liczba}. Zgadłeś za {self.ruchy}. razem"
            if liczba < self.liczba:
                self.od = liczba + 1
                return f"{liczba}? Więcej!"
            self.do = liczba - 1
            return f"{liczba}? Mniej!"
        self.koniec = True
        return ""                               # quiz ocenia AI
