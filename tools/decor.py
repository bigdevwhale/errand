"""Cuts the small decor out of the «sign» painting, so each bought piece shows on the bare office too (#9).

    python tools/decor.py              # writes res/drawable-nodpi/decor_<item>_<phase>.webp
    python tools/decor.py --preview out.png

The office is painted in stages (depot_<stage>_<phase>); the second one, with the enamel sign, also has the
flag, the clock, the lamp, the mailbox and the window flowers. Before the sign is bought none of them showed,
however many were paid for. Each piece is cut from depot_1 where it differs from depot_0 (a soft mask), for
the day, the evening and the night, and is drawn over depot_0 at its place (DECOR in ui/art/Depot.kt).
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
PHASES = ["day", "eve", "night"]
# boxes in painting pixels (1080 × 660 = the 360 × 220 plan × 3)
BOXES = {
    "flag": (138, 40, 210, 192),
    "clock": (548, 40, 682, 226),
    "lamp": (16, 250, 98, 592),
    "mailbox": (910, 384, 984, 462),
    "flowers": (178, 452, 558, 514),
}


def cut(name, ph):
    a = np.asarray(Image.open(RES / f"depot_0_{ph}.webp").convert("RGB")).astype(int)
    b = Image.open(RES / f"depot_1_{ph}.webp").convert("RGB")
    bb = np.asarray(b).astype(int)
    x0, y0, x1, y1 = BOXES[name]
    d = np.abs(a[y0:y1, x0:x1] - bb[y0:y1, x0:x1]).sum(2) > 45
    d = ndimage.binary_opening(d, iterations=1)
    d = ndimage.binary_closing(d, iterations=3)
    d = ndimage.binary_fill_holes(d)
    d = ndimage.binary_dilation(d, iterations=2)
    mask = Image.fromarray((d * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.2))
    patch = b.crop((x0, y0, x1, y1)).convert("RGBA")
    patch.putalpha(mask)
    return patch


def main():
    out = {}
    for name in BOXES:
        for ph in PHASES:
            p = cut(name, ph)
            out[(name, ph)] = p
            if "--preview" not in sys.argv:
                p.save(RES / f"decor_{name}_{ph}.webp", "WEBP", lossless=True)
    if "--preview" in sys.argv:
        dst = sys.argv[sys.argv.index("--preview") + 1]
        rows = []
        for ph in PHASES:
            base = Image.open(RES / f"depot_0_{ph}.webp").convert("RGBA")
            for name, (x0, y0, _, _) in BOXES.items():
                base.alpha_composite(out[(name, ph)], (x0, y0))
            rows.append(base)
        c = Image.new("RGB", (1080, 660 * 3))
        for i, r in enumerate(rows):
            c.paste(r, (0, 660 * i))
        c.save(dst)
        print(dst)


if __name__ == "__main__":
    main()
