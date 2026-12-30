import base64, io, pathlib, zipfile
from PIL import Image
b = io.BytesIO()
with zipfile.ZipFile(b, "w", zipfile.ZIP_DEFLATED) as z:
    for n in ("zwykly", "swieta", "sylwester", "halloween", "urodziny"):
        o = io.BytesIO(); Image.open(f"/tmp/m/n_{n}.png").save(o, "JPEG", quality=92, subsampling=0); z.writestr(n + ".jpg", o.getvalue())
    for p in sorted(pathlib.Path("/tmp/m/ik").glob("*")):
        if p.suffix != ".png": z.write(p, p.name)
    for p in sorted(pathlib.Path("/tmp/m/oz").iterdir()): z.write(p, p.name)
p = None
pathlib.Path("/home/claude/motyw_dane.txt").write_text(base64.b64encode(b.getvalue()).decode(), encoding="ascii"); print(len(b.getvalue()) // 1024, "KB")
