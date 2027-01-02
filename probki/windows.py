"""Zbiera, jak bardzo czytnik waha sie przy kazdej literze, zeby dobrac zasady wyboru slow."""
import io
import json
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, "probki")
import os  # noqa: E402
os.environ["CIASTEK_MODELE"] = "modele"
import czytnik  # noqa: E402
c = czytnik.wczytaj()
random.seed(21)
Z = [l.strip() for l in open("probki/kwestie.txt", encoding="utf-8")]
Z = [z for z in Z if 6 < len(z) < 46]
random.shuffle(Z)
GRUPY = ["aą", "eę", "cć", "nń", "oó", "sś", "zżź", "ltłfi", "AĄ", "CĆ", "SŚ", "ZŻŹ", "LŁ", "EĘ", "OÓ"]
ile = 0
for i, z in enumerate(Z[:400]):
    a = np.random.RandomState(i + 900)
    o = Image.fromarray(a.randint(0, 255, (5, 9, 3), "u1")).resize((1024, 100), Image.BICUBIC)
    n = Image.fromarray(a.randint(0, 255, (25, 256, 3), "u1")).resize((1024, 100)).filter(ImageFilter.GaussianBlur(2))
    o = Image.blend(o, n, .12)
    f = ImageFont.truetype(["arial.ttf", "segoeui.ttf", "verdana.ttf"][(i + 1) % 3], [25, 29, 35][(i // 3) % 3])
    d = ImageDraw.Draw(o)
    sz = d.textlength(z, font=f)
    if sz > 990:
        continue
    d.text(((1024 - sz) / 2, 30), z, font=f, fill=(240, 240, 240), stroke_width=1 + i % 2, stroke_fill=(5, 5, 5))
    b = io.BytesIO()
    o.save(b, "JPEG", quality=[40, 55, 75][i % 3])
    o = Image.open(b).convert("RGB").resize((1536, 150), Image.BICUBIC)          # film 720p na ekranie 1080p
    l = c._linijki(o)
    if not l:
        continue
    x0, y0, x1, y1 = max(l, key=lambda q: q[2] - q[0])
    k = o.crop((int(x0), int(y0), int(x1) + 1, int(y1) + 1))
    w = max(48, int(k.width * 48 / k.height))
    x = np.asarray(k.resize((w, 48), Image.BICUBIC), "f4")[:, :, ::-1] / 127.5 - 1
    p = c.czytaj.run(None, {c.czytaj.get_inputs()[0].name: np.ascontiguousarray(x.transpose(2, 0, 1)[None])})[0][0]
    m = p.argmax(1)
    wy = []
    for t in range(len(m)):
        if not m[t] or t and m[t] == m[t - 1]:
            continue
        e = t
        while e + 1 < len(m) and m[e + 1] == m[t]:
            e += 1
        zn = c.znaki[m[t]]
        okno = p[max(0, t - 1):e + 2].max(0)
        g = next((g for g in GRUPY if zn in g), "")
        wy.append([zn, round(float(okno[m[t]]), 3), {q: round(float(okno[c.znaki.index(q)]), 8) for q in g if q != zn and okno[c.znaki.index(q)] > 1e-7}])
    print("WYNIK", json.dumps([z, wy], ensure_ascii=False))
