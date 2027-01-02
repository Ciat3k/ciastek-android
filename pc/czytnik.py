"""Czytnik napisow z ekranu dla lektora: PP-OCRv5 (PaddleOCR, licencja Apache 2.0), dziala na procesorze i bez internetu.

Myli litery duzo rzadziej niz czytnik Windowsa, zwlaszcza na ruchomym tle. Modele pobieraja sie raz, razem okolo 13 MB.
"""
import hashlib
import os
import urllib.request
from pathlib import Path

MODELE = Path(os.environ.get("CIASTEK_MODELE") or Path(__file__).resolve().parent / "modele")
ZRODLO = "https://github.com/Ciat3k/ciastek-android/releases/download/modele-czytnika/"
PLIKI = {"napisy-szukaj.onnx": "4d97c44a20d30a81aad087d6a396b08f786c4635742afc391f6621f5c6ae78ae", "napisy-czytaj.onnx": "b20bd37c168a570f583afbc8cd7925603890efbcdc000a59e22c269d160b5f5a"}


def pobierz_plik(adres, cel, suma):
    """Pobiera do pliku obok i podmienia dopiero wtedy, gdy to dokladnie ten plik, ktory byl testowany."""
    cel.parent.mkdir(exist_ok=True)
    obok, h = cel.with_suffix(".czesc"), hashlib.sha256()
    with urllib.request.urlopen(adres, timeout=30) as z, open(obok, "wb") as do:
        while kawalek := z.read(1 << 18):
            h.update(kawalek)
            do.write(kawalek)
    if h.hexdigest() != suma:
        obok.unlink()
        raise OSError(f"{cel.name}: pobrany plik ma złą sumę kontrolną")
    os.replace(obok, cel)


def _obszary(mapa):
    """Prostokaty wokol plam na malej siatce: (x0, y0, x1, y1), prawa i dolna krawedz juz za plama."""
    wys, szer = mapa.shape
    numer, rodzic, pudla = {}, [], []

    def korzen(i):
        while rodzic[i] != i:
            i = rodzic[i]
        return i
    for y in range(wys):
        x = 0
        while x < szer:
            if not mapa[y, x]:
                x += 1
                continue
            od = x
            while x < szer and mapa[y, x]:
                x += 1
            nad = {korzen(numer[y - 1, i]) for i in range(od, x) if (y - 1, i) in numer}
            n = min(nad) if nad else len(rodzic)
            if not nad:
                rodzic.append(n)
                pudla.append([od, y, x, y + 1])
            for i in nad:
                rodzic[i] = n
                p, q = pudla[n], pudla[i]
                pudla[n] = [min(p[0], q[0]), min(p[1], q[1]), max(p[2], q[2]), max(p[3], q[3])]
            p = pudla[n]
            pudla[n] = [min(p[0], od), p[1], max(p[2], x), y + 1]
            for i in range(od, x):
                numer[y, i] = n
    return [p for i, p in enumerate(pudla) if rodzic[i] == i]


class Czytnik:
    SZER = 736                              # na takim obrazku szuka napisow
    GRUPY = "aą eę cć nń oó sś zżź ltłfi AĄ EĘ CĆ OÓ SŚ ZŻŹ LŁ".split()      # te litery myli najczesciej

    def __init__(self, folder=MODELE, watki=2):
        import onnxruntime as ort
        o = ort.SessionOptions()
        o.intra_op_num_threads, o.inter_op_num_threads, o.log_severity_level = watki, 1, 3
        self.szukaj, self.czytaj = (ort.InferenceSession(str(Path(folder) / p), o, providers=["CPUExecutionProvider"]) for p in PLIKI)
        self.znaki = [""] + self.czytaj.get_modelmeta().custom_metadata_map["character"].splitlines() + [" "]
        self.podobne = {c: [(q, self.znaki.index(q)) for q in g if q != c] for g in self.GRUPY for c in g}
        self.wybierz = None                 # sklada slowa z liter i ich mozliwych zamian, ustawia to lektor

    def _linijki(self, obraz):
        import numpy as np
        szer = min(self.SZER, obraz.width) // 32 * 32
        wys = max(32, round(obraz.height * szer / obraz.width / 32) * 32)
        x = np.asarray(obraz.resize((szer, wys)), "f4")[:, :, ::-1] / 255
        x = (x - np.array([.485, .456, .406], "f4")) / np.array([.229, .224, .225], "f4")
        m = self.szukaj.run(None, {self.szukaj.get_inputs()[0].name: np.ascontiguousarray(x.transpose(2, 0, 1)[None])})[0][0, 0]
        b = 2                               # siatka co 2 piksele: szybciej, a literom nie szkodzi
        siatka = m[:wys // b * b, :szer // b * b].reshape(wys // b, b, szer // b, b).max((1, 3))
        kx, ky, wynik = obraz.width / szer, obraz.height / wys, []
        for x0, y0, x1, y1 in _obszary(siatka > .3):
            if x1 - x0 < 4 or y1 - y0 < 3 or siatka[y0:y1, x0:x1].mean() < .4:
                continue
            w, h = x1 - x0, y1 - y0
            r = w * h * 1.6 / (2 * (w + h))     # model zaznacza sam srodek liter, wiec ramke trzeba powiekszyc
            wynik.append((max(0, (x0 - r) * b * kx), max(0, (y0 - r) * b * ky), min(obraz.width, (x1 + r) * b * kx), min(obraz.height, (y1 + r) * b * ky)))
        return wynik

    def _przeczytaj(self, kawalek):
        import numpy as np
        from PIL import Image
        w = max(48, int(kawalek.width * 48 / kawalek.height))
        x = np.asarray(kawalek.resize((w, 48), Image.BICUBIC), "f4")[:, :, ::-1] / 127.5 - 1
        o = self.czytaj.run(None, {self.czytaj.get_inputs()[0].name: np.ascontiguousarray(x.transpose(2, 0, 1)[None])})[0][0]
        k, p = o.argmax(1), o.max(1)
        ok = [i for i in range(len(k)) if k[i] and (i == 0 or k[i] != k[i - 1])]
        if not ok:
            return "", 0.0
        litery = []
        for i in ok:
            c, koniec = self.znaki[k[i]], i + 1
            while koniec < len(k) and k[koniec] == k[i]:
                koniec += 1
            inne = self.podobne.get(c, [])
            obok = o[max(0, i - 1):koniec + 1, [n for _, n in inne]].max(0) if inne else []
            litery.append((c, {q: float(v) for (q, _), v in zip(inne, obok) if v > 1e-5}))
        return (self.wybierz(litery) if self.wybierz else "".join(c for c, _ in litery)).strip(), float(np.mean(p[ok]))

    def __call__(self, obraz):
        """Linijki (tekst, x, y, wysokosc, szerokosc) w pikselach podanego obrazu, tak jak tlumacz.czytaj."""
        obraz, wynik = obraz.convert("RGB"), []
        for x0, y0, x1, y1 in self._linijki(obraz):
            if x0 > obraz.width * .75 or x1 < obraz.width * .25:
                continue                    # napis nigdy nie stoi caly z boku
            tekst, pewnosc = self._przeczytaj(obraz.crop((int(x0), int(y0), int(x1) + 1, int(y1) + 1)))
            if tekst and pewnosc > .6:
                h = y1 - y0
                wynik.append((tekst, int(x0 + h * .15), int(y0 + h * .12), int(h * .76), int(x1 - x0 - h * .3)))
        return wynik


def wczytaj():
    """Gotowy czytnik. Brakujace modele najpierw pobiera."""
    for plik, suma in PLIKI.items():
        if not (MODELE / plik).exists():
            pobierz_plik(ZRODLO + plik, MODELE / plik, suma)
    return Czytnik()
