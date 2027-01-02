"""Porownuje na Windowsie nowy czytnik napisow z czytnikiem systemu."""
import difflib
import hashlib
import io
import os
import random
import re
import shutil
import sys
import time
import urllib.request

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, "probki")
sys.path.insert(0, "pc")
os.makedirs("modele", exist_ok=True)
B = "https://www.modelscope.cn/models/RapidAI/RapidOCR/resolve/v3.10.0/onnx/PP-OCRv5/"
for cel, adresy in (("napisy-czytaj.onnx", ["rec/latin_PP-OCRv5_rec_mobile.onnx"]), ("napisy-szukaj.onnx", ["det/ch_PP-OCRv5_det_mobile.onnx", "det/ch_PP-OCRv5_mobile_det.onnx", "det/multi_PP-OCRv5_det_mobile.onnx"])):
    for a in adresy:
        try:
            d = urllib.request.urlopen(B + a).read()
            open("modele/" + cel, "wb").write(d)
            print("WYNIK", a, len(d), hashlib.sha256(d).hexdigest())
            break
        except Exception as blad:
            print("WYNIK", a, blad)
import czytnik  # noqa: E402
import tlumacz  # noqa: E402
import lektor  # noqa: E402
random.seed(4)
Z = [l.strip() for l in open("probki/kwestie.txt", encoding="utf-8")]
Z = random.sample([z for z in Z if 8 < len(z) < 62], 50)
font = ImageFont.truetype("arial.ttf", 46)


def tlo(r, trudne):
    a = np.random.RandomState(r)
    o = Image.fromarray(a.randint(0, 255, (5, 9, 3), "u1")).resize((1536, 432), Image.BICUBIC)
    n = Image.fromarray(a.randint(0, 255, (108, 384, 3), "u1")).resize((1536, 432)).filter(ImageFilter.GaussianBlur(2))
    return Image.blend(o, n, .35 if trudne else .08)


def cer(a, b):
    u = lambda q: re.sub(r"[^\w ]", "", q.lower()).strip()  # noqa: E731
    return 1 - difflib.SequenceMatcher(None, u(a), u(b), autojunk=False).ratio()


W = {}
for szer in (736, 544, 960):
    c = czytnik.Czytnik("modele")
    c.SZER = szer
    for trudne in (False, True):
        for i, z in enumerate(Z):
            o = tlo(i, trudne)
            d = ImageDraw.Draw(o)
            dwie = len(z) > 34
            sl = z.split()
            linie = [" ".join(sl[:len(sl) // 2]), " ".join(sl[len(sl) // 2:])] if dwie else [z]
            for j, l in enumerate(linie):
                d.text(((1536 - d.textlength(l, font=font)) / 2, 320 - 56 * (len(linie) - 1 - j)), l, font=font, fill=(245, 245, 245), stroke_width=2, stroke_fill=(10, 10, 10))
            b = io.BytesIO()
            o.save(b, "JPEG", quality=45)
            o = Image.open(b).convert("RGB")
            for nazwa, f in ((f"nowy {szer}", c), ("windows", lambda q: tlumacz.czytaj(q.resize((1000, 281)), "pl"))):
                if nazwa == "windows" and szer != 736:
                    continue
                s = time.time()
                l = f(o)
                t = time.time() - s
                rozm = (1536, 432) if nazwa != "windows" else (1000, 281)
                surowe = " ".join(x[0] for x in sorted(l, key=lambda q: q[2]))
                wyb = " ".join(lektor.wybierz(l, *rozm)[0])
                W.setdefault((nazwa, "trudne" if trudne else "film"), []).append((cer(surowe, z), cer(wyb, z), wyb == z, t))
                if i < 16 and nazwa == "nowy 736":
                    print("WYNIK", z, "|", surowe, "|", wyb)
for k, l in W.items():
    print("WYNIK", *k, "blad surowy", round(float(np.mean([a[0] for a in l])), 3), "po slowniku", round(float(np.mean([a[1] for a in l])), 3), "idealnie", sum(a[2] for a in l), "z", len(l), "czas", round(float(np.median([a[3] for a in l])), 3))
