#!/usr/bin/env python3
"""Gera o ícone adaptativo, a imagem de abertura e o ícone 512 px a partir de art/v-drums.png."""
from pathlib import Path
from PIL import Image

root = Path(__file__).resolve().parent.parent
art = Image.open(root / "art/v-drums.png").convert("RGB")
res = root / "app/src/main/res"
# Camada de 108 dp: a arte ocupa os 72 dp visíveis; as bordas pretas são a folga do Android.
for density, size in {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}.items():
    inner = size * 2 // 3
    canvas = Image.new("RGB", (size, size), (0, 0, 0))
    canvas.paste(art.resize((inner, inner), Image.LANCZOS), ((size - inner) // 2,) * 2)
    out = res / f"mipmap-{density}"
    out.mkdir(parents=True, exist_ok=True)
    canvas.save(out / "ic_foreground.png", optimize=True)
art.save(res / "drawable-nodpi/splash.jpg", quality=93)
art.resize((512, 512), Image.LANCZOS).save(root / "store/icone-512.png", optimize=True)
