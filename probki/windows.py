"""Porownuje na Windowsie czytniki napisow i mierzy lokalny glos lektora."""
import difflib
import glob
import importlib.metadata as im
import io
import random
import re
import sys
import tarfile
import time
import urllib.request
import wave
import zipfile

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, "pc")
import tlumacz  # noqa: E402
import onnxruntime as ort  # noqa: E402
for p in ("piper-tts", "onnxruntime", "numpy"):
    print("WYNIK", p, im.version(p))
# ----- glos -----
g = "pl_PL-meski_wg_glos-medium"
urllib.request.urlretrieve(f"https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-{g}.tar.bz2", "g.tar.bz2")
with tarfile.open("g.tar.bz2") as t:
    t.extractall("g", filter="data")
from piper import PiperVoice, SynthesisConfig  # noqa: E402
m = glob.glob("g/*/*.onnx")[0]
s = time.time()
v = PiperVoice.load(m)
print("WYNIK glos wczytany", round(time.time() - s, 2))
for z in ("Co ty tu robisz?", "Nie.", "Nie wiem, czy to dobry pomysł, ale innego wyjścia nie mamy.", "Co ty tu robisz?"):
    s = time.time()
    with wave.open(io.BytesIO(), "wb") as w:
        v.synthesize_wav(z, w, syn_config=SynthesisConfig(length_scale=1 / 1.18))
        ile = w.getnframes() / w.getframerate()
    print("WYNIK glos", z, round(time.time() - s, 3), "s, dzwiek", round(ile, 2))
# ----- czytnik -----
zz = zipfile.ZipFile(glob.glob("ro/*.whl")[0])
y = zz.read([n for n in zz.namelist() if n.endswith("default_models.yaml")][0]).decode()
adresy = [l.strip() for l in y.splitlines() if "latin" in l]
print("WYNIK", "\nWYNIK ".join(adresy[:14]))
url = next(re.search(r"https?://\S+latin_PP-OCRv5\S+\.onnx", l)[0] for l in adresy if re.search(r"https?://\S+latin_PP-OCRv5\S+\.onnx", l))
dane = urllib.request.urlopen(url).read()
import hashlib  # noqa: E402
print("WYNIK model", url, len(dane), hashlib.sha256(dane).hexdigest())
op = ort.SessionOptions()
op.intra_op_num_threads = 2
ses = ort.InferenceSession(dane, op, providers=["CPUExecutionProvider"])
znaki = [""] + ses.get_modelmeta().custom_metadata_map["character"].splitlines() + [" "]
print("WYNIK znakow", len(znaki), ses.get_inputs()[0].shape, ses.get_outputs()[0].shape, "polskie", [c for c in "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ" if c not in znaki])


def rozpoznaj(kawalek):
    w = max(48, int(kawalek.width * 48 / kawalek.height))
    x = np.asarray(kawalek.convert("RGB").resize((w, 48), Image.BICUBIC), "f4")[:, :, ::-1] / 127.5 - 1
    o = ses.run(None, {ses.get_inputs()[0].name: np.ascontiguousarray(x.transpose(2, 0, 1)[None])})[0][0]
    k, p = o.argmax(1), o.max(1)
    dob = [i for i in range(len(k)) if k[i] and (i == 0 or k[i] != k[i - 1])]
    return "".join(znaki[k[i]] for i in dob), float(np.mean([p[i] for i in dob])) if dob else 0


random.seed(4)
Z = [l.strip() for l in open("probki/kwestie.txt", encoding="utf-8")]
Z = random.sample([z for z in Z if 8 < len(z) < 60], 60)
font = ImageFont.truetype("arial.ttf", 46)


def tlo(r):
    a = np.random.RandomState(r)
    o = Image.fromarray(a.randint(0, 255, (14, 30, 3), "u1")).resize((1536, 432), Image.BICUBIC)
    n = Image.fromarray(a.randint(0, 255, (108, 384, 3), "u1")).resize((1536, 432)).filter(ImageFilter.GaussianBlur(2))
    return Image.blend(o, n, .35)


def cer(a, b):
    u = lambda q: re.sub(r"[^\w ]", "", q.lower()).strip()  # noqa: E731
    return 1 - difflib.SequenceMatcher(None, u(a), u(b), autojunk=False).ratio()


W = {}
def dopisz(k, blad, czas, ok):  # noqa: E302
    W.setdefault(k, []).append((blad, czas, ok))


for i, z in enumerate(Z):
    o = tlo(i)
    d = ImageDraw.Draw(o)
    sz = d.textlength(z, font=font)
    d.text(((1536 - sz) / 2, 320), z, font=font, fill=(245, 245, 245), stroke_width=2, stroke_fill=(10, 10, 10))
    b = io.BytesIO()
    o.save(b, "JPEG", quality=45)                   # jak film z sieci
    o = Image.open(b).convert("RGB")
    for nazwa, szer in (("win 1000", 1000), ("win 1536", 1536)):
        x = o.resize((szer, int(432 * szer / 1536)), Image.BICUBIC) if szer != 1536 else o
        s = time.time()
        linie = tlumacz.czytaj(x, "pl")
        c = time.time() - s
        n = max(linie, key=lambda l: difflib.SequenceMatcher(None, l[0], z).ratio()) if linie else ("", 0, 0, 1, 1)
        dopisz(nazwa, cer(n[0], z), c, n[0] == z)
        if linie:
            t, X, Y, H, L = n
            q = H * .25
            kaw = x.crop((max(0, int(X - q * 2)), max(0, int(Y - q)), int(X + L + q * 2), int(Y + H + q)))
            s = time.time()
            r, p = rozpoznaj(kaw)
            dopisz(nazwa + " + latin", cer(r, z), c + time.time() - s, r == z)
            if i < 14 and szer == 1536:
                print("WYNIK", z, "|", t, "|", r, round(p, 2))
    kaw = o.crop((int((1536 - sz) / 2) - 20, 310, int((1536 + sz) / 2) + 20, 385))
    s = time.time()
    r, p = rozpoznaj(kaw)
    dopisz("latin idealny wycinek", cer(r, z), time.time() - s, r == z)
for k, l in W.items():
    print("WYNIK", k, "blad", round(float(np.mean([a for a, *_ in l])), 4), "czas", round(float(np.median([b for _, b, _ in l])), 3), "bez bledu", sum(c for *_, c in l), "z", len(Z))
