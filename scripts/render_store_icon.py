#!/usr/bin/env python3
from pathlib import Path
import cairosvg
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
SVG = ROOT / "design/icon-concepts/lens-shield.svg"
OUTPUT = ROOT / "store-assets/ic_launcher_512.png"
TMP = OUTPUT.with_suffix(".render.png")

cairosvg.svg2png(url=str(SVG), write_to=str(TMP), output_width=512, output_height=512)
image = Image.open(TMP).convert("RGB")
palette_image = Image.new("P", (1, 1))
palette = []
for color in ("#0A0E17", "#131A2A", "#00E5FF", "#F8FAFC"):
    palette.extend(int(color[index:index + 2], 16) for index in (1, 3, 5))
palette_image.putpalette(palette + [0] * (768 - len(palette)))
rgba = image.quantize(palette=palette_image, dither=Image.Dither.NONE).convert("RGBA")
rgba.save(OUTPUT, format="PNG", optimize=True)
TMP.unlink()
print(f"Rendered {OUTPUT.relative_to(ROOT)} as 512x512 RGBA PNG")
